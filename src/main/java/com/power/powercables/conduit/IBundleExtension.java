package com.power.powercables.conduit;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Extension point of the conduit bundle. Optional integrations (the AE2 module) attach their own
 * parts to a bundle through this interface WITHOUT the core referencing any of their classes.
 * An extension is created by a {@link IBundleExtensionFactory} registered in {@link BundleExtensions}.
 */
public interface IBundleExtension {
    ResourceLocation id();

    void save(CompoundTag tag, HolderLookup.Provider registries);

    void load(CompoundTag tag, HolderLookup.Provider registries);

    /** Texture (full path under textures/) used to draw this extension's shapes, or null to draw nothing. */
    @Nullable
    default ResourceLocation texture() {
        return null;
    }

    /** Texture of the shape with this index in {@link #shapes()} (lets one extension use several textures). */
    @Nullable
    default ResourceLocation shapeTexture(int index) {
        return texture();
    }

    /**
     * For an end piece shape: the side it faces. The renderer then uses the model
     * models/block/conduit/&lt;extension id&gt;_end.json (built on the north side) when that file exists.
     */
    @Nullable
    default net.minecraft.core.Direction endSide(int index) {
        return null;
    }

    /** A bundle this extension tunnels the given conduit kind to (e.g. a quantum tunnel partner), or null. */
    @Nullable
    default ConduitBundleBlockEntity linkedBundle(ConduitKind kind) {
        return null;
    }

    /** Server side: the bundle is loaded in a level (or the extension was just attached). */
    default void onServerLoad() {}

    /** Server side: the bundle is unloaded or removed. */
    default void onServerUnload() {}

    /** The set of extensions of the host changed. */
    default void onExtensionsChanged() {}

    /** Called once after creation, before load(). */
    default void onAttached(ConduitBundleBlockEntity host) {}

    /** The bundle block was removed (broken or destroyed). */
    default void onRemoved() {}

    default void onNeighborChanged() {}

    /** Local (0..1) collision/selection shapes of this extension. */
    default List<VoxelShape> shapes() {
        return List.of();
    }

    default void collectDrops(List<ItemStack> drops) {}

    /** An extension with no content is dropped; a bundle with nothing in it is removed. */
    default boolean isEmpty() {
        return false;
    }

    default ItemInteractionResult use(Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
