package com.power.powercables.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitPart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;

/** Highlights only the conduit part the player is looking at instead of the whole bundle. */
@EventBusSubscriber(modid = PowerCables.MOD_ID, value = Dist.CLIENT)
public final class ConduitHighlight {
    private ConduitHighlight() {}

    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block event) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        BlockHitResult hit = event.getTarget();
        BlockPos pos = hit.getBlockPos();
        if (!(level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle)) {
            return;
        }
        if (com.power.powercables.compat.sable.SableSupport.onSubLevel(level, pos)) {
            return; // on a Sable physics object: keep the normal outline (Sable moves it with the object)
        }
        Vec3 local = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        ConduitPart part = bundle.findPart(local);
        if (part == null) {
            return;
        }
        event.setCanceled(true);
        Vec3 camera = event.getCamera().getPosition();
        VertexConsumer consumer = event.getMultiBufferSource().getBuffer(RenderType.lines());
        for (AABB box : part.boxes()) {
            AABB moved = box.move(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            LevelRenderer.renderLineBox(event.getPoseStack(), consumer, moved, 0.0F, 0.0F, 0.0F, 0.5F);
        }
    }
}
