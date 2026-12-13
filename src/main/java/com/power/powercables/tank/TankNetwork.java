package com.power.powercables.tank;

import com.power.powercables.PowerCables;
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
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Runtime object shared by all LOADED, face-adjacent fluid tank blocks of one tank (one fluid only).
 * Same design as the power bank: no ticking, I/O budgets refreshed lazily from the game time.
 */
public final class TankNetwork {
    private final Level level;
    private Map<BlockPos, FluidTankBlockEntity> members = new HashMap<>();
    /** The stored fluid with amount 1 (only the type and components), EMPTY when the tank is empty. */
    private FluidStack fluid = FluidStack.EMPTY;
    private long amount;
    private long capacity;
    private long maxIo;
    /** Lowest max input / output set on the members (GUI fields), Long.MAX_VALUE = no limit. */
    private long inLimit = Long.MAX_VALUE;
    private long outLimit = Long.MAX_VALUE;

    private long budgetTick = Long.MIN_VALUE;
    private long inLeft;
    private long outLeft;
    private long lastIn;
    private long lastOut;

    private TankNetwork(Level level) {
        this.level = level;
    }

    // ---------------------------------------------------------------- queries

    public FluidStack fluid() { return fluid; }
    public long amount() { return amount; }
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
        for (FluidTankBlockEntity be : members.values()) {
            in = Math.min(in, be.inputLimit());
            out = Math.min(out, be.outputLimit());
        }
        inLimit = in;
        outLimit = out;
        inLeft = Math.min(inLeft, inBudget());
        outLeft = Math.min(outLeft, outBudget());
    }
    public int size() { return members.size(); }

    long shareOf(FluidTankBlockEntity be) {
        if (capacity <= 0 || amount <= 0) {
            return 0;
        }
        return proportion(amount, be.tier().capacity(), capacity);
    }

    static long proportion(long value, long part, long total) {
        if (total <= 0) {
            return 0;
        }
        return BigInteger.valueOf(value).multiply(BigInteger.valueOf(part))
                .divide(BigInteger.valueOf(total)).longValue();
    }

    void forEachMember(Consumer<FluidTankBlockEntity> action) {
        for (FluidTankBlockEntity be : new ArrayList<>(members.values())) {
            action.accept(be);
        }
    }

    /** Whether this tank can hold the given fluid (it is empty or holds the same fluid). */
    public boolean accepts(FluidStack stack) {
        return !stack.isEmpty() && (fluid.isEmpty() || amount <= 0 || FluidStack.isSameFluidSameComponents(fluid, stack));
    }

    // ------------------------------------------------------------- fluid / IO

    public long lastInput(long gameTime) {
        if (budgetTick == gameTime - 1) {
            return Math.max(0, inBudget() - inLeft);
        }
        return budgetTick == gameTime ? lastIn : 0;
    }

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

    /** @return mB accepted */
    public int fill(FluidStack stack, boolean simulate, long gameTime) {
        if (!accepts(stack)) {
            return 0;
        }
        refresh(gameTime);
        long accepted = Math.min(Math.min(stack.getAmount(), capacity - amount), inLeft);
        if (accepted <= 0) {
            return 0;
        }
        if (!simulate) {
            if (amount <= 0 || fluid.isEmpty()) {
                fluid = stack.copyWithAmount(1);
            }
            amount += accepted;
            inLeft -= accepted;
            TankManager.markDirty(this);
        }
        return (int) accepted;
    }

    /** Drains up to max mB of the stored fluid. */
    public FluidStack drain(int max, boolean simulate, long gameTime) {
        if (fluid.isEmpty() || amount <= 0 || max <= 0) {
            return FluidStack.EMPTY;
        }
        refresh(gameTime);
        long taken = Math.min(Math.min(max, amount), outLeft);
        if (taken <= 0) {
            return FluidStack.EMPTY;
        }
        FluidStack result = fluid.copyWithAmount((int) taken);
        if (!simulate) {
            amount -= taken;
            outLeft -= taken;
            if (amount <= 0) {
                amount = 0;
                fluid = FluidStack.EMPTY;
            }
            TankManager.markDirty(this);
        }
        return result;
    }

    // --------------------------------------------------------------- topology

    /** Joins the tank block to the networks of its loaded neighbours (merging them) or creates a new one. */
    static void join(FluidTankBlockEntity be) {
        Level level = be.getLevel();
        if (level == null || level.isClientSide || be.isRemoved() || be.network() != null) {
            return;
        }
        Set<TankNetwork> adjacent = new LinkedHashSet<>();
        for (Direction dir : Direction.values()) {
            BlockPos neighbour = be.getBlockPos().relative(dir);
            if (!level.hasChunkAt(neighbour)) {
                continue;
            }
            if (level.getBlockEntity(neighbour) instanceof FluidTankBlockEntity other && other.network() != null) {
                adjacent.add(other.network());
            }
        }
        TankNetwork target = null;
        for (TankNetwork net : adjacent) {
            if (target == null || net.members.size() > target.members.size()) {
                target = net;
            }
        }
        if (target == null) {
            target = new TankNetwork(level);
        }
        for (TankNetwork net : adjacent) {
            if (net != target) {
                target.absorb(net);
            }
        }
        target.add(be);
        TankManager.markDirty(target);
    }

    private void mergeFluid(FluidStack otherFluid, long otherAmount, String what) {
        if (otherAmount <= 0 || otherFluid.isEmpty()) {
            return;
        }
        if (amount <= 0 || fluid.isEmpty()) {
            fluid = otherFluid.copyWithAmount(1);
            amount = otherAmount;
        } else if (FluidStack.isSameFluidSameComponents(fluid, otherFluid)) {
            amount += otherAmount;
        } else {
            // placement prevents this; it can only happen with edited worlds
            PowerCables.LOGGER.warn("Fluid tank at {} joined a tank holding another fluid; {} mB of {} were lost",
                    what, otherAmount, otherFluid.getHoverName().getString());
        }
    }

    private void add(FluidTankBlockEntity be) {
        members.put(be.getBlockPos(), be);
        be.setNetwork(this);
        FluidStack stored = be.takeStoredShare();
        mergeFluid(stored, stored.getAmount(), be.getBlockPos().toShortString());
        recalc();
    }

    private void absorb(TankNetwork other) {
        for (FluidTankBlockEntity be : other.members.values()) {
            members.put(be.getBlockPos(), be);
            be.setNetwork(this);
        }
        mergeFluid(other.fluid, other.amount, "a merge");
        other.members = new HashMap<>();
        other.amount = 0;
        other.fluid = FluidStack.EMPTY;
        other.recalc();
        recalc();
    }

    /** Removes a block (broken or unloaded). Its proportional share of the fluid leaves with it. */
    void detach(FluidTankBlockEntity be) {
        if (members.get(be.getBlockPos()) != be) {
            return;
        }
        long share = shareOf(be);
        members.remove(be.getBlockPos());
        amount -= share;
        be.setNetwork(null);
        be.setStoredShare(share <= 0 ? FluidStack.EMPTY : fluid.copyWithAmount((int) Math.min(Integer.MAX_VALUE, share)));
        if (amount <= 0) {
            amount = 0;
            fluid = FluidStack.EMPTY;
        }
        recalc();
        if (!members.isEmpty()) {
            split();
            TankManager.markDirty(this);
        }
    }

    private void recalc() {
        long cap = 0;
        long io = 0;
        for (FluidTankBlockEntity be : members.values()) {
            cap += be.tier().capacity();
            io += be.tier().maxIo();
        }
        capacity = cap;
        maxIo = io;
        refreshLimits();
        amount = Math.max(0, Math.min(amount, capacity));
        if (amount == 0) {
            fluid = FluidStack.EMPTY;
        }
        budgetTick = Long.MIN_VALUE;
    }

    /** Splits into connected components, distributing the fluid proportionally to capacity. */
    private void split() {
        Set<BlockPos> unvisited = new HashSet<>(members.keySet());
        List<Map<BlockPos, FluidTankBlockEntity>> components = new ArrayList<>();
        while (!unvisited.isEmpty()) {
            BlockPos start = unvisited.iterator().next();
            Map<BlockPos, FluidTankBlockEntity> component = new HashMap<>();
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
        long totalAmount = amount;
        long remaining = totalAmount;
        FluidStack type = fluid;
        for (int i = 0; i < components.size(); i++) {
            Map<BlockPos, FluidTankBlockEntity> component = components.get(i);
            long compCap = 0;
            for (FluidTankBlockEntity be : component.values()) {
                compCap += be.tier().capacity();
            }
            long compAmount = i == components.size() - 1 ? remaining : proportion(totalAmount, compCap, totalCap);
            remaining -= compAmount;

            TankNetwork target = i == 0 ? this : new TankNetwork(level);
            target.members = component;
            target.amount = compAmount;
            target.fluid = compAmount > 0 ? type : FluidStack.EMPTY;
            for (FluidTankBlockEntity be : component.values()) {
                be.setNetwork(target);
            }
            target.recalc();
            TankManager.markDirty(target);
        }
    }

    /** Marks every member's chunk as needing a save and sends the fill level and fluid to clients. */
    void flushDirty() {
        int fill = capacity <= 0 ? 0 : (int) Math.min(1000L, proportion(amount, 1000L, capacity));
        for (FluidTankBlockEntity be : members.values()) {
            be.setChanged();
            be.setDisplay(fill, fluid);
        }
    }
}
