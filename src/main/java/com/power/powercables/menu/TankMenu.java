package com.power.powercables.menu;

import com.power.powercables.registry.ModMenus;
import com.power.powercables.tank.TankNetwork;
import com.power.powercables.storage.IoMode;
import com.power.powercables.tank.FluidTankBlockEntity;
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
 * Fluid tank GUI: one slot that empties a container (bucket) into the tank, one slot that fills a container from
 * the tank, the fluid of the whole (multiblock) tank, its I/O and the side modes of the clicked block.
 * Menu data slots are sent as 16 bit values, so every long is split into 4 slots.
 */
public class TankMenu extends AbstractContainerMenu {
    public static final int VALUE_AMOUNT = 0;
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
    /** Click on the level bar with a container on the cursor: 8 = fill the container with 1 bucket, 9 = empty 1 bucket into the tank. */
    public static final int BUTTON_BAR_FILL_ITEM = 8;
    public static final int BUTTON_BAR_EMPTY_ITEM = 9;

    private final BlockPos pos;
    @Nullable
    private final FluidTankBlockEntity tank;
    private final ContainerData data;

    /** Client constructor. */
    public TankMenu(int id, Inventory inventory, BlockPos pos) {
        this(id, inventory, pos, new ItemStackHandler(2), new net.minecraft.world.inventory.SimpleContainerData(VALUES * 4));
    }

    /** Server constructor. */
    public TankMenu(int id, Inventory inventory, FluidTankBlockEntity tank) {
        this(id, inventory, tank.getBlockPos(), tank.items(), new ServerData(tank));
    }

    private TankMenu(int id, Inventory inventory, BlockPos pos, IItemHandler items, ContainerData data) {
        super(ModMenus.FLUID_TANK.get(), id);
        this.pos = pos;
        this.tank = inventory.player.level().getBlockEntity(pos) instanceof FluidTankBlockEntity be ? be : null;
        this.data = data;

        addSlot(new FluidSlot(items, FluidTankBlockEntity.SLOT_DRAIN, 51, 72));
        addSlot(new FluidSlot(items, FluidTankBlockEntity.SLOT_FILL, 51, 41));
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

    private static final class FluidSlot extends SlotItemHandler {
        FluidSlot(IItemHandler handler, int index, int x, int y) {
            super(handler, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return FluidTankBlockEntity.isFluidContainer(stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    /** Live values read from the tank on the server. */
    private static final class ServerData implements ContainerData {
        private final FluidTankBlockEntity tank;

        ServerData(FluidTankBlockEntity tank) {
            this.tank = tank;
        }

        private long value(int which) {
            TankNetwork net = tank.getNetwork();
            if (net == null || tank.getLevel() == null) {
                long tierIo = tank.tier().maxIo();
                return switch (which) {
                    case VALUE_CAPACITY -> tank.tier().capacity();
                    case VALUE_MAX_IO -> tierIo;
                    case VALUE_IN_LIMIT -> Math.min(tierIo, tank.inputLimit());
                    case VALUE_OUT_LIMIT -> Math.min(tierIo, tank.outputLimit());
                    default -> 0;
                };
            }
            long time = tank.getLevel().getGameTime();
            return switch (which) {
                case VALUE_AMOUNT -> net.amount();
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
    public FluidTankBlockEntity tank() {
        return tank;
    }

    /** Mode of a face of the opened block, or null when that face touches another tank block (internal). */
    @Nullable
    public IoMode mode(Direction face) {
        if (tank == null || tank.getLevel() == null || tank.isInternalFace(face)) {
            return null;
        }
        return tank.getMode(face);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (tank != null && (id == BUTTON_BAR_FILL_ITEM || id == BUTTON_BAR_EMPTY_ITEM)) {
            barClick(player, id == BUTTON_BAR_FILL_ITEM);
            return true;
        }
        if (tank != null && id == BUTTON_INPUT_CONTROL) {
            tank.cycleInputControl();
            return true;
        }
        if (tank != null && id == BUTTON_OUTPUT_CONTROL) {
            tank.cycleOutputControl();
            return true;
        }
        return false;
    }

    /** Moves exactly 1 bucket between the tank and ONE container on the cursor (extra containers stay on the cursor). */
    private void barClick(Player player, boolean fillItem) {
        ItemStack carried = getCarried();
        if (carried.isEmpty() || tank == null) {
            return;
        }
        net.neoforged.neoforge.fluids.capability.IFluidHandler handler = tank.getFluidHandler(null);
        if (handler == null) {
            return;
        }
        ItemStack one = carried.copyWithCount(1);
        net.neoforged.neoforge.fluids.FluidActionResult result = fillItem
                ? net.neoforged.neoforge.fluids.FluidUtil.tryFillContainer(one, handler, 1000, player, true)
                : net.neoforged.neoforge.fluids.FluidUtil.tryEmptyContainer(one, handler, 1000, player, true);
        if (!result.isSuccess()) {
            return;
        }
        ItemStack changed = result.getResult();
        if (carried.getCount() == 1) {
            setCarried(changed);
        } else {
            carried.shrink(1);
            if (!player.getInventory().add(changed)) {
                player.drop(changed, false);
            }
        }
        broadcastChanges();
    }

    /** Server: max input / output typed into the GUI fields (see MachineLimitPayload). */
    public void applyLimits(long in, long out) {
        if (tank != null) {
            tank.setLimits(in, out);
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
            if (!FluidTankBlockEntity.isFluidContainer(stack)) {
                return ItemStack.EMPTY;
            }
            // containers with fluid go to the drain slot first, empty ones to the fill slot first
            boolean full = net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(stack).isPresent();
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
        return tank != null && !tank.isRemoved()
                && com.power.powercables.compat.sable.SableSupport.withinReach(player, pos);
    }
}
