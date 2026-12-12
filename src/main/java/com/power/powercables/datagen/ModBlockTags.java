package com.power.powercables.datagen;

import com.power.powercables.ModTags;
import com.power.powercables.PowerCables;
import com.power.powercables.registry.ModBlocks;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public class ModBlockTags extends BlockTagsProvider {
    public ModBlockTags(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup, @Nullable ExistingFileHelper helper) {
        super(output, lookup, PowerCables.MOD_ID, helper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        for (Block block : ModBlocks.storageBankBlocks()) {
            tag(ModTags.STORAGE_BANK_BLOCKS).add(block);
            tag(BlockTags.MINEABLE_WITH_PICKAXE).add(block);
            tag(BlockTags.NEEDS_STONE_TOOL).add(block);
        }
        for (Block block : ModBlocks.fluidTankBlocks()) {
            tag(BlockTags.MINEABLE_WITH_PICKAXE).add(block);
            tag(BlockTags.NEEDS_STONE_TOOL).add(block);
        }
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(ModBlocks.CONDUIT_BUNDLE.get());
        // AE2 cables say they are redstone sources (they can hold redstone parts): keep redstone conduits off them
        tag(ModTags.REDSTONE_CONDUIT_IGNORE)
                .addOptional(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("ae2", "cable_bus"));
    }
}
