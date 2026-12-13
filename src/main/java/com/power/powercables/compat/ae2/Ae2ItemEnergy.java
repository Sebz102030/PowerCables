package com.power.powercables.compat.ae2;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.PowerUnit;
import appeng.api.implementations.items.IAEItemPowerStorage;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** FE view of an AE2 powered item (portable cell, wireless terminal, charged staff ...) for the power bank slots. */
final class Ae2ItemEnergy implements IEnergyStorage {
    private final ItemStack stack;
    private final IAEItemPowerStorage item;

    private Ae2ItemEnergy(ItemStack stack, IAEItemPowerStorage item) {
        this.stack = stack;
        this.item = item;
    }

    @Nullable
    static IEnergyStorage of(ItemStack stack) {
        return stack.getItem() instanceof IAEItemPowerStorage item ? new Ae2ItemEnergy(stack, item) : null;
    }

    private static double toAe(double fe) {
        return PowerUnit.FE.convertTo(PowerUnit.AE, fe);
    }

    private static int toFe(double ae) {
        return (int) Math.min(Integer.MAX_VALUE, Math.floor(PowerUnit.AE.convertTo(PowerUnit.FE, ae) + 1e-6));
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        if (maxReceive <= 0 || !canReceive()) {
            return 0;
        }
        double offered = toAe(maxReceive);
        double left = item.injectAEPower(stack, offered, Actionable.SIMULATE);
        int accepted = toFe(offered - left);
        if (accepted > 0 && !simulate) {
            item.injectAEPower(stack, toAe(accepted), Actionable.MODULATE);
        }
        return accepted;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        if (maxExtract <= 0 || !canExtract()) {
            return 0;
        }
        double taken = item.extractAEPower(stack, toAe(maxExtract), Actionable.SIMULATE);
        int given = toFe(taken);
        if (given > 0 && !simulate) {
            item.extractAEPower(stack, toAe(given), Actionable.MODULATE);
        }
        return given;
    }

    @Override
    public int getEnergyStored() {
        return toFe(item.getAECurrentPower(stack));
    }

    @Override
    public int getMaxEnergyStored() {
        return toFe(item.getAEMaxPower(stack));
    }

    /**
     * AE2 marks its powered items as "charge only" (WRITE), but the power bank's drain slot should still be able
     * to empty them, so only NO_ACCESS blocks extraction.
     */
    @Override
    public boolean canExtract() {
        return item.getPowerFlow(stack) != AccessRestriction.NO_ACCESS;
    }

    @Override
    public boolean canReceive() {
        return item.getPowerFlow(stack) != AccessRestriction.NO_ACCESS;
    }
}
