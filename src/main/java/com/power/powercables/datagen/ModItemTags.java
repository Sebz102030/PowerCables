package com.power.powercables.datagen;

import com.power.powercables.ModTags;
import com.power.powercables.PowerCables;
import com.power.powercables.registry.ModItems;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public class ModItemTags extends ItemTagsProvider {
    public ModItemTags(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                       CompletableFuture<TagLookup<Block>> blockTags, @Nullable ExistingFileHelper helper) {
        super(output, lookup, blockTags, PowerCables.MOD_ID, helper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        copy(ModTags.STORAGE_BANK_BLOCKS, ModTags.STORAGE_BANK_ITEMS);

        // Wrench tag: every entry other than our own wrench is OPTIONAL so missing mods never break it.
        tag(ModTags.WRENCHES)
                .add(ModItems.WRENCH.get())
                .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"))
                .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "wrenches"))
                .addOptional(ResourceLocation.fromNamespaceAndPath("ae2", "certus_quartz_wrench"))
                .addOptional(ResourceLocation.fromNamespaceAndPath("ae2", "nether_quartz_wrench"))
                .addOptional(ResourceLocation.fromNamespaceAndPath("create", "wrench"));
        // our wrench counts as a wrench for AE2 (and every other mod that uses the common tag)
        tag(net.minecraft.tags.ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "tools/wrench")))
                .add(ModItems.WRENCH.get());
    }
}
