package com.example.zombiepursuit;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.DrownedModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Drowned;

public final class DrownedPursuitOuterLayer extends RenderLayer<Drowned, DrownedModel<Drowned>> {
   private static final ResourceLocation TEXTURE = ResourceLocation.parse("textures/entity/zombie/drowned_outer_layer.png");
   private final DrownedPursuitModel model;

   public DrownedPursuitOuterLayer(RenderLayerParent<Drowned, DrownedModel<Drowned>> parent, EntityModelSet modelSet) {
      super(parent);
      this.model = new DrownedPursuitModel(modelSet.bakeLayer(ModelLayers.DROWNED_OUTER_LAYER));
   }

   public void render(
      PoseStack poseStack,
      MultiBufferSource buffer,
      int packedLight,
      Drowned drowned,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      coloredCutoutModelCopyLayerRender(
         this.getParentModel(),
         this.model,
         TEXTURE,
         poseStack,
         buffer,
         packedLight,
         drowned,
         limbSwing,
         limbSwingAmount,
         ageInTicks,
         netHeadYaw,
         headPitch,
         partialTick,
         -1
      );
   }
}
