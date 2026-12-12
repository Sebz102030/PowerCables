package com.power.powercables.registry;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.storage.StorageBankBlockEntity;
import com.power.powercables.tank.FluidTankBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PowerCables.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageBankBlockEntity>> STORAGE_BANK =
            BLOCK_ENTITIES.register("storage_bank", () -> BlockEntityType.Builder
                    .of(StorageBankBlockEntity::new, ModBlocks.storageBankBlocks())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConduitBundleBlockEntity>> CONDUIT_BUNDLE =
            BLOCK_ENTITIES.register("conduit_bundle", () -> BlockEntityType.Builder
                    .of(ConduitBundleBlockEntity::new, ModBlocks.CONDUIT_BUNDLE.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidTankBlockEntity>> FLUID_TANK =
            BLOCK_ENTITIES.register("fluid_tank", () -> BlockEntityType.Builder
                    .of(FluidTankBlockEntity::new, ModBlocks.fluidTankBlocks())
                    .build(null));

    private ModBlockEntities() {}
}
