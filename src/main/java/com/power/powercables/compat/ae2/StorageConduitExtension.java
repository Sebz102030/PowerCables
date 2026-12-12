package com.power.powercables.compat.ae2;

import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.IBundleExtension;
import com.power.powercables.conduit.IBundleExtensionFactory;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Storage Conduit: a thin conduit that links bundles into a "storage line". It can be placed on its own (it creates
 * a bundle) and connects to neighbouring storage conduits and to the Storage Connect Interface of its own bundle.
 * A Storage Connect Interface at the end of the line exposes the inventory it faces to the AE2 network of any
 * ME cable on the same line.
 */
public final class StorageConduitExtension implements IBundleExtension {
    static final class Factory implements IBundleExtensionFactory {
        @Override
        public ResourceLocation id() {
            return Ae2Ids.STORAGE_CONDUIT;
        }

        @Override
        public IBundleExtension create() {
            return new StorageConduitExtension();
        }

        @Override
        public boolean canCreateNewBundle() {
            return true;
        }
    }

    /** Core position (1/16 block): off the conduit diagonal, in the upper south-west corner. */
    private static final double LO_X = 1, HI_X = 4, LO_Y = 12, HI_Y = 15, LO_Z = 12, HI_Z = 15;
    private static final int MAX_LINE = 4096;

    @Nullable
    private ConduitBundleBlockEntity host;
    /** Bit per direction: an arm is drawn towards that side. Computed on the server, synced in the bundle data. */
    private int connectionMask;

    @Override
    public ResourceLocation id() {
        return Ae2Ids.STORAGE_CONDUIT;
    }

    @Override
    public ResourceLocation texture() {
        return Ae2Ids.texture(id());
    }

    @Nullable
    private StorageLineItemHandler itemHandler;

    @Override
    public void onAttached(ConduitBundleBlockEntity host) {
        this.host = host;
    }

    StorageLineItemHandler itemHandler(ConduitBundleBlockEntity bundle) {
        if (itemHandler == null) {
            itemHandler = new StorageLineItemHandler(bundle);
        }
        return itemHandler;
    }

    // ------------------------------------------------------------- connections

    static boolean hasStorageConduit(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle
                && bundle.getExtension(Ae2Ids.STORAGE_CONDUIT) != null;
    }

    private void updateConnectionMask() {
        if (host == null || host.getLevel() == null || host.getLevel().isClientSide) {
            return;
        }
        Level level = host.getLevel();
        int mask = 0;
        IBundleExtension iface = host.getExtension(Ae2Ids.STORAGE_INTERFACE);
        for (Direction dir : Direction.values()) {
            boolean towardsInterface = iface instanceof StorageInterfaceExtension i && i.side() == dir;
            if (towardsInterface || hasStorageConduit(level, host.getBlockPos().relative(dir))) {
                mask |= 1 << dir.ordinal();
            }
        }
        if (mask != connectionMask) {
            connectionMask = mask;
            host.extensionChanged();
        }
    }

    @Override
    public void onServerLoad() {
        updateConnectionMask();
    }

    @Override
    public void onNeighborChanged() {
        updateConnectionMask();
    }

    @Override
    public void onExtensionsChanged() {
        updateConnectionMask();
    }

    /** All loaded bundles connected to start through storage conduits (start included when it has one). */
    static List<ConduitBundleBlockEntity> line(Level level, BlockPos start) {
        List<ConduitBundleBlockEntity> result = new ArrayList<>();
        if (!hasStorageConduit(level, start)) {
            return result;
        }
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start.immutable());
        seen.add(start.immutable());
        while (!queue.isEmpty() && result.size() < MAX_LINE) {
            BlockPos pos = queue.poll();
            if (!(level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle)) {
                continue;
            }
            result.add(bundle);
            for (Direction dir : Direction.values()) {
                BlockPos next = pos.relative(dir);
                if (!seen.contains(next) && hasStorageConduit(level, next)) {
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        return result;
    }

    // ------------------------------------------------------------- shape / data

    @Override
    public List<VoxelShape> shapes() {
        List<VoxelShape> shapes = new ArrayList<>();
        shapes.add(Block.box(LO_X, LO_Y, LO_Z, HI_X, HI_Y, HI_Z));
        for (Direction dir : Direction.values()) {
            if ((connectionMask & (1 << dir.ordinal())) == 0) {
                continue;
            }
            shapes.add(switch (dir) {
                case DOWN -> Block.box(LO_X, 0, LO_Z, HI_X, LO_Y, HI_Z);
                case UP -> Block.box(LO_X, HI_Y, LO_Z, HI_X, 16, HI_Z);
                case NORTH -> Block.box(LO_X, LO_Y, 0, HI_X, HI_Y, LO_Z);
                case SOUTH -> Block.box(LO_X, LO_Y, HI_Z, HI_X, HI_Y, 16);
                case WEST -> Block.box(0, LO_Y, LO_Z, LO_X, HI_Y, HI_Z);
                case EAST -> Block.box(HI_X, LO_Y, LO_Z, 16, HI_Y, HI_Z);
            });
        }
        return shapes;
    }

    @Override
    public void collectDrops(List<ItemStack> drops) {
        drops.add(new ItemStack(Ae2Items.STORAGE_CONDUIT.get()));
    }

    @Override
    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putByte("Mask", (byte) connectionMask);
    }

    @Override
    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        connectionMask = tag.getByte("Mask") & 0x3F;
    }
}
