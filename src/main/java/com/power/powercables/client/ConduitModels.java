package com.power.powercables.client;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitType;
import com.power.powercables.conduit.ConduitTypes;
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
 * Optional hand-made (e.g. Blockbench) JSON models for conduits. For each conduit type id (power_1, fluid_2, ...)
 * and each part (core, arm, connector) the file
 *   assets/powercables/models/block/conduit/&lt;type&gt;_&lt;part&gt;.json
 * is used when it exists; otherwise that part is drawn as a plain textured box. See MODELS_GUIDE.md.
 */
public final class ConduitModels {
    public static final String CORE = "core";
    public static final String ARM = "arm";
    public static final String CONNECTOR = "connector";
    /** End piece where the conduit meets an AE2 cable bus (built like the connector, for the north side). */
    public static final String AE2_CONNECTOR = "ae2_connector";
    private static final String[] PARTS = {CORE, ARM, CONNECTOR, AE2_CONNECTOR};

    /** Extra optional models (not per conduit type): end pieces of the ME conduits at fluix / dense cable. */
    private static final String[] EXTRA = {"ae2_cable_end", "ae2_dense_cable_end"};

    private static final Set<ResourceLocation> PRESENT = new HashSet<>();

    private static ResourceLocation extraId(String name) {
        return ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "block/conduit/" + name);
    }

    private ConduitModels() {}

    private static ResourceLocation modelId(String typeId, String part) {
        return ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "block/conduit/" + typeId + "_" + part);
    }

    /** Registers only the model files that exist, so missing ones cause no log errors. */
    static void registerAdditional(ModelEvent.RegisterAdditional event) {
        PRESENT.clear();
        var resources = Minecraft.getInstance().getResourceManager();
        for (ConduitType type : ConduitTypes.all()) {
            for (String part : PARTS) {
                ResourceLocation id = modelId(type.id(), part);
                ResourceLocation file = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "models/" + id.getPath() + ".json");
                if (resources.getResource(file).isPresent()) {
                    event.register(ModelResourceLocation.standalone(id));
                    PRESENT.add(id);
                }
            }
        }
        for (String name : EXTRA) {
            ResourceLocation id = extraId(name);
            if (resources.getResource(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "models/" + id.getPath() + ".json")).isPresent()) {
                event.register(ModelResourceLocation.standalone(id));
                PRESENT.add(id);
            }
        }
        if (!PRESENT.isEmpty()) {
            PowerCables.LOGGER.info("Loaded {} custom conduit model(s)", PRESENT.size());
        }
    }

    /** The baked custom model of a conduit part, or null to draw the default box. */
    @Nullable
    static BakedModel get(ConduitType type, String part) {
        if (PRESENT.isEmpty()) {
            return null;
        }
        ResourceLocation id = modelId(type.id(), part);
        if (!PRESENT.contains(id)) {
            return null;
        }
        ModelManager manager = Minecraft.getInstance().getModelManager();
        BakedModel model = manager.getModel(ModelResourceLocation.standalone(id));
        return model == manager.getMissingModel() ? null : model;
    }

    /** One of the EXTRA models (e.g. "ae2_cable_end"), or null when the file does not exist. */
    @Nullable
    static BakedModel getExtra(String name) {
        ResourceLocation id = extraId(name);
        if (!PRESENT.contains(id)) {
            return null;
        }
        ModelManager manager = Minecraft.getInstance().getModelManager();
        BakedModel model = manager.getModel(ModelResourceLocation.standalone(id));
        return model == manager.getMissingModel() ? null : model;
    }
}
