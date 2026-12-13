package com.power.powercables.storage;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * Runtime object shared by all LOADED, face-adjacent storage blocks of one bank.
 * There is no ticking: IO budgets are refreshed lazily from the game time, and
 * topology is rebuilt only when blocks are added, removed or (un)loaded.
 */
public final class BankNetwork {
    private final Level level;
    private Map<BlockPos, StorageBankBlockEntity> members = new HashMap<>();
    private long energy;
    private long capacity;
    private long maxIo;
    /** Lowest max input / output set on the members (GUI fields), Long.MAX_VALUE = no limit. */
    private long inLimit = Long.MAX_VALUE;
    private long outLimit = Long.MAX_VALUE;

    private long budgetTick = Long.MIN_VALUE;
    private long inLeft;
    private long outLeft;
    /** FE that went in / out during the last complete tick (for the GUI). */
    private long lastIn;
    private long lastOut;

    private BankNetwork(Level level) {
        this.level = level;
    }

    // ---------------------------------------------------------------- queries

    public long energy() { return energy; }
    public long capacity() { return capacity; }
    public long maxIo() { return maxIo; }
    /** Max input per tick after the GUI limit. */
    public long inBudget() { return Math.min(maxIo, inLimit); }
    /** Max output per tick after the GUI limit. */
    public long outBudget() { return Math.min(maxIo, outLimit); }

    /** Re-reads the input / output limits of the members (after a GUI change). */
    void refreshLimits() {
        long in = Long.MAX_VALUE;
        long out = Long.MAX_VALUE;
        for (StorageBankBlockEntity be : members.values()) {
            in = Math.min(in, be.inputLimit());
            out = Math.min(out, be.outputLimit());
        }
        inLimit = in;
        outLimit = out;
        inLeft = Math.min(inLeft, inBudget());
        outLeft = Math.min(outLeft, outBudget());
    }
    public int size() { return members.size(); }

    long shareOf(StorageBankBlockEntity be) {
        if (capacity <= 0 || energy <= 0) {
            return 0;
        }
        return proportion(energy, be.tier().capacity(), capacity);
    }

    private static long proportion(long value, long part, long total) {
        if (total <= 0) {
            return 0;
        }
        return BigInteger.valueOf(value).multiply(BigInteger.valueOf(part))
                .divide(BigInteger.valueOf(total)).longValue();
    }

    void forEachMember(java.util.function.Consumer<StorageBankBlockEntity> action) {
        for (StorageBankBlockEntity be : new ArrayList<>(members.values())) {
            action.accept(be);
        }
    }

    // ----------------------------------------------------------- energy / IO

    /** FE received during the last complete tick. */
    public long lastInput(long gameTime) {
        if (budgetTick == gameTime - 1) {
            return Math.max(0, inBudget() - inLeft);
        }
        return budgetTick == gameTime ? lastIn : 0;
    }

    /** FE extracted during the last complete tick. */
    public long lastOutput(long gameTime) {
        if (budgetTick == gameTime - 1) {
            return Math.max(0, outBudget() - outLeft);
        }
        return budgetTick == gameTime ? lastOut : 0;
    }

    private void refresh(long gameTime) {
        if (gameTime != budgetTick) {
            boolean previousTick = budgetTick == gameTime - 1;
            lastIn = previousTick ? Math.max(0, inBudget() - inLeft) : 0;
            lastOut = previousTick ? Math.max(0, outBudget() - outLeft) : 0;
            budgetTick = gameTime;
            inLeft = inBudget();
            outLeft = outBudget();
        }
    }

    public long receive(long amount, boolean simulate, long gameTime) {
        refresh(gameTime);
        long accepted = Math.min(Math.min(amount, capacity - energy), inLeft);
        if (accepted <= 0) {
            return 0;
        }
        if (!simulate) {
            energy += accepted;
            inLeft -= accepted;
            BankManager.markDirty(this);
        }
        return accepted;
    }

    public long extract(long amount, boolean simulate, long gameTime) {
        refresh(gameTime);
        long taken = Math.min(Math.min(amount, energy), outLeft);
        if (taken <= 0) {
            return 0;
        }
        if (!simulate) {
            energy -= taken;
            outLeft -= taken;
            BankManager.markDirty(this);
        }
        return taken;
    }

    // --------------------------------------------------------------- topology

    /** Joins the bank block to the networks of its loaded neighbours (merging them) or creates a new one. */
    static void join(StorageBankBlockEntity be) {
        Level level = be.getLevel();
        if (level == null || level.isClientSide || be.isRemoved() || be.network() != null) {
            return;
        }
        Set<BankNetwork> adjacent = new LinkedHashSet<>();
        for (Direction dir : Direction.values()) {
            BlockPos neighbour = be.getBlockPos().relative(dir);
            if (!level.hasChunkAt(neighbour)) {
                continue;
            }
            if (level.getBlockEntity(neighbour) instanceof StorageBankBlockEntity other && other.network() != null) {
                adjacent.add(other.network());
            }
        }
        BankNetwork target = null;
        for (BankNetwork net : adjacent) {
            if (target == null || net.members.size() > target.members.size()) {
                target = net;
            }
        }
        if (target == null) {
            target = new BankNetwork(level);
        }
        for (BankNetwork net : adjacent) {
            if (net != target) {
                target.absorb(net);
            }
        }
        target.add(be);
        BankManager.markDirty(target);
    }

    private void add(StorageBankBlockEntity be) {
        members.put(be.getBlockPos(), be);
        be.setNetwork(this);
        energy += be.takeStoredShare();
        recalc();
    }

    private void absorb(BankNetwork other) {
        for (StorageBankBlockEntity be : other.members.values()) {
            members.put(be.getBlockPos(), be);
            be.setNetwork(this);
        }
        energy += other.energy;
        other.members = new HashMap<>();
        other.energy = 0;
        other.recalc();
        recalc();
    }

    /** Removes a block (broken or unloaded). Its proportional share of energy leaves with it. */
    void detach(StorageBankBlockEntity be) {
        if (members.get(be.getBlockPos()) != be) {
            return;
        }
        long share = shareOf(be);
        members.remove(be.getBlockPos());
        energy -= share;
        be.setNetwork(null);
        be.setStoredShare(share);
        recalc();
        if (!members.isEmpty()) {
            split();
            BankManager.markDirty(this);
        }
    }

    private void recalc() {
        long cap = 0;
        long io = 0;
        for (StorageBankBlockEntity be : members.values()) {
            cap += be.tier().capacity();
            io += be.tier().maxIo();
        }
        capacity = cap;
        maxIo = io;
        refreshLimits();
        energy = Math.max(0, Math.min(energy, capacity));
        budgetTick = Long.MIN_VALUE;
    }

    /** Splits into connected components, distributing energy proportionally to capacity. */
    private void split() {
        Set<BlockPos> unvisited = new HashSet<>(members.keySet());
        List<Map<BlockPos, StorageBankBlockEntity>> components = new ArrayList<>();
        while (!unvisited.isEmpty()) {
            BlockPos start = unvisited.iterator().next();
            Map<BlockPos, StorageBankBlockEntity> component = new HashMap<>();
            Deque<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            unvisited.remove(start);
            while (!queue.isEmpty()) {
                BlockPos pos = queue.poll();
                component.put(pos, members.get(pos));
                for (Direction dir : Direction.values()) {
                    BlockPos next = pos.relative(dir);
                    if (unvisited.remove(next)) {
                        queue.add(next);
                    }
                }
            }
            components.add(component);
        }
        if (components.size() <= 1) {
            return;
        }

        long totalCap = capacity;
        long totalEnergy = energy;
        long remaining = totalEnergy;
        for (int i = 0; i < components.size(); i++) {
            Map<BlockPos, StorageBankBlockEntity> component = components.get(i);
            long compCap = 0;
            for (StorageBankBlockEntity be : component.values()) {
                compCap += be.tier().capacity();
            }
            long compEnergy = i == components.size() - 1 ? remaining : proportion(totalEnergy, compCap, totalCap);
            remaining -= compEnergy;

            BankNetwork target = i == 0 ? this : new BankNetwork(level);
            target.members = component;
            target.energy = compEnergy;
            for (StorageBankBlockEntity be : component.values()) {
                be.setNetwork(target);
            }
            target.recalc();
            BankManager.markDirty(target);
        }
    }

    /** Marks every member's chunk as needing a save and refreshes the visual charge level. */
    void flushDirty() {
        int charge = 0;
        if (energy > 0 && capacity > 0) {
            charge = (int) Math.min(5L, 1L + energy * 4L / capacity);
        }
        int fill = capacity <= 0 ? 0 : (int) Math.min(1000L, proportion(energy, 1000L, capacity));
        for (StorageBankBlockEntity be : members.values()) {
            be.setChanged();
            be.setCharge(charge);
            be.setFill(fill);
        }
    }
}
