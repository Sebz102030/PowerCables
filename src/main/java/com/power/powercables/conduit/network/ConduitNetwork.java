package com.power.powercables.conduit.network;

import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitKind;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** A connected group of bundles that all carry a conduit of one kind. Ticked by the manager, never by blocks. */
public abstract class ConduitNetwork {
    protected final ConduitKind kind;
    final Map<BlockPos, ConduitBundleBlockEntity> nodes = new HashMap<>();

    protected ConduitNetwork(ConduitKind kind) {
        this.kind = kind;
    }

    /** The bundles that make up this network. */
    public Collection<ConduitBundleBlockEntity> bundles() {
        return nodes.values();
    }

    public ConduitKind kind() {
        return kind;
    }

    /** Rebuilds cached endpoints. Called only when the topology changed. */
    abstract void rebuild(ServerLevel level);

    abstract void tick(ServerLevel level);
}
