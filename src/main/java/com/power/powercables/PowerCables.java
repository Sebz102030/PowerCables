package com.power.powercables;

import com.mojang.logging.LogUtils;
import com.power.powercables.registry.ModBlockEntities;
import com.power.powercables.registry.ModBlocks;
import com.power.powercables.registry.ModCreativeTabs;
import com.power.powercables.registry.ModDataComponents;
import com.power.powercables.registry.ModItems;
import com.power.powercables.registry.ModMenus;
import com.power.powercables.menu.ConduitConfigPayload;
import com.power.powercables.compat.ae2.Ae2Compat;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.slf4j.Logger;

@Mod(PowerCables.MOD_ID)
public class PowerCables {
    public static final String MOD_ID = "powercables";
    public static final Logger LOGGER = LogUtils.getLogger();

    public PowerCables(IEventBus modBus, ModContainer container) {
        ModDataComponents.DATA_COMPONENTS.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModCreativeTabs.TABS.register(modBus);
        ModMenus.MENUS.register(modBus);

        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);

        // AE2 is optional: its module is only touched when AE2 is loaded
        if (ModList.get().isLoaded("ae2")) {
            Ae2Compat.init(modBus);
        }
        modBus.addListener(this::registerCapabilities);
        modBus.addListener(ConduitConfigPayload::register);
        modBus.addListener(com.power.powercables.menu.MachineLimitPayload::register);
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.STORAGE_BANK.get(),
                (be, side) -> be.getEnergyStorage(side));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,
                ModBlockEntities.FLUID_TANK.get(),
                (be, side) -> be.getFluidHandler(side));
        // fluid tank items hold their fluid in STORED_FLUID: buckets / pipes / other mods can fill and empty them
        for (var entry : com.power.powercables.registry.ModItems.FLUID_TANKS.entrySet()) {
            com.power.powercables.tank.TankTier tier = entry.getKey();
            event.registerItem(Capabilities.FluidHandler.ITEM,
                    (stack, ctx) -> new net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack(
                            com.power.powercables.registry.ModDataComponents.STORED_FLUID, stack,
                            (int) Math.min(Integer.MAX_VALUE, tier.capacity())),
                    entry.getValue().get());
        }
    }
}
