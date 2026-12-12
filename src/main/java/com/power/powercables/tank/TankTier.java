package com.power.powercables.tank;

import com.mojang.serialization.Codec;
import com.power.powercables.Config;
import net.minecraft.util.StringRepresentable;

/** Single-fluid multiblock tank tiers. Capacities are in mB (1 bucket = 1000 mB). */
public enum TankTier implements StringRepresentable {
    TIER_1("tier_1", 100_000L),      // 100 buckets
    TIER_2("tier_2", 1_000_000L),    // 1,000 buckets
    TIER_3("tier_3", 10_000_000L);   // 10,000 buckets

    public static final Codec<TankTier> CODEC = StringRepresentable.fromEnum(TankTier::values);

    private final String name;
    private final long defaultCapacity;

    TankTier(String name, long defaultCapacity) {
        this.name = name;
        this.defaultCapacity = defaultCapacity;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public int number() {
        return ordinal() + 1;
    }

    public String blockName() {
        return "fluid_tank_" + name;
    }

    public long defaultCapacity() {
        return defaultCapacity;
    }

    /** Capacity / 50 mB per tick (2,000 / 20,000 / 200,000). */
    public long defaultIo() {
        return defaultCapacity / 50L;
    }

    /** mB of one block of this tier (never more than Integer.MAX_VALUE, so one block fits in a FluidStack). */
    public long capacity() {
        return Config.tankCapacity(this);
    }

    public long maxIo() {
        return Config.tankMaxIo(this);
    }
}
