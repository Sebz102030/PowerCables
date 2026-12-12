package com.power.powercables.registry;

import com.mojang.serialization.Codec;
import com.power.powercables.PowerCables;
import com.power.powercables.filter.FilterData;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(PowerCables.MOD_ID);

    /** Energy (FE) kept by a storage bank item. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> STORED_ENERGY =
            DATA_COMPONENTS.registerComponentType("stored_energy",
                    b -> b.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));

    /** Fluid kept by a fluid tank item. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.neoforged.neoforge.fluids.SimpleFluidContent>> STORED_FLUID =
            DATA_COMPONENTS.registerComponentType("stored_fluid",
                    b -> b.persistent(net.neoforged.neoforge.fluids.SimpleFluidContent.CODEC)
                            .networkSynchronized(net.neoforged.neoforge.fluids.SimpleFluidContent.STREAM_CODEC));

    /** Side modes of a conduit, kept when a conduit is picked up with the wrench (disconnected sides survive). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<Integer>>> SIDE_MODES =
            DATA_COMPONENTS.registerComponentType("side_modes",
                    b -> b.persistent(Codec.INT.listOf()).networkSynchronized(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list())));

    /** Contents of an item filter. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FilterData>> FILTER_DATA =
            DATA_COMPONENTS.registerComponentType("filter_data",
                    b -> b.persistent(FilterData.CODEC).networkSynchronized(FilterData.STREAM_CODEC));

    private ModDataComponents() {}
}
