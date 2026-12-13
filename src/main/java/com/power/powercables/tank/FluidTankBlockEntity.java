package com.power.powercables.tank;

import com.power.powercables.conduit.RedstoneControl;
import com.power.powercables.registry.ModBlockEntities;
import com.power.powercables.registry.ModDataComponents;
import com.power.powercables.storage.IoMode;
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
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.items.ItemStackHandler;

/** One block of a single-fluid multiblock tank. Works like the power bank: all touching tank blocks share one tank. */
public class FluidTankBlockEntity extends BlockEntity {
    public static final int SLOT_DRAIN = 0;
    public static final int SLOT_FILL = 1;
    private static final int UPDATE_ALL = 3;

    private final IoMode[] modes = new IoMode[6];
    private final TankFluidHandler[] handlers = new TankFluidHandler[7];
    @Nullable
    private TankNetwork network;
    /** Fluid owned by this block while it is not part of a loaded tank (item / saved data). */
    private FluidStack storedShare = FluidStack.EMPTY;

    /** Slot 0: container emptied into the tank (e.g. a water bucket). Slot 1: container filled from the tank. */
    private final ItemStackHandler items = new ItemStackHandler(2) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return isFluidContainer(stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            trackBuckets();
        }
    };

    public FluidTankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FLUID_TANK.get(), pos, state);
        Arrays.fill(modes, IoMode.BOTH);
    }

    public static boolean isFluidContainer(ItemStack stack) {
        return !stack.isEmpty() && stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM) != null;
    }

    public TankTier tier() {
        return getBlockState().getBlock() instanceof FluidTankBlock block ? block.tier() : TankTier.TIER_1;
    }

    public ItemStackHandler items() {
        return items;
    }

    // ----------------------------------------------------------- bucket slots

    private void trackBuckets() {
        if (level != null && !level.isClientSide
                && (!items.getStackInSlot(SLOT_DRAIN).isEmpty() || !items.getStackInSlot(SLOT_FILL).isEmpty())) {
            TankManager.trackBuckets(this);
        }
    }

    /** Called every server tick by TankManager while a slot holds an item. @return false when both slots are empty. */
    boolean bucketTick() {
        ItemStack drainStack = items.getStackInSlot(SLOT_DRAIN);
        ItemStack fillStack = items.getStackInSlot(SLOT_FILL);
        if (drainStack.isEmpty() && fillStack.isEmpty()) {
            return false;
        }
        if (network == null || level == null) {
            return true;
        }
        long time = level.getGameTime();
        if (!drainStack.isEmpty() && inputAllowed()) {
            ItemStack work = drainStack.copyWithCount(1);
            IFluidHandlerItem source = work.getCapability(Capabilities.FluidHandler.ITEM);
            if (source != null) {
                FluidStack offered = source.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.SIMULATE);
                int accepted = offered.isEmpty() ? 0 : network.fill(offered, true, time);
                if (accepted > 0) {
                    FluidStack taken = source.drain(accepted, IFluidHandler.FluidAction.EXECUTE);
                    if (!taken.isEmpty()) {
                        network.fill(taken, false, time);
                        items.setStackInSlot(SLOT_DRAIN, source.getContainer());
                    }
                }
            }
        }
        if (!fillStack.isEmpty() && outputAllowed()) {
            ItemStack work = fillStack.copyWithCount(1);
            IFluidHandlerItem target = work.getCapability(Capabilities.FluidHandler.ITEM);
            FluidStack available = network.drain(Integer.MAX_VALUE, true, time);
            if (target != null && !available.isEmpty()) {
                int wanted = target.fill(available, IFluidHandler.FluidAction.SIMULATE);
                if (wanted > 0) {
                    int given = target.fill(available.copyWithAmount(wanted), IFluidHandler.FluidAction.EXECUTE);
                    if (given > 0) {
                        network.drain(given, false, time);
                        items.setStackInSlot(SLOT_FILL, target.getContainer());
                    }
                }
            }
        }
        return true;
    }

    /** Drops the items of the bucket slots (called when the block is removed). */
    public void dropContents() {
        if (level == null) {
            return;
        }
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                        worldPosition.getZ() + 0.5, stack.copy());
                items.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    // ------------------------------------------------------------ network glue

    @Nullable
    TankNetwork network() { return network; }

    @Nullable
    public TankNetwork getNetwork() { return network; }

    void setNetwork(@Nullable TankNetwork network) { this.network = network; }

    void setStoredShare(FluidStack value) { this.storedShare = value == null ? FluidStack.EMPTY : value; }

    FluidStack takeStoredShare() {
        FluidStack value = storedShare;
        storedShare = FluidStack.EMPTY;
        return value;
    }

    FluidStack pendingShare() { return storedShare; }

    /** Fluid this block currently owns: its proportional part of the tank, or its own stored share. */
    FluidStack currentShare() {
        if (network == null) {
            return storedShare;
        }
        long share = network.shareOf(this);
        return share <= 0 || network.fluid().isEmpty() ? FluidStack.EMPTY
                : network.fluid().copyWithAmount((int) Math.min(Integer.MAX_VALUE, share));
    }

    public void joinNow() {
        TankNetwork.join(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            TankManager.queueJoin(this);
            trackBuckets();
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide && network != null) {
            network.detach(this);
        }
        super.setRemoved();
    }

    /** Called by TankManager after joining (kept for parity with the bank: fixes outline connections). */
    void refreshConnections() {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockState state = getBlockState();
        BlockState fixed = FluidTankBlock.withConnections(state, level, worldPosition);
        if (fixed != state) {
            level.setBlock(worldPosition, fixed, 2);
        }
    }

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

    public IoMode cycleMode(Direction side, boolean reverse) {
        IoMode next = reverse ? getMode(side).previous() : getMode(side).next();
        setMode(side, next);
        return next;
    }

    /** A face that touches another tank block (no I/O there). */
    public boolean isInternalFace(Direction side) {
        return level != null && level.getBlockState(worldPosition.relative(side)).getBlock() instanceof FluidTankBlock;
    }

    @Nullable
    public IFluidHandler getFluidHandler(@Nullable Direction side) {
        if (side != null && isInternalFace(side)) {
            return null;
        }
        int index = side == null ? 6 : side.ordinal();
        if (handlers[index] == null) {
            handlers[index] = new TankFluidHandler(this, side);
        }
        return handlers[index];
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

    public boolean inputAllowed() {
        return inputControl.allows(isPowered());
    }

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

    /** Fill of the whole tank in 1/1000 and its fluid (client side: drives the bar). */
    private int fill;
    private FluidStack displayFluid = FluidStack.EMPTY;

    public int fill() {
        return fill;
    }

    /** Fluid of the whole tank as last sent by the server (amount 1), for the bar and the GUI. */
    public FluidStack displayFluid() {
        return displayFluid;
    }

    void setDisplay(int value, FluidStack fluid) {
        if (level == null || level.isClientSide) {
            return;
        }
        FluidStack type = fluid.isEmpty() ? FluidStack.EMPTY : fluid.copyWithAmount(1);
        if (value == fill && FluidStack.matches(type, displayFluid)) {
            return;
        }
        fill = value;
        displayFluid = type;
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, 2);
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

    private void writeSettings(CompoundTag tag) {
        tag.putByteArray("Modes", modeBytes());
        tag.putByte("InControl", (byte) inputControl.ordinal());
        tag.putByte("OutControl", (byte) outputControl.ordinal());
        tag.putByte("BarFaces", (byte) barFaces);
        tag.putLong("InLimit", inputLimit);
        tag.putLong("OutLimit", outputLimit);
    }

    private void readSettings(CompoundTag tag) {
        if (tag.contains("Modes")) {
            readModes(tag.getByteArray("Modes"));
        }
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

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        FluidStack share = currentShare();
        if (!share.isEmpty()) {
            tag.put("Fluid", share.save(registries));
        }
        tag.put("Items", items.serializeNBT(registries));
        writeSettings(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Fluid")) {
            storedShare = FluidStack.parseOptional(registries, tag.getCompound("Fluid"));
        }
        readSettings(tag);
        if (tag.contains("Fill")) {
            fill = tag.getShort("Fill");
            displayFluid = tag.contains("Shown")
                    ? FluidStack.parseOptional(registries, tag.getCompound("Shown")) : FluidStack.EMPTY;
        }
        if (tag.contains("Items")) {
            items.deserializeNBT(registries, tag.getCompound("Items"));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        writeSettings(tag);
        tag.putShort("Fill", (short) fill);
        if (!displayFluid.isEmpty()) {
            tag.put("Shown", displayFluid.save(registries));
        }
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        FluidStack share = currentShare();
        if (!share.isEmpty()) {
            builder.set(ModDataComponents.STORED_FLUID.get(), SimpleFluidContent.copyOf(share));
        }
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        SimpleFluidContent value = input.get(ModDataComponents.STORED_FLUID.get());
        if (value != null) {
            storedShare = value.copy();
        }
    }
}
