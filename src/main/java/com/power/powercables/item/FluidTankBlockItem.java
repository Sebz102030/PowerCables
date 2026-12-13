package com.power.powercables.item;

import com.power.powercables.registry.ModDataComponents;
import com.power.powercables.tank.FluidTankBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;

public class FluidTankBlockItem extends BlockItem {
    private static final int BAR_SEGMENTS = 20;

    public FluidTankBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** Item bar (like durability): fluid stored compared to the tier capacity. Shown always, also when empty. */
    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getBlock() instanceof FluidTankBlock;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        if (!(getBlock() instanceof FluidTankBlock tank)) {
            return 0;
        }
        long stored = stack.getOrDefault(ModDataComponents.STORED_FLUID.get(), SimpleFluidContent.EMPTY).getAmount();
        long capacity = Math.max(1L, tank.tier().capacity());
        int width = (int) Math.min(13L, stored * 13L / capacity);
        return stored > 0 && width == 0 ? 1 : width;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x3F76E4; // water blue
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (!(getBlock() instanceof FluidTankBlock tank)) {
            return;
        }
        SimpleFluidContent content = stack.getOrDefault(ModDataComponents.STORED_FLUID.get(), SimpleFluidContent.EMPTY);
        FluidStack fluid = content.copy();
        long stored = fluid.getAmount();
        long capacity = Math.max(1L, tank.tier().capacity());
        int percent = (int) Math.min(100L, stored * 100L / capacity);
        tooltip.add(Component.translatable("tooltip.powercables.tier", tank.tier().number()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.powercables.tank_fluid",
                fluid.isEmpty() ? Component.translatable("gui.powercables.tank_empty") : fluid.getHoverName())
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(bar(stored, capacity, percent));
        tooltip.add(Component.translatable("tooltip.powercables.tank_stored_of",
                FluidTankBlock.buckets(stored), FluidTankBlock.buckets(capacity)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.powercables.tank_io",
                StorageBankBlockItem.fmt(tank.tier().maxIo())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.powercables.tank_merge").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component bar(long stored, long capacity, int percent) {
        int filled = (int) Math.min(BAR_SEGMENTS, stored * BAR_SEGMENTS / capacity);
        if (stored > 0 && filled == 0) {
            filled = 1;
        }
        MutableComponent bar = Component.literal("|".repeat(filled)).withStyle(ChatFormatting.BLUE);
        bar.append(Component.literal("|".repeat(BAR_SEGMENTS - filled)).withStyle(ChatFormatting.DARK_GRAY));
        bar.append(Component.literal(" " + percent + "%").withStyle(ChatFormatting.GRAY));
        return bar;
    }
}
