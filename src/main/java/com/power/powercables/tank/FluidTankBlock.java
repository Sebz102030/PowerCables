package com.power.powercables.tank;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.power.powercables.ModTags;
import com.power.powercables.menu.TankMenu;
import com.power.powercables.registry.ModDataComponents;
import com.power.powercables.storage.IoMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Single-fluid multiblock tank. Touching tank blocks (any tier) form one tank, like the power bank.
 * Wrench: cycle a face mode. Sneak + wrench: dismantle (the item keeps its fluid). Bucket / fluid container:
 * fill or empty it. Empty hand: GUI. Sneak + empty hand: tank info.
 */
public class FluidTankBlock extends BaseEntityBlock {
    public static final MapCodec<FluidTankBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            TankTier.CODEC.fieldOf("tier").forGetter(FluidTankBlock::tier),
            propertiesCodec()
    ).apply(i, FluidTankBlock::new));

    /** Per side: true when the neighbour there is another tank block (the outline is drawn only on free sides). */
    public static final Map<Direction, BooleanProperty> CONNECTED = PipeBlock.PROPERTY_BY_DIRECTION;

    private final TankTier tier;

    public FluidTankBlock(TankTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
        BlockState state = stateDefinition.any();
        for (BooleanProperty property : CONNECTED.values()) {
            state = state.setValue(property, false);
        }
        registerDefaultState(state);
    }

    public TankTier tier() {
        return tier;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        CONNECTED.values().forEach(builder::add);
    }

    static BlockState withConnections(BlockState state, LevelAccessor level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            state = state.setValue(CONNECTED.get(dir),
                    level.getBlockState(pos.relative(dir)).getBlock() instanceof FluidTankBlock);
        }
        return state;
    }

    /** Refuses a placement that would join two tanks holding different fluids. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        List<FluidStack> fluids = new ArrayList<>();
        SimpleFluidContent carried = context.getItemInHand().get(ModDataComponents.STORED_FLUID.get());
        if (carried != null && !carried.isEmpty()) {
            fluids.add(carried.copy());
        }
        for (Direction dir : Direction.values()) {
            if (level.getBlockEntity(pos.relative(dir)) instanceof FluidTankBlockEntity other) {
                FluidStack fluid;
                if (level.isClientSide) {
                    fluid = other.displayFluid();
                } else {
                    TankNetwork net = other.getNetwork();
                    fluid = net == null ? other.pendingShare() : net.fluid();
                }
                if (!fluid.isEmpty()) {
                    fluids.add(fluid);
                }
            }
        }
        for (FluidStack a : fluids) {
            for (FluidStack b : fluids) {
                if (!FluidStack.isSameFluidSameComponents(a, b)) {
                    if (!level.isClientSide && context.getPlayer() != null) {
                        context.getPlayer().displayClientMessage(
                                Component.translatable("message.powercables.tank_mixed_fluids"), true);
                    }
                    return null;
                }
            }
        }
        return withConnections(defaultBlockState(), level, pos);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(CONNECTED.get(direction), neighborState.getBlock() instanceof FluidTankBlock);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidTankBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FluidTankBlockEntity be) {
            be.joinNow();
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof FluidTankBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.is(ModTags.WRENCHES)) {
            if (!level.isClientSide) {
                if (player.isShiftKeyDown()) {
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
        // buckets and other fluid containers: fill / empty them directly (the redstone controls still apply)
        // a tank item is placed (to build the multiblock), not used as a bucket
        if (FluidTankBlockEntity.isFluidContainer(stack)
                && !(stack.getItem() instanceof com.power.powercables.item.FluidTankBlockItem)) {
            IFluidHandler handler = be.getFluidHandler(null);
            if (handler != null && FluidUtil.interactWithFluidHandler(player, hand, handler)) {
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return level.isClientSide ? ItemInteractionResult.SUCCESS : ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof FluidTankBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            TankNetwork net = be.getNetwork();
            if (net != null) {
                Component fluid = net.fluid().isEmpty() ? Component.translatable("gui.powercables.tank_empty")
                        : net.fluid().getHoverName();
                player.displayClientMessage(Component.translatable("message.powercables.tank_info", fluid,
                        buckets(net.amount()), buckets(net.capacity()), fmt(net.maxIo()), net.size()), true);
            }
        } else if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, p) -> new TankMenu(id, inventory, be),
                    state.getBlock().getName()), buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (level.getBlockEntity(pos) instanceof FluidTankBlockEntity be) {
            be.updatePowered();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof FluidTankBlockEntity be) {
            be.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    private static String fmt(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    /** mB as buckets with up to 3 decimals: 12500 -> "12.5". */
    public static String buckets(long mb) {
        if (mb % 1000 == 0) {
            return fmt(mb / 1000);
        }
        String text = String.format(Locale.ROOT, "%,.3f", mb / 1000.0);
        return text.replaceAll("0+$", "");
    }

    /** Whether the wrench hit the middle strip of a horizontal face, where the level bar is drawn. */
    static boolean onBar(BlockHitResult hit, BlockPos pos, Direction face) {
        double u = face.getAxis() == Direction.Axis.Z ? hit.getLocation().x - pos.getX() : hit.getLocation().z - pos.getZ();
        return Math.abs(u - 0.5) <= 5 / 16.0;
    }
}
