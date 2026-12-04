package com.example.zombiepursuit;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public final class TargetFocusLayer<T extends LivingEntity, M extends EntityModel<T> & HeadedModel> extends RenderLayer<T, M> {
   private final LivingEntityRenderer<T, M> parent;

   public TargetFocusLayer(LivingEntityRenderer<T, M> parent) {
      super(parent);
      this.parent = parent;
   }

   public void render(
      PoseStack ps,
      MultiBufferSource buffers,
      int light,
      T entity,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (ZombieVisionClient.isFocusTarget(entity)) {
         ModelPart head = ((HeadedModel)this.getParentModel()).getHead();
         float t = ageInTicks;
         VertexConsumer ghost = buffers.getBuffer(RenderType.entityTranslucent(this.parent.getTextureLocation(entity)));

         for (int i = 0; i < 4; i++) {
            float a = t * (0.55F + 0.13F * (float)i) + (float)i * 1.9F;
            float dx = Mth.sin(a) * 0.035F;
            float dy = Mth.cos(a * 1.3F) * 0.03F;
            float dz = Mth.sin(a * 0.8F + 1.0F) * 0.025F;
            ps.pushPose();
            ps.translate(dx, dy, dz);
            // 0x42 = 66/255 alpha: the ghost-head after-image the original faded with a per-vertex colour.
            head.render(ps, ghost, light, OverlayTexture.NO_OVERLAY, 0x42FFFFFF);
            ps.popPose();
         }
      }
   }
}
