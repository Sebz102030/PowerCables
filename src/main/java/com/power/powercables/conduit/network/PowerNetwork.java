package com.power.powercables.conduit.network;

import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitInstance;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.conduit.SideMode;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Energy network. Endpoints (blocks next to the conduits) are discovered once per topology change and
 * cached. Every tick the network pulls from "extract" endpoints and pushes into "insert" endpoints.
 * Throughput: each endpoint is limited by the tier of the conduit it touches, the network total by the
 * highest tier in the network.
 */
public final class PowerNetwork extends ConduitNetwork {
    /** both = the side is Extract + Insert: it never sends to another Extract + Insert side (no ping-pong). */
    private record Endpoint(BlockPos pos, BlockCapabilityCache<IEnergyStorage, Direction> cache, int rate, boolean both) {
        @Nullable
        IEnergyStorage handler() {
            return cache.getCapability();
        }
    }

    private final List<Endpoint> extractors = new ArrayList<>();
    private final List<Endpoint> inserters = new ArrayList<>();
    private long budget;
    private int rotation;

    public PowerNetwork(ConduitKind kind) {
        super(kind);
    }

    @Override
    void rebuild(ServerLevel level) {
        extractors.clear();
        inserters.clear();
        budget = 0;
        for (ConduitBundleBlockEntity bundle : nodes.values()) {
            ConduitInstance conduit = bundle.getConduit(kind);
            if (conduit == null) {
                continue;
            }
            int rate = conduit.type().rate();
            budget = Math.max(budget, rate);
            for (Direction dir : Direction.values()) {
                if (!conduit.hasEndpoint(dir)) {
                    continue;
                }
                SideMode mode = conduit.mode(dir);
                if (mode == SideMode.DISCONNECTED) {
                    continue;
                }
                BlockPos neighbour = bundle.getBlockPos().relative(dir);
                BlockCapabilityCache<IEnergyStorage, Direction> cache = BlockCapabilityCache.create(
                        Capabilities.EnergyStorage.BLOCK, level, neighbour, dir.getOpposite());
                Endpoint endpoint = new Endpoint(neighbour, cache, rate, mode == SideMode.BOTH);
                if (mode.canExtract()) {
                    extractors.add(endpoint);
                }
                if (mode.canInsert()) {
                    inserters.add(endpoint);
                }
            }
        }
    }

    @Override
    void tick(ServerLevel level) {
        if (extractors.isEmpty() || inserters.isEmpty() || budget <= 0) {
            return;
        }
        long remaining = budget;
        int insertCount = inserters.size();
        int[] demand = new int[insertCount];
        long totalDemand = 0;
        for (int i = 0; i < insertCount; i++) {
            Endpoint endpoint = inserters.get(i);
            IEnergyStorage handler = endpoint.handler();
            if (handler != null) {
                demand[i] = handler.receiveEnergy((int) Math.min(endpoint.rate(), remaining), true);
                totalDemand += demand[i];
            }
        }
        if (totalDemand <= 0) {
            return;
        }

        int extractCount = extractors.size();
        int start = rotation++ % extractCount;
        for (int n = 0; n < extractCount && remaining > 0 && totalDemand > 0; n++) {
            Endpoint source = extractors.get((start + n) % extractCount);
            IEnergyStorage from = source.handler();
            if (from == null) {
                continue;
            }
            int want = (int) Math.min(Math.min(source.rate(), remaining), totalDemand);
            int available = from.extractEnergy(want, true);
            if (available <= 0) {
                continue;
            }
            int moved = distribute(source, available, demand, insertCount);
            if (moved > 0) {
                from.extractEnergy(moved, false);
                remaining -= moved;
                totalDemand -= moved;
            }
        }
    }

    /** Pushes up to 'amount' into the inserters (round-robin start) and returns what was accepted. */
    private int distribute(Endpoint source, int amount, int[] demand, int insertCount) {
        int left = amount;
        int moved = 0;
        int start = rotation % insertCount;
        for (int n = 0; n < insertCount && left > 0; n++) {
            int index = (start + n) % insertCount;
            Endpoint target = inserters.get(index);
            if (demand[index] <= 0 || target.pos().equals(source.pos()) || (source.both() && target.both())) {
                continue;
            }
            IEnergyStorage to = target.handler();
            if (to == null) {
                continue;
            }
            int accepted = to.receiveEnergy(Math.min(demand[index], left), false);
            demand[index] -= accepted;
            left -= accepted;
            moved += accepted;
        }
        return moved;
    }
}
