package com.power.powercables.compat.ae2;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.IManagedGridNode;
import appeng.api.util.AECableType;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.IBundleExtension;
import com.power.powercables.conduit.IBundleExtensionFactory;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Regular (8 channels, GridFlags.PREFERRED) or dense (32 channels, GridFlags.DENSE_CAPACITY) ME cable.
 * It is a real AE2 grid node exposed on all sides and published through AE2's IN_WORLD_GRID_NODE_HOST
 * capability, so AE2 cables, controllers, devices and P2P tunnels connect to it like to any AE2 cable.
 * It is NOT an AE2 IPart (see README: IPartHost is "Do Not Implement").
 */
public final class MeCableExtension implements IBundleExtension, IInWorldGridNodeHost {
    private static final IGridNodeListener<MeCableExtension> LISTENER = new IGridNodeListener<>() {
        @Override
        public void onSaveChanges(MeCableExtension owner, IGridNode node) {
            if (owner.host != null) {
                owner.host.setChanged();
            }
        }

        @Override
        public void onInWorldConnectionChanged(MeCableExtension owner, IGridNode node) {
            owner.updateConnectionMask();
        }
    };

    static final class Factory implements IBundleExtensionFactory {
        private final boolean dense;

        Factory(boolean dense) {
            this.dense = dense;
        }

        @Override
        public ResourceLocation id() {
            return dense ? Ae2Ids.DENSE_CABLE : Ae2Ids.CABLE;
        }

        @Override
        public IBundleExtension create() {
            return new MeCableExtension(dense);
        }

        @Override
        public boolean canAttach(ConduitBundleBlockEntity host, @Nullable Direction side) {
            // only one ME cable (regular OR dense) per bundle
            return host.getExtension(Ae2Ids.CABLE) == null && host.getExtension(Ae2Ids.DENSE_CABLE) == null;
        }

        @Override
        public boolean canCreateNewBundle() {
            return true;
        }
    }

    private final boolean dense;
    private final IManagedGridNode node;
    @Nullable
    private ConduitBundleBlockEntity host;
    private int connectionMask;
    /** Connected sides whose neighbour is an AE2 cable bus (fluix / dense cable): they get a closed end piece. */
    private int endMask;
    private boolean created;

    private MeCableExtension(boolean dense) {
        this.dense = dense;
        this.node = GridHelper.createManagedNode(this, LISTENER)
                .setFlags(dense ? GridFlags.DENSE_CAPACITY : GridFlags.PREFERRED)
                .setIdlePowerUsage(0.0)
                .setInWorldNode(true)
                .setExposedOnSides(EnumSet.allOf(Direction.class))
                .setVisualRepresentation(dense ? Ae2Items.DENSE_ME_CABLE.get() : Ae2Items.ME_CABLE.get());
    }

    IManagedGridNode managedNode() {
        return node;
    }

    @Override
    public ResourceLocation id() {
        return dense ? Ae2Ids.DENSE_CABLE : Ae2Ids.CABLE;
    }

    @Override
    public ResourceLocation texture() {
        return Ae2Ids.texture(id());
    }

    // ------------------------------------------------------- IInWorldGridNodeHost

    @Nullable
    @Override
    public IGridNode getGridNode(Direction dir) {
        return node.getNode();
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return dense ? AECableType.DENSE_SMART : AECableType.SMART;
    }

    // ------------------------------------------------------------- lifecycle

    @Override
    public void onAttached(ConduitBundleBlockEntity host) {
        this.host = host;
    }

    @Override
    public void onServerLoad() {
        ConduitBundleBlockEntity bundle = host;
        if (bundle == null) {
            return;
        }
        GridHelper.onFirstTick(bundle, b -> {
            if (!b.isRemoved() && !created && b.getExtension(id()) == this && b.getLevel() != null) {
                created = true;
                node.create(b.getLevel(), b.getBlockPos());
                updateConnectionMask();
                b.notifyExtensionsChanged();
            }
        });
    }

    @Override
    public void onServerUnload() {
        if (created) {
            created = false;
            node.destroy();
        }
    }

    @Override
    public void onNeighborChanged() {
        if (created) {
            updateConnectionMask();
        }
    }

    @Override
    public void onRemoved() {
        onServerUnload();
    }

    private void updateConnectionMask() {
        IGridNode gridNode = node.getNode();
        int mask = 0;
        if (gridNode != null) {
            for (Direction dir : gridNode.getInWorldConnections().keySet()) {
                mask |= 1 << dir.ordinal();
            }
        }
        int ends = 0;
        if (host != null && host.getLevel() != null) {
            for (Direction dir : Direction.values()) {
                if ((mask & (1 << dir.ordinal())) != 0) {
                    net.minecraft.core.BlockPos next = host.getBlockPos().relative(dir);
                    if (host.getLevel().isLoaded(next)
                            && host.getLevel().getBlockEntity(next) instanceof appeng.api.parts.IPartHost) {
                        ends |= 1 << dir.ordinal();
                    }
                }
            }
        }
        if (mask != connectionMask || ends != endMask) {
            connectionMask = mask;
            endMask = ends;
            if (host != null) {
                host.extensionChanged();
            }
        }
    }

    // ------------------------------------------------------------- shape / data

    @Override
    public List<VoxelShape> shapes() {
        List<VoxelShape> shapes = new ArrayList<>();
        double lo = dense ? 5.0 : 6.0;
        double hi = 16.0 - lo;
        shapes.add(Block.box(lo, lo, lo, hi, hi, hi));
        double a = lo + 1.0;
        double b = hi - 1.0;
        for (Direction dir : Direction.values()) {
            if ((connectionMask & (1 << dir.ordinal())) == 0) {
                continue;
            }
            // towards an AE2 cable the arm stops at the end piece (E px thick at the block face)
            double e = (endMask & (1 << dir.ordinal())) != 0 ? END : 0;
            shapes.add(switch (dir) {
                case DOWN -> Block.box(a, e, a, b, lo, b);
                case UP -> Block.box(a, hi, a, b, 16 - e, b);
                case NORTH -> Block.box(a, a, e, b, b, lo);
                case SOUTH -> Block.box(a, a, hi, b, b, 16 - e);
                case WEST -> Block.box(e, a, a, lo, b, b);
                case EAST -> Block.box(hi, a, a, 16 - e, b, b);
            });
        }
        // closed end pieces (after all arms: see shapeTexture / endSide)
        double c = a - 1.0;
        double d = b + 1.0;
        for (Direction dir : Direction.values()) {
            if ((endMask & (1 << dir.ordinal())) == 0) {
                continue;
            }
            shapes.add(switch (dir) {
                case DOWN -> Block.box(c, 0, c, d, END, d);
                case UP -> Block.box(c, 16 - END, c, d, 16, d);
                case NORTH -> Block.box(c, c, 0, d, d, END);
                case SOUTH -> Block.box(c, c, 16 - END, d, d, 16);
                case WEST -> Block.box(0, c, c, END, d, d);
                case EAST -> Block.box(16 - END, c, c, 16, d, d);
            });
        }
        return shapes;
    }

    /** Thickness (1/16 block) of the end piece where the ME conduit meets a fluix / dense cable. */
    private static final double END = 2.0;

    private int plainShapes() {
        return 1 + Integer.bitCount(connectionMask);
    }

    /** End piece texture: textures/conduit/ae2_cable_end.png or ae2_dense_cable_end.png. */
    @Override
    public ResourceLocation shapeTexture(int index) {
        if (index >= plainShapes()) {
            return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(id().getNamespace(),
                    "textures/conduit/" + id().getPath() + "_end.png");
        }
        return texture();
    }

    /** The side of an end piece (for the optional model models/block/conduit/ae2_cable_end.json, built facing north). */
    @Nullable
    @Override
    public Direction endSide(int index) {
        int n = index - plainShapes();
        if (n < 0) {
            return null;
        }
        for (Direction dir : Direction.values()) {
            if ((endMask & (1 << dir.ordinal())) != 0 && n-- == 0) {
                return dir;
            }
        }
        return null;
    }

    @Override
    public void collectDrops(List<ItemStack> drops) {
        drops.add(new ItemStack(dense ? Ae2Items.DENSE_ME_CABLE.get() : Ae2Items.ME_CABLE.get()));
    }

    @Override
    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag nodeTag = new CompoundTag();
        node.saveToNBT(nodeTag);
        tag.put("Node", nodeTag);
        tag.putByte("Mask", (byte) connectionMask);
        tag.putByte("Ends", (byte) endMask);
    }

    @Override
    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains("Node")) {
            node.loadFromNBT(tag.getCompound("Node"));
        }
        connectionMask = tag.getByte("Mask") & 0x3F;
        endMask = tag.getByte("Ends") & connectionMask;
    }
}
