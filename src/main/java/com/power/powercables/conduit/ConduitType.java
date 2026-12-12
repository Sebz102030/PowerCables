package com.power.powercables.conduit;

import com.power.powercables.Config;
import com.power.powercables.PowerCables;
import net.minecraft.resources.ResourceLocation;

/** One concrete conduit (kind + tier), e.g. power tier 2. */
public record ConduitType(String id, ConduitKind kind, int tier) {

    public String itemName() {
        return kind.id() + "_conduit_" + tier;
    }

    /** Full path of the 16x16 texture used by the bundle renderer. */
    public ResourceLocation texture() {
        return ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/conduit/" + id + ".png");
    }

    /** Max transfer per tick for this conduit (FE/t for power). */
    public int rate() {
        switch (kind) {
            case REDSTONE:
                return 0;
            case FLUID:
                return Config.fluidRate(tier);
            case ITEM:
                return Config.itemRate(tier);
            case POWER:
            default:
                return Config.powerRate(tier);
        }
    }
}
