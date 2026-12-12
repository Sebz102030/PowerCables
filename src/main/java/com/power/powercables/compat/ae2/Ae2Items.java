package com.power.powercables.compat.ae2;

import com.power.powercables.PowerCables;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Separate register for AE2-only items. It is only registered to the mod bus when AE2 is loaded. */
public final class Ae2Items {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PowerCables.MOD_ID);

    public static final DeferredItem<Item> ME_CABLE = ITEMS.register("ae2_cable",
            () -> new ExtensionItem(Ae2Ids.CABLE, new Item.Properties()));
    public static final DeferredItem<Item> DENSE_ME_CABLE = ITEMS.register("ae2_dense_cable",
            () -> new ExtensionItem(Ae2Ids.DENSE_CABLE, new Item.Properties()));
    public static final DeferredItem<Item> STORAGE_CONDUIT = ITEMS.register("storage_conduit",
            () -> new ExtensionItem(Ae2Ids.STORAGE_CONDUIT, new Item.Properties()));
    public static final DeferredItem<Item> STORAGE_CONNECT_INTERFACE = ITEMS.register("storage_connect_interface",
            () -> new ExtensionItem(Ae2Ids.STORAGE_INTERFACE, new Item.Properties()));
    /** AE2 P2P tunnel part (goes on a fluix cable). Old bundles with the former panel still load and drop this. */
    public static final DeferredItem<Item> QUANTUM_TUNNEL = ITEMS.register("quantum_tunnel", Ae2Parts::quantumTunnel);
    /** AE2 part: takes AE power from the ME network and outputs FE to the block it faces. */
    public static final DeferredItem<Item> ENERGY_PANEL = ITEMS.register("energy_panel", Ae2Parts::energyPanel);

    private Ae2Items() {}
}
