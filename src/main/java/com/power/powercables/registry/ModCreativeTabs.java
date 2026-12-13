package com.power.powercables.registry;

import com.power.powercables.PowerCables;
import com.power.powercables.storage.StorageTier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PowerCables.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.powercables.main"))
                    .icon(() -> new ItemStack(ModItems.STORAGE_BANKS.get(StorageTier.TIER_3).get()))
                    .displayItems((params, output) -> {
                        for (StorageTier tier : StorageTier.values()) {
                            output.accept(ModItems.STORAGE_BANKS.get(tier).get());
                        }
                        for (var tank : ModItems.FLUID_TANKS.values()) {
                            output.accept(tank.get());
                        }
                        for (var conduit : ModItems.CONDUITS.values()) {
                            output.accept(conduit.get());
                        }
                        output.accept(ModItems.SPEED_UPGRADE.get());
                        output.accept(ModItems.BASIC_FILTER.get());
                        output.accept(ModItems.ADVANCED_FILTER.get());
                        output.accept(ModItems.QUANTUM_FILTER.get());
                        output.accept(ModItems.FLUID_FILTER.get());
                        output.accept(ModItems.WRENCH.get());
                        // AE2-only items appear only when the AE2 module registered them and is enabled
                        CompatContent.fillTab(output);
                    })
                    .build());

    private ModCreativeTabs() {}
}
