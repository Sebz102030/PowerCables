package com.power.powercables.storage;

import com.power.powercables.conduit.RedstoneControl;
import com.power.powercables.registry.ModBlockEntities;
import com.power.powercables.registry.ModDataComponents;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.minecraft.world.item.ItemStack;

public class StorageBankBlockEntity extends BlockEntity {
    private final IoMode[] modes = new IoMode[6];
    private final BankEnergyHandler[] handlers = new BankEnergyHandler[7];
    @Nullable
    private BankNetwork network;
    /** Energy owned by this block while it is not part of a loaded network (item / saved data). */
    private long storedShare;

    public static final int SLOT_DISCHARGE = 0;
    public static final int SLOT_CHARGE = 1;

    /** Slot 0: item drained into the bank. Slot 1: item charged from the bank. Only items with an energy capability. */
    private final ItemStackHandler items = new ItemStackHandler(2) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return hasEnergy(stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            trackCharging();
        }
    };

    public static boolean hasEnergy(ItemStack stack) {
        return ItemEnergy.get(stack) != null;
    }

    public ItemStackHandler items() {
        return items;
    }

    private void trackCharging() {
        if (level != null && !level.isClientSide
                && (!items.getStackInSlot(SLOT_DISCHARGE).isEmpty() || !items.getStackInSlot(SLOT_CHARGE).isEmpty())) {
            BankManager.trackCharger(this);
        }
    }

    /** Called every server tick by BankManager while a slot holds an item. @return false when idle (both empty). */
    boolean chargeTick() {
        ItemStack drain = items.getStackInSlot(SLOT_DISCHARGE);
        ItemStack charge = items.getStackInSlot(SLOT_CHARGE);
        if (drain.isEmpty() && charge.isEmpty()) {
            return false;
        }
        if (network == null || level == null) {
            return true;
        }
        long time = level.getGameTime();
        boolean changed = false;
        IEnergyStorage source = ItemEnergy.get(drain);
        if (source != null && source.canExtract() && inputAllowed()) {
            int offered = source.extractEnergy(Integer.MAX_VALUE, true);
            long accepted = offered <= 0 ? 0 : network.receive(offered, true, time);
            if (accepted > 0) {
                int taken = source.extractEnergy((int) accepted, false);
                network.receive(taken, false, time);
                changed = taken > 0;
            }
        }
        IEnergyStorage target = ItemEnergy.get(charge);
        if (target != null && target.canReceive() && outputAllowed()) {
            int wanted = target.receiveEnergy(Integer.MAX_VALUE, true);
            long available = wanted <= 0 ? 0 : network.extract(wanted, true, time);
            if (available > 0) {
                int given = target.receiveEnergy((int) available, false);
                network.extract(given, false, time);
                changed |= given > 0;
            }
        }
        if (changed) {
            setChanged();
        }
        return true;
    }

    /** Drops the items of the charge slots (called when the block is removed). */
    public void dropContents() {
        if (level == null) {
            return;
        }
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (!stack.isEmpty()) {
                net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX() + 0.5,
                        worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, stack.copy());
                items.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    public StorageBankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STORAGE_BANK.get(), pos, state);
        Arrays.fill(modes, IoMode.BOTH);
    }

    public StorageTier tier() {
        return getBlockState().getBlock() instanceof StorageBankBlock block ? block.tier() : StorageTier.TIER_1;
    }

    // ------------------------------------------------------------ network glue

    @Nullable
    BankNetwork network() { return network; }
    void setNetwork(@Nullable BankNetwork network) { this.network = network; }
    void setStoredShare(long value) { this.storedShare = Math.max(0, value); }

    long takeStoredShare() {
        long value = storedShare;
        storedShare = 0;
        return value;
    }

    long pendingShare() { return storedShare; }

    /** Energy this block currently owns: its proportional part of the bank, or its own stored share. */
    long currentShare() {
        return network != null ? network.shareOf(this) : storedShare;
    }

    /** Called right after placement so the bank is correct immediately. */
    public void joinNow() {
        BankNetwork.join(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            BankManager.queueJoin(this);
            trackCharging();
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide && network != null) {
            network.detach(this);
        }
        super.setRemoved();
    }

    @Nullable
    public BankNetwork getNetwork() { return network; }

    // ---------------------------------------------------------------- side IO

    public IoMode getMode(Direction side) {
        return modes[side.ordinal()];
    }

    public void setMode(Direction side, IoMode mode) {
        if (modes[side.ordinal()] == mode) {
            return;
        }
        modes[side.ordinal()] = mode;
        setChanged();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, UPDATE_ALL);
            level.invalidateCapabilities(worldPosition);
            level.updateNeighborsAt(worldPosition, state.getBlock());
        }
    }

    private static final int UPDATE_ALL = 3;

    public IoMode cycleMode(Direction side, boolean reverse) {
        IoMode next = reverse ? getMode(side).previous() : getMode(side).next();
        setMode(side, next);
        return next;
    }

    /** Fixes the outline connections of blocks saved before they existed (called once after loading). */
    void refreshConnections() {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockState state = getBlockState();
        BlockState fixed = StorageBankBlock.withConnections(state, level, worldPosition);
        if (fixed != state) {
            level.setBlock(worldPosition, fixed, 2);
        }
    }

    // ------------------------------------------------------------ redstone / display

    private RedstoneControl inputControl = RedstoneControl.IGNORED;
    private RedstoneControl outputControl = RedstoneControl.IGNORED;
    /** Faces (bit = Direction ordinal) that show the level bar. Default: the 4 horizontal faces. */
    private int barFaces = DEFAULT_BAR_FACES;
    private static final int DEFAULT_BAR_FACES = 0b111100;
    /** Max input / output per tick set in the GUI (applies to the whole multiblock), Long.MAX_VALUE = tier max. */
    private long inputLimit = Long.MAX_VALUE;
    private long outputLimit = Long.MAX_VALUE;
    /** Cached redstone signal at this block (refreshed on neighbour change). */
    private Boolean powered;

    public RedstoneControl inputControl() { return inputControl; }
    public RedstoneControl outputControl() { return outputControl; }
    public boolean showBar(Direction face) { return (barFaces & (1 << face.ordinal())) != 0; }
    public long inputLimit() { return inputLimit; }
    public long outputLimit() { return outputLimit; }

    private boolean isPowered() {
        if (powered == null) {
            powered = level != null && level.hasNeighborSignal(worldPosition);
        }
        return powered;
    }

    void updatePowered() {
        powered = null;
    }

    /** Whether this block may take energy in now (its input redstone control). */
    public boolean inputAllowed() {
        return inputControl.allows(isPowered());
    }

    /** Whether this block may give energy out now (its output redstone control). */
    public boolean outputAllowed() {
        return outputControl.allows(isPowered());
    }

    public void cycleInputControl() {
        inputControl = inputControl.next();
        syncSettings();
    }

    public void cycleOutputControl() {
        outputControl = outputControl.next();
        syncSettings();
    }

    /** Shows / hides the charge bar on every block of this bank. */
    /**
     * Wrench on the bar strip: shows / hides the bar on this face of THIS block only. Neighbours above / below that
     * also show it on the same face join into one taller bar. @return the new state
     */
    public boolean toggleBar(Direction face) {
        boolean value = !showBar(face);
        setBarFace(face, value);
        return value;
    }

    void setBarFace(Direction face, boolean value) {
        int mask = value ? barFaces | (1 << face.ordinal()) : barFaces & ~(1 << face.ordinal());
        if (mask != barFaces) {
            barFaces = mask;
            syncSettings();
        }
    }

    /** GUI fields: sets the max input / output on every block of this multiblock (value is clamped to >= 0). */
    public void setLimits(long in, long out) {
        long inValue = Math.max(0, in);
        long outValue = Math.max(0, out);
        if (network != null) {
            network.forEachMember(be -> be.applyLimits(inValue, outValue));
            network.refreshLimits();
        } else {
            applyLimits(inValue, outValue);
        }
    }

    void applyLimits(long in, long out) {
        if (inputLimit != in || outputLimit != out) {
            inputLimit = in;
            outputLimit = out;
            setChanged();
        }
    }

    private void syncSettings() {
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 2);
        }
    }

    private void writeSettings(CompoundTag tag) {
        tag.putByte("InControl", (byte) inputControl.ordinal());
        tag.putByte("OutControl", (byte) outputControl.ordinal());
        tag.putByte("BarFaces", (byte) barFaces);
        tag.putLong("InLimit", inputLimit);
        tag.putLong("OutLimit", outputLimit);
    }

    private void readSettings(CompoundTag tag) {
        if (tag.contains("InControl")) {
            inputControl = RedstoneControl.byOrdinal(tag.getByte("InControl"));
            outputControl = RedstoneControl.byOrdinal(tag.getByte("OutControl"));
            if (tag.contains("BarFaces")) {
                barFaces = tag.getByte("BarFaces") & 0x3F;
            } else if (tag.contains("ShowBar")) {
                barFaces = tag.getBoolean("ShowBar") ? DEFAULT_BAR_FACES : 0;
            }
            if (tag.contains("InLimit")) {
                inputLimit = tag.getLong("InLimit");
                outputLimit = tag.getLong("OutLimit");
            }
        }
    }

    /** Fill of the whole bank in 1/1000 (client side: drives the charge bar). */
    private int fill;

    public int fill() {
        return fill;
    }

    /** Server: stores the bank fill and sends it to clients when it changed. */
    void setFill(int value) {
        if (value == fill || level == null || level.isClientSide) {
            return;
        }
        fill = value;
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, 2);
    }

    /** Updates the visual fill level (blockstate) of this block. */
    void setCharge(int charge) {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockState state = getBlockState();
        if (state.hasProperty(StorageBankBlock.CHARGE) && state.getValue(StorageBankBlock.CHARGE) != charge) {
            level.setBlock(worldPosition, state.setValue(StorageBankBlock.CHARGE, charge), 2);
        }
    }

    // -------------------------------------------------------------- capability

    /** A face that touches another bank block (no I/O there: the blocks share one bank). */
    public boolean isInternalFace(Direction side) {
        return level != null && level.getBlockState(worldPosition.relative(side)).getBlock() instanceof StorageBankBlock;
    }

    @Nullable
    public IEnergyStorage getEnergyStorage(@Nullable Direction side) {
        if (side != null && isInternalFace(side)) {
            return null; // internal face of a bank
        }
        int index = side == null ? 6 : side.ordinal();
        if (handlers[index] == null) {
            handlers[index] = new BankEnergyHandler(this, side);
        }
        return handlers[index];
    }

    // -------------------------------------------------------------------- data

    private byte[] modeBytes() {
        byte[] bytes = new byte[6];
        for (int i = 0; i < 6; i++) {
            bytes[i] = (byte) modes[i].ordinal();
        }
        return bytes;
    }

    private void readModes(byte[] bytes) {
        for (int i = 0; i < 6 && i < bytes.length; i++) {
            modes[i] = IoMode.byOrdinal(bytes[i]);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("Energy", currentShare());
        tag.putByteArray("Modes", modeBytes());
        tag.put("Items", items.serializeNBT(registries));
        writeSettings(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Energy")) {
            storedShare = Math.max(0, tag.getLong("Energy"));
        }
        if (tag.contains("Modes")) {
            readModes(tag.getByteArray("Modes"));
        }
        readSettings(tag);
        if (tag.contains("Fill")) {
            fill = tag.getShort("Fill");
        }
        if (tag.contains("Items")) {
            items.deserializeNBT(registries, tag.getCompound("Items"));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putByteArray("Modes", modeBytes());
        tag.putShort("Fill", (short) fill);
        writeSettings(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        long share = currentShare();
        if (share > 0) {
            builder.set(ModDataComponents.STORED_ENERGY.get(), share);
        }
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        Long value = input.get(ModDataComponents.STORED_ENERGY.get());
        if (value != null) {
            storedShare = Math.max(0, value);
        }
    }
}
