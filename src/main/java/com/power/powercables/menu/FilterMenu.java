package com.power.powercables.menu;

import com.power.powercables.filter.FilterData;
import com.power.powercables.filter.FilterItem;
import com.power.powercables.registry.ModDataComponents;
import com.power.powercables.registry.ModMenus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Editor of a filter item held in a hand. The ghost slots are copies (nothing is consumed); every change is
 * written straight back to the item's data component.
 */
public class FilterMenu extends AbstractContainerMenu {
    public static final int BUTTON_TOGGLE_WHITELIST = 0;
    public static final int BUTTON_TOGGLE_COMPONENTS = 1;

    private static final class GhostSlot extends Slot {
        GhostSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    private final InteractionHand hand;
    private final Player player;
    private final ItemStack filterStack;
    private final int ghostCount;
    private final SimpleContainer ghost;
    private final int heldSlotIndex;
    private final int height;
    private final boolean fluid;

    public FilterMenu(int id, Inventory inventory, InteractionHand hand) {
        super(ModMenus.FILTER.get(), id);
        this.hand = hand;
        this.player = inventory.player;
        this.filterStack = player.getItemInHand(hand);
        this.ghostCount = filterStack.getItem() instanceof FilterItem item ? item.slots() : 9;
        this.fluid = FilterItem.isFluidFilter(filterStack);
        this.ghost = new SimpleContainer(ghostCount);

        FilterData data = filterStack.getOrDefault(ModDataComponents.FILTER_DATA.get(), FilterData.EMPTY);
        for (int i = 0; i < data.items().size() && i < ghostCount; i++) {
            ghost.setItem(i, data.items().get(i).copyWithCount(1));
        }

        int rows = ghostCount / 9;
        for (int i = 0; i < ghostCount; i++) {
            addSlot(new GhostSlot(ghost, i, 8 + (i % 9) * 18, 42 + (i / 9) * 18));
        }
        int inventoryY = 42 + rows * 18 + 14;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, inventoryY + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, inventoryY + 58));
        }
        this.heldSlotIndex = hand == InteractionHand.MAIN_HAND ? ghostCount + 27 + inventory.selected : -1;
        this.height = inventoryY + 58 + 18 + 7;
    }

    public int imageHeight() {
        return height;
    }

    public FilterData data() {
        return filterStack.getOrDefault(ModDataComponents.FILTER_DATA.get(), FilterData.EMPTY);
    }

    public boolean whitelist() {
        return data().whitelist();
    }

    public boolean matchComponents() {
        return data().matchComponents();
    }

    private boolean same(ItemStack a, ItemStack b, boolean matchComponents) {
        if (fluid) {
            var fa = FilterData.fluidOf(a);
            var fb = FilterData.fluidOf(b);
            return matchComponents ? net.neoforged.neoforge.fluids.FluidStack.isSameFluidSameComponents(fa, fb)
                    : net.neoforged.neoforge.fluids.FluidStack.isSameFluid(fa, fb);
        }
        return matchComponents ? ItemStack.isSameItemSameComponents(a, b) : ItemStack.isSameItem(a, b);
    }

    public boolean isFluidFilter() {
        return fluid;
    }

    /** Whether another ghost slot already holds the same item (with the current component matching). */
    private boolean isDuplicate(int slot, ItemStack candidate) {
        for (int i = 0; i < ghostCount; i++) {
            ItemStack other = ghost.getItem(i);
            if (i != slot && !other.isEmpty() && same(other, candidate, matchComponents())) {
                return true;
            }
        }
        return false;
    }

    private void save(boolean whitelist, boolean matchComponents) {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < ghostCount; i++) {
            ItemStack stack = ghost.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            boolean duplicate = false;
            for (ItemStack kept : items) {
                if (same(kept, stack, matchComponents)) {
                    duplicate = true;
                    break;
                }
            }
            if (duplicate) {
                ghost.setItem(i, ItemStack.EMPTY); // e.g. two enchanted books once components are ignored
            } else {
                items.add(stack.copyWithCount(1));
            }
        }
        filterStack.set(ModDataComponents.FILTER_DATA.get(), new FilterData(items, whitelist, matchComponents));
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        FilterData data = data();
        if (id == BUTTON_TOGGLE_WHITELIST) {
            save(!data.whitelist(), data.matchComponents());
            return true;
        }
        if (id == BUTTON_TOGGLE_COMPONENTS) {
            save(data.whitelist(), !data.matchComponents());
            return true;
        }
        return false;
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < slots.size()) {
            if (slotId == heldSlotIndex) {
                return; // the filter being edited cannot be moved
            }
            if (clickType == ClickType.SWAP && hand == InteractionHand.MAIN_HAND && button == player.getInventory().selected) {
                return;
            }
            if (slotId < ghostCount) {
                ItemStack carried = getCarried();
                if (!carried.isEmpty() && fluid && FilterData.fluidOf(carried).isEmpty()) {
                    return; // fluid filter: only filled containers (bucket of water, a tank with lava ...)
                }
                if (!carried.isEmpty() && isDuplicate(slotId, carried)) {
                    return; // already in the filter
                }
                ghost.setItem(slotId, carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1));
                FilterData data = data();
                save(data.whitelist(), data.matchComponents());
                return;
            }
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.getItemInHand(hand).getItem() instanceof FilterItem;
    }
}
