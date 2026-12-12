package com.power.powercables.storage;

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
 *  - flushes "dirty" networks to disk once per second so energy is saved.
 */
@EventBusSubscriber(modid = PowerCables.MOD_ID)
public final class BankManager {
    private static final ArrayDeque<StorageBankBlockEntity> PENDING = new ArrayDeque<>();
    private static final Set<BankNetwork> DIRTY = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Bank blocks with an item in a charge / discharge slot. */
    private static final Set<StorageBankBlockEntity> CHARGERS = Collections.newSetFromMap(new IdentityHashMap<>());

    private BankManager() {}

    static void queueJoin(StorageBankBlockEntity be) {
        PENDING.add(be);
    }

    static void trackCharger(StorageBankBlockEntity be) {
        CHARGERS.add(be);
    }

    static void markDirty(BankNetwork network) {
        DIRTY.add(network);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        while (!PENDING.isEmpty()) {
            StorageBankBlockEntity be = PENDING.poll();
            if (!be.isRemoved()) {
                BankNetwork.join(be);
                be.refreshConnections();
            }
        }
        if (!CHARGERS.isEmpty()) {
            CHARGERS.removeIf(be -> be.isRemoved() || !be.chargeTick());
        }
        if (!DIRTY.isEmpty() && event.getServer().getTickCount() % 20 == 0) {
            BankNetwork[] snapshot = DIRTY.toArray(new BankNetwork[0]);
            DIRTY.clear();
            for (BankNetwork network : snapshot) {
                network.flushDirty();
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (BankNetwork network : DIRTY) {
            network.flushDirty();
        }
        DIRTY.clear();
        PENDING.clear();
        CHARGERS.clear();
    }
}
