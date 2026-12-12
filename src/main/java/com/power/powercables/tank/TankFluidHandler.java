package com.power.powercables.tank;

import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** One face (or the unsided view) of a tank block. All faces share the tank's fluid. */
final class TankFluidHandler implements IFluidHandler {
    private final FluidTankBlockEntity be;
    @Nullable
    private final Direction side;

    TankFluidHandler(FluidTankBlockEntity be, @Nullable Direction side) {
        this.be = be;
        this.side = side;
    }

    private long gameTime() {
        Level level = be.getLevel();
        return level == null ? 0L : level.getGameTime();
    }

    private boolean canInput() {
        return be.inputAllowed() && (side == null || be.getMode(side).canInput());
    }

    private boolean canOutput() {
        return be.outputAllowed() && (side == null || be.getMode(side).canOutput());
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        TankNetwork net = be.network();
        if (net == null) {
            return be.pendingShare().copy();
        }
        if (net.fluid().isEmpty() || net.amount() <= 0) {
            return FluidStack.EMPTY;
        }
        return net.fluid().copyWithAmount((int) Math.min(Integer.MAX_VALUE, net.amount()));
    }

    @Override
    public int getTankCapacity(int tank) {
        TankNetwork net = be.network();
        long value = net == null ? be.tier().capacity() : net.capacity();
        return (int) Math.min(Integer.MAX_VALUE, value);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        TankNetwork net = be.network();
        return net != null && net.accepts(stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        TankNetwork net = be.network();
        if (net == null || resource.isEmpty() || !canInput()) {
            return 0;
        }
        return net.fill(resource, action.simulate(), gameTime());
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        TankNetwork net = be.network();
        if (net == null || resource.isEmpty() || !canOutput()
                || !FluidStack.isSameFluidSameComponents(resource, net.fluid())) {
            return FluidStack.EMPTY;
        }
        return net.drain(resource.getAmount(), action.simulate(), gameTime());
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        TankNetwork net = be.network();
        if (net == null || maxDrain <= 0 || !canOutput()) {
            return FluidStack.EMPTY;
        }
        return net.drain(maxDrain, action.simulate(), gameTime());
    }
}
