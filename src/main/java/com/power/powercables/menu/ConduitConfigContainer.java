package com.power.powercables.menu;

import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitInstance;
import com.power.powercables.conduit.ConduitKind;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Container view of one conduit side: slot 0 = filter of that side, slot 1 = speed upgrades of the conduit. */
final class ConduitConfigContainer implements Container {
    private final ConduitBundleBlockEntity bundle;
    private final ConduitKind kind;
    private final Direction side;

    ConduitConfigContainer(@Nullable ConduitBundleBlockEntity bundle, ConduitKind kind, Direction side) {
        this.bundle = bundle;
        this.kind = kind;
        this.side = side;
    }

    @Nullable
    private ConduitInstance conduit() {
        return bundle == null ? null : bundle.getConduit(kind);
    }

    @Override
    public int getContainerSize() {
        return 2;
    }

    @Override
    public boolean isEmpty() {
        return getItem(0).isEmpty() && getItem(1).isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        ConduitInstance c = conduit();
        if (c == null) {
            return ItemStack.EMPTY;
        }
        return slot == 0 ? c.filter(side) : c.upgrades();
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ConduitInstance c = conduit();
        if (c == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = getItem(slot);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = stack.split(amount);
        if (stack.isEmpty()) {
            store(c, slot, ItemStack.EMPTY);
        }
        setChanged();
        return result;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ConduitInstance c = conduit();
        if (c == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = getItem(slot);
        store(c, slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        ConduitInstance c = conduit();
        if (c != null) {
            store(c, slot, stack);
        }
        setChanged();
    }

    private void store(ConduitInstance c, int slot, ItemStack stack) {
        if (slot == 0) {
            c.setFilter(side, stack);
        } else {
            c.setUpgrades(stack);
        }
    }

    @Override
    public void setChanged() {
        if (bundle != null) {
            bundle.configChanged(kind);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return bundle != null && !bundle.isRemoved() && com.power.powercables.compat.sable.SableSupport.withinReach(player, bundle.getBlockPos());
    }

    @Override
    public void clearContent() {}
}
