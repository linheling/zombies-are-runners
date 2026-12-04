package com.example.zombiepursuit;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Zombie;

public final class ZombiePursuitRenderer extends ZombieRenderer {
   public ZombiePursuitRenderer(Context context) {
      super(context);
      this.model = new ZombiePursuitModel(context.bakeLayer(ModelLayers.ZOMBIE));
      this.addLayer(new SpecialZombieLayer(this));
   }

   protected boolean isShaking(Zombie zombie) {
      return ZombiePursuitEvents.isChasing(zombie) || super.isShaking(zombie);
   }

   protected void setupRotations(Zombie zombie, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTicks, float scale) {
      if (!SickPose.lyingTransform(zombie, poseStack, ageInTicks, rotationYaw)) {
         if (!(Boolean)ZombiePursuitConfig.ENABLE_HUMAN_SWIMMING.get()
            || !zombie.isInWaterOrBubble()
            || !ZombieSwim.shouldLeanForward(zombie) && !zombie.isSwimming() && zombie.getPose() != Pose.SWIMMING) {
            super.setupRotations(zombie, poseStack, ageInTicks, rotationYaw, partialTicks, scale);
         } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - rotationYaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            poseStack.translate(0.0F, -1.0F, 0.3F);
         }
      }
   }
}
