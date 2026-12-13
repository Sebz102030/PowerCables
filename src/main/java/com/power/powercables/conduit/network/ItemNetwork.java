package com.power.powercables.conduit.network;

import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitInstance;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.conduit.RedstoneControl;
import com.power.powercables.conduit.SideMode;
import com.power.powercables.filter.FilterData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * Item network. Extract endpoints move up to their conduit's rate (tier base + 16 per speed upgrade) of items
 * per tick into insert endpoints. Inserters are ordered by priority (highest first); inside one priority
 * group the extractor's round-robin flag rotates the starting point. Filters apply on both ends.
 */
public final class ItemNetwork extends ConduitNetwork {
    private static final class Endpoint {
        final BlockPos pos;
        final BlockCapabilityCache<IItemHandler, Direction> cache;
        final ConduitBundleBlockEntity bundle;
        final ItemStack filter;
        final int priority;
        final boolean roundRobin;
        final RedstoneControl control;
        final int rate;
        final int inChannel;
        final int outChannel;
        int rr;

        Endpoint(BlockPos pos, BlockCapabilityCache<IItemHandler, Direction> cache, ConduitBundleBlockEntity bundle,
                 ItemStack filter, int priority, boolean roundRobin, RedstoneControl control, int rate,
                 int inChannel, int outChannel) {
            this.inChannel = inChannel;
            this.outChannel = outChannel;
            this.pos = pos;
            this.cache = cache;
            this.bundle = bundle;
            this.filter = filter;
            this.priority = priority;
            this.roundRobin = roundRobin;
            this.control = control;
            this.rate = rate;
        }

        @Nullable
        IItemHandler handler() {
            return cache.getCapability();
        }
    }

    private final List<Endpoint> extractors = new ArrayList<>();
    private final List<Endpoint> everyEndpoint = new ArrayList<>();
    private final List<List<Endpoint>> insertGroups = new ArrayList<>();
    private int rotation;

    public ItemNetwork(ConduitKind kind) {
        super(kind);
    }

    @Override
    void rebuild(ServerLevel level) {
        extractors.clear();
        everyEndpoint.clear();
        insertGroups.clear();
        List<Endpoint> inserters = new ArrayList<>();
        for (ConduitBundleBlockEntity bundle : nodes.values()) {
            ConduitInstance conduit = bundle.getConduit(kind);
            if (conduit == null) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                if (!conduit.hasEndpoint(dir) || conduit.mode(dir) == SideMode.DISCONNECTED) {
                    continue;
                }
                BlockPos neighbour = bundle.getBlockPos().relative(dir);
                Endpoint endpoint = new Endpoint(neighbour,
                        BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK, level, neighbour, dir.getOpposite()),
                        bundle, conduit.filter(dir), conduit.priority(dir), conduit.roundRobin(dir),
                        conduit.control(dir), conduit.itemRate(), conduit.channel(dir), conduit.outChannel(dir));
                everyEndpoint.add(endpoint);
                if (conduit.mode(dir).canExtract()) {
                    extractors.add(endpoint);
                }
                if (conduit.mode(dir).canInsert()) {
                    inserters.add(endpoint);
                }
            }
        }
        inserters.sort(Comparator.comparingInt((Endpoint e) -> e.priority).reversed());
        List<Endpoint> group = null;
        int groupPriority = 0;
        for (Endpoint endpoint : inserters) {
            if (group == null || endpoint.priority != groupPriority) {
                group = new ArrayList<>();
                insertGroups.add(group);
                groupPriority = endpoint.priority;
            }
            group.add(endpoint);
        }
    }

    /** Every inventory this network is connected to (used by the AE2 storage bridge). */
    public List<IItemHandler> inventories() {
        List<IItemHandler> result = new ArrayList<>();
        for (Endpoint endpoint : everyEndpoint) {
            IItemHandler handler = endpoint.handler();
            if (handler != null && result.stream().noneMatch(existing -> existing == handler)) {
                result.add(handler);
            }
        }
        return result;
    }

    @Override
    void tick(ServerLevel level) {
        if (extractors.isEmpty() || insertGroups.isEmpty()) {
            return;
        }
        int count = extractors.size();
        int start = rotation++ % count;
        for (int n = 0; n < count; n++) {
            Endpoint source = extractors.get((start + n) % count);
            if (!source.control.allows(level.hasNeighborSignal(source.bundle.getBlockPos()))) {
                continue;
            }
            IItemHandler from = source.handler();
            if (from == null) {
                continue;
            }
            int remaining = source.rate;
            int slots = from.getSlots();
            for (int slot = 0; slot < slots && remaining > 0; slot++) {
                ItemStack inSlot = from.getStackInSlot(slot);
                if (inSlot.isEmpty() || !FilterData.allows(source.filter, inSlot)) {
                    continue;
                }
                remaining -= moveFromSlot(level, source, from, slot, inSlot.copy(), Math.min(remaining, inSlot.getCount()));
            }
        }
    }

    private int moveFromSlot(ServerLevel level, Endpoint source, IItemHandler from, int slot, ItemStack template, int want) {
        int moved = 0;
        for (List<Endpoint> group : insertGroups) {
            int size = group.size();
            int offset = source.roundRobin ? Math.floorMod(source.rr, size) : 0;
            for (int i = 0; i < size && moved < want; i++) {
                Endpoint target = group.get((offset + i) % size);
                if (target.pos.equals(source.pos) || target.outChannel != source.inChannel
                        || !FilterData.allows(target.filter, template)) {
                    continue;
                }
                IItemHandler to = target.handler();
                if (to == null) {
                    continue;
                }
                int attempt = want - moved;
                ItemStack simulated = ItemHandlerHelper.insertItem(to, template.copyWithCount(attempt), true);
                int fits = attempt - simulated.getCount();
                if (fits <= 0) {
                    continue;
                }
                ItemStack extracted = from.extractItem(slot, fits, false);
                if (extracted.isEmpty()) {
                    return moved;
                }
                ItemStack leftover = ItemHandlerHelper.insertItem(to, extracted, false);
                if (!leftover.isEmpty()) {
                    leftover = ItemHandlerHelper.insertItem(from, leftover, false);
                    if (!leftover.isEmpty()) {
                        Block.popResource(level, target.pos, leftover);
                    }
                }
                moved += extracted.getCount();
                source.rr++;
            }
            if (moved >= want) {
                break;
            }
        }
        return moved;
    }
}
