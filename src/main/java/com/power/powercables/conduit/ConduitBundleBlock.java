package com.power.powercables.conduit;

import com.power.powercables.compat.sable.SableSupport;

import com.mojang.serialization.MapCodec;
import com.power.powercables.ModTags;
import com.power.powercables.registry.ModItems;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.power.powercables.menu.ConduitConfigMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.material.FluidState;

public class ConduitBundleBlock extends BaseEntityBlock {
    public static final MapCodec<ConduitBundleBlock> CODEC = simpleCodec(ConduitBundleBlock::new);

    public ConduitBundleBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** Drawn by a BlockEntityRenderer (one model per conduit). */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConduitBundleBlockEntity(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle) {
            return bundle.getShape();
        }
        return Block.box(5, 5, 5, 11, 11, 11);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getShape(state, level, pos, context);
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        for (IBundleExtension extension : bundle.getExtensions()) {
            ItemInteractionResult result = extension.use(player, hand, stack, hit);
            if (result != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
                return result;
            }
        }
        if (!stack.is(ModTags.WRENCHES)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.sidedSuccess(true);
        }

        Vec3 local = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        ConduitPart part = bundle.findPart(local);
        if (part == null) {
            return ItemInteractionResult.sidedSuccess(false);
        }
        if (player.isShiftKeyDown()) {
            // sneak + wrench: dismantle the targeted conduit / part in one click
            bundle.dismantlePart(part, player, true);
            return ItemInteractionResult.sidedSuccess(false);
        }
        if (part.kind() == null) {
            return ItemInteractionResult.sidedSuccess(false);
        }
        ConduitKind kind = part.kind();
        ConduitInstance conduit = bundle.getConduit(kind);
        if (conduit == null) {
            return ItemInteractionResult.sidedSuccess(false);
        }
        Component name = ModItems.conduitItem(conduit.type()).get().getDescription();

        Direction side = part.side() != null ? part.side() : hit.getDirection();
        SideMode mode = bundle.cycleSideMode(kind, side);
        if (mode != null) {
            player.displayClientMessage(Component.translatable("message.powercables.conduit_side_mode", name,
                    Component.translatable("direction.powercables." + side.getSerializedName()),
                    Component.translatable(mode.translationKey())), true);
        }
        return ItemInteractionResult.sidedSuccess(false);
    }

    /** Empty hand: open the configuration GUI of the targeted conduit side. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
                || !(level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle)) {
            return InteractionResult.PASS;
        }
        Vec3 local = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        ConduitPart part = bundle.findPart(local);
        if (part == null || part.kind() == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            ConduitKind kind = part.kind();
            Direction side = part.side() != null ? part.side() : hit.getDirection();
            ConduitInstance conduit = bundle.getConduit(kind);
            if (conduit == null) {
                return InteractionResult.PASS;
            }
            if (kind == ConduitKind.POWER) {
                // nothing to set in a GUI: power conduits are only changed with the wrench
                player.displayClientMessage(Component.translatable("message.powercables.wrench_only"), true);
                return InteractionResult.CONSUME;
            }
            Component title = Component.translatable("gui.powercables.conduit_config_title",
                    ModItems.conduitItem(conduit.type()).get().getDescription(),
                    Component.translatable("direction.powercables." + side.getSerializedName()));
            serverPlayer.openMenu(new SimpleMenuProvider(
                    (id, inventory, p) -> new ConduitConfigMenu(id, inventory, pos, kind, side), title),
                    buf -> {
                        buf.writeBlockPos(pos);
                        buf.writeByte(kind.ordinal());
                        buf.writeByte(side.ordinal());
                    });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ------------------------------------------------------------- redstone

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    /**
     * Redstone dust / repeaters only connect to a bundle side that has an enabled redstone conduit
     * (isSignalSource alone would make dust connect to every conduit bundle).
     */
    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        if (!(level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle)) {
            return false;
        }
        var redstone = bundle.getConduit(com.power.powercables.conduit.ConduitKind.REDSTONE);
        if (redstone == null) {
            return false;
        }
        if (direction == null) {
            return true;
        }
        // 'direction' points from the wire towards this block
        return redstone.mode(direction.getOpposite()) != SideMode.DISCONNECTED;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        // 'direction' points from the asking block towards this block
        if (level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle) {
            return bundle.getRedstoneOutput(direction.getOpposite());
        }
        return 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return getSignal(state, level, pos, direction);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle) {
            bundle.onNeighborChanged();
        }
    }

    /**
     * Breaking (survival or creative) removes only the conduit / part the player is looking at.
     * The block itself is only removed together with its last part.
     */
    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean willHarvest, FluidState fluid) {
        if (level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle) {
            ConduitPart part = targetedPart(bundle, player, pos);
            if (part != null && bundle.partCount() > 1) {
                if (!level.isClientSide) {
                    bundle.dismantlePart(part, player, false);
                }
                return false;
            }
            bundle.setCreativeBreak(player.getAbilities().instabuild);
        }
        return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    /** The part the player is looking at (works on both sides: the client has the same part list). */
    @Nullable
    static ConduitPart targetedPart(ConduitBundleBlockEntity bundle, Player player, BlockPos pos) {
        HitResult hit = player.pick(player.blockInteractionRange() + 1.0, 1.0F, false);
        Vec3 local;
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK
                && blockHit.getBlockPos().equals(pos)) {
            local = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        } else {
            // fallback: the point of the look ray closest to the block centre
            // (eye and look turned into the block's space, so this also works on a Sable physics object)
            Vec3 eye = SableSupport.toBlockSpace(player.level(), pos, player.getEyePosition());
            Vec3 look = SableSupport.toBlockSpaceDirection(player.level(), pos, player.getLookAngle());
            Vec3 center = Vec3.atCenterOf(pos);
            double distance = eye.distanceTo(center);
            local = eye.add(look.scale(distance)).subtract(pos.getX(), pos.getY(), pos.getZ());
        }
        return bundle.findPart(local);
    }

    /** Drops every conduit when the bundle is removed (the loot table is empty). */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle) {
            for (ItemStack drop : bundle.collectDrops()) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, drop);
            }
            bundle.onBlockRemoved();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** Middle click (pick block): the conduit or part under the crosshair. */
    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle)) {
            return ItemStack.EMPTY;
        }
        ConduitPart part = null;
        if (target instanceof BlockHitResult hit) {
            part = bundle.findPart(hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ()));
        }
        if (part == null) {
            part = targetedPart(bundle, player, pos);
        }
        if (part == null) {
            return ItemStack.EMPTY;
        }
        if (part.kind() != null) {
            ConduitInstance conduit = bundle.getConduit(part.kind());
            return conduit == null ? ItemStack.EMPTY : new ItemStack(ModItems.conduitItem(conduit.type()).get());
        }
        if (part.extensionId() != null) {
            IBundleExtension extension = bundle.getExtension(part.extensionId());
            if (extension != null) {
                java.util.List<ItemStack> drops = new java.util.ArrayList<>();
                extension.collectDrops(drops);
                for (ItemStack drop : drops) {
                    if (!drop.isEmpty()) {
                        return drop.copyWithCount(1);
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }
}
