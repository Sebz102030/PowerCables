package com.power.powercables.conduit;

import com.power.powercables.Config;
import com.power.powercables.registry.ModDataComponents;
import com.power.powercables.registry.ModItems;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** The conduit of one kind inside one bundle: its type, per-side configuration and the current connections. */
public final class ConduitInstance {
    private final ConduitType type;
    private final SideMode[] modes = new SideMode[6];
    /** Colour channel: redstone = the side's channel; item = channel of items EXTRACTED on this side. */
    private final int[] channels = new int[6];
    /** Item conduits: channel of items INSERTED on this side (only items extracted on the same channel). */
    private final int[] outChannels = new int[6];
    private final int[] priorities = new int[6];
    private final boolean[] roundRobin = new boolean[6];
    private final RedstoneControl[] control = new RedstoneControl[6];
    private final ItemStack[] filters = new ItemStack[6];
    /** Redstone output per side (runtime only). */
    private final int[] outputs = new int[6];
    /** Speed upgrades (item conduits). The stack object is shared with the config GUI slot. */
    private ItemStack upgrades = ItemStack.EMPTY;
    /** Bit per direction: connected to a conduit of the same kind in a neighbouring bundle. */
    private int linkMask;
    /** Bit per direction: connected to a non-conduit block. */
    private int endpointMask;

    public ConduitInstance(ConduitType type) {
        this.type = type;
        Arrays.fill(modes, type.kind().defaultMode());
        Arrays.fill(control, RedstoneControl.IGNORED);
        Arrays.fill(filters, ItemStack.EMPTY);
    }

    public ConduitType type() { return type; }
    public ConduitKind kind() { return type.kind(); }

    public SideMode mode(Direction side) { return modes[side.ordinal()]; }
    public void setMode(Direction side, SideMode mode) { modes[side.ordinal()] = mode; }

    public int channel(Direction side) { return channels[side.ordinal()]; }
    public void setChannel(Direction side, int channel) { channels[side.ordinal()] = Math.max(0, Math.min(14, channel)); }

    public int outChannel(Direction side) { return outChannels[side.ordinal()]; }
    public void setOutChannel(Direction side, int channel) { outChannels[side.ordinal()] = Math.max(0, Math.min(14, channel)); }

    public int priority(Direction side) { return priorities[side.ordinal()]; }
    public void setPriority(Direction side, int priority) { priorities[side.ordinal()] = Math.max(-99, Math.min(99, priority)); }

    public boolean roundRobin(Direction side) { return roundRobin[side.ordinal()]; }
    public void setRoundRobin(Direction side, boolean value) { roundRobin[side.ordinal()] = value; }

    public RedstoneControl control(Direction side) { return control[side.ordinal()]; }
    public void setControl(Direction side, RedstoneControl value) { control[side.ordinal()] = value; }

    public ItemStack filter(Direction side) { return filters[side.ordinal()]; }
    public void setFilter(Direction side, ItemStack stack) { filters[side.ordinal()] = stack; }

    public int output(Direction side) { return outputs[side.ordinal()]; }
    public void setOutput(Direction side, int value) { outputs[side.ordinal()] = value; }

    public ItemStack upgrades() { return upgrades; }
    public void setUpgrades(ItemStack stack) { upgrades = stack; }

    /** Items per tick for an item conduit: tier base plus upgrades. */
    public int itemRate() {
        return type.rate() + upgrades.getCount() * Config.itemUpgradeBonus();
    }

    public boolean hasLink(Direction side) { return (linkMask & (1 << side.ordinal())) != 0; }
    public boolean hasEndpoint(Direction side) { return (endpointMask & (1 << side.ordinal())) != 0; }
    public boolean isConnected(Direction side) { return hasLink(side) || hasEndpoint(side); }
    int linkMask() { return linkMask; }
    int endpointMask() { return endpointMask; }

    /** @return true if anything changed */
    boolean setMasks(int link, int endpoint) {
        boolean changed = link != linkMask || endpoint != endpointMask;
        linkMask = link;
        endpointMask = endpoint;
        return changed;
    }

    /** Applies side modes saved in a conduit item (data component). */
    void applyModes(@Nullable List<Integer> saved) {
        if (saved == null) {
            return;
        }
        for (int i = 0; i < 6 && i < saved.size(); i++) {
            modes[i] = SideMode.byOrdinal(saved.get(i));
        }
    }

    /** The item for this conduit, carrying its side modes as a data component when they are not default. */
    public ItemStack toStack() {
        ItemStack stack = new ItemStack(ModItems.conduitItem(type).get());
        boolean custom = false;
        List<Integer> saved = new ArrayList<>();
        for (SideMode mode : modes) {
            saved.add(mode.ordinal());
            if (mode != type.kind().defaultMode()) {
                custom = true;
            }
        }
        if (custom) {
            stack.set(ModDataComponents.SIDE_MODES.get(), saved);
        }
        return stack;
    }

    /** Filters and upgrades that must be returned to the player when the conduit is removed. */
    public void collectExtras(List<ItemStack> out) {
        for (ItemStack filter : filters) {
            if (!filter.isEmpty()) {
                out.add(filter.copy());
            }
        }
        if (!upgrades.isEmpty()) {
            out.add(upgrades.copy());
        }
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Type", type.id());
        byte[] modeBytes = new byte[6];
        byte[] channelBytes = new byte[6];
        byte[] controlBytes = new byte[6];
        int roundRobinMask = 0;
        for (int i = 0; i < 6; i++) {
            modeBytes[i] = (byte) modes[i].ordinal();
            channelBytes[i] = (byte) channels[i];
            controlBytes[i] = (byte) control[i].ordinal();
            if (roundRobin[i]) {
                roundRobinMask |= 1 << i;
            }
        }
        tag.putByteArray("Modes", modeBytes);
        tag.putByteArray("Channels", channelBytes);
        byte[] outBytes = new byte[6];
        for (int i = 0; i < 6; i++) {
            outBytes[i] = (byte) outChannels[i];
        }
        tag.putByteArray("OutChannels", outBytes);
        tag.putByteArray("Control", controlBytes);
        tag.putIntArray("Priorities", priorities);
        tag.putByte("RoundRobin", (byte) roundRobinMask);
        ListTag filterList = new ListTag();
        for (ItemStack filter : filters) {
            filterList.add(filter.saveOptional(registries));
        }
        tag.put("Filters", filterList);
        tag.put("Upgrades", upgrades.saveOptional(registries));
        tag.putByte("Link", (byte) linkMask);
        tag.putByte("Endpoint", (byte) endpointMask);
        return tag;
    }

    /** Returns null for unknown types (e.g. from a newer version), which are skipped safely. */
    @Nullable
    static ConduitInstance load(CompoundTag tag, HolderLookup.Provider registries) {
        ConduitType type = ConduitTypes.byId(tag.getString("Type"));
        if (type == null) {
            return null;
        }
        ConduitInstance instance = new ConduitInstance(type);
        byte[] modeBytes = tag.getByteArray("Modes");
        byte[] channelBytes = tag.getByteArray("Channels");
        byte[] controlBytes = tag.getByteArray("Control");
        int[] priorityValues = tag.getIntArray("Priorities");
        int roundRobinMask = tag.getByte("RoundRobin");
        byte[] outBytes = tag.getByteArray("OutChannels");
        for (int i = 0; i < 6; i++) {
            if (i < modeBytes.length) {
                instance.modes[i] = SideMode.byOrdinal(modeBytes[i]);
            }
            if (i < channelBytes.length) {
                instance.channels[i] = Math.max(0, Math.min(14, channelBytes[i]));
            }
            if (i < controlBytes.length) {
                instance.control[i] = RedstoneControl.byOrdinal(controlBytes[i]);
            }
            if (i < priorityValues.length) {
                instance.priorities[i] = priorityValues[i];
            }
            instance.roundRobin[i] = (roundRobinMask & (1 << i)) != 0;
            if (i < outBytes.length) {
                instance.outChannels[i] = Math.max(0, Math.min(14, outBytes[i]));
            }
        }
        ListTag filterList = tag.getList("Filters", Tag.TAG_COMPOUND);
        for (int i = 0; i < 6 && i < filterList.size(); i++) {
            instance.filters[i] = ItemStack.parseOptional(registries, filterList.getCompound(i));
        }
        instance.upgrades = ItemStack.parseOptional(registries, tag.getCompound("Upgrades"));
        instance.linkMask = tag.getByte("Link") & 0x3F;
        instance.endpointMask = tag.getByte("Endpoint") & 0x3F;
        return instance;
    }
}
