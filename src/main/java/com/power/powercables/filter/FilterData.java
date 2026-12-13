package com.power.powercables.filter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.power.powercables.registry.ModDataComponents;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** Contents of a filter item (data component): ghost items plus whitelist/blacklist and component matching. */
public record FilterData(List<ItemStack> items, boolean whitelist, boolean matchComponents) {
    public static final FilterData EMPTY = new FilterData(List.of(), true, false);

    public static final Codec<FilterData> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemStack.CODEC.listOf().fieldOf("items").forGetter(FilterData::items),
            Codec.BOOL.fieldOf("whitelist").forGetter(FilterData::whitelist),
            Codec.BOOL.fieldOf("match_components").forGetter(FilterData::matchComponents)
    ).apply(i, FilterData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, FilterData> STREAM_CODEC = StreamCodec.composite(
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()), FilterData::items,
            ByteBufCodecs.BOOL, FilterData::whitelist,
            ByteBufCodecs.BOOL, FilterData::matchComponents,
            FilterData::new);

    /** An empty filter lets everything through (in both modes). */
    public boolean test(ItemStack candidate) {
        if (items.isEmpty()) {
            return true;
        }
        boolean found = false;
        for (ItemStack ghost : items) {
            boolean same = matchComponents
                    ? ItemStack.isSameItemSameComponents(ghost, candidate)
                    : ItemStack.isSameItem(ghost, candidate);
            if (same) {
                found = true;
                break;
            }
        }
        return whitelist == found;
    }

    /**
     * Records compare lists of ItemStacks by identity, so two filters with the same contents would never stack.
     * Compare the ghost items by item + components instead.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof FilterData other) || whitelist != other.whitelist || matchComponents != other.matchComponents
                || items.size() != other.items.size()) {
            return false;
        }
        for (int i = 0; i < items.size(); i++) {
            if (!ItemStack.isSameItemSameComponents(items.get(i), other.items.get(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        int hash = (whitelist ? 1 : 0) * 31 + (matchComponents ? 1 : 0);
        for (ItemStack stack : items) {
            hash = hash * 31 + ItemStack.hashItemAndComponents(stack);
        }
        return hash;
    }

    /** The fluid a ghost item stands for (fluid filters store filled containers such as a water bucket). */
    public static net.neoforged.neoforge.fluids.FluidStack fluidOf(ItemStack ghost) {
        return net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(ghost)
                .orElse(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
    }

    /** Fluid version of test(): an empty filter lets every fluid through. */
    public boolean testFluid(net.neoforged.neoforge.fluids.FluidStack candidate) {
        if (items.isEmpty()) {
            return true;
        }
        boolean found = false;
        for (ItemStack ghost : items) {
            net.neoforged.neoforge.fluids.FluidStack fluid = fluidOf(ghost);
            boolean same = !fluid.isEmpty() && (matchComponents
                    ? net.neoforged.neoforge.fluids.FluidStack.isSameFluidSameComponents(fluid, candidate)
                    : net.neoforged.neoforge.fluids.FluidStack.isSameFluid(fluid, candidate));
            if (same) {
                found = true;
                break;
            }
        }
        return whitelist == found;
    }

    /** @param filterStack the fluid filter stored in a conduit side (may be empty = no filter) */
    public static boolean allowsFluid(ItemStack filterStack, net.neoforged.neoforge.fluids.FluidStack candidate) {
        if (filterStack.isEmpty()) {
            return true;
        }
        FilterData data = filterStack.get(ModDataComponents.FILTER_DATA.get());
        return data == null || data.testFluid(candidate);
    }

    /** @param filterStack the filter item stored in a conduit side (may be empty = no filter) */
    public static boolean allows(ItemStack filterStack, ItemStack candidate) {
        if (filterStack.isEmpty()) {
            return true;
        }
        FilterData data = filterStack.get(ModDataComponents.FILTER_DATA.get());
        return data == null || data.test(candidate);
    }
}
