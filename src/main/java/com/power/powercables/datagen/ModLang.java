package com.power.powercables.datagen;

import com.power.powercables.PowerCables;
import com.power.powercables.registry.ModBlocks;
import com.power.powercables.compat.ae2.Ae2Items;
import com.power.powercables.conduit.ConduitType;
import com.power.powercables.registry.ModItems;
import com.power.powercables.storage.StorageTier;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

/**
 * The ONLY source of en_us.json (src/generated/resources). Do not add a second en_us.json in src/main/resources:
 * it hides this one and every text without an entry there shows as a raw key (that was the tooltip bug).
 */
public class ModLang extends LanguageProvider {
    public ModLang(PackOutput output) {
        super(output, PowerCables.MOD_ID, "en_us");
    }

    @Override
    protected void addTranslations() {
        add("itemGroup.powercables.main", "Power Cables");
        for (StorageTier tier : StorageTier.values()) {
            addBlock(ModBlocks.STORAGE_BANKS.get(tier), "Power Bank Tier " + tier.number());
        }
        addItem(ModItems.WRENCH, "Cable Wrench");
        addBlock(ModBlocks.CONDUIT_BUNDLE, "Conduit Bundle");
        for (var entry : ModItems.CONDUITS.entrySet()) {
            ConduitType type = entry.getKey();
            String name = switch (type.kind()) {
                case POWER -> "Power Conduit Tier " + type.tier();
                case REDSTONE -> "Redstone Conduit";
                case FLUID -> "Fluid Conduit Tier " + type.tier();
                case ITEM -> "Item Conduit Tier " + type.tier();
            };
            addItem(entry.getValue(), name);
        }
        addItem(ModItems.SPEED_UPGRADE, "Speed Upgrade");
        addItem(ModItems.BASIC_FILTER, "Basic Filter");
        addItem(ModItems.ADVANCED_FILTER, "Advanced Filter");
        addItem(ModItems.QUANTUM_FILTER, "Quantum Filter");

        addItem(Ae2Items.ME_CABLE, "ME Cable (Conduit Bundle)");
        addItem(Ae2Items.DENSE_ME_CABLE, "Dense ME Cable (Conduit Bundle)");
        addItem(Ae2Items.STORAGE_CONDUIT, "Storage Conduit");
        addItem(Ae2Items.STORAGE_CONNECT_INTERFACE, "Storage Connect Interface");
        addItem(Ae2Items.QUANTUM_TUNNEL, "Quantum Tunnel Panel");
        add("tooltip.powercables.ae2_cable", "Carries an AE2 network (8 channels) inside a conduit bundle");
        add("tooltip.powercables.ae2_dense_cable", "Carries an AE2 network (32 channels) inside a conduit bundle");
        add("tooltip.powercables.storage_conduit", "Can be placed alone. Put a Storage Connect Interface on its end and an ME Cable somewhere on the line");
        add("tooltip.powercables.storage_connect_interface", "Goes on the end of a Storage Conduit, facing an inventory: shows that inventory in the AE2 network");
        add("tooltip.powercables.quantum_tunnel", "Panel that links an AE2 network to the panel with the same frequency (right-click with empty hand to change it)");
        add("message.powercables.ae2_disabled", "The AE2 module is disabled in the Power Cables config");
        add("message.powercables.filter_set", "Filter set");
        add("message.powercables.tunnel_frequency", "Frequency: %s (%s)");
        add("message.powercables.tunnel_linked", "linked: %s");
        add("message.powercables.tunnel_unlinked", "no partner");
        add("gui.powercables.conduit_storage", "Conduit storage");

        add("gui.powercables.conduit_config_title", "%s - %s side");
        add("gui.powercables.mode", "Mode: %s");
        add("gui.powercables.priority", "Priority: %s");
        add("gui.powercables.round_robin", "Round robin: %s");
        add("gui.powercables.redstone_control", "Redstone: %s");
        add("gui.powercables.on", "On");
        add("gui.powercables.off", "Off");
        add("gui.powercables.filter", "Filter");
        add("gui.powercables.upgrades", "Upgrades");
        add("gui.powercables.whitelist", "Whitelist");
        add("gui.powercables.blacklist", "Blacklist");
        add("gui.powercables.match_components", "Match NBT/components: %s");
        add("redstone_control.powercables.ignored", "Ignored");
        add("redstone_control.powercables.on_signal", "Needs signal");
        add("redstone_control.powercables.on_no_signal", "Needs no signal");
        add("redstone_control.powercables.never", "Never");
        add("tooltip.powercables.filter_slots", "Slots: %s");
        add("tooltip.powercables.filter_items", "Items: %s / %s");
        add("tooltip.powercables.filter_empty", "No items set");
        add("tooltip.powercables.hold_shift", "Hold Shift to see the items");
        add("message.powercables.conduit_side_mode", "%s %s: %s");
        add("side_mode.powercables.both", "Extract + Insert");
        add("side_mode.powercables.extract", "Extract");
        add("side_mode.powercables.insert", "Insert");
        add("side_mode.powercables.disconnected", "Disconnected");

        add("tooltip.powercables.tier", "Tier %s");
        add("tooltip.powercables.charge", "Charge: %s%%");
        add("tooltip.powercables.stored_of", "%s / %s FE");
        add("tooltip.powercables.stored", "Stored: %s FE");
        add("tooltip.powercables.capacity", "Capacity: %s FE");
        add("tooltip.powercables.io", "Max I/O: %s FE/t");
        add("tooltip.powercables.merge", "Adjacent banks merge into one shared bank");

        add("gui.powercables.drain", "Drain");
        add("gui.powercables.charge", "Charge");
        add("gui.powercables.drain_hint", "Put a charged item here: its energy goes into the bank");
        add("gui.powercables.charge_hint", "Put an item here to charge it from the bank");
        add("gui.powercables.percent", "%s%% full");
        add("gui.powercables.rate_in", "In: %s FE/t");
        add("gui.powercables.rate_out", "Out: %s FE/t");
        add("gui.powercables.max_io", "Max I/O: %s FE/t");
        add("gui.powercables.blocks", "Blocks: %s");
        add("gui.powercables.energy_exact", "%s / %s FE");
        add("gui.powercables.face_mode", "%s: %s (click to change)");
        add("gui.powercables.face_internal", "%s: touches another bank block");

        add("message.powercables.side_mode", "%s side: %s");
        add("message.powercables.bank_info", "Bank: %s / %s FE | I/O %s FE/t | %s blocks");

        add("io_mode.powercables.both", "In/Out");
        add("io_mode.powercables.input", "In");
        add("io_mode.powercables.output", "Out");
        add("io_mode.powercables.disabled", "Off");
        add("io_mode.powercables.short.both", "IO");
        add("io_mode.powercables.short.input", "In");
        add("io_mode.powercables.short.output", "Out");
        add("io_mode.powercables.short.disabled", "Off");

        add("direction.powercables.down", "Bottom");
        add("direction.powercables.up", "Top");
        add("direction.powercables.north", "North");
        add("direction.powercables.south", "South");
        add("direction.powercables.west", "West");
        add("direction.powercables.east", "East");
        add("direction.powercables.short.down", "B");
        add("direction.powercables.short.up", "T");
        add("direction.powercables.short.north", "N");
        add("direction.powercables.short.south", "S");
        add("direction.powercables.short.west", "W");
        add("direction.powercables.short.east", "E");
    }
}
