package com.power.powercables.datagen;

import com.power.powercables.registry.ModBlocks;
import com.power.powercables.registry.ModDataComponents;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

public class ModBlockLoot extends BlockLootSubProvider {
    public ModBlockLoot(HolderLookup.Provider registries) {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
    }

    @Override
    protected void generate() {
        for (Block block : ModBlocks.storageBankBlocks()) {
            add(block, LootTable.lootTable().withPool(applyExplosionCondition(block, LootPool.lootPool()
                    .setRolls(ConstantValue.exactly(1))
                    .add(LootItem.lootTableItem(block).apply(
                            CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)
                                    .include(ModDataComponents.STORED_ENERGY.get()))))));
        }
        for (Block block : ModBlocks.fluidTankBlocks()) {
            add(block, LootTable.lootTable().withPool(applyExplosionCondition(block, LootPool.lootPool()
                    .setRolls(ConstantValue.exactly(1))
                    .add(LootItem.lootTableItem(block).apply(
                            CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)
                                    .include(ModDataComponents.STORED_FLUID.get()))))));
        }
        // Conduit items are dropped by the block itself when it is removed.
        add(ModBlocks.CONDUIT_BUNDLE.get(), noDrop());
    }

    @Override
    protected Iterable<Block> getKnownBlocks() {
        java.util.List<Block> blocks = new java.util.ArrayList<>(java.util.Arrays.asList(ModBlocks.storageBankBlocks()));
        blocks.addAll(java.util.Arrays.asList(ModBlocks.fluidTankBlocks()));
        blocks.add(ModBlocks.CONDUIT_BUNDLE.get());
        return blocks;
    }
}
