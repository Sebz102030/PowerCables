package com.power.powercables.storage;

import com.power.powercables.registry.ModDataComponents;
import javax.annotation.Nullable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * FE view of a power bank ITEM (the energy is kept in its STORED_ENERGY component), so a bank item can be charged
 * or drained in another bank's slots. Speed per call = the tier's max I/O.
 */
final class BankItemEnergy implements IEnergyStorage {
    private final ItemStack stack;
    private final StorageTier tier;

    private BankItemEnergy(ItemStack stack, StorageTier tier) {
        this.stack = stack;
        this.tier = tier;
    }

    @Nullable
    static IEnergyStorage of(ItemStack stack) {
        if (stack.getCount() == 1 && stack.getItem() instanceof BlockItem item
                && item.getBlock() instanceof StorageBankBlock bank) {
            return new BankItemEnergy(stack, bank.tier());
        }
        return null;
    }

    private long stored() {
        return stack.getOrDefault(ModDataComponents.STORED_ENERGY.get(), 0L);
    }

    private void setStored(long value) {
        if (value <= 0) {
            stack.remove(ModDataComponents.STORED_ENERGY.get());
        } else {
            stack.set(ModDataComponents.STORED_ENERGY.get(), value);
        }
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        long stored = stored();
        long accepted = Math.min(Math.min(maxReceive, tier.maxIo()), tier.capacity() - stored);
        if (accepted <= 0) {
            return 0;
        }
        if (!simulate) {
            setStored(stored + accepted);
        }
        return (int) accepted;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        long stored = stored();
        long taken = Math.min(Math.min(maxExtract, tier.maxIo()), stored);
        if (taken <= 0) {
            return 0;
        }
        if (!simulate) {
            setStored(stored - taken);
        }
        return (int) taken;
    }

    @Override
    public int getEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, stored());
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, tier.capacity());
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }
}
