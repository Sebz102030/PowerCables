package com.power.powercables.menu;

import com.power.powercables.Config;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.filter.FilterItem;
import com.power.powercables.registry.ModItems;
import com.power.powercables.registry.ModMenus;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Per-side configuration GUI of one conduit. Buttons are sent with {@link ConduitConfigPayload}. */
public class ConduitConfigMenu extends AbstractContainerMenu {
    public static final int SLOT_X = 148;
    public static final int FILTER_Y = 30;
    public static final int UPGRADE_Y = 76;
    public static final int INVENTORY_Y = 128;

    private final BlockPos pos;
    private final ConduitKind kind;
    private final Direction side;
    @Nullable
    private final ConduitBundleBlockEntity bundle;

    public ConduitConfigMenu(int id, Inventory inventory, BlockPos pos, ConduitKind kind, Direction side) {
        super(ModMenus.CONDUIT_CONFIG.get(), id);
        this.pos = pos;
        this.kind = kind;
        this.side = side;
        this.bundle = inventory.player.level().getBlockEntity(pos) instanceof ConduitBundleBlockEntity b ? b : null;

        Container container = new ConduitConfigContainer(bundle, kind, side);
        addSlot(new Slot(container, 0, SLOT_X, FILTER_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return ConduitConfigMenu.this.kind == ConduitKind.FLUID ? FilterItem.isFluidFilter(stack)
                        : FilterItem.isItemFilter(stack);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }

            @Override
            public boolean isActive() {
                return ConduitConfigMenu.this.kind == ConduitKind.ITEM || ConduitConfigMenu.this.kind == ConduitKind.FLUID;
            }
        });
        addSlot(new Slot(container, 1, SLOT_X, UPGRADE_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.SPEED_UPGRADE.get());
            }

            @Override
            public int getMaxStackSize() {
                return Config.maxItemUpgrades();
            }

            @Override
            public boolean isActive() {
                return ConduitConfigMenu.this.kind == ConduitKind.ITEM;
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, INVENTORY_Y + 58));
        }
    }

    public BlockPos pos() { return pos; }
    public ConduitKind kind() { return kind; }
    public Direction side() { return side; }

    @Nullable
    public ConduitBundleBlockEntity bundle() { return bundle; }

    public boolean matches(BlockPos pos, int kindOrdinal, int sideOrdinal) {
        return this.pos.equals(pos) && kind.ordinal() == kindOrdinal && side.ordinal() == sideOrdinal;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < 2) {
            if (!moveItemStackTo(stack, 2, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            boolean moved = false;
            if (kind == ConduitKind.ITEM) {
                if (FilterItem.isItemFilter(stack) && !slots.get(0).hasItem()) {
                    moved = moveItemStackTo(stack, 0, 1, false);
                } else if (stack.is(ModItems.SPEED_UPGRADE.get())) {
                    moved = moveItemStackTo(stack, 1, 2, false);
                }
            } else if (kind == ConduitKind.FLUID && FilterItem.isFluidFilter(stack) && !slots.get(0).hasItem()) {
                moved = moveItemStackTo(stack, 0, 1, false);
            }
            if (!moved) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return bundle != null && !bundle.isRemoved() && bundle.getConduit(kind) != null
                && com.power.powercables.compat.sable.SableSupport.withinReach(player, pos);
    }
}
