package com.power.powercables.conduit;

import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

public interface IBundleExtensionFactory {
    ResourceLocation id();

    IBundleExtension create();

    /** Creates the extension for a placement on the given side of the bundle (null when not side based). */
    default IBundleExtension createFor(@Nullable Direction side) {
        return create();
    }

    default boolean canAttach(ConduitBundleBlockEntity host, @Nullable Direction side) {
        return true;
    }

    /** Whether the item may create a brand-new bundle block when no accepting bundle is targeted. */
    default boolean canCreateNewBundle() {
        return false;
    }
}
