package com.power.powercables.compat.sable;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Sable (Create: Aeronautics physics) support through the Sable Companion library.
 * Blocks on a Sable physics object (sub-level) live in a far away "plot" and are moved / turned when drawn, so
 * every check that mixes a player position (world space) with a block position (plot space) goes through here.
 * Without Sable installed the companion's default implementation is used and nothing changes.
 */
public final class SableSupport {
    private SableSupport() {}

    /** Max distance (squared) for an open GUI, same as vanilla containers. */
    private static final double REACH_SQ = 64.0;

    @Nullable
    public static SubLevelAccess subLevel(Level level, BlockPos pos) {
        return SableCompanion.INSTANCE.getContaining(level, pos);
    }

    public static boolean onSubLevel(Level level, BlockPos pos) {
        return subLevel(level, pos) != null;
    }

    /** Squared distance from the player to the block centre, correct when the block is on a physics object. */
    public static double distanceSq(Player player, BlockPos pos) {
        return SableCompanion.INSTANCE.distanceSquaredWithSubLevels(player.level(), player.getX(), player.getY(),
                player.getZ(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    /** GUI still valid: the player is within 8 blocks of the block (also on a moving physics object). */
    public static boolean withinReach(Player player, BlockPos pos) {
        return distanceSq(player, pos) <= REACH_SQ;
    }

    /** World space point to the block's own space (plot space when it is on a physics object). */
    public static Vec3 toBlockSpace(Level level, BlockPos pos, Vec3 world) {
        SubLevelAccess sub = subLevel(level, pos);
        return sub == null ? world : sub.logicalPose().transformPositionInverse(world);
    }

    /** World space direction to the block's own space (only the rotation of the physics object). */
    public static Vec3 toBlockSpaceDirection(Level level, BlockPos pos, Vec3 world) {
        SubLevelAccess sub = subLevel(level, pos);
        return sub == null ? world : sub.logicalPose().transformNormalInverse(world);
    }
}
