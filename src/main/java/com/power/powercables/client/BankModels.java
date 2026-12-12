package com.power.powercables.client;

import com.power.powercables.PowerCables;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * Overlay models drawn on top of storage bank faces, from assets/powercables/models/block/states/:
 * io_in, io_out, io_both, io_off (side mode markers) and bar_top, bar_middle, bar_bottom, bar_single (charge bar frame).
 * A missing file simply draws nothing for that piece.
 */
public final class BankModels {
    public static final String[] NAMES = {"io_in", "io_out", "io_both", "io_off",
            "bar_top", "bar_middle", "bar_bottom", "bar_single",
            "tank_bar_top", "tank_bar_middle", "tank_bar_bottom", "tank_bar_single"};
    private static final Set<String> PRESENT = new HashSet<>();

    private BankModels() {}

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "block/states/" + name);
    }

    static void registerAdditional(ModelEvent.RegisterAdditional event) {
        PRESENT.clear();
        var resources = Minecraft.getInstance().getResourceManager();
        for (String name : NAMES) {
            ResourceLocation file = ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "models/block/states/" + name + ".json");
            if (resources.getResource(file).isPresent()) {
                event.register(ModelResourceLocation.standalone(id(name)));
                PRESENT.add(name);
            }
        }
    }

    @Nullable
    static BakedModel get(String name) {
        if (!PRESENT.contains(name)) {
            return null;
        }
        ModelManager manager = Minecraft.getInstance().getModelManager();
        BakedModel model = manager.getModel(ModelResourceLocation.standalone(id(name)));
        return model == manager.getMissingModel() ? null : model;
    }
}
