package com.power.powercables.item;

import com.power.powercables.registry.ModDataComponents;
import com.power.powercables.storage.StorageBankBlock;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

public class StorageBankBlockItem extends BlockItem {
    private static final int BAR_SEGMENTS = 20;

    public StorageBankBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** Item bar (like durability): energy stored compared to the tier capacity. Shown always, also when empty. */
    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getBlock() instanceof StorageBankBlock;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        if (!(getBlock() instanceof StorageBankBlock bank)) {
            return 0;
        }
        long stored = stack.getOrDefault(ModDataComponents.STORED_ENERGY.get(), 0L);
        long capacity = Math.max(1L, bank.tier().capacity());
        int width = (int) Math.min(13L, stored * 13L / capacity);
        return stored > 0 && width == 0 ? 1 : width;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xB040FF; // purple like the bar on the block
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (!(getBlock() instanceof StorageBankBlock bank)) {
            return;
        }
        long stored = stack.getOrDefault(ModDataComponents.STORED_ENERGY.get(), 0L);
        long capacity = Math.max(1L, bank.tier().capacity());
        int percent = (int) Math.min(100L, stored * 100L / capacity);
        tooltip.add(Component.translatable("tooltip.powercables.tier", bank.tier().number()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.powercables.charge", percent).withStyle(ChatFormatting.AQUA));
        tooltip.add(bar(stored, capacity));
        tooltip.add(Component.translatable("tooltip.powercables.stored_of", fmt(stored), fmt(capacity)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.powercables.io", fmt(bank.tier().maxIo())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.powercables.merge").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Text charge bar: filled segments green, empty ones dark gray. */
    private static Component bar(long stored, long capacity) {
        int filled = (int) Math.min(BAR_SEGMENTS, stored * BAR_SEGMENTS / capacity);
        if (stored > 0 && filled == 0) {
            filled = 1;
        }
        MutableComponent bar = Component.literal("|".repeat(filled)).withStyle(ChatFormatting.GREEN);
        bar.append(Component.literal("|".repeat(BAR_SEGMENTS - filled)).withStyle(ChatFormatting.DARK_GRAY));
        return bar;
    }

    public static String fmt(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
