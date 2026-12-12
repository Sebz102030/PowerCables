package com.power.powercables.conduit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;

public final class ConduitTypes {
    private static final List<ConduitType> ALL = new ArrayList<>();
    private static final Map<String, ConduitType> BY_ID = new HashMap<>();

    static {
        for (int tier = 1; tier <= 4; tier++) {
            register(new ConduitType(ConduitKind.POWER.id() + "_" + tier, ConduitKind.POWER, tier));
        }
        register(new ConduitType(ConduitKind.REDSTONE.id() + "_1", ConduitKind.REDSTONE, 1));
        for (int tier = 1; tier <= 3; tier++) {
            register(new ConduitType(ConduitKind.FLUID.id() + "_" + tier, ConduitKind.FLUID, tier));
        }
        for (int tier = 1; tier <= 2; tier++) {
            register(new ConduitType(ConduitKind.ITEM.id() + "_" + tier, ConduitKind.ITEM, tier));
        }
    }

    private ConduitTypes() {}

    private static void register(ConduitType type) {
        ALL.add(type);
        BY_ID.put(type.id(), type);
    }

    public static List<ConduitType> all() {
        return List.copyOf(ALL);
    }

    @Nullable
    public static ConduitType byId(String id) {
        return BY_ID.get(id);
    }

    public static ConduitType power(int tier) {
        return of(ConduitKind.POWER, tier);
    }

    public static ConduitType of(ConduitKind kind, int tier) {
        return BY_ID.get(kind.id() + "_" + tier);
    }
}
