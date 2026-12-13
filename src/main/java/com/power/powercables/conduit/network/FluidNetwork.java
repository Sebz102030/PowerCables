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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Fluid network. Transfers directly between endpoints (no buffer, so nothing is lost when the topology
 * changes). The network is locked to ONE fluid type: the first fluid that moves locks it, and it is released
 * after 20 ticks without any transfer.
 */
public final class FluidNetwork extends ConduitNetwork {
    /** both = the side is Extract + Insert: it never sends to another Extract + Insert side (no ping-pong). */
    private record Endpoint(BlockPos pos, BlockCapabilityCache<IFluidHandler, Direction> cache, int rate, boolean both) {
        @Nullable
        IFluidHandler handler() {
            return cache.getCapability();
        }
    }

    private final List<Endpoint> extractors = new ArrayList<>();
    private final List<Endpoint> inserters = new ArrayList<>();
    private int budget;
    private int rotation;
    private FluidStack locked = FluidStack.EMPTY;
    private int idleTicks;

    public FluidNetwork(ConduitKind kind) {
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
                if (!conduit.hasEndpoint(dir) || conduit.mode(dir) == SideMode.DISCONNECTED) {
                    continue;
                }
                BlockPos neighbour = bundle.getBlockPos().relative(dir);
                Endpoint endpoint = new Endpoint(neighbour, BlockCapabilityCache.create(
                        Capabilities.FluidHandler.BLOCK, level, neighbour, dir.getOpposite()), rate,
                        conduit.mode(dir) == SideMode.BOTH);
                if (conduit.mode(dir).canExtract()) {
                    extractors.add(endpoint);
                }
                if (conduit.mode(dir).canInsert()) {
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
        int remaining = budget;
        boolean movedAny = false;
        int extractCount = extractors.size();
        int start = rotation++ % extractCount;

        for (int n = 0; n < extractCount && remaining > 0; n++) {
            Endpoint source = extractors.get((start + n) % extractCount);
            IFluidHandler from = source.handler();
            if (from == null) {
                continue;
            }
            int want = Math.min(source.rate(), remaining);
            FluidStack available = from.drain(want, IFluidHandler.FluidAction.SIMULATE);
            if (available.isEmpty()) {
                continue;
            }
            if (!locked.isEmpty() && !FluidStack.isSameFluidSameComponents(locked, available)) {
                continue;
            }

            // plan: how much every inserter would accept
            int[] plan = new int[inserters.size()];
            int total = 0;
            for (int i = 0; i < inserters.size() && total < available.getAmount(); i++) {
                Endpoint target = inserters.get(i);
                IFluidHandler to = target.handler();
                if (to == null || target.pos().equals(source.pos()) || (source.both() && target.both())) {
                    continue;
                }
                int room = Math.min(target.rate(), available.getAmount() - total);
                plan[i] = to.fill(available.copyWithAmount(room), IFluidHandler.FluidAction.SIMULATE);
                total += plan[i];
            }
            if (total <= 0) {
                continue;
            }

            FluidStack drained = from.drain(available.copyWithAmount(total), IFluidHandler.FluidAction.EXECUTE);
            int left = drained.getAmount();
            int moved = 0;
            for (int i = 0; i < inserters.size() && left > 0; i++) {
                if (plan[i] <= 0) {
                    continue;
                }
                IFluidHandler to = inserters.get(i).handler();
                if (to == null) {
                    continue;
                }
                int filled = to.fill(drained.copyWithAmount(Math.min(plan[i], left)), IFluidHandler.FluidAction.EXECUTE);
                left -= filled;
                moved += filled;
            }
            if (left > 0) {
                from.fill(drained.copyWithAmount(left), IFluidHandler.FluidAction.EXECUTE);
            }
            if (moved > 0) {
                locked = drained.copyWithAmount(1);
                remaining -= moved;
                movedAny = true;
            }
        }

        if (movedAny) {
            idleTicks = 0;
        } else if (!locked.isEmpty() && ++idleTicks > 20) {
            locked = FluidStack.EMPTY;
            idleTicks = 0;
        }
    }
}
