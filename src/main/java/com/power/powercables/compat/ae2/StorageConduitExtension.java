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
    /** Bit per direction: an AE2 Storage Bus faces this side (the arm ends in a "storage bus end" plate). */
    private int busMask;

    static final ResourceLocation BUS_END_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            com.power.powercables.PowerCables.MOD_ID, "textures/conduit/storage_bus_end.png");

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
        int bus = 0;
        IBundleExtension iface = host.getExtension(Ae2Ids.STORAGE_INTERFACE);
        for (Direction dir : Direction.values()) {
            boolean towardsInterface = iface instanceof StorageInterfaceExtension i && i.side() == dir;
            BlockPos next = host.getBlockPos().relative(dir);
            if (towardsInterface || hasStorageConduit(level, next)) {
                mask |= 1 << dir.ordinal();
            } else if (level.isLoaded(next) && level.getBlockEntity(next) instanceof appeng.api.parts.IPartHost partHost
                    && partHost.getPart(dir.getOpposite()) instanceof appeng.parts.storagebus.StorageBusPart) {
                mask |= 1 << dir.ordinal();
                bus |= 1 << dir.ordinal();
            }
        }
        if (mask != connectionMask || bus != busMask) {
            connectionMask = mask;
            busMask = bus;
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
        // end plates for storage buses (after all arms: see shapeTexture)
        double g = 1, i = 0.25, d = 2.25;
        for (Direction dir : Direction.values()) {
            if ((busMask & (1 << dir.ordinal())) == 0) {
                continue;
            }
            shapes.add(switch (dir) {
                case DOWN -> Block.box(LO_X - g, i, LO_Z - g, HI_X + g, d, HI_Z + g);
                case UP -> Block.box(LO_X - g, 16 - d, LO_Z - g, HI_X + g, 16 - i, HI_Z + g);
                case NORTH -> Block.box(LO_X - g, LO_Y - g, i, HI_X + g, HI_Y + g, d);
                case SOUTH -> Block.box(LO_X - g, LO_Y - g, 16 - d, HI_X + g, HI_Y + g, 16 - i);
                case WEST -> Block.box(i, LO_Y - g, LO_Z - g, d, HI_Y + g, HI_Z + g);
                case EAST -> Block.box(16 - d, LO_Y - g, LO_Z - g, 16 - i, HI_Y + g, HI_Z + g);
            });
        }
        return shapes;
    }

    @Override
    public ResourceLocation shapeTexture(int index) {
        int plain = 1 + Integer.bitCount(connectionMask);
        return index >= plain ? BUS_END_TEXTURE : texture();
    }

    // ------------------------------------------------------------ line screen

    /** Empty hand on the storage conduit: screen with every inventory of the line (on / off for storage buses). */
    @Override
    public net.minecraft.world.ItemInteractionResult use(net.minecraft.world.entity.player.Player player,
                                                        net.minecraft.world.InteractionHand hand, ItemStack stack,
                                                        net.minecraft.world.phys.BlockHitResult hit) {
        if (host == null || !stack.isEmpty() || player.isShiftKeyDown()) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        var part = host.findPart(hit);
        if (part == null || !Ae2Ids.STORAGE_CONDUIT.equals(part.extensionId())) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (host.getLevel() == null || host.getLevel().isClientSide) {
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(true);
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            List<com.power.powercables.menu.StorageLineMenu.Entry> entries = new ArrayList<>();
            for (ConduitBundleBlockEntity member : line(host.getLevel(), host.getBlockPos())) {
                if (member.getExtension(Ae2Ids.STORAGE_INTERFACE) instanceof StorageInterfaceExtension iface) {
                    entries.add(iface.lineEntry());
                }
            }
            BlockPos origin = host.getBlockPos();
            serverPlayer.openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id, inventory, p) -> new com.power.powercables.menu.StorageLineMenu(id, origin, entries),
                    net.minecraft.network.chat.Component.translatable("gui.powercables.storage_line")),
                    buf -> com.power.powercables.menu.StorageLineMenu.write(buf, origin, entries));
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(false);
    }

    @Override
    public void collectDrops(List<ItemStack> drops) {
        drops.add(new ItemStack(Ae2Items.STORAGE_CONDUIT.get()));
    }

    @Override
    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putByte("Mask", (byte) connectionMask);
        tag.putByte("Bus", (byte) busMask);
    }

    @Override
    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        connectionMask = tag.getByte("Mask") & 0x3F;
        busMask = tag.getByte("Bus") & 0x3F;
    }
}
