package com.power.powercables.conduit;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/** Service registry for bundle extensions. Empty unless an optional module registers into it. */
public final class BundleExtensions {
    private static final Map<ResourceLocation, IBundleExtensionFactory> FACTORIES = new ConcurrentHashMap<>();

    private BundleExtensions() {}

    public static void register(IBundleExtensionFactory factory) {
        FACTORIES.put(factory.id(), factory);
    }

    @Nullable
    public static IBundleExtensionFactory get(ResourceLocation id) {
        return FACTORIES.get(id);
    }

    public static Collection<IBundleExtensionFactory> all() {
        return FACTORIES.values();
    }
}
