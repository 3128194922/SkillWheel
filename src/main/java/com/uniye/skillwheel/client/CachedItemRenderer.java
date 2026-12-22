package com.uniye.skillwheel.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

public final class CachedItemRenderer {
    private CachedItemRenderer() {
    }

    public static void render(GuiGraphics g, ItemStack stack, BakedModel model, int x, int y) {
        if (stack.isEmpty()) return;
        if (model == null) {
            g.renderItem(stack, x, y);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        PoseStack pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(x + 8.0F, y + 8.0F, 150.0F);
            pose.mulPoseMatrix(new Matrix4f().scaling(1.0F, -1.0F, 1.0F));
            pose.scale(16.0F, 16.0F, 16.0F);

            boolean flatLighting = !model.usesBlockLight();
            if (flatLighting) Lighting.setupForFlatItems();
            try {
                mc.getItemRenderer().render(
                        stack,
                        ItemDisplayContext.GUI,
                        false,
                        pose,
                        g.bufferSource(),
                        15728880,
                        OverlayTexture.NO_OVERLAY,
                        model
                );
                g.flush();
            }
            finally {
                if (flatLighting) Lighting.setupFor3DItems();
            }
        }
        finally {
            pose.popPose();
        }
    }
}
