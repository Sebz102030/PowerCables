package com.power.powercables;

import com.power.powercables.storage.StorageTier;
import com.power.powercables.tank.TankTier;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.LongValue[] CAPACITY = new ModConfigSpec.LongValue[StorageTier.values().length];
    private static final ModConfigSpec.LongValue[] IO = new ModConfigSpec.LongValue[StorageTier.values().length];
    private static final ModConfigSpec.LongValue[] TANK_CAPACITY = new ModConfigSpec.LongValue[TankTier.values().length];
    private static final ModConfigSpec.LongValue[] TANK_IO = new ModConfigSpec.LongValue[TankTier.values().length];
    private static final int[] DEFAULT_POWER_RATES = {1024, 2048, 8192, 24576};
    private static final ModConfigSpec.IntValue[] POWER_RATE = new ModConfigSpec.IntValue[DEFAULT_POWER_RATES.length];
    private static final int[] DEFAULT_FLUID_RATES = {1000, 2000, 5000};
    private static final int[] DEFAULT_ITEM_RATES = {32, 64};
    private static final ModConfigSpec.IntValue[] FLUID_RATE = new ModConfigSpec.IntValue[DEFAULT_FLUID_RATES.length];
    private static final ModConfigSpec.IntValue[] ITEM_RATE = new ModConfigSpec.IntValue[DEFAULT_ITEM_RATES.length];
    public static final ModConfigSpec.IntValue ITEM_UPGRADE_BONUS;
    public static final ModConfigSpec.IntValue ITEM_MAX_UPGRADES;
    public static final ModConfigSpec.BooleanValue AE2_MODULE_ENABLED;
    public static final ModConfigSpec.IntValue ENERGY_PANEL_MAX_FE;
    public static final ModConfigSpec SPEC;

    static {
        BUILDER.comment("Power storage bank settings").push("storage");
        for (StorageTier tier : StorageTier.values()) {
            CAPACITY[tier.ordinal()] = BUILDER
                    .comment("Capacity in FE of one tier " + tier.number() + " storage block")
                    .defineInRange("tier" + tier.number() + "Capacity", tier.defaultCapacity(), 1L, 1_000_000_000_000L);
            IO[tier.ordinal()] = BUILDER
                    .comment("Max FE per tick (input and output) of one tier " + tier.number() + " storage block")
                    .defineInRange("tier" + tier.number() + "MaxIo", tier.defaultIo(), 1L, 1_000_000_000_000L);
        }
        BUILDER.pop();

        BUILDER.comment("Fluid tank settings (amounts in mB, 1000 mB = 1 bucket)").push("tanks");
        for (TankTier tier : TankTier.values()) {
            TANK_CAPACITY[tier.ordinal()] = BUILDER
                    .comment("Capacity in mB of one tier " + tier.number() + " fluid tank block")
                    .defineInRange("tier" + tier.number() + "Capacity", tier.defaultCapacity(), 1000L, Integer.MAX_VALUE);
            TANK_IO[tier.ordinal()] = BUILDER
                    .comment("Max mB per tick (input and output) of one tier " + tier.number() + " fluid tank block")
                    .defineInRange("tier" + tier.number() + "MaxIo", tier.defaultIo(), 1L, Integer.MAX_VALUE);
        }
        BUILDER.pop();

        BUILDER.comment("Conduit settings").push("conduits");
        for (int i = 0; i < DEFAULT_POWER_RATES.length; i++) {
            POWER_RATE[i] = BUILDER
                    .comment("Max FE per tick of the tier " + (i + 1) + " power conduit")
                    .defineInRange("powerTier" + (i + 1) + "Rate", DEFAULT_POWER_RATES[i], 1, Integer.MAX_VALUE);
        }
        for (int i = 0; i < DEFAULT_FLUID_RATES.length; i++) {
            FLUID_RATE[i] = BUILDER
                    .comment("Max mB per tick of the tier " + (i + 1) + " fluid conduit")
                    .defineInRange("fluidTier" + (i + 1) + "Rate", DEFAULT_FLUID_RATES[i], 1, Integer.MAX_VALUE);
        }
        for (int i = 0; i < DEFAULT_ITEM_RATES.length; i++) {
            ITEM_RATE[i] = BUILDER
                    .comment("Base items per tick of the tier " + (i + 1) + " item conduit")
                    .defineInRange("itemTier" + (i + 1) + "Rate", DEFAULT_ITEM_RATES[i], 1, 100_000);
        }
        ITEM_UPGRADE_BONUS = BUILDER.comment("Extra items per tick for every speed upgrade")
                .defineInRange("itemUpgradeBonus", 16, 0, 100_000);
        ITEM_MAX_UPGRADES = BUILDER.comment("Max speed upgrades per item conduit")
                .defineInRange("itemMaxUpgrades", 16, 0, 64);
        BUILDER.pop();

        BUILDER.comment("Applied Energistics 2 integration").push("ae2");
        AE2_MODULE_ENABLED = BUILDER
                .comment("Set to false to disable the AE2 module even when AE2 is installed.")
                .define("enabled", true);
        ENERGY_PANEL_MAX_FE = BUILDER
                .comment("Max FE per tick that one ME Energy Output Panel takes from the ME network")
                .defineInRange("energyPanelMaxFe", 1000, 1, Integer.MAX_VALUE);
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private Config() {}

    public static long capacity(StorageTier tier) {
        return SPEC.isLoaded() ? CAPACITY[tier.ordinal()].get() : tier.defaultCapacity();
    }

    public static long maxIo(StorageTier tier) {
        return SPEC.isLoaded() ? IO[tier.ordinal()].get() : tier.defaultIo();
    }

    public static long tankCapacity(TankTier tier) {
        return SPEC.isLoaded() ? TANK_CAPACITY[tier.ordinal()].get() : tier.defaultCapacity();
    }

    public static long tankMaxIo(TankTier tier) {
        return SPEC.isLoaded() ? TANK_IO[tier.ordinal()].get() : tier.defaultIo();
    }

    public static int powerRate(int tier) {
        int index = Math.max(1, Math.min(tier, DEFAULT_POWER_RATES.length)) - 1;
        return SPEC.isLoaded() ? POWER_RATE[index].get() : DEFAULT_POWER_RATES[index];
    }

    public static int fluidRate(int tier) {
        int index = Math.max(1, Math.min(tier, DEFAULT_FLUID_RATES.length)) - 1;
        return SPEC.isLoaded() ? FLUID_RATE[index].get() : DEFAULT_FLUID_RATES[index];
    }

    public static int itemRate(int tier) {
        int index = Math.max(1, Math.min(tier, DEFAULT_ITEM_RATES.length)) - 1;
        return SPEC.isLoaded() ? ITEM_RATE[index].get() : DEFAULT_ITEM_RATES[index];
    }

    public static int itemUpgradeBonus() {
        return SPEC.isLoaded() ? ITEM_UPGRADE_BONUS.get() : 16;
    }

    public static int maxItemUpgrades() {
        return SPEC.isLoaded() ? ITEM_MAX_UPGRADES.get() : 16;
    }

    public static int energyPanelMaxFe() {
        return SPEC.isLoaded() ? ENERGY_PANEL_MAX_FE.get() : 1000;
    }

    public static boolean ae2ModuleEnabled() {
        return SPEC.isLoaded() && AE2_MODULE_ENABLED.get();
    }
}
