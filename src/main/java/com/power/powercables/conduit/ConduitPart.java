package com.power.powercables.conduit;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * drop: a vertical piece that takes an arm down to a low block (slab, pressure plate...).
 * shiftY: how far (1/16 block, negative = down) a connector was moved from its normal place.
 *
 * One selectable piece of a bundle: a conduit core (side == null), a conduit arm (side != null),
 * the connector plate where an arm meets a block (connector == true), or a shape contributed by an extension
 * (extensionId != null).
 */
public record ConduitPart(@Nullable ConduitKind kind, @Nullable Direction side,
                          @Nullable ResourceLocation extensionId, VoxelShape shape, List<AABB> boxes, boolean connector,
                          boolean drop, double shiftY, boolean ae2End) {

    public static ConduitPart of(@Nullable ConduitKind kind, @Nullable Direction side,
                                 @Nullable ResourceLocation extensionId, VoxelShape shape) {
        return new ConduitPart(kind, side, extensionId, shape, shape.toAabbs(), false, false, 0, false);
    }

    public static ConduitPart connector(ConduitKind kind, Direction side, VoxelShape shape) {
        return new ConduitPart(kind, side, null, shape, shape.toAabbs(), true, false, 0, false);
    }

    public static ConduitPart connector(ConduitKind kind, Direction side, VoxelShape shape, double shiftY) {
        return new ConduitPart(kind, side, null, shape, shape.toAabbs(), true, false, shiftY, false);
    }

    public static ConduitPart drop(ConduitKind kind, Direction side, VoxelShape shape) {
        return new ConduitPart(kind, side, null, shape, shape.toAabbs(), false, true, 0, false);
    }

    /** End plate where a conduit meets an AE2 cable bus (own texture / model, set back a little from the face). */
    public static ConduitPart ae2End(ConduitKind kind, Direction side, VoxelShape shape) {
        return new ConduitPart(kind, side, null, shape, shape.toAabbs(), true, false, 0, true);
    }
}
