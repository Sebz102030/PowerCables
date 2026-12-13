package com.power.powercables.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.power.powercables.PowerCables;
import com.power.powercables.storage.IoMode;
import com.power.powercables.storage.StorageBankBlock;
import com.power.powercables.storage.StorageBankBlockEntity;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Draws on every OUTER face of a bank block (a face that does not touch another bank):
 * <ul>
 *   <li>the side mode marker (models/block/states/io_in|io_out|io_both|io_off.json),</li>
 *   <li>on the 4 vertical faces, the charge bar: frame model bar_top / bar_middle / bar_bottom / bar_single
 *       (picked from the position in the vertical column of banks) plus a purple fill (textures/block/bank_bar_fill.png)
 *       for the charge of the whole bank, empty part = textures/block/bank_bar_empty.png.</li>
 * </ul>
 * All overlay models are built for the NORTH face and turned to the real face here.
 */
public class StorageBankRenderer implements BlockEntityRenderer<StorageBankBlockEntity> {
    private static final ResourceLocation FILL =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/block/bank_bar_fill.png");
    private static final ResourceLocation EMPTY =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/block/bank_bar_empty.png");
    /** Channel of the fill, in pixels on the north face (between the two rails of the frame). */
    private static final float CHANNEL_X0 = 7, CHANNEL_X1 = 9;
    /** Inner end of the bar in the top / bottom block (inside the end caps). */
    private static final float BAR_TOP = 14, BAR_BOTTOM = 2;
    private static final int MAX_COLUMN = 64;

    public StorageBankRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(StorageBankBlockEntity bank, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        Level level = bank.getLevel();
        if (level == null) {
            return;
        }
        BlockState state = bank.getBlockState();
        BlockPos pos = bank.getBlockPos();
        int below = -1;
        int above = -1;
        for (Direction face : Direction.values()) {
            if (state.hasProperty(StorageBankBlock.CONNECTED.get(face)) && state.getValue(StorageBankBlock.CONNECTED.get(face))) {
                continue; // inside the multiblock
            }
            // the bank block itself is opaque, so take the light in front of the face
            int light = LevelRenderer.getLightColor(level, pos.relative(face));
            poseStack.pushPose();
            turnToFace(poseStack, face);

            BakedModel io = BankModels.get(ioModel(bank.getMode(face)));
            if (io != null) {
                renderModel(poseStack, buffers, io, light);
            }
            if (face.getAxis().isHorizontal() && bank.showBar(face)) {
                // only the neighbours that also show the bar on this face join this bar (per block, per side)
                below = countBanks(level, pos, Direction.DOWN, face);
                above = countBanks(level, pos, Direction.UP, face);
                renderBar(poseStack, buffers, below, above, bank.fill(), light);
            }
            poseStack.popPose();
        }
    }

    static String ioModel(IoMode mode) {
        return switch (mode) {
            case INPUT -> "io_in";
            case OUTPUT -> "io_out";
            case DISABLED -> "io_off";
            default -> "io_both";
        };
    }

    private static int countBanks(Level level, BlockPos pos, Direction dir, Direction face) {
        int count = 0;
        BlockPos.MutableBlockPos cursor = pos.mutable();
        while (count < MAX_COLUMN) {
            cursor.move(dir);
            if (!(level.getBlockEntity(cursor) instanceof StorageBankBlockEntity other) || !other.showBar(face) || other.isInternalFace(face)) {
                break;
            }
            count++;
        }
        return count;
    }

    /** Frame model for this block's place in the column, plus fill / empty quads in the channel. */
    private static void renderBar(PoseStack poseStack, MultiBufferSource buffers, int below, int above, int fill, int light) {
        boolean bottom = below == 0;
        boolean top = above == 0;
        String piece = top && bottom ? "bar_single" : top ? "bar_top" : bottom ? "bar_bottom" : "bar_middle";
        BakedModel frame = BankModels.get(piece);
        if (frame != null) {
            renderModel(poseStack, buffers, frame, light);
        }
        // whole column in pixels: from BAR_BOTTOM in the lowest block to BAR_TOP in the highest block
        int height = below + above + 1;
        float total = height * 16 - BAR_BOTTOM - (16 - BAR_TOP);
        float filledTo = BAR_BOTTOM + total * Math.max(0, Math.min(1000, fill)) / 1000f; // column pixels
        float y0 = below * 16 + (bottom ? BAR_BOTTOM : 0);
        float y1 = below * 16 + (top ? BAR_TOP : 16);
        float split = Math.max(y0, Math.min(y1, filledTo));
        float base = below * 16;
        if (split > y0) {
            quad(poseStack, buffers.getBuffer(RenderType.entityCutoutNoCull(FILL)), y0 - base, split - base, light);
        }
        if (y1 > split) {
            quad(poseStack, buffers.getBuffer(RenderType.entityCutoutNoCull(EMPTY)), split - base, y1 - base, light);
        }
    }

    /** A flat quad on the north face (just outside it) over the channel, from y0 to y1 pixels. */
    private static void quad(PoseStack poseStack, VertexConsumer c, float y0, float y1, int light) {
        PoseStack.Pose pose = poseStack.last();
        float x0 = CHANNEL_X0 / 16f, x1 = CHANNEL_X1 / 16f;
        float b = y0 / 16f, t = y1 / 16f;
        float z = -0.002f;
        float v0 = 1 - t, v1 = 1 - b;
        vertex(pose, c, x1, b, z, 0, v1, light);
        vertex(pose, c, x0, b, z, 1, v1, light);
        vertex(pose, c, x0, t, z, 1, v0, light);
        vertex(pose, c, x1, t, z, 0, v0, light);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float u, float v, int light) {
        c.addVertex(pose, x, y, z).setColor(255, 255, 255, 255).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
    }

    /** Rotates around the block centre so that something built on the north face lands on the given face. */
    static void turnToFace(PoseStack poseStack, Direction face) {
        poseStack.translate(0.5, 0.5, 0.5);
        switch (face) {
            case SOUTH -> poseStack.mulPose(Axis.YP.rotationDegrees(180));
            case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(-90));
            case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(90));
            case UP -> poseStack.mulPose(Axis.XP.rotationDegrees(90));
            case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(-90));
            default -> {}
        }
        poseStack.translate(-0.5, -0.5, -0.5);
    }

    static void renderModel(PoseStack poseStack, MultiBufferSource buffers, @Nullable BakedModel model, int light) {
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(),
                buffers.getBuffer(Sheets.cutoutBlockSheet()), null, model, 1.0F, 1.0F, 1.0F, light,
                OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }
}
