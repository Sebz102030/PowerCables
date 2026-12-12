package com.power.powercables.datagen;

import com.power.powercables.PowerCables;
import com.power.powercables.registry.ModBlocks;
import com.power.powercables.storage.StorageBankBlock;
import com.power.powercables.storage.StorageTier;
import com.power.powercables.tank.FluidTankBlock;
import com.power.powercables.tank.TankTier;
import net.minecraft.data.PackOutput;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.MultiPartBlockStateBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public class ModBlockStates extends BlockStateProvider {
    public ModBlockStates(PackOutput output, ExistingFileHelper helper) {
        super(output, PowerCables.MOD_ID, helper);
    }

    @Override
    protected void registerStatesAndModels() {
        // Bank: base cube (no outline, no indicator) + one dark 1px edge overlay per side that does NOT touch
        // another bank (multipart), so connected banks look like one block. The side mode markers and the
        // charge bar are drawn on top by StorageBankRenderer (models/block/states/*.json).
        for (StorageTier tier : StorageTier.values()) {
            String name = tier.blockName();
            Block block = ModBlocks.STORAGE_BANKS.get(tier).get();
            ModelFile base = models().cubeAll(name, modLoc("block/" + name + "_base"));
            MultiPartBlockStateBuilder builder = getMultipartBuilder(block);
            builder.part().modelFile(base).addModel().end();
            for (Direction dir : Direction.values()) {
                ModelFile edge = models().withExistingParent(name + "_edge_" + dir.getSerializedName(),
                                modLoc("block/bank_edge_" + dir.getSerializedName()))
                        .texture("edge", modLoc("block/" + name + "_edge"))
                        .texture("particle", modLoc("block/" + name + "_edge"));
                builder.part().modelFile(edge).addModel()
                        .condition(StorageBankBlock.CONNECTED.get(dir), false).end();
            }
            // the item looks like a single bank: the original texture with outline and indicator
            simpleBlockItem(block, models().cubeAll(name + "_item", modLoc("block/" + name)));
        }

        // Fluid tanks: same multiblock look as the bank (base + edge overlays on free sides)
        for (TankTier tier : TankTier.values()) {
            String name = tier.blockName();
            Block block = ModBlocks.FLUID_TANKS.get(tier).get();
            ModelFile base = models().cubeAll(name, modLoc("block/" + name + "_base"));
            MultiPartBlockStateBuilder builder = getMultipartBuilder(block);
            builder.part().modelFile(base).addModel().end();
            for (Direction dir : Direction.values()) {
                ModelFile edge = models().withExistingParent(name + "_edge_" + dir.getSerializedName(),
                                modLoc("block/bank_edge_" + dir.getSerializedName()))
                        .texture("edge", modLoc("block/" + name + "_edge"))
                        .texture("particle", modLoc("block/" + name + "_edge"));
                builder.part().modelFile(edge).addModel()
                        .condition(FluidTankBlock.CONNECTED.get(dir), false).end();
            }
            simpleBlockItem(block, models().cubeAll(name + "_item", modLoc("block/" + name)));
        }

        // The conduit bundle is drawn by a block entity renderer; the model only provides the break particle.
        ModelFile particle = models().getBuilder("conduit_bundle").texture("particle", modLoc("conduit/connector"));
        simpleBlock(ModBlocks.CONDUIT_BUNDLE.get(), particle);
    }
}
