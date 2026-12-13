package com.power.powercables.registry;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitItem;
import com.power.powercables.conduit.ConduitType;
import com.power.powercables.conduit.ConduitTypes;
import com.power.powercables.filter.FilterItem;
import com.power.powercables.item.StorageBankBlockItem;
import java.util.LinkedHashMap;
import com.power.powercables.storage.StorageTier;
import com.power.powercables.item.FluidTankBlockItem;
import com.power.powercables.tank.TankTier;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PowerCables.MOD_ID);

    public static final Map<StorageTier, DeferredItem<StorageBankBlockItem>> STORAGE_BANKS = new EnumMap<>(StorageTier.class);

    public static final Map<TankTier, DeferredItem<FluidTankBlockItem>> FLUID_TANKS = new EnumMap<>(TankTier.class);

    public static final Map<ConduitType, DeferredItem<ConduitItem>> CONDUITS = new LinkedHashMap<>();

    public static final DeferredItem<Item> WRENCH =
            ITEMS.register("wrench", () -> new Item(new Item.Properties().stacksTo(1)));

    static {
        for (StorageTier tier : StorageTier.values()) {
            STORAGE_BANKS.put(tier, ITEMS.register(tier.blockName(),
                    () -> new StorageBankBlockItem(ModBlocks.STORAGE_BANKS.get(tier).get(), new Item.Properties())));
        }
        for (TankTier tier : TankTier.values()) {
            FLUID_TANKS.put(tier, ITEMS.register(tier.blockName(),
                    () -> new FluidTankBlockItem(ModBlocks.FLUID_TANKS.get(tier).get(), new Item.Properties())));
        }
    }

    public static final DeferredItem<Item> SPEED_UPGRADE =
            ITEMS.register("speed_upgrade", () -> new Item(new Item.Properties()));
    public static final DeferredItem<FilterItem> BASIC_FILTER =
            ITEMS.register("basic_filter", () -> new FilterItem(9, new Item.Properties()));
    public static final DeferredItem<FilterItem> ADVANCED_FILTER =
            ITEMS.register("advanced_filter", () -> new FilterItem(18, new Item.Properties()));
    public static final DeferredItem<FilterItem> QUANTUM_FILTER =
            ITEMS.register("quantum_filter", () -> new FilterItem(36, new Item.Properties()));
    public static final DeferredItem<FilterItem> FLUID_FILTER =
            ITEMS.register("fluid_filter", () -> new FilterItem(9, true, new Item.Properties()));

    static {
        for (ConduitType type : ConduitTypes.all()) {
            CONDUITS.put(type, ITEMS.register(type.itemName(), () -> new ConduitItem(type, new Item.Properties())));
        }
    }

    private ModItems() {}

    public static DeferredItem<ConduitItem> conduitItem(ConduitType type) {
        return CONDUITS.get(type);
    }
}
