package com.power.powercables.filter;

import com.power.powercables.menu.FilterMenu;
import com.power.powercables.registry.ModDataComponents;
import com.power.powercables.util.ClientKeys;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Basic (9 slots), advanced (18) and quantum (36) item filter, and the fluid filter (9 slots, set with filled
 * containers such as buckets). Right-click to edit. Stacks to 16 (only with the same contents); a conduit side holds 1.
 */
public class FilterItem extends Item {
    public static final int MAX_STACK = 16;
    private final int slots;
    private final boolean fluid;

    public FilterItem(int slots, Properties properties) {
        this(slots, false, properties);
    }

    public FilterItem(int slots, boolean fluid, Properties properties) {
        super(properties.stacksTo(MAX_STACK));
        this.slots = slots;
        this.fluid = fluid;
    }

    public int slots() {
        return slots;
    }

    /** True for the fluid filter (fluid conduits), false for item filters (item conduits). */
    public boolean fluid() {
        return fluid;
    }

    public static boolean isItemFilter(ItemStack stack) {
        return stack.getItem() instanceof FilterItem filter && !filter.fluid();
    }

    public static boolean isFluidFilter(ItemStack stack) {
        return stack.getItem() instanceof FilterItem filter && filter.fluid();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new SimpleMenuProvider(
                    (id, inventory, p) -> new FilterMenu(id, inventory, hand), stack.getHoverName()),
                    buf -> buf.writeEnum(hand));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        FilterData data = stack.getOrDefault(ModDataComponents.FILTER_DATA.get(), FilterData.EMPTY);
        tooltip.add(Component.translatable(data.whitelist() ? "gui.powercables.whitelist" : "gui.powercables.blacklist")
                .withStyle(data.whitelist() ? ChatFormatting.GREEN : ChatFormatting.RED));
        if (ClientKeys.isShiftDown()) {
            tooltip.add(Component.translatable("tooltip.powercables.filter_items", data.items().size(), slots)
                    .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("gui.powercables.match_components",
                    Component.translatable(data.matchComponents() ? "gui.powercables.on" : "gui.powercables.off"))
                    .withStyle(ChatFormatting.GRAY));
            if (data.items().isEmpty()) {
                tooltip.add(Component.translatable("tooltip.powercables.filter_empty").withStyle(ChatFormatting.DARK_GRAY));
            }
        } else {
            tooltip.add(Component.translatable("tooltip.powercables.hold_shift").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** With Shift held, the tooltip shows the filter's items as icons (see FilterTooltipRenderer). */
    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
        FilterData data = stack.getOrDefault(ModDataComponents.FILTER_DATA.get(), FilterData.EMPTY);
        if (data.items().isEmpty() || !ClientKeys.isShiftDown()) {
            return Optional.empty();
        }
        return Optional.of(new FilterTooltip(data, slots));
    }
}
