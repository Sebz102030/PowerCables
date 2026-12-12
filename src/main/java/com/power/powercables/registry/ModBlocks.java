package com.power.powercables.registry;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitBundleBlock;
import com.power.powercables.storage.StorageBankBlock;
import com.power.powercables.storage.StorageTier;
import com.power.powercables.tank.FluidTankBlock;
import com.power.powercables.tank.TankTier;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(PowerCables.MOD_ID);

    public static final Map<StorageTier, DeferredBlock<StorageBankBlock>> STORAGE_BANKS = new EnumMap<>(StorageTier.class);

    public static final Map<TankTier, DeferredBlock<FluidTankBlock>> FLUID_TANKS = new EnumMap<>(TankTier.class);

    public static final DeferredBlock<ConduitBundleBlock> CONDUIT_BUNDLE = BLOCKS.register("conduit_bundle",
            () -> new ConduitBundleBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .dynamicShape()));

    static {
        for (StorageTier tier : StorageTier.values()) {
            STORAGE_BANKS.put(tier, BLOCKS.register(tier.blockName(), () -> new StorageBankBlock(tier,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0F, 6.0F)
                            .sound(SoundType.METAL)
                            .requiresCorrectToolForDrops())));
        }
    }

    static {
        for (TankTier tier : TankTier.values()) {
            FLUID_TANKS.put(tier, BLOCKS.register(tier.blockName(), () -> new FluidTankBlock(tier,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0F, 6.0F)
                            .sound(SoundType.METAL)
                            .requiresCorrectToolForDrops())));
        }
    }

    private ModBlocks() {}

    public static Block[] fluidTankBlocks() {
        return FLUID_TANKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
    }

    public static Block[] storageBankBlocks() {
        return STORAGE_BANKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
    }
}
