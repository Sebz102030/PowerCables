package com.power.powercables.storage;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Energy of an item for the power bank slots: the normal FE item capability, or a bridge registered by a
 * compat module for items that only have their own energy system (AE2 powered items, AE units).
 */
public final class ItemEnergy {
    private static final List<Function<ItemStack, IEnergyStorage>> BRIDGES = new CopyOnWriteArrayList<>();

    private ItemEnergy() {}

    public static void registerBridge(Function<ItemStack, IEnergyStorage> bridge) {
        BRIDGES.add(bridge);
    }

    /**
     * Bridges go first: AE2 registers its own FE capability for some powered items, but that one can only charge
     * (extract always gives 0) and AE2 energy cell items have none, so our bridge handles all AE2 powered items.
     */
    @Nullable
    public static IEnergyStorage get(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        IEnergyStorage storage = BankItemEnergy.of(stack);
        if (storage != null) {
            return storage;
        }
        for (Function<ItemStack, IEnergyStorage> bridge : BRIDGES) {
            storage = bridge.apply(stack);
            if (storage != null) {
                return storage;
            }
        }
        return stack.getCapability(Capabilities.EnergyStorage.ITEM);
    }
}
