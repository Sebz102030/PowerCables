package com.power.powercables.storage;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.power.powercables.ModTags;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
import com.power.powercables.menu.BankMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;

public class StorageBankBlock extends BaseEntityBlock {
    public static final MapCodec<StorageBankBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            StorageTier.CODEC.fieldOf("tier").forGetter(StorageBankBlock::tier),
            propertiesCodec()
    ).apply(i, StorageBankBlock::new));

    /** Visual fill level 0 (empty) .. 5 (full), shown on the block like the Ender IO capacitor bank. */
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 5);

    private final StorageTier tier;

    public StorageBankBlock(StorageTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
        BlockState state = stateDefinition.any().setValue(CHARGE, 0);
        for (BooleanProperty property : CONNECTED.values()) {
            state = state.setValue(property, false);
        }
        registerDefaultState(state);
    }

    /**
     * Per side: true when the neighbour there is another bank block (any tier). The block model draws its dark
     * 1px outline only along edges whose side is NOT connected, so a multiblock looks like one big block.
     */
    public static final java.util.Map<Direction, BooleanProperty> CONNECTED = PipeBlock.PROPERTY_BY_DIRECTION;

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGE);
        CONNECTED.values().forEach(builder::add);
    }

    static BlockState withConnections(BlockState state, LevelAccessor level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            state = state.setValue(CONNECTED.get(dir),
                    level.getBlockState(pos.relative(dir)).getBlock() instanceof StorageBankBlock);
        }
        return state;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withConnections(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(CONNECTED.get(direction), neighborState.getBlock() instanceof StorageBankBlock);
    }

    public StorageTier tier() {
        return tier;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageBankBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof StorageBankBlockEntity be) {
            be.joinNow();
        }
    }

    /**
     * Wrench: click a face = cycle its mode (In/Out > In > Out > Off); click the middle strip of a side face =
     * show / hide the charge bar there (this block only).
     * Sneak + wrench = dismantle the block in one click (the item keeps its energy; nothing drops in creative).
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ModTags.WRENCHES)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof StorageBankBlockEntity be) {
            if (player.isShiftKeyDown()) {
                // drops are created before the block is removed, so the item gets this block's share of energy
                level.destroyBlock(pos, !player.getAbilities().instabuild, player);
                return ItemInteractionResult.sidedSuccess(false);
            }
            Direction face = hit.getDirection();
            if (be.isInternalFace(face)) {
                return ItemInteractionResult.sidedSuccess(false);
            }
            if (face.getAxis().isHorizontal() && onBar(hit, pos, face)) {
                boolean shown = be.toggleBar(face);
                player.displayClientMessage(Component.translatable(shown ? "message.powercables.bar_shown"
                        : "message.powercables.bar_hidden"), true);
                return ItemInteractionResult.sidedSuccess(false);
            }
            IoMode mode = be.cycleMode(face, false);
            player.displayClientMessage(Component.translatable("message.powercables.side_mode",
                    Component.translatable("direction.powercables." + face.getSerializedName()),
                    Component.translatable(mode.translationKey())), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Empty hand: open the bank GUI. Sneak + empty hand: show bank info in the action bar. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof StorageBankBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            BankNetwork net = be.getNetwork();
            if (net != null) {
                player.displayClientMessage(Component.translatable("message.powercables.bank_info",
                        fmt(net.energy()), fmt(net.capacity()), fmt(net.maxIo()), net.size()), true);
            }
        } else if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, p) -> new BankMenu(id, inventory, be),
                    state.getBlock().getName()), buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (level.getBlockEntity(pos) instanceof StorageBankBlockEntity be) {
            be.updatePowered();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof StorageBankBlockEntity be) {
            be.dropContents(); // charge / discharge slot items always drop
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    private static String fmt(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    /** Whether the wrench hit the middle strip of a horizontal face, where the level bar is drawn. */
    static boolean onBar(BlockHitResult hit, BlockPos pos, Direction face) {
        double u = face.getAxis() == Direction.Axis.Z ? hit.getLocation().x - pos.getX() : hit.getLocation().z - pos.getZ();
        return Math.abs(u - 0.5) <= 3 / 16.0;
    }
}
