package com.power.powercables.conduit.network;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.conduit.IBundleExtension;
import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Owns all conduit networks. One tick listener per level: no block entity ticks.
 * Topology is rebuilt incrementally: only the networks touched by a change are dissolved and rebuilt.
 */
@EventBusSubscriber(modid = PowerCables.MOD_ID)
public final class ConduitNetworkManager {
    private record NodeKey(BlockPos pos, ConduitKind kind) {}

    private static final class LevelData {
        final Map<BlockPos, ConduitBundleBlockEntity> bundles = new HashMap<>();
        final Set<BlockPos> pendingInit = new LinkedHashSet<>();
        final Set<NodeKey> dirty = new LinkedHashSet<>();
        final Map<ConduitKind, Map<BlockPos, ConduitNetwork>> networkOf = new EnumMap<>(ConduitKind.class);
        final Set<ConduitNetwork> networks = Collections.newSetFromMap(new IdentityHashMap<>());

        LevelData() {
            for (ConduitKind kind : ConduitKind.values()) {
                networkOf.put(kind, new HashMap<>());
            }
        }
    }

    private static final Map<ResourceKey<Level>, LevelData> LEVELS = new HashMap<>();

    private ConduitNetworkManager() {}

    private static LevelData data(Level level) {
        return LEVELS.computeIfAbsent(level.dimension(), key -> new LevelData());
    }

    // ------------------------------------------------------------ bundle API

    public static void register(ConduitBundleBlockEntity bundle) {
        if (!(bundle.getLevel() instanceof ServerLevel level)) {
            return;
        }
        LevelData data = data(level);
        BlockPos pos = bundle.getBlockPos().immutable();
        data.bundles.put(pos, bundle);
        data.pendingInit.add(pos);
        for (var conduit : bundle.getConduits()) {
            data.dirty.add(new NodeKey(pos, conduit.kind()));
        }
    }

    public static void unregister(ConduitBundleBlockEntity bundle) {
        if (!(bundle.getLevel() instanceof ServerLevel level)) {
            return;
        }
        LevelData data = data(level);
        BlockPos pos = bundle.getBlockPos().immutable();
        if (data.bundles.get(pos) == bundle) {
            data.bundles.remove(pos);
        }
        data.pendingInit.remove(pos);
        for (ConduitKind kind : ConduitKind.values()) {
            data.dirty.add(new NodeKey(pos, kind));
        }
    }

    public static void markDirty(ConduitBundleBlockEntity bundle, ConduitKind kind) {
        if (bundle.getLevel() instanceof ServerLevel level) {
            data(level).dirty.add(new NodeKey(bundle.getBlockPos().immutable(), kind));
        }
    }

    /** Marks every conduit kind of the bundle at pos (if any) for a network rebuild. */
    public static void markDirtyAt(ServerLevel level, BlockPos pos) {
        LevelData data = LEVELS.get(level.dimension());
        if (data == null || !data.bundles.containsKey(pos)) {
            return;
        }
        for (ConduitKind kind : ConduitKind.values()) {
            data.dirty.add(new NodeKey(pos.immutable(), kind));
        }
    }

    /** The network of the given kind that contains the bundle at pos, or null. */
    @Nullable
    public static ConduitNetwork networkAt(ServerLevel level, BlockPos pos, ConduitKind kind) {
        LevelData data = LEVELS.get(level.dimension());
        return data == null ? null : data.networkOf.get(kind).get(pos);
    }

    // ----------------------------------------------------------------- ticks

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            LevelData data = LEVELS.get(level.dimension());
            if (data != null) {
                tick(level, data);
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            LEVELS.remove(level.dimension());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LEVELS.clear();
    }

    private static void tick(ServerLevel level, LevelData data) {
        if (!data.pendingInit.isEmpty()) {
            for (BlockPos pos : new ArrayList<>(data.pendingInit)) {
                ConduitBundleBlockEntity bundle = data.bundles.get(pos);
                if (bundle != null && !bundle.isRemoved()) {
                    bundle.updateConnections();
                }
            }
            data.pendingInit.clear();
        }
        if (!data.dirty.isEmpty()) {
            rebuild(level, data);
        }
        for (ConduitNetwork network : data.networks.toArray(new ConduitNetwork[0])) {
            network.tick(level);
        }
    }

    private static void rebuild(ServerLevel level, LevelData data) {
        Set<NodeKey> work = new LinkedHashSet<>(data.dirty);
        data.dirty.clear();
        Set<NodeKey> expanded = new LinkedHashSet<>(work);

        for (NodeKey key : work) {
            ConduitNetwork network = data.networkOf.get(key.kind()).get(key.pos());
            if (network != null) {
                data.networks.remove(network);
                for (BlockPos pos : network.nodes.keySet()) {
                    data.networkOf.get(network.kind()).remove(pos);
                    expanded.add(new NodeKey(pos, network.kind()));
                }
                network.nodes.clear();
            }
        }

        for (NodeKey key : expanded) {
            if (data.networkOf.get(key.kind()).containsKey(key.pos())) {
                continue;
            }
            ConduitBundleBlockEntity bundle = data.bundles.get(key.pos());
            if (bundle == null || bundle.isRemoved() || bundle.getConduit(key.kind()) == null) {
                continue;
            }
            build(level, data, key.pos(), key.kind(), bundle);
        }
    }

    private static void build(ServerLevel level, LevelData data, BlockPos start, ConduitKind kind,
                              ConduitBundleBlockEntity startBundle) {
        ConduitNetwork network = kind.createNetwork();
        Map<BlockPos, ConduitNetwork> membership = data.networkOf.get(kind);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        network.nodes.put(start, startBundle);
        membership.put(start, network);

        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            ConduitBundleBlockEntity bundle = data.bundles.get(pos);
            if (bundle == null) {
                continue;
            }
            // tunnels (extensions) can link two bundles that are not adjacent
            for (IBundleExtension extension : bundle.getExtensions()) {
                ConduitBundleBlockEntity partner = extension.linkedBundle(kind);
                if (partner != null && !partner.isRemoved() && data.bundles.get(partner.getBlockPos()) == partner
                        && partner.getConduit(kind) != null && !membership.containsKey(partner.getBlockPos())) {
                    network.nodes.put(partner.getBlockPos(), partner);
                    membership.put(partner.getBlockPos(), network);
                    queue.add(partner.getBlockPos());
                }
            }
            // links added from outside the bundle (AE2 quantum tunnel parts)
            ConduitLinks.collect(level, pos, kind, linked -> {
                ConduitBundleBlockEntity partner = data.bundles.get(linked);
                if (partner == null || partner.isRemoved() || linked.equals(pos) || partner.getConduit(kind) == null) {
                    return;
                }
                ConduitNetwork other = membership.get(linked);
                if (other == network) {
                    return;
                }
                if (other != null) {
                    // the far side was built before the link existed: dissolve it, the search below takes it over
                    data.networks.remove(other);
                    for (BlockPos member : other.nodes.keySet()) {
                        membership.remove(member);
                    }
                    other.nodes.clear();
                }
                BlockPos key = linked.immutable();
                network.nodes.put(key, partner);
                membership.put(key, network);
                queue.add(key);
            });
            for (Direction dir : Direction.values()) {
                if (!bundle.hasLink(kind, dir)) {
                    continue;
                }
                BlockPos next = pos.relative(dir);
                ConduitBundleBlockEntity other = data.bundles.get(next);
                if (other == null || other.isRemoved() || membership.containsKey(next)
                        || !other.hasLink(kind, dir.getOpposite())) {
                    continue;
                }
                network.nodes.put(next, other);
                membership.put(next, network);
                queue.add(next);
            }
        }
        network.rebuild(level);
        data.networks.add(network);
    }
}
