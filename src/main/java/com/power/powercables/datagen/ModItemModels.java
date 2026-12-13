package com.power.powercables.datagen;

import com.power.powercables.PowerCables;
import com.power.powercables.compat.ae2.Ae2Items;
import com.power.powercables.registry.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public class ModItemModels extends ItemModelProvider {
    public ModItemModels(PackOutput output, ExistingFileHelper helper) {
        super(output, PowerCables.MOD_ID, helper);
    }

    @Override
    protected void registerModels() {
        basicItem(ModItems.WRENCH.get());
        // AE2-module items (the models are harmless when AE2 is absent: the items are not registered then)
        basicItem(Ae2Items.ME_CABLE.get());
        basicItem(Ae2Items.DENSE_ME_CABLE.get());
        basicItem(Ae2Items.STORAGE_CONDUIT.get());
        basicItem(Ae2Items.STORAGE_CONNECT_INTERFACE.get());
        basicItem(ModItems.SPEED_UPGRADE.get());
        basicItem(ModItems.BASIC_FILTER.get());
        basicItem(ModItems.FLUID_FILTER.get());
        basicItem(ModItems.ADVANCED_FILTER.get());
        basicItem(ModItems.QUANTUM_FILTER.get());
        for (var conduit : ModItems.CONDUITS.values()) {
            basicItem((Item) conduit.get());
        }
    }
}
