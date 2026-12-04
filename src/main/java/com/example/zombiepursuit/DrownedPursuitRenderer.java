package com.example.zombiepursuit;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.DrownedRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.DrownedOuterLayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Drowned;

public final class DrownedPursuitRenderer extends DrownedRenderer {
   public DrownedPursuitRenderer(Context context) {
      super(context);
      this.model = new DrownedPursuitModel(context.bakeLayer(ModelLayers.DROWNED));
      this.layers.removeIf(layer -> layer instanceof DrownedOuterLayer);
      this.addLayer(new DrownedPursuitOuterLayer(this, context.getModelSet()));
   }

   protected boolean isShaking(Drowned drowned) {
      return ZombiePursuitEvents.isChasing(drowned) || super.isShaking(drowned);
   }

   protected void setupRotations(Drowned drowned, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTicks, float scale) {
      if (!SickPose.lyingTransform(drowned, poseStack, ageInTicks, rotationYaw)) {
         if (!drowned.isInWaterOrBubble() || !ZombieSwim.shouldLeanForward(drowned) && !drowned.isSwimming() && drowned.getPose() != Pose.SWIMMING) {
            super.setupRotations(drowned, poseStack, ageInTicks, rotationYaw, partialTicks, scale);
         } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - rotationYaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            poseStack.translate(0.0F, -1.0F, 0.3F);
         }
      }
   }
}
