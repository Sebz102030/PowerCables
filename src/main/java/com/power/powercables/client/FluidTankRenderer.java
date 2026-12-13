package com.power.powercables.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.power.powercables.PowerCables;
import com.power.powercables.tank.FluidTankBlock;
import com.power.powercables.tank.FluidTankBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Same side markers as the power bank; the level bar is 6px wide (frame models tank_bar_* in models/block/states/) and
 * is filled with the stored fluid's own texture and colour. The empty part uses textures/block/bank_bar_empty.png.
 */
public class FluidTankRenderer implements BlockEntityRenderer<FluidTankBlockEntity> {
    private static final ResourceLocation EMPTY =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/block/bank_bar_empty.png");
    /** 6px wide channel (the bank's is 2px), between the rails of the tank_bar_* frame models. */
    private static final float CHANNEL_X0 = 5, CHANNEL_X1 = 11;
    private static final float BAR_TOP = 14, BAR_BOTTOM = 2;
    private static final int MAX_COLUMN = 64;

    public FluidTankRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(FluidTankBlockEntity tank, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        Level level = tank.getLevel();
        if (level == null) {
            return;
        }
        BlockState state = tank.getBlockState();
        BlockPos pos = tank.getBlockPos();
        int below = -1;
        int above = -1;
        for (Direction face : Direction.values()) {
            if (state.hasProperty(FluidTankBlock.CONNECTED.get(face)) && state.getValue(FluidTankBlock.CONNECTED.get(face))) {
                continue;
            }
            int light = LevelRenderer.getLightColor(level, pos.relative(face));
            poseStack.pushPose();
            StorageBankRenderer.turnToFace(poseStack, face);
            BakedModel io = BankModels.get(StorageBankRenderer.ioModel(tank.getMode(face)));
            if (io != null) {
                StorageBankRenderer.renderModel(poseStack, buffers, io, light);
            }
            if (face.getAxis().isHorizontal() && tank.showBar(face)) {
                // only the neighbours that also show the bar on this face join this bar (per block, per side)
                below = count(level, pos, Direction.DOWN, face);
                above = count(level, pos, Direction.UP, face);
                renderBar(poseStack, buffers, below, above, tank.fill(), tank.displayFluid(), light);
            }
            poseStack.popPose();
        }
    }

    private static int count(Level level, BlockPos pos, Direction dir, Direction face) {
        int count = 0;
        BlockPos.MutableBlockPos cursor = pos.mutable();
        while (count < MAX_COLUMN) {
            cursor.move(dir);
            if (!(level.getBlockEntity(cursor) instanceof FluidTankBlockEntity other) || !other.showBar(face) || other.isInternalFace(face)) {
                break;
            }
            count++;
        }
        return count;
    }

    private static void renderBar(PoseStack poseStack, MultiBufferSource buffers, int below, int above, int fill,
                                  FluidStack fluid, int light) {
        boolean bottom = below == 0;
        boolean top = above == 0;
        String piece = top && bottom ? "tank_bar_single" : top ? "tank_bar_top" : bottom ? "tank_bar_bottom" : "tank_bar_middle";
        BakedModel frame = BankModels.get(piece);
        if (frame != null) {
            StorageBankRenderer.renderModel(poseStack, buffers, frame, light);
        }
        int height = below + above + 1;
        float total = height * 16 - BAR_BOTTOM - (16 - BAR_TOP);
        float filledTo = BAR_BOTTOM + total * Math.max(0, Math.min(1000, fluid.isEmpty() ? 0 : fill)) / 1000f;
        float y0 = below * 16 + (bottom ? BAR_BOTTOM : 0);
        float y1 = below * 16 + (top ? BAR_TOP : 16);
        float split = Math.max(y0, Math.min(y1, filledTo));
        float base = below * 16;
        if (split > y0) {
            IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(fluid.getFluid());
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ext.getStillTexture(fluid));
            int color = ext.getTintColor(fluid);
            quad(poseStack, buffers.getBuffer(Sheets.translucentCullBlockSheet()), y0 - base, split - base, light,
                    sprite.getU(CHANNEL_X0 / 16f), sprite.getU(CHANNEL_X1 / 16f), sprite, color);
        }
        if (y1 > split) {
            quad(poseStack, buffers.getBuffer(RenderType.entityCutoutNoCull(EMPTY)), split - base, y1 - base, light,
                    0, 1, null, 0xFFFFFFFF);
        }
    }

    /** A flat quad just outside the north face over the channel, from y0 to y1 pixels. */
    private static void quad(PoseStack poseStack, VertexConsumer c, float y0, float y1, int light,
                             float u0, float u1, TextureAtlasSprite sprite, int color) {
        PoseStack.Pose pose = poseStack.last();
        float x0 = CHANNEL_X0 / 16f, x1 = CHANNEL_X1 / 16f;
        float b = y0 / 16f, t = y1 / 16f;
        float z = -0.002f;
        float vTop;
        float vBottom;
        if (sprite != null) {
            vTop = sprite.getV(1 - (y1 / 16f));
            vBottom = sprite.getV(1 - (y0 / 16f));
        } else {
            vTop = 1 - t;
            vBottom = 1 - b;
        }
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, bl = color & 0xFF, a = (color >>> 24) & 0xFF;
        if (a == 0) {
            a = 255;
        }
        vertex(pose, c, x1, b, z, u0, vBottom, light, r, g, bl, a);
        vertex(pose, c, x0, b, z, u1, vBottom, light, r, g, bl, a);
        vertex(pose, c, x0, t, z, u1, vTop, light, r, g, bl, a);
        vertex(pose, c, x1, t, z, u0, vTop, light, r, g, bl, a);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float u, float v,
                               int light, int r, int g, int b, int a) {
        c.addVertex(pose, x, y, z).setColor(r, g, b, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
    }
}
