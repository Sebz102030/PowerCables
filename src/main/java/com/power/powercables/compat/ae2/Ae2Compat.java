package com.power.powercables.compat.ae2;

import appeng.api.AECapabilities;
import com.power.powercables.Config;
import com.power.powercables.PowerCables;
import com.power.powercables.conduit.BundleExtensions;
import com.power.powercables.registry.CompatContent;
import com.power.powercables.registry.ModBlockEntities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Entry point of the AE2 module. This class (and everything in this package except Ae2Ids, Ae2Items and
 * ExtensionItem) is only loaded when AE2 is installed: PowerCables calls {@link #init} behind a ModList check.
 */
public final class Ae2Compat {
    private Ae2Compat() {}

    public static void init(IEventBus modBus) {
        PowerCables.LOGGER.info("Applied Energistics 2 found: enabling the Power Cables AE2 module");
        Ae2Items.ITEMS.register(modBus);
        CompatContent.addTabItem(Ae2Items.ME_CABLE);
        CompatContent.addTabItem(Ae2Items.DENSE_ME_CABLE);
        CompatContent.addTabItem(Ae2Items.STORAGE_CONDUIT);
        CompatContent.addTabItem(Ae2Items.STORAGE_CONNECT_INTERFACE);
        CompatContent.addTabItem(Ae2Items.QUANTUM_TUNNEL);
        CompatContent.addTabItem(Ae2Items.ENERGY_PANEL);

        modBus.addListener(Ae2Compat::onCommonSetup);
        modBus.addListener(Ae2Compat::onRegisterCapabilities);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            QuantumTunnelExtension.clearRegistry();
            StorageInterfaceExtension.clearLive();
            EnergyOutputPart.clearLive();
        });
        // storage lines can change anywhere (a conduit broken far away): re-link interfaces once per second
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            EnergyOutputPart.tickAll(event.getServer().getTickCount());
            if (event.getServer().getTickCount() % 20 == 0) {
                StorageInterfaceExtension.relinkAll();
            }
        });
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        if (!Config.ae2ModuleEnabled()) {
            PowerCables.LOGGER.info("The AE2 module is disabled in the config");
            return;
        }
        event.enqueueWork(() -> {
            BundleExtensions.register(new MeCableExtension.Factory(false));
            BundleExtensions.register(new MeCableExtension.Factory(true));
            BundleExtensions.register(new StorageConduitExtension.Factory());
            BundleExtensions.register(new StorageInterfaceExtension.Factory());
            // kept only so bundles saved with the old panel still load; the item now places an AE2 P2P part
            BundleExtensions.register(new QuantumTunnelExtension.Factory());
            QuantumConduitTunnelPart.registerLinkProvider();
            com.power.powercables.storage.ItemEnergy.registerBridge(Ae2ItemEnergy::of);
            com.power.powercables.conduit.network.ConduitLinks.registerAe2Host(
                    (level, pos) -> level.getBlockEntity(pos) instanceof appeng.api.parts.IPartHost);
        });
    }

    /** Lets AE2 find the ME cable (or a quantum tunnel panel) of a bundle through its in-world grid node capability. */
    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        if (!Config.ae2ModuleEnabled()) {
            return;
        }
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, ModBlockEntities.CONDUIT_BUNDLE.get(),
                (bundle, side) -> BundleNodeHost.of(bundle));
        // an AE2 Storage Bus (or anything else) facing a storage conduit sees the inventories of its storage line
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.CONDUIT_BUNDLE.get(),
                (bundle, side) -> bundle.getExtension(Ae2Ids.STORAGE_CONDUIT) instanceof StorageConduitExtension storage
                        ? storage.itemHandler(bundle) : null);
    }
}
