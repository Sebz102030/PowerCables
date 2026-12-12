package com.power.powercables.tank;

import com.power.powercables.PowerCables;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Single server-side manager (no per-block ticking):
 *  - joins freshly loaded block entities once all chunk data is registered,
 *  - flushes "dirty" networks to disk once per second so the fluid is saved.
 */
@EventBusSubscriber(modid = PowerCables.MOD_ID)
public final class TankManager {
    private static final ArrayDeque<FluidTankBlockEntity> PENDING = new ArrayDeque<>();
    private static final Set<TankNetwork> DIRTY = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Bank blocks with an item in a bucket slot. */
    private static final Set<FluidTankBlockEntity> CHARGERS = Collections.newSetFromMap(new IdentityHashMap<>());

    private TankManager() {}

    static void queueJoin(FluidTankBlockEntity be) {
        PENDING.add(be);
    }

    static void trackBuckets(FluidTankBlockEntity be) {
        CHARGERS.add(be);
    }

    static void markDirty(TankNetwork network) {
        DIRTY.add(network);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        while (!PENDING.isEmpty()) {
            FluidTankBlockEntity be = PENDING.poll();
            if (!be.isRemoved()) {
                TankNetwork.join(be);
                be.refreshConnections();
            }
        }
        if (!CHARGERS.isEmpty()) {
            CHARGERS.removeIf(be -> be.isRemoved() || !be.bucketTick());
        }
        if (!DIRTY.isEmpty() && event.getServer().getTickCount() % 20 == 0) {
            TankNetwork[] snapshot = DIRTY.toArray(new TankNetwork[0]);
            DIRTY.clear();
            for (TankNetwork network : snapshot) {
                network.flushDirty();
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (TankNetwork network : DIRTY) {
            network.flushDirty();
        }
        DIRTY.clear();
        PENDING.clear();
        CHARGERS.clear();
    }
}
