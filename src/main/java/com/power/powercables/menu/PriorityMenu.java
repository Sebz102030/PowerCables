package com.power.powercables.menu;

import com.power.powercables.registry.ModMenus;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** Small screen with one priority value (-99..99). Buttons: 0 = -10, 1 = -1, 2 = +1, 3 = +10, 4 = reset. */
public class PriorityMenu extends AbstractContainerMenu {
    public static final int[] STEPS = {-10, -1, 1, 10};
    public static final int RESET = 4;

    private final BlockPos pos;
    private final ContainerData data;
    private final IntSupplier getter;
    private final IntConsumer setter;

    /** Server constructor. */
    public PriorityMenu(int id, BlockPos pos, IntSupplier getter, IntConsumer setter) {
        super(ModMenus.PRIORITY.get(), id);
        this.pos = pos;
        this.getter = getter;
        this.setter = setter;
        this.data = new ContainerData() {
            @Override
            public int get(int index) {
                return getter.getAsInt() + 100; // data slots are sent as unsigned shorts
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return 1;
            }
        };
        addDataSlots(data);
    }

    /** Client constructor. */
    public PriorityMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        super(ModMenus.PRIORITY.get(), id);
        this.pos = buf.readBlockPos();
        this.getter = () -> 0;
        this.setter = value -> {};
        this.data = new SimpleContainerData(1);
        this.data.set(0, buf.readVarInt() + 100);
        addDataSlots(data);
    }

    public int priority() {
        return data.get(0) - 100;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        int value;
        if (id >= 0 && id < STEPS.length) {
            value = getter.getAsInt() + STEPS[id];
        } else if (id == RESET) {
            value = 0;
        } else {
            return false;
        }
        setter.accept(Math.max(-99, Math.min(99, value)));
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return com.power.powercables.compat.sable.SableSupport.withinReach(player, pos);
    }
}
