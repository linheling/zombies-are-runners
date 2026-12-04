package com.example.zombiepursuit;

import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GlowEyeParticle extends Particle {
   private static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath("zombie_pursuit", "textures/misc/target_eye_glow.png");
   private static final ParticleRenderType ADDITIVE = new ParticleRenderType() {
      @Override
      public BufferBuilder begin(Tesselator tesselator, TextureManager textures) {
         RenderSystem.depthMask(false);
         RenderSystem.enableBlend();
         RenderSystem.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE);
         RenderSystem.setShader(GameRenderer::getParticleShader);
         RenderSystem.setShaderTexture(0, GlowEyeParticle.GLOW);
         return tesselator.begin(Mode.QUADS, DefaultVertexFormat.PARTICLE);
      }

      @Override
      public String toString() {
         return "zombie_pursuit_additive";
      }
   };
   private final LivingEntity target;
   private final float side;
   private final boolean halo;

   public GlowEyeParticle(ClientLevel level, LivingEntity target, float side, boolean halo) {
      super(level, target.getX(), target.getEyeY(), target.getZ());
      this.target = target;
      this.side = side;
      this.halo = halo;
      this.hasPhysics = false;
      this.gravity = 0.0F;
      this.lifetime = 1000000;
      if (halo) {
         this.rCol = 1.0F;
         this.gCol = 0.55F;
         this.bCol = 0.12F;
      } else {
         this.rCol = 1.0F;
         this.gCol = 0.93F;
         this.bCol = 0.55F;
      }
   }

   public ParticleRenderType getRenderType() {
      return ADDITIVE;
   }

   public void tick() {
      this.xo = this.x;
      this.yo = this.y;
      this.zo = this.z;
      if (this.target.isRemoved() || !ZombieVisionClient.isFocusTarget(this.target)) {
         this.remove();
      }
   }

   protected int getLightColor(float partialTick) {
      return 15728880;
   }

   public void render(VertexConsumer buffer, Camera camera, float partialTick) {
      LivingEntity e = this.target;
      float yaw = Mth.rotLerp(partialTick, e.yHeadRotO, e.yHeadRot) * (float) (Math.PI / 180.0);
      float pitch = Mth.lerp(partialTick, e.xRotO, e.getXRot()) * (float) (Math.PI / 180.0);
      float width = e.getBbWidth();
      double fx = (double)(-Mth.sin(yaw) * Mth.cos(pitch));
      double fy = (double)(-Mth.sin(pitch));
      double fz = (double)(Mth.cos(yaw) * Mth.cos(pitch));
      double sx = (double)(-Mth.cos(yaw));
      double sz = (double)(-Mth.sin(yaw));
      Vec3 eye = e.getEyePosition(partialTick);
      double forward = (double)width * 0.43;
      double sep = (double)width * 0.2 * (double)this.side;
      double px = eye.x + fx * forward + sx * sep;
      double py = eye.y + fy * forward;
      double pz = eye.z + fz * forward + sz * sep;
      Vec3 cam = camera.getPosition();
      if (!((cam.x - eye.x) * fx + (cam.y - eye.y) * fy + (cam.z - eye.z) * fz < 0.0)) {
         float flicker = 0.85F + 0.15F * Mth.sin(((float)this.age + partialTick) * 0.7F);
         float unit = Math.max(0.5F, width / 0.6F);
         float size = (this.halo ? 0.15F : 0.06F) * unit;
         float alpha = (this.halo ? 0.6F : 1.0F) * flicker;
         float x = (float)(px - cam.x);
         float y = (float)(py - cam.y);
         float z = (float)(pz - cam.z);
         Quaternionf rot = camera.rotation();
         Vector3f[] c = new Vector3f[]{
            new Vector3f(-1.0F, -1.0F, 0.0F), new Vector3f(-1.0F, 1.0F, 0.0F), new Vector3f(1.0F, 1.0F, 0.0F), new Vector3f(1.0F, -1.0F, 0.0F)
         };
         float[] us = new float[]{1.0F, 1.0F, 0.0F, 0.0F};
         float[] vs = new float[]{1.0F, 0.0F, 0.0F, 1.0F};

         for (int i = 0; i < 4; i++) {
            c[i].rotate(rot).mul(size).add(x, y, z);
            buffer.addVertex(c[i].x(), c[i].y(), c[i].z())
               .setUv(us[i], vs[i])
               .setColor(this.rCol, this.gCol, this.bCol, alpha)
               .setLight(15728880);
         }
      }
   }
}
