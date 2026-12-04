package com.example.zombiepursuit;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Zombie;

public final class SpecialZombieLayer extends RenderLayer<Zombie, ZombieModel<Zombie>> {
   private static final ResourceLocation RIOT = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/riot_zombie.png");
   private static final ResourceLocation CEDA = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/ceda_zombie.png");
   private static final ResourceLocation CEDA_WHITE = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/ceda_zombie_white.png");
   private static final ResourceLocation CEDA_GREEN = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/ceda_zombie_green.png");
   private static final ResourceLocation CEDA_BLACK = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/ceda_zombie_black.png");
   private static final ResourceLocation JIMMY = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/jimmy_gibbs_zombie.png");
   private static final ResourceLocation CLOWN = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/clown_zombie.png");
   private static final ResourceLocation CLOWN_YELLOW = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/clown_zombie_yellow.png");
   private static final ResourceLocation WORKER = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/worker_zombie.png");
   private static final ResourceLocation FALLEN_SURVIVOR = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/entity/fallen_survivor_zombie.png");

   public SpecialZombieLayer(RenderLayerParent<Zombie, ZombieModel<Zombie>> renderer) {
      super(renderer);
   }

   public void render(
      PoseStack poseStack,
      MultiBufferSource buffer,
      int packedLight,
      Zombie zombie,
      float limbSwing,
      float limbSwingAmount,
      float partialTicks,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (!zombie.isInvisible()) {
         ResourceLocation texture = null;
         if (RiotZombie.isRiot(zombie)) {
            texture = RIOT;
         } else if (CedaZombie.isCeda(zombie)) {
            texture = switch (CedaZombie.getSkin(zombie)) {
               case 1 -> CEDA_WHITE;
               case 2 -> CEDA_GREEN;
               case 3 -> CEDA_BLACK;
               default -> CEDA;
            };
         } else if (JimmyGibbsZombie.isJimmy(zombie)) {
            texture = JIMMY;
         } else if (ClownZombie.isClown(zombie)) {
            texture = ClownZombie.getSkin(zombie) == 1 ? CLOWN_YELLOW : CLOWN;
         } else if (WorkerZombie.isWorker(zombie)) {
            texture = WORKER;
         } else if (FallenSurvivorZombie.isFallen(zombie)) {
            texture = FALLEN_SURVIVOR;
         }

         if (texture != null) {
            VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(texture));
            int overlay = LivingEntityRenderer.getOverlayCoords(zombie, 0.0F);
            ((ZombieModel)this.getParentModel()).renderToBuffer(poseStack, consumer, packedLight, overlay);
         }
      }
   }
}
