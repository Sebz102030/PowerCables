package com.power.powercables.storage;

import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** One face (or the unsided view) of a bank block. All faces share the bank's pool. */
final class BankEnergyHandler implements IEnergyStorage {
    private final StorageBankBlockEntity be;
    @Nullable
    private final Direction side;

    BankEnergyHandler(StorageBankBlockEntity be, @Nullable Direction side) {
        this.be = be;
        this.side = side;
    }

    private long gameTime() {
        Level level = be.getLevel();
        return level == null ? 0L : level.getGameTime();
    }

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        BankNetwork net = be.network();
        if (net == null || toReceive <= 0 || !canReceive()) {
            return 0;
        }
        return (int) net.receive(toReceive, simulate, gameTime());
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        BankNetwork net = be.network();
        if (net == null || toExtract <= 0 || !canExtract()) {
            return 0;
        }
        return (int) net.extract(toExtract, simulate, gameTime());
    }

    @Override
    public int getEnergyStored() {
        BankNetwork net = be.network();
        long value = net == null ? be.pendingShare() : net.energy();
        return (int) Math.min(value, Integer.MAX_VALUE);
    }

    @Override
    public int getMaxEnergyStored() {
        BankNetwork net = be.network();
        long value = net == null ? be.tier().capacity() : net.capacity();
        return (int) Math.min(value, Integer.MAX_VALUE);
    }

    @Override
    public boolean canExtract() {
        return be.outputAllowed() && (side == null || be.getMode(side).canOutput());
    }

    @Override
    public boolean canReceive() {
        return be.inputAllowed() && (side == null || be.getMode(side).canInput());
    }
}
