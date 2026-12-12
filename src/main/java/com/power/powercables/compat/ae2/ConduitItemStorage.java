package com.power.powercables.compat.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * All inventories of a conduit item network seen as ONE MEStorage. The view is live (it asks the network on every
 * call), so it never has to be remounted when the conduit network changes. Items only.
 */
final class ConduitItemStorage implements MEStorage {
    private final StorageInterfaceExtension owner;

    ConduitItemStorage(StorageInterfaceExtension owner) {
        this.owner = owner;
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (!(what instanceof AEItemKey key) || amount <= 0 || !owner.allows(key.toStack(1))) {
            return 0;
        }
        long inserted = 0;
        for (IItemHandler handler : owner.inventories()) {
            while (inserted < amount) {
                int chunk = (int) Math.min(amount - inserted, Integer.MAX_VALUE);
                ItemStack remainder = ItemHandlerHelper.insertItem(handler, key.toStack(chunk), mode == Actionable.SIMULATE);
                int accepted = chunk - remainder.getCount();
                if (accepted <= 0) {
                    break;
                }
                inserted += accepted;
            }
            if (inserted >= amount) {
                break;
            }
        }
        return inserted;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (!(what instanceof AEItemKey key) || amount <= 0) {
            return 0;
        }
        long extracted = 0;
        for (IItemHandler handler : owner.inventories()) {
            for (int slot = 0; slot < handler.getSlots() && extracted < amount; slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (stack.isEmpty() || !key.matches(stack) || !owner.allows(stack)) {
                    continue;
                }
                int want = (int) Math.min(amount - extracted, stack.getCount());
                extracted += handler.extractItem(slot, want, mode == Actionable.SIMULATE).getCount();
            }
            if (extracted >= amount) {
                break;
            }
        }
        return extracted;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (IItemHandler handler : owner.inventories()) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (stack.isEmpty() || !owner.allows(stack)) {
                    continue;
                }
                AEItemKey key = AEItemKey.of(stack);
                if (key != null) {
                    out.add(key, stack.getCount());
                }
            }
        }
    }

    @Override
    public Component getDescription() {
        return Component.translatable("gui.powercables.conduit_storage");
    }
}
