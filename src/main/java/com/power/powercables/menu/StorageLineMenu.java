package com.power.powercables.menu;

import com.power.powercables.registry.ModMenus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/**
 * Storage line screen: lists every inventory a storage conduit line gives to AE2 (through its Storage Connect
 * Interfaces) and lets the player switch each one on / off for storage buses facing the line.
 * Button id N = toggle entry N. Max {@link #MAX} entries (the on/off state is synced as two 16 bit masks).
 */
public class StorageLineMenu extends AbstractContainerMenu {
    public static final int MAX = 32;

    /** One inventory of the line. Server side the toggle acts on the interface that exposes it. */
    public interface Entry {
        ItemStack icon();
        Component name();
        BlockPos pos();
        boolean enabled();
        void toggle();
    }

    public record ClientEntry(ItemStack icon, Component name, BlockPos pos) {}

    private final List<Entry> entries;
    private final List<ClientEntry> clientEntries;
    private final BlockPos origin;
    private final ContainerData data;

    /** Server constructor. */
    public StorageLineMenu(int id, BlockPos origin, List<Entry> entries) {
        super(ModMenus.STORAGE_LINE.get(), id);
        this.origin = origin;
        this.entries = entries.size() > MAX ? entries.subList(0, MAX) : entries;
        this.clientEntries = List.of();
        this.data = new ContainerData() {
            @Override
            public int get(int index) {
                int mask = 0;
                for (int i = 0; i < 16; i++) {
                    int entry = index * 16 + i;
                    if (entry < StorageLineMenu.this.entries.size() && StorageLineMenu.this.entries.get(entry).enabled()) {
                        mask |= 1 << i;
                    }
                }
                return mask;
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return 2;
            }
        };
        addDataSlots(data);
    }

    /** Client constructor (entries come from the open packet). */
    public StorageLineMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        super(ModMenus.STORAGE_LINE.get(), id);
        this.origin = buf.readBlockPos();
        int count = buf.readVarInt();
        List<ClientEntry> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ItemStack icon = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            Component name = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
            list.add(new ClientEntry(icon, name, buf.readBlockPos()));
        }
        this.clientEntries = list;
        this.entries = List.of();
        this.data = new SimpleContainerData(2);
        addDataSlots(data);
    }

    /** Writes what the client constructor reads. */
    public static void write(RegistryFriendlyByteBuf buf, BlockPos origin, List<Entry> entries) {
        buf.writeBlockPos(origin);
        int count = Math.min(MAX, entries.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            Entry entry = entries.get(i);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, entry.icon());
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, entry.name());
            buf.writeBlockPos(entry.pos());
        }
    }

    public List<ClientEntry> clientEntries() {
        return clientEntries;
    }

    public boolean enabled(int index) {
        return (data.get(index / 16) & (1 << (index % 16))) != 0;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id >= 0 && id < entries.size()) {
            entries.get(id).toggle();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return com.power.powercables.compat.sable.SableSupport.withinReach(player, origin);
    }
}
