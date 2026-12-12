package com.power.powercables.storage;

import com.mojang.serialization.Codec;
import com.power.powercables.Config;
import net.minecraft.util.StringRepresentable;

public enum StorageTier implements StringRepresentable {
    TIER_1("tier_1", 10_000L),
    TIER_2("tier_2", 25_000L),
    TIER_3("tier_3", 75_000L),
    TIER_4("tier_4", 1_000_000L),
    TIER_5("tier_5", 25_000_000L);

    public static final Codec<StorageTier> CODEC = StringRepresentable.fromEnum(StorageTier::values);

    private final String name;
    private final long defaultCapacity;

    StorageTier(String name, long defaultCapacity) {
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
        return "storage_bank_" + name;
    }

    public long defaultCapacity() {
        return defaultCapacity;
    }

    /** Capacity / 50 */
    public long defaultIo() {
        return defaultCapacity / 50L;
    }

    public long capacity() {
        return Config.capacity(this);
    }

    public long maxIo() {
        return Config.maxIo(this);
    }
}
