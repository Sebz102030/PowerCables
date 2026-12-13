package com.power.powercables.compat.ae2;

import com.power.powercables.conduit.ConduitBundleBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Item capability of a bundle with a Storage Conduit: all inventories that the Storage Connect Interfaces on the same
 * storage line face, seen as ONE inventory. This is what an AE2 Storage Bus (or a hopper, a pipe...) sees when it
 * faces a storage conduit. The list is rebuilt at most once per tick.
 */
final class StorageLineItemHandler implements IItemHandler {
    /** Guards against loops (an interface facing something that leads back to this line). */
    private static int depth;

    private final ConduitBundleBlockEntity bundle;
    private List<IItemHandler> cache = List.of();
    private long cacheTick = Long.MIN_VALUE;

    StorageLineItemHandler(ConduitBundleBlockEntity bundle) {
        this.bundle = bundle;
    }

    private List<IItemHandler> handlers() {
        Level level = bundle.getLevel();
        if (level == null || bundle.isRemoved() || depth > 0) {
            return List.of();
        }
        long now = level.getGameTime();
        if (now != cacheTick) {
            cacheTick = now;
            depth++;
            try {
                List<IItemHandler> list = new ArrayList<>();
                for (ConduitBundleBlockEntity member : StorageConduitExtension.line(level, bundle.getBlockPos())) {
                    if (member.getExtension(Ae2Ids.STORAGE_INTERFACE) instanceof StorageInterfaceExtension iface
                            && iface.busEnabled()) {
                        for (IItemHandler handler : iface.inventories()) {
                            if (!list.contains(handler)) {
                                list.add(handler);
                            }
                        }
                    }
                }
                cache = list;
            } finally {
                depth--;
            }
        }
        return cache;
    }

    @Override
    public int getSlots() {
        int slots = 0;
        for (IItemHandler handler : handlers()) {
            slots += handler.getSlots();
        }
        return slots;
    }

    /** Finds the handler and its local slot for a global slot index. */
    private IItemHandler locate(int slot, int[] local) {
        int index = slot;
        for (IItemHandler handler : handlers()) {
            if (index < handler.getSlots()) {
                local[0] = index;
                return handler;
            }
            index -= handler.getSlots();
        }
        return null;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        int[] local = new int[1];
        IItemHandler handler = locate(slot, local);
        return handler == null ? ItemStack.EMPTY : handler.getStackInSlot(local[0]);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        int[] local = new int[1];
        IItemHandler handler = locate(slot, local);
        return handler == null ? stack : handler.insertItem(local[0], stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        int[] local = new int[1];
        IItemHandler handler = locate(slot, local);
        return handler == null ? ItemStack.EMPTY : handler.extractItem(local[0], amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        int[] local = new int[1];
        IItemHandler handler = locate(slot, local);
        return handler == null ? 0 : handler.getSlotLimit(local[0]);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        int[] local = new int[1];
        IItemHandler handler = locate(slot, local);
        return handler != null && handler.isItemValid(local[0], stack);
    }
}
