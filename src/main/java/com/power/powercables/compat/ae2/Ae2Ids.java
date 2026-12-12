package com.power.powercables.compat.ae2;

import com.power.powercables.PowerCables;
import net.minecraft.resources.ResourceLocation;

public final class Ae2Ids {
    public static final ResourceLocation CABLE = id("ae2_cable");
    public static final ResourceLocation DENSE_CABLE = id("ae2_dense_cable");
    public static final ResourceLocation STORAGE_CONDUIT = id("storage_conduit");
    public static final ResourceLocation STORAGE_INTERFACE = id("storage_connect_interface");
    public static final ResourceLocation QUANTUM_TUNNEL = id("quantum_tunnel");

    private Ae2Ids() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, path);
    }

    /** Full texture path used to draw the extension with this id. */
    public static ResourceLocation texture(ResourceLocation id) {
        return ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/conduit/" + id.getPath() + ".png");
    }
}
