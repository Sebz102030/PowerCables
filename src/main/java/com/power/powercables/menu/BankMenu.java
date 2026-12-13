package com.power.powercables.menu;

import com.power.powercables.registry.ModMenus;
import com.power.powercables.storage.BankNetwork;
import com.power.powercables.storage.IoMode;
import com.power.powercables.storage.StorageBankBlockEntity;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Storage bank GUI: one slot that drains an item into the bank, one slot that charges an item from the bank,
 * the energy of the whole (multiblock) bank, its I/O and the side modes of the clicked block.
 * Menu data slots are sent as 16 bit values, so every long is split into 4 slots.
 */
public class BankMenu extends AbstractContainerMenu {
    public static final int VALUE_ENERGY = 0;
    public static final int VALUE_CAPACITY = 1;
    public static final int VALUE_MAX_IO = 2;
    public static final int VALUE_LAST_IN = 3;
    public static final int VALUE_LAST_OUT = 4;
    public static final int VALUE_BLOCKS = 5;
    /** Max input / output per tick after the GUI limit. */
    public static final int VALUE_IN_LIMIT = 6;
    public static final int VALUE_OUT_LIMIT = 7;
    private static final int VALUES = 8;

    /** Side modes and the bar are set with the wrench on the block; the GUI only has the redstone controls. */
    public static final int BUTTON_INPUT_CONTROL = 6;
    public static final int BUTTON_OUTPUT_CONTROL = 7;

    private final BlockPos pos;
    @Nullable
    private final StorageBankBlockEntity bank;
    private final ContainerData data;

    /** Client constructor. */
    public BankMenu(int id, Inventory inventory, BlockPos pos) {
        this(id, inventory, pos, new ItemStackHandler(2), new net.minecraft.world.inventory.SimpleContainerData(VALUES * 4));
    }

    /** Server constructor. */
    public BankMenu(int id, Inventory inventory, StorageBankBlockEntity bank) {
        this(id, inventory, bank.getBlockPos(), bank.items(), new ServerData(bank));
    }

    private BankMenu(int id, Inventory inventory, BlockPos pos, IItemHandler items, ContainerData data) {
        super(ModMenus.BANK.get(), id);
        this.pos = pos;
        this.bank = inventory.player.level().getBlockEntity(pos) instanceof StorageBankBlockEntity be ? be : null;
        this.data = data;

        addSlot(new EnergySlot(items, StorageBankBlockEntity.SLOT_DISCHARGE, 51, 72));
        addSlot(new EnergySlot(items, StorageBankBlockEntity.SLOT_CHARGE, 51, 41));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 104 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 162));
        }
        addDataSlots(data);
    }

    private static final class EnergySlot extends SlotItemHandler {
        EnergySlot(IItemHandler handler, int index, int x, int y) {
            super(handler, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return StorageBankBlockEntity.hasEnergy(stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    /** Live values read from the bank on the server. */
    private static final class ServerData implements ContainerData {
        private final StorageBankBlockEntity bank;

        ServerData(StorageBankBlockEntity bank) {
            this.bank = bank;
        }

        private long value(int which) {
            BankNetwork net = bank.getNetwork();
            if (net == null || bank.getLevel() == null) {
                long tierIo = bank.tier().maxIo();
                return switch (which) {
                    case VALUE_CAPACITY -> bank.tier().capacity();
                    case VALUE_MAX_IO -> tierIo;
                    case VALUE_IN_LIMIT -> Math.min(tierIo, bank.inputLimit());
                    case VALUE_OUT_LIMIT -> Math.min(tierIo, bank.outputLimit());
                    default -> 0;
                };
            }
            long time = bank.getLevel().getGameTime();
            return switch (which) {
                case VALUE_ENERGY -> net.energy();
                case VALUE_CAPACITY -> net.capacity();
                case VALUE_MAX_IO -> net.maxIo();
                case VALUE_LAST_IN -> net.lastInput(time);
                case VALUE_LAST_OUT -> net.lastOutput(time);
                case VALUE_BLOCKS -> net.size();
                case VALUE_IN_LIMIT -> net.inBudget();
                case VALUE_OUT_LIMIT -> net.outBudget();
                default -> 0;
            };
        }

        @Override
        public int get(int index) {
            return (int) ((value(index / 4) >>> ((index % 4) * 16)) & 0xFFFF);
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return VALUES * 4;
        }
    }

    public long value(int which) {
        long result = 0;
        for (int i = 0; i < 4; i++) {
            result |= ((long) (data.get(which * 4 + i) & 0xFFFF)) << (i * 16);
        }
        return result;
    }

    public BlockPos pos() {
        return pos;
    }

    @Nullable
    public StorageBankBlockEntity bank() {
        return bank;
    }

    /** Mode of a face of the opened block, or null when that face touches another bank block (internal). */
    @Nullable
    public IoMode mode(Direction face) {
        if (bank == null || bank.getLevel() == null || bank.isInternalFace(face)) {
            return null;
        }
        return bank.getMode(face);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (bank != null && id == BUTTON_INPUT_CONTROL) {
            bank.cycleInputControl();
            return true;
        }
        if (bank != null && id == BUTTON_OUTPUT_CONTROL) {
            bank.cycleOutputControl();
            return true;
        }
        return false;
    }

    /** Server: max input / output typed into the GUI fields (see MachineLimitPayload). */
    public void applyLimits(long in, long out) {
        if (bank != null) {
            bank.setLimits(in, out);
        }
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
            if (!StorageBankBlockEntity.hasEnergy(stack)) {
                return ItemStack.EMPTY;
            }
            // full items go to the drain slot first, empty ones to the charge slot first
            var energy = com.power.powercables.storage.ItemEnergy.get(stack);
            boolean full = energy != null && energy.getEnergyStored() >= energy.getMaxEnergyStored();
            boolean moved = full ? moveItemStackTo(stack, 0, 1, false) || moveItemStackTo(stack, 1, 2, false)
                    : moveItemStackTo(stack, 1, 2, false) || moveItemStackTo(stack, 0, 1, false);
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
        return bank != null && !bank.isRemoved()
                && com.power.powercables.compat.sable.SableSupport.withinReach(player, pos);
    }
}
