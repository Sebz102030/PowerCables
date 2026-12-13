package com.power.powercables.conduit;

import com.power.powercables.conduit.network.ConduitNetworkManager;
import com.power.powercables.registry.ModBlockEntities;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Multipart host: holds at most one conduit per {@link ConduitKind} plus optional extensions.
 * It does NOT implement any third-party interface; optional modules attach via {@link IBundleExtension}.
 */
public class ConduitBundleBlockEntity extends BlockEntity {
    /** Core size and start offset (in 1/16 blocks) per slot. Cores lie on the block diagonal so that
     *  arms of different conduits never overlap. */
    private static final double CORE = 3.0;
    private static final double[] SLOT_START = {1.0, 4.5, 8.0, 11.5};

    private final EnumMap<ConduitKind, ConduitInstance> conduits = new EnumMap<>(ConduitKind.class);
    private final Map<ResourceLocation, IBundleExtension> extensions = new LinkedHashMap<>();
    /** Extension data whose factory is not registered (e.g. AE2 removed). Kept untouched so it comes back with the module. */
    private final Map<String, CompoundTag> unknownExtensions = new LinkedHashMap<>();

    @Nullable
    private List<ConduitPart> parts;
    @Nullable
    private VoxelShape shape;
    /** Set when a creative player breaks the last part: only items that always drop (filters, upgrades) drop. */
    private boolean creativeBreak;

    public ConduitBundleBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONDUIT_BUNDLE.get(), pos, state);
    }

    // ------------------------------------------------------------- accessors

    public Collection<ConduitInstance> getConduits() {
        return conduits.values();
    }

    @Nullable
    public ConduitInstance getConduit(ConduitKind kind) {
        return conduits.get(kind);
    }

    public boolean hasLink(ConduitKind kind, Direction side) {
        ConduitInstance c = conduits.get(kind);
        return c != null && c.hasLink(side);
    }

    public Collection<IBundleExtension> getExtensions() {
        return new ArrayList<>(extensions.values());
    }

    public boolean canAdd(ConduitType type) {
        return !conduits.containsKey(type.kind());
    }

    public boolean isBundleEmpty() {
        if (!conduits.isEmpty()) {
            return false;
        }
        for (IBundleExtension ext : extensions.values()) {
            if (!ext.isEmpty()) {
                return false;
            }
        }
        return unknownExtensions.isEmpty();
    }

    void setCreativeBreak(boolean value) {
        creativeBreak = value;
    }

    /** Number of separately removable parts (conduits + extensions). */
    public int partCount() {
        return conduits.size() + extensions.size();
    }

    /** Filters and speed upgrades are always returned, even to creative players. */
    public static boolean alwaysDrops(ItemStack stack) {
        return stack.getItem() instanceof com.power.powercables.filter.FilterItem
                || stack.is(com.power.powercables.registry.ModItems.SPEED_UPGRADE.get());
    }

    /**
     * Removes one part (a conduit or an extension) for a player: the wrench (toInventory = true) or breaking.
     * The part item itself is only given in survival; filters and upgrades are always dropped.
     * Removes the whole block when nothing is left.
     */
    public void dismantlePart(ConduitPart part, net.minecraft.world.entity.player.Player player, boolean toInventory) {
        if (level == null || level.isClientSide) {
            return;
        }
        boolean creative = player.getAbilities().instabuild;
        List<ItemStack> drops = new ArrayList<>();
        if (part.extensionId() != null) {
            drops.addAll(removeExtension(part.extensionId()));
        } else if (part.kind() != null) {
            // removeConduit() already pops the filters / upgrades of the conduit into the world
            drops.add(removeConduit(part.kind()));
        }
        for (ItemStack drop : drops) {
            if (drop.isEmpty() || (creative && !alwaysDrops(drop))) {
                continue;
            }
            if (toInventory) {
                if (!player.addItem(drop)) {
                    player.drop(drop, false);
                }
            } else {
                Block.popResource(level, worldPosition, drop);
            }
        }
        level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.METAL_BREAK,
                net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.0F);
    }

    // ------------------------------------------------------------- lifecycle

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel) {
            ConduitNetworkManager.register(this);
            for (IBundleExtension extension : getExtensions()) {
                extension.onServerLoad();
            }
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel) {
            for (IBundleExtension extension : getExtensions()) {
                extension.onServerUnload();
            }
            ConduitNetworkManager.unregister(this);
        }
        super.setRemoved();
    }

    // ---------------------------------------------------------- modification

    public boolean addConduit(ConduitType type) {
        return addConduit(type, null);
    }

    public boolean addConduit(ConduitType type, @Nullable List<Integer> savedModes) {
        if (!canAdd(type)) {
            return false;
        }
        ConduitInstance instance = new ConduitInstance(type);
        instance.applyModes(savedModes);
        conduits.put(type.kind(), instance);
        invalidateShape();
        updateConnections();
        ConduitNetworkManager.markDirty(this, type.kind());
        syncAndNotify();
        return true;
    }

    /** Removes a conduit and returns its item. Removes the whole block when the bundle becomes empty. */
    public ItemStack removeConduit(ConduitKind kind) {
        ConduitInstance removed = conduits.remove(kind);
        if (removed == null) {
            return ItemStack.EMPTY;
        }
        invalidateShape();
        ConduitNetworkManager.markDirty(this, kind);
        ItemStack stack = removed.toStack();
        if (level != null && !level.isClientSide) {
            List<ItemStack> extras = new ArrayList<>();
            removed.collectExtras(extras);
            for (ItemStack extra : extras) {
                Block.popResource(level, worldPosition, extra);
            }
            if (kind == ConduitKind.REDSTONE) {
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            }
        }
        if (isBundleEmpty() && level != null) {
            level.removeBlock(worldPosition, false);
        } else {
            syncAndNotify();
        }
        return stack;
    }

    /** Wrench: cycles the mode of one side of one conduit. */
    @Nullable
    public SideMode cycleSideMode(ConduitKind kind, Direction side) {
        ConduitInstance c = conduits.get(kind);
        if (c == null || level == null) {
            return null;
        }
        SideMode current = c.mode(side);
        boolean conduitNeighbour = level.getBlockEntity(worldPosition.relative(side)) instanceof ConduitBundleBlockEntity other
                && other.getConduit(kind) != null;
        SideMode next;
        if (conduitNeighbour) {
            next = current == SideMode.DISCONNECTED ? kind.defaultMode() : SideMode.DISCONNECTED;
        } else {
            next = kind.nextEndpointMode(current);
        }
        c.setMode(side, next);
        invalidateShape();
        updateConnections();
        ConduitNetworkManager.markDirty(this, kind);
        syncAndNotify();
        return next;
    }

    // ----------------------------------------------------- GUI configuration

    public static final int ACTION_CYCLE_MODE = 0;
    public static final int ACTION_SET_CHANNEL = 1;
    public static final int ACTION_SET_PRIORITY = 2;
    public static final int ACTION_TOGGLE_ROUND_ROBIN = 3;
    public static final int ACTION_CYCLE_REDSTONE_CONTROL = 4;
    public static final int ACTION_SET_OUT_CHANNEL = 5;

    /** Server side: applies one change coming from the config GUI. */
    public void applyConfig(ConduitKind kind, Direction side, int action, int value) {
        ConduitInstance c = conduits.get(kind);
        if (c == null) {
            return;
        }
        switch (action) {
            case ACTION_CYCLE_MODE -> {
                cycleSideMode(kind, side);
                return;
            }
            case ACTION_SET_CHANNEL -> c.setChannel(side, value);
            case ACTION_SET_OUT_CHANNEL -> c.setOutChannel(side, value);
            case ACTION_SET_PRIORITY -> c.setPriority(side, value);
            case ACTION_TOGGLE_ROUND_ROBIN -> c.setRoundRobin(side, !c.roundRobin(side));
            case ACTION_CYCLE_REDSTONE_CONTROL -> c.setControl(side, c.control(side).next());
            default -> {
                return;
            }
        }
        configChanged(kind);
    }

    /** Called after any config change (also from the filter/upgrade slots of the config GUI). */
    public void configChanged(ConduitKind kind) {
        if (level == null || level.isClientSide) {
            return;
        }
        ConduitNetworkManager.markDirty(this, kind);
        syncAndNotify();
    }

    // -------------------------------------------------------------- redstone

    /** Signal emitted towards the given side of the bundle (0 if that side is not a redstone output). */
    public int getRedstoneOutput(Direction side) {
        ConduitInstance c = conduits.get(ConduitKind.REDSTONE);
        if (c == null || !c.mode(side).canInsert() || !c.hasEndpoint(side)) {
            return 0;
        }
        return c.output(side);
    }

    /** Sets the emitted strength and notifies the neighbour when it changed. */
    public void setRedstoneOutput(Direction side, int value) {
        ConduitInstance c = conduits.get(ConduitKind.REDSTONE);
        if (c == null || c.output(side) == value) {
            return;
        }
        c.setOutput(side, value);
        if (level != null && !level.isClientSide) {
            BlockPos neighbour = worldPosition.relative(side);
            if (level.isLoaded(neighbour)) {
                Block block = getBlockState().getBlock();
                level.neighborChanged(neighbour, block, worldPosition);
                level.updateNeighborsAtExceptFromFacing(neighbour, block, side.getOpposite());
            }
        }
    }

    @Nullable
    public IBundleExtension getExtension(ResourceLocation id) {
        return extensions.get(id);
    }

    public boolean canAttach(IBundleExtensionFactory factory, @Nullable Direction side) {
        return !extensions.containsKey(factory.id()) && factory.canAttach(this, side);
    }

    public void attachExtension(IBundleExtension extension) {
        extension.onAttached(this);
        extensions.put(extension.id(), extension);
        invalidateShape();
        if (level != null && !level.isClientSide) {
            level.invalidateCapabilities(worldPosition);
            extension.onServerLoad();
        }
        syncAndNotify();
        notifyExtensionsChanged();
    }

    /** Removes an extension and returns what it drops. Removes the whole block when the bundle becomes empty. */
    public List<ItemStack> removeExtension(ResourceLocation id) {
        IBundleExtension extension = extensions.remove(id);
        List<ItemStack> drops = new ArrayList<>();
        if (extension == null) {
            return drops;
        }
        extension.collectDrops(drops);
        extension.onServerUnload();
        extension.onRemoved();
        invalidateShape();
        if (level != null && !level.isClientSide) {
            level.invalidateCapabilities(worldPosition);
        }
        if (isBundleEmpty() && level != null) {
            level.removeBlock(worldPosition, false);
        } else {
            syncAndNotify();
            notifyExtensionsChanged();
        }
        return drops;
    }

    public void notifyExtensionsChanged() {
        for (IBundleExtension extension : getExtensions()) {
            extension.onExtensionsChanged();
        }
    }

    /** An extension changed its shape or saved data: resync the client without notifying neighbours. */
    public void extensionChanged() {
        invalidateShape();
        setChanged();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    /** Re-evaluates the networks of every conduit kind in this bundle (e.g. after a tunnel pairing changed). */
    public void markAllKindsDirty() {
        for (ConduitKind kind : conduits.keySet()) {
            ConduitNetworkManager.markDirty(this, kind);
        }
    }

    public List<ItemStack> collectDrops() {
        List<ItemStack> drops = new ArrayList<>();
        for (ConduitInstance c : conduits.values()) {
            drops.add(c.toStack());
            c.collectExtras(drops);
        }
        for (IBundleExtension ext : extensions.values()) {
            ext.collectDrops(drops);
        }
        if (creativeBreak) {
            drops.removeIf(stack -> !alwaysDrops(stack));
        }
        return drops;
    }

    /** Called by the block when it is removed. */
    void onBlockRemoved() {
        for (IBundleExtension ext : extensions.values()) {
            ext.onRemoved();
        }
    }

    void onNeighborChanged() {
        updateConnections();
        for (IBundleExtension ext : extensions.values()) {
            ext.onNeighborChanged();
        }
    }

    private void syncAndNotify() {
        setChanged();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
            level.updateNeighborsAt(worldPosition, state.getBlock());
        }
    }

    // ----------------------------------------------------------- connections

    /** Recomputes which sides of each conduit are connected. Server side only. */
    public void updateConnections() {
        if (level == null || level.isClientSide) {
            return;
        }
        boolean changed = false;
        for (ConduitInstance c : conduits.values()) {
            int link = 0;
            int endpoint = 0;
            for (Direction dir : Direction.values()) {
                int bit = 1 << dir.ordinal();
                BlockPos neighbourPos = worldPosition.relative(dir);
                if (!level.isLoaded(neighbourPos)) {
                    // keep the previous state for unloaded neighbours
                    link |= c.linkMask() & bit;
                    endpoint |= c.endpointMask() & bit;
                    continue;
                }
                if (c.mode(dir) == SideMode.DISCONNECTED) {
                    continue;
                }
                if (level.getBlockEntity(neighbourPos) instanceof ConduitBundleBlockEntity other) {
                    ConduitInstance otherConduit = other.getConduit(c.kind());
                    if (otherConduit != null && otherConduit.mode(dir.getOpposite()) != SideMode.DISCONNECTED) {
                        link |= bit;
                    }
                    continue;
                }
                if (com.power.powercables.conduit.network.ConduitLinks.isLinkFace(level, worldPosition, dir)) {
                    link |= bit; // a quantum tunnel part faces this side: arm out to it
                    continue;
                }
                if (c.kind().canConnect(level, neighbourPos, dir.getOpposite(), c.mode(dir))) {
                    endpoint |= bit;
                }
            }
            if (c.setMasks(link, endpoint)) {
                changed = true;
                ConduitNetworkManager.markDirty(this, c.kind());
            }
        }
        long drops = dropSignature();
        if (drops != lastDropSignature) {
            lastDropSignature = drops;
            changed = true;
        }
        if (changed) {
            invalidateShape();
            syncAndNotify();
        }
    }

    // ---------------------------------------------------------------- shapes

    private void invalidateShape() {
        parts = null;
        shape = null;
    }

    private static VoxelShape arm(Direction dir, double s, double e, double inset) {
        double i = inset;
        return switch (dir) {
            case DOWN -> Block.box(s, i, s, e, s, e);
            case UP -> Block.box(s, e, s, e, 16 - i, e);
            case NORTH -> Block.box(s, s, i, e, e, s);
            case SOUTH -> Block.box(s, s, e, e, e, 16 - i);
            case WEST -> Block.box(i, s, s, s, e, e);
            case EAST -> Block.box(e, s, s, 16 - i, e, e);
        };
    }

    private static VoxelShape arm(Direction dir, double s, double e) {
        return switch (dir) {
            case DOWN -> Block.box(s, 0, s, e, s, e);
            case UP -> Block.box(s, e, s, e, 16, e);
            case NORTH -> Block.box(s, s, 0, e, e, s);
            case SOUTH -> Block.box(s, s, e, e, e, 16);
            case WEST -> Block.box(0, s, s, s, e, e);
            case EAST -> Block.box(e, s, s, 16, e, e);
        };
    }

    /** Connector plate where an arm meets a block: slightly wider than the arm, CONNECTOR_DEPTH deep. */
    public static final double CONNECTOR_DEPTH = 2.0;
    private static final double CONNECTOR_GROW = 0.5;

    private static VoxelShape connector(Direction dir, double s, double e) {
        double a = Math.max(0, s - CONNECTOR_GROW);
        double b = Math.min(16, e + CONNECTOR_GROW);
        double d = CONNECTOR_DEPTH;
        return switch (dir) {
            case DOWN -> Block.box(a, 0, a, b, d, b);
            case UP -> Block.box(a, 16 - d, a, b, 16, b);
            case NORTH -> Block.box(a, a, 0, b, b, d);
            case SOUTH -> Block.box(a, a, 16 - d, b, b, 16);
            case WEST -> Block.box(0, a, a, d, b, b);
            case EAST -> Block.box(16 - d, a, a, 16, b, b);
        };
    }

    /**
     * For a horizontal side whose neighbour has a low shape that does not reach the arm: the height (1/16 block)
     * of the top of that shape under the arm, where the connector should go. -1 = normal connector.
     */
    private double dropTarget(Direction dir, double s, double e) {
        if (level == null || !dir.getAxis().isHorizontal()) {
            return -1;
        }
        BlockPos pos = worldPosition.relative(dir);
        if (!level.isLoaded(pos)) {
            return -1;
        }
        VoxelShape neighbour = level.getBlockState(pos).getShape(level, pos);
        if (neighbour.isEmpty()) {
            return -1;
        }
        // across the face: x for north/south, z for east/west (0..1)
        double centre = (s + e) / 32.0;
        double armBottom = s / 16.0;
        double best = -1;
        for (AABB box : neighbour.toAabbs()) {
            double min = dir.getAxis() == Direction.Axis.Z ? box.minX : box.minZ;
            double max = dir.getAxis() == Direction.Axis.Z ? box.maxX : box.maxZ;
            if (centre < min || centre > max) {
                continue;
            }
            if (box.maxY > armBottom) {
                return -1; // the block reaches the arm: plug in normally
            }
            best = Math.max(best, box.maxY);
        }
        if (best < 0) {
            return -1;
        }
        double target = best * 16.0;
        double plate = (e + CONNECTOR_GROW) - Math.max(0, s - CONNECTOR_GROW);
        // not worth it when the plate would almost be at its normal place
        return s - target < 1.0 ? -1 : Math.min(target, 16.0 - plate);
    }

    /** How far (1/16 block) the AE2 end piece stays away from the face. */
    public static final double AE2_INSET = 0.25;

    private static VoxelShape ae2Connector(Direction dir, double s, double e) {
        double a = Math.max(0, s - CONNECTOR_GROW);
        double b = Math.min(16, e + CONNECTOR_GROW);
        double i = AE2_INSET;
        double d = CONNECTOR_DEPTH + AE2_INSET;
        return switch (dir) {
            case DOWN -> Block.box(a, i, a, b, d, b);
            case UP -> Block.box(a, 16 - d, a, b, 16 - i, b);
            case NORTH -> Block.box(a, a, i, b, b, d);
            case SOUTH -> Block.box(a, a, 16 - d, b, b, 16 - i);
            case WEST -> Block.box(i, a, a, d, b, b);
            case EAST -> Block.box(16 - d, a, a, 16 - i, b, b);
        };
    }

    /** Vertical piece at the face, from the arm down to the target height. */
    private static VoxelShape dropColumn(Direction dir, double s, double e, double target) {
        double w = e - s;
        return switch (dir) {
            case NORTH -> Block.box(s, target, 0, e, e, w);
            case SOUTH -> Block.box(s, target, 16 - w, e, e, 16);
            case WEST -> Block.box(0, target, s, w, e, e);
            case EAST -> Block.box(16 - w, target, s, 16, e, e);
            default -> Block.box(s, s, s, e, e, e);
        };
    }

    /** Connector plate on a horizontal face whose bottom is at the given height. */
    private static VoxelShape connectorAt(Direction dir, double s, double e, double bottom) {
        double a = Math.max(0, s - CONNECTOR_GROW);
        double b = Math.min(16, e + CONNECTOR_GROW);
        double top = bottom + (b - a);
        double d = CONNECTOR_DEPTH;
        return switch (dir) {
            case NORTH -> Block.box(a, bottom, 0, b, top, d);
            case SOUTH -> Block.box(a, bottom, 16 - d, b, top, 16);
            case WEST -> Block.box(0, bottom, a, d, top, b);
            case EAST -> Block.box(16 - d, bottom, a, 16, top, b);
            default -> connector(dir, s, e);
        };
    }

    /** Changes whenever a low neighbour shape changes (so the server re-sends the bundle). */
    private long dropSignature() {
        long sig = 0;
        if (level != null) {
            for (Direction dir : Direction.values()) {
                if (com.power.powercables.conduit.network.ConduitLinks.isAe2Host(level, worldPosition.relative(dir))) {
                    sig += 1L << (40 + dir.ordinal());
                }
            }
        }
        for (ConduitInstance c : conduits.values()) {
            double s = SLOT_START[Math.min(c.kind().slot(), SLOT_START.length - 1)];
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (c.hasEndpoint(dir)) {
                    sig = sig * 31 + (long) (dropTarget(dir, s, s + CORE) * 16) + dir.ordinal() * 7L + c.kind().ordinal();
                }
            }
        }
        return sig;
    }

    private long lastDropSignature;

    /** Start (in 1/16 block) of the core of a kind; the core is CORE_SIZE wide on every axis. */
    public static double slotStart(ConduitKind kind) {
        return SLOT_START[Math.min(kind.slot(), SLOT_START.length - 1)];
    }

    public static final double CORE_SIZE = CORE;

    private void ensureShape() {
        if (parts != null && shape != null) {
            return;
        }
        List<ConduitPart> list = new ArrayList<>();
        for (ConduitInstance c : conduits.values()) {
            double s = SLOT_START[Math.min(c.kind().slot(), SLOT_START.length - 1)];
            double e = s + CORE;
            list.add(ConduitPart.of(c.kind(), null, null, Block.box(s, s, s, e, e, e)));
            for (Direction dir : Direction.values()) {
                boolean ae2Side = c.isConnected(dir) && level != null
                        && !(level.getBlockEntity(worldPosition.relative(dir)) instanceof ConduitBundleBlockEntity)
                        && com.power.powercables.conduit.network.ConduitLinks.isAe2Host(level, worldPosition.relative(dir));
                if (c.isConnected(dir)) {
                    // next to an AE2 cable bus the arm stops AE2_INSET short of the face (the AE2 part sits right behind it)
                    VoxelShape armShape = ae2Side ? arm(dir, s, e, AE2_INSET) : arm(dir, s, e);
                    list.add(ConduitPart.of(c.kind(), dir, null, armShape));
                }
                if (ae2Side) {
                    // AE2 cable bus: own end piece, set back AE2_INSET from the face so it never flickers with AE2 parts
                    list.add(ConduitPart.ae2End(c.kind(), dir, ae2Connector(dir, s, e)));
                    continue;
                }
                if (c.hasEndpoint(dir)) {
                    double target = dropTarget(dir, s, e);
                    if (target < 0) {
                        list.add(ConduitPart.connector(c.kind(), dir, connector(dir, s, e)));
                    } else {
                        // low block (slab, pressure plate, carpet...): go down along the face and plug in at its top
                        list.add(ConduitPart.drop(c.kind(), dir, dropColumn(dir, s, e, target)));
                        double a = Math.max(0, s - CONNECTOR_GROW);
                        list.add(ConduitPart.connector(c.kind(), dir, connectorAt(dir, s, e, target), target - a));
                    }
                }
            }
        }
        for (IBundleExtension ext : extensions.values()) {
            for (VoxelShape extShape : ext.shapes()) {
                list.add(ConduitPart.of(null, null, ext.id(), extShape));
            }
        }
        VoxelShape all = Shapes.empty();
        for (ConduitPart part : list) {
            all = Shapes.or(all, part.shape());
        }
        if (list.isEmpty()) {
            all = Block.box(5, 5, 5, 11, 11, 11);
        }
        parts = list;
        shape = all.optimize();
    }

    public VoxelShape getShape() {
        ensureShape();
        return shape;
    }

    public List<ConduitPart> getParts() {
        ensureShape();
        return parts;
    }

    /** The part under a hit result (world coordinates). */
    @Nullable
    public ConduitPart findPart(net.minecraft.world.phys.BlockHitResult hit) {
        return findPart(hit.getLocation().subtract(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()));
    }

    /** Finds the part closest to a point given in block-local coordinates (0..1). */
    @Nullable
    public ConduitPart findPart(Vec3 local) {
        ConduitPart best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ConduitPart part : getParts()) {
            for (AABB box : part.boxes()) {
                double dx = Math.max(Math.max(box.minX - local.x, 0), local.x - box.maxX);
                double dy = Math.max(Math.max(box.minY - local.y, 0), local.y - box.maxY);
                double dz = Math.max(Math.max(box.minZ - local.z, 0), local.z - box.maxZ);
                double distance = dx * dx + dy * dy + dz * dz;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = part;
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ data

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (ConduitInstance c : conduits.values()) {
            list.add(c.save(registries));
        }
        tag.put("Conduits", list);

        CompoundTag ext = new CompoundTag();
        for (IBundleExtension extension : extensions.values()) {
            CompoundTag data = new CompoundTag();
            extension.save(data, registries);
            ext.put(extension.id().toString(), data);
        }
        for (Map.Entry<String, CompoundTag> entry : unknownExtensions.entrySet()) {
            ext.put(entry.getKey(), entry.getValue().copy());
        }
        if (!ext.isEmpty()) {
            tag.put("Extensions", ext);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        conduits.clear();
        ListTag list = tag.getList("Conduits", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ConduitInstance instance = ConduitInstance.load(list.getCompound(i), registries);
            if (instance != null) {
                conduits.put(instance.kind(), instance);
            }
        }

        extensions.clear();
        unknownExtensions.clear();
        CompoundTag ext = tag.getCompound("Extensions");
        for (String key : ext.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            IBundleExtensionFactory factory = id == null ? null : BundleExtensions.get(id);
            if (factory == null) {
                // Module not present (e.g. AE2 removed): skip and keep the raw data, never crash.
                unknownExtensions.put(key, ext.getCompound(key).copy());
                continue;
            }
            try {
                IBundleExtension extension = factory.create();
                extension.onAttached(this);
                extension.load(ext.getCompound(key), registries);
                extensions.put(id, extension);
            } catch (RuntimeException e) {
                unknownExtensions.put(key, ext.getCompound(key).copy());
            }
        }
        invalidateShape();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
