package com.power.powercables.conduit.network;

import com.power.powercables.conduit.ConduitKind;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Extra links between conduit bundles that are not next to each other, added by blocks outside the bundle
 * (for example the AE2 Quantum Conduit Tunnel part sitting on an ME cable next to the bundle).
 * A provider must be symmetric: if A links to B, B must link to A.
 */
public final class ConduitLinks {
    @FunctionalInterface
    public interface Provider {
        /** Reports the positions of the bundles linked to the bundle at pos for the given conduit kind. */
        void collect(ServerLevel level, BlockPos pos, ConduitKind kind, Consumer<BlockPos> out);
    }

    /** Says whether a bundle face looks at a tunnel (the conduit arms then reach out to it). */
    @FunctionalInterface
    public interface FaceProvider {
        boolean isLinkFace(net.minecraft.world.level.Level level, BlockPos bundlePos, net.minecraft.core.Direction dir);
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();
    private static final List<FaceProvider> FACES = new CopyOnWriteArrayList<>();

    private static final List<java.util.function.BiPredicate<net.minecraft.world.level.BlockGetter, BlockPos>> AE2_HOSTS =
            new CopyOnWriteArrayList<>();

    /** Registered by the AE2 module: true for an AE2 cable bus (fluix cable with parts). */
    public static void registerAe2Host(java.util.function.BiPredicate<net.minecraft.world.level.BlockGetter, BlockPos> test) {
        AE2_HOSTS.add(test);
    }

    /** Conduits that touch such a block end with the "ae2_connector" piece instead of the normal connector. */
    public static boolean isAe2Host(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        for (var test : AE2_HOSTS) {
            if (test.test(level, pos)) {
                return true;
            }
        }
        return false;
    }

    public static void registerFace(FaceProvider provider) {
        FACES.add(provider);
    }

    /** True when the bundle side faces a tunnel part: every conduit draws an arm to it (no item / fluid I/O). */
    public static boolean isLinkFace(net.minecraft.world.level.Level level, BlockPos bundlePos, net.minecraft.core.Direction dir) {
        for (FaceProvider provider : FACES) {
            if (provider.isLinkFace(level, bundlePos, dir)) {
                return true;
            }
        }
        return false;
    }

    private ConduitLinks() {}

    public static void register(Provider provider) {
        PROVIDERS.add(provider);
    }

    static void collect(ServerLevel level, BlockPos pos, ConduitKind kind, Consumer<BlockPos> out) {
        for (Provider provider : PROVIDERS) {
            provider.collect(level, pos, kind, out);
        }
    }
}
