package com.power.powercables;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class ModTags {
    public static final TagKey<Item> WRENCHES = ItemTags.create(id("wrenches"));
    public static final TagKey<Item> STORAGE_BANK_ITEMS = ItemTags.create(id("storage_banks"));
    public static final TagKey<Block> STORAGE_BANK_BLOCKS = BlockTags.create(id("storage_banks"));
    /** Blocks a redstone conduit never connects to (e.g. AE2 cables, which claim to be signal sources). */
    public static final TagKey<Block> REDSTONE_CONDUIT_IGNORE = BlockTags.create(id("redstone_conduit_ignore"));

    private ModTags() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, path);
    }
}
