package com.power.powercables.conduit;

import com.power.powercables.registry.ModBlocks;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Shared "put something into a bundle, or create a bundle for it" logic of conduit and extension items. */
public final class BundlePlacer {
    private BundlePlacer() {}

    private static boolean accepts(Level level, BlockPos pos, Direction side,
                                   BiPredicate<ConduitBundleBlockEntity, Direction> predicate) {
        return level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle && predicate.test(bundle, side);
    }

    /**
     * @param accepts   whether an existing bundle can take the item (second argument = side of the bundle that was targeted)
     * @param allowNew  whether a new bundle may be created
     * @param apply     performs the change on the server; returns true when the item should be consumed
     */
    public static InteractionResult use(UseOnContext context, BiPredicate<ConduitBundleBlockEntity, Direction> accepts,
                                        boolean allowNew, BiPredicate<ConduitBundleBlockEntity, Direction> apply) {
        Level level = context.getLevel();
        BlockPos clicked = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockPos target;
        Direction side;

        if (accepts(level, clicked, face, accepts)) {
            target = clicked;
            side = face;
        } else {
            BlockPos adjacent = clicked.relative(face);
            if (accepts(level, adjacent, face.getOpposite(), accepts)) {
                target = adjacent;
                side = face.getOpposite();
            } else if (allowNew) {
                BlockPlaceContext placeContext = new BlockPlaceContext(context);
                if (!placeContext.canPlace()) {
                    return InteractionResult.FAIL;
                }
                target = placeContext.getClickedPos();
                side = target.equals(clicked) ? face : face.getOpposite();
            } else {
                return InteractionResult.FAIL;
            }
        }

        if (!level.isClientSide) {
            boolean created = false;
            if (!(level.getBlockEntity(target) instanceof ConduitBundleBlockEntity)) {
                level.setBlock(target, ModBlocks.CONDUIT_BUNDLE.get().defaultBlockState(), 3);
                created = true;
            }
            if (level.getBlockEntity(target) instanceof ConduitBundleBlockEntity bundle) {
                if (apply.test(bundle, side)) {
                    Player player = context.getPlayer();
                    if (player == null || !player.getAbilities().instabuild) {
                        context.getItemInHand().shrink(1);
                    }
                    level.playSound(null, target, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
                } else if (created && bundle.isBundleEmpty()) {
                    level.removeBlock(target, false);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
