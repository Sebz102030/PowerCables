package com.power.powercables.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitInstance;
import com.power.powercables.conduit.ConduitPart;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.conduit.IBundleExtension;
import com.power.powercables.conduit.SideMode;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Draws every conduit of a bundle: core + one arm per connected side + a connector plate where an arm meets a block.
 * Each piece uses a custom JSON model when one exists (see {@link ConduitModels} and MODELS_GUIDE.md),
 * otherwise a box with the conduit texture (connector plates: textures/conduit/connector.png).
 */
public class ConduitBundleRenderer implements BlockEntityRenderer<ConduitBundleBlockEntity> {
    public static final ResourceLocation CONNECTOR_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/conduit/connector.png");

    public static final ResourceLocation ARROW_INSERT =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/conduit/arrow_insert.png");
    public static final ResourceLocation ARROW_EXTRACT =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/conduit/arrow_extract.png");
    public static final ResourceLocation ARROW_BOTH =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/conduit/arrow_both.png");
    /** End piece where a conduit meets an AE2 cable bus. */
    public static final ResourceLocation AE2_CONNECTOR_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/conduit/ae2_connector.png");

    /** Item conduits: white mark drawn over the arrow, tinted with the side's colour channel. */
    public static final ResourceLocation ARROW_CHANNEL =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/conduit/arrow_channel.png");
    private static final int FACES_P = 1 | 2;
    private static final int FACES_Q = 4 | 8;
    /** Vertex colour for the next quads (render thread only); -1 = white. */
    private static int tint = -1;

    static int channelColor(int channel) {
        return 0xFF000000 | net.minecraft.world.item.DyeColor.byId(channel).getTextureDiffuseColor();
    }

    private static void arrow(MultiBufferSource buffers, PoseStack poseStack, ResourceLocation texture, AABB arm,
                              Direction side, int faces, double outset, int color, int light, int overlay) {
        tint = color;
        renderArrow(poseStack.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), arm, side, faces,
                outset, light, overlay);
        tint = -1;
    }

    /** Max arrow length (1/16 block); it sits on the arm between the connector plate and the core. */
    private static final double ARROW_LENGTH = 5.0;

    /** Where the custom models are authored (1/16 block): core centred, arm pointing north. */
    private static final double MODEL_CORE_START = 6.5;
    private static final double MODEL_ARM_LENGTH = 6.5;

    public ConduitBundleRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(ConduitBundleBlockEntity bundle, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int light, int overlay) {
        // NOTE: never keep a VertexConsumer across another getBuffer(...) call: the shared buffer of the previous
        // render type is finished at that moment and writing to it crashes ("Not building!").
        for (ConduitInstance conduit : bundle.getConduits()) {
            ResourceLocation texture = conduit.type().texture();
            double s = ConduitBundleBlockEntity.slotStart(conduit.kind());
            for (ConduitPart part : bundle.getParts()) {
                if (part.kind() != conduit.kind() || part.extensionId() != null) {
                    continue;
                }
                if (!part.drop()) {
                    String piece = part.ae2End() ? ConduitModels.AE2_CONNECTOR : part.connector() ? ConduitModels.CONNECTOR : part.side() == null ? ConduitModels.CORE : ConduitModels.ARM;
                    BakedModel model = ConduitModels.get(conduit.type(), piece);
                    if (model != null) {
                        poseStack.pushPose();
                        poseStack.translate(0, part.shiftY() / 16.0, 0);
                        renderModel(poseStack, buffers, model, piece, part.side(), s, light, overlay);
                        poseStack.popPose();
                        continue;
                    }
                }
                VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(
                        part.ae2End() ? AE2_CONNECTOR_TEXTURE : part.connector() ? CONNECTOR_TEXTURE : texture));
                for (AABB box : part.boxes()) {
                    renderBox(poseStack.last(), consumer, box, light, overlay);
                }
            }
            // insert / extract arrows on the arms that end at a block (not for power and fluid conduits)
            if (conduit.kind() == ConduitKind.POWER || conduit.kind() == ConduitKind.FLUID) {
                continue;
            }
            boolean item = conduit.kind() == ConduitKind.ITEM;
            for (ConduitPart part : bundle.getParts()) {
                if (part.kind() != conduit.kind() || part.extensionId() != null || part.connector() || part.drop()
                        || part.side() == null || !conduit.hasEndpoint(part.side()) || part.boxes().isEmpty()) {
                    continue;
                }
                Direction side = part.side();
                SideMode mode = conduit.mode(side);
                AABB arm = part.boxes().get(0);
                if (item && mode == SideMode.BOTH) {
                    // two faces: extract arrow + input colour, the other two: insert arrow + output colour
                    arrow(buffers, poseStack, ARROW_EXTRACT, arm, side, FACES_P, 0.002, -1, light, overlay);
                    arrow(buffers, poseStack, ARROW_CHANNEL, arm, side, FACES_P, 0.003, channelColor(conduit.channel(side)), light, overlay);
                    arrow(buffers, poseStack, ARROW_INSERT, arm, side, FACES_Q, 0.002, -1, light, overlay);
                    arrow(buffers, poseStack, ARROW_CHANNEL, arm, side, FACES_Q, 0.003, channelColor(conduit.outChannel(side)), light, overlay);
                    continue;
                }
                ResourceLocation arrowTexture = mode == SideMode.INSERT ? ARROW_INSERT
                        : mode == SideMode.EXTRACT ? ARROW_EXTRACT : mode == SideMode.BOTH ? ARROW_BOTH : null;
                if (arrowTexture == null) {
                    continue;
                }
                arrow(buffers, poseStack, arrowTexture, arm, side, FACES_P | FACES_Q, 0.002, -1, light, overlay);
                if (item) {
                    int channel = mode == SideMode.INSERT ? conduit.outChannel(side) : conduit.channel(side);
                    arrow(buffers, poseStack, ARROW_CHANNEL, arm, side, FACES_P | FACES_Q, 0.003, channelColor(channel), light, overlay);
                }
            }
        }
        // extension shapes come in the order of IBundleExtension.shapes(): count them to know each one's index
        java.util.Map<ResourceLocation, Integer> shapeIndex = new java.util.HashMap<>();
        for (ConduitPart part : bundle.getParts()) {
            if (part.extensionId() == null) {
                continue;
            }
            int index = shapeIndex.merge(part.extensionId(), 1, Integer::sum) - 1;
            IBundleExtension extension = bundle.getExtension(part.extensionId());
            Direction endSide = extension == null ? null : extension.endSide(index);
            if (endSide != null) {
                BakedModel endModel = ConduitModels.getExtra(part.extensionId().getPath() + "_end");
                if (endModel != null) {
                    poseStack.pushPose();
                    StorageBankRenderer.turnToFace(poseStack, endSide);
                    StorageBankRenderer.renderModel(poseStack, buffers, endModel, light);
                    poseStack.popPose();
                    continue;
                }
            }
            ResourceLocation texture = extension == null ? null : extension.shapeTexture(index);
            if (texture == null) {
                continue;
            }
            VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
            for (AABB box : part.boxes()) {
                renderBox(poseStack.last(), consumer, box, light, overlay);
            }
        }
    }

    /**
     * Places a custom model. Models are authored for the centre of the block and (arm / connector) for the north side;
     * here they are rotated to the real side, moved onto the conduit's own diagonal slot and (arm) stretched to reach
     * from the core to the block face.
     */
    private static void renderModel(PoseStack poseStack, MultiBufferSource buffers, BakedModel model, String piece,
                                    @Nullable Direction side, double slotStart, int light, int overlay) {
        poseStack.pushPose();
        double shift = (slotStart - MODEL_CORE_START) / 16.0;
        if (side == null) {
            poseStack.translate(shift, shift, shift);
        } else {
            // 3) move the two axes across the arm onto this conduit's slot
            poseStack.translate(side.getStepX() == 0 ? shift : 0, side.getStepY() == 0 ? shift : 0, side.getStepZ() == 0 ? shift : 0);
            // 2) arm: stretch along the side axis, keeping the block face fixed
            if (ConduitModels.ARM.equals(piece)) {
                double coreEnd = slotStart + ConduitBundleBlockEntity.CORE_SIZE;
                double length = side.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? slotStart : 16.0 - coreEnd;
                float k = (float) (length / MODEL_ARM_LENGTH);
                double face = side.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? 0.0 : 1.0;
                poseStack.translate(side.getAxis() == Direction.Axis.X ? face : 0,
                        side.getAxis() == Direction.Axis.Y ? face : 0, side.getAxis() == Direction.Axis.Z ? face : 0);
                poseStack.scale(side.getAxis() == Direction.Axis.X ? k : 1, side.getAxis() == Direction.Axis.Y ? k : 1,
                        side.getAxis() == Direction.Axis.Z ? k : 1);
                poseStack.translate(side.getAxis() == Direction.Axis.X ? -face : 0,
                        side.getAxis() == Direction.Axis.Y ? -face : 0, side.getAxis() == Direction.Axis.Z ? -face : 0);
            }
            // 1) rotate the north-facing model to the real side, around the block centre
            poseStack.translate(0.5, 0.5, 0.5);
            switch (side) {
                case SOUTH -> poseStack.mulPose(Axis.YP.rotationDegrees(180));
                case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(-90));
                case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(90));
                case UP -> poseStack.mulPose(Axis.XP.rotationDegrees(90));
                case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(-90));
                default -> {}
            }
            poseStack.translate(-0.5, -0.5, -0.5);
        }
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(),
                buffers.getBuffer(Sheets.cutoutBlockSheet()), null, model, 1.0F, 1.0F, 1.0F, light, overlay,
                ModelData.EMPTY, null);
        poseStack.popPose();
    }

    /**
     * Draws the arrow texture on the 4 long sides of an arm, just outside it, next to the connector plate.
     * The texture's +u (right) points towards the block: insert = right, extract = left.
     */
    private static void renderArrow(PoseStack.Pose pose, VertexConsumer c, AABB arm, Direction side, int faces,
                                    double e, int light, int overlay) {
        Direction.Axis axis = side.getAxis();
        boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        double lo = arm.min(axis);
        double hi = arm.max(axis);
        double depth = ConduitBundleBlockEntity.CONNECTOR_DEPTH / 16.0;
        double available = (hi - lo) - depth;
        if (available < 1.0 / 16.0) {
            return; // arm too short (hidden by the connector)
        }
        double length = Math.min(available, ARROW_LENGTH / 16.0);
        double end = positive ? hi - depth : lo + depth;     // block side of the arrow
        double start = positive ? end - length : end + length; // core side of the arrow
        Direction.Axis p = axis == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
        Direction.Axis q = axis == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
        double pMin = arm.min(p) - e, pMax = arm.max(p) + e, qMin = arm.min(q) - e, qMax = arm.max(q) + e;
        // two faces with p fixed (spanning q), two with q fixed (spanning p)
        if ((faces & 1) != 0) arrowQuad(pose, c, axis, p, q, start, end, pMin, -1, qMin, qMax, true, light, overlay);
        if ((faces & 2) != 0) arrowQuad(pose, c, axis, p, q, start, end, pMax, 1, qMin, qMax, true, light, overlay);
        if ((faces & 4) != 0) arrowQuad(pose, c, axis, p, q, start, end, qMin, -1, pMin, pMax, false, light, overlay);
        if ((faces & 8) != 0) arrowQuad(pose, c, axis, p, q, start, end, qMax, 1, pMin, pMax, false, light, overlay);
    }

    private static void arrowQuad(PoseStack.Pose pose, VertexConsumer c, Direction.Axis axis, Direction.Axis p,
                                  Direction.Axis q, double start, double end, double fixed, float sign, double from, double to,
                                  boolean fixedIsP, int light, int overlay) {
        double[][] corners = {{start, from, 0, 0}, {end, from, 1, 0}, {end, to, 1, 1}, {start, to, 0, 1}};
        for (double[] corner : corners) {
            double[] xyz = new double[3];
            xyz[axis.ordinal()] = corner[0];
            xyz[(fixedIsP ? p : q).ordinal()] = fixed;
            xyz[(fixedIsP ? q : p).ordinal()] = corner[1];
            float nx = 0, ny = 0, nz = 0;
            Direction.Axis normalAxis = fixedIsP ? p : q;
            if (normalAxis == Direction.Axis.X) nx = sign; else if (normalAxis == Direction.Axis.Y) ny = sign; else nz = sign;
            vertex(pose, c, light, overlay, nx, ny, nz, (float) xyz[0], (float) xyz[1], (float) xyz[2],
                    (float) corner[2], (float) corner[3]);
        }
    }

    private static void renderBox(PoseStack.Pose pose, VertexConsumer c, AABB b, int light, int overlay) {
        float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ;
        float x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;
        // down
        quad(pose, c, light, overlay, 0, -1, 0, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
        // up
        quad(pose, c, light, overlay, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        // north
        quad(pose, c, light, overlay, 0, 0, -1, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
        // south
        quad(pose, c, light, overlay, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        // west
        quad(pose, c, light, overlay, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        // east
        quad(pose, c, light, overlay, 1, 0, 0, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer c, int light, int overlay,
                             float nx, float ny, float nz,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        vertex(pose, c, light, overlay, nx, ny, nz, ax, ay, az, 0, 1);
        vertex(pose, c, light, overlay, nx, ny, nz, bx, by, bz, 1, 1);
        vertex(pose, c, light, overlay, nx, ny, nz, cx, cy, cz, 1, 0);
        vertex(pose, c, light, overlay, nx, ny, nz, dx, dy, dz, 0, 0);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer c, int light, int overlay,
                               float nx, float ny, float nz, float x, float y, float z, float u, float v) {
        c.addVertex(pose, x, y, z)
                .setColor((tint >> 16) & 0xFF, (tint >> 8) & 0xFF, tint & 0xFF, 255)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
