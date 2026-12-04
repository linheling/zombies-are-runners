package com.example.zombiepursuit;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class VomitParticle extends TextureSheetParticle {
   private boolean landed;
   private int landedAge;
   private final float spin;
   private final float stretch;
   private final float maxSpread;
   private final float yJitter;
   private static final int FADE_TICKS = 30;
   private static final int MIN_LIGHT = 192;
   private static final float SPREAD_TICKS = 28.0F;

   private VomitParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
      super(level, x, y, z);
      this.xd = xd;
      this.yd = yd;
      this.zd = zd;
      this.pickSprite(sprites);
      this.gravity = 1.0F;
      this.hasPhysics = true;
      this.lifetime = 110 + this.random.nextInt(70);
      this.quadSize = 0.045F + this.random.nextFloat() * 0.035F;
      this.setSize(0.05F, 0.05F);
      this.spin = this.random.nextFloat() * (float) (Math.PI * 2);
      this.stretch = 0.25F + this.random.nextFloat() * 0.35F;
      this.maxSpread = 3.2F + this.random.nextFloat() * 2.6F;
      this.yJitter = this.random.nextFloat() * 0.006F;
      float shade = 0.95F + this.random.nextFloat() * 0.05F;
      this.rCol = shade;
      this.gCol = shade;
      this.bCol = shade;
   }

   public ParticleRenderType getRenderType() {
      return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
   }

   public void tick() {
      this.xo = this.x;
      this.yo = this.y;
      this.zo = this.z;
      if (this.age++ >= this.lifetime) {
         this.remove();
      } else if (this.landed) {
         this.landedAge++;
      } else {
         this.yd = this.yd - 0.04 * (double)this.gravity;
         this.move(this.xd, this.yd, this.zd);
         this.xd *= 0.98;
         this.yd *= 0.98;
         this.zd *= 0.98;
         if (this.onGround) {
            this.landed = true;
            this.lifetime = this.age + 110 + this.random.nextInt(70);
            this.xd = 0.0;
            this.yd = 0.0;
            this.zd = 0.0;
         }
      }
   }

   protected int getLightColor(float partialTick) {
      BlockPos pos = BlockPos.containing(this.x, this.y + 0.25, this.z);
      int block = 192;
      int sky = 192;
      if (this.level.hasChunkAt(pos)) {
         int a = LevelRenderer.getLightColor(this.level, pos);
         block = Math.max(block, a & 65535);
         sky = Math.max(sky, a >> 16 & 65535);
      }

      return block | sky << 16;
   }

   public void render(VertexConsumer buffer, Camera camera, float partialTick) {
      if (!this.landed) {
         super.render(buffer, camera, partialTick);
      } else {
         Vec3 cam = camera.getPosition();
         float px = (float)(Mth.lerp((double)partialTick, this.xo, this.x) - cam.x());
         float py = (float)(Mth.lerp((double)partialTick, this.yo, this.y) - cam.y()) + 0.012F + this.yJitter;
         float pz = (float)(Mth.lerp((double)partialTick, this.zo, this.z) - cam.z());
         float u = Mth.clamp(((float)this.landedAge + partialTick) / 28.0F, 0.0F, 1.0F);
         float ease = 1.0F - (1.0F - u) * (1.0F - u) * (1.0F - u);
         float spread = 1.0F + (this.maxSpread - 1.0F) * ease;
         float size = this.quadSize * spread;
         float sizeX = size * (1.0F + this.stretch * ease);
         float sizeZ = size * (1.0F - this.stretch * 0.6F * ease);
         float left = (float)(this.lifetime - this.age);
         float fade = left < 30.0F ? Math.max(0.0F, left / 30.0F) : 1.0F;
         float ca = Mth.cos(this.spin);
         float sa = Mth.sin(this.spin);
         float[] lx = new float[]{-sizeX, -sizeX, sizeX, sizeX};
         float[] lz = new float[]{-sizeZ, sizeZ, sizeZ, -sizeZ};
         float[] cx = new float[4];
         float[] cz = new float[4];

         for (int i = 0; i < 4; i++) {
            cx[i] = lx[i] * ca - lz[i] * sa;
            cz[i] = lx[i] * sa + lz[i] * ca;
         }

         float[] us = new float[]{this.getU0(), this.getU0(), this.getU1(), this.getU1()};
         float[] vs = new float[]{this.getV1(), this.getV0(), this.getV0(), this.getV1()};
         int light = this.getLightColor(partialTick);

         for (int i = 0; i < 4; i++) {
            this.vertex(buffer, px + cx[i], py, pz + cz[i], us[i], vs[i], fade, light);
         }

         for (int i = 3; i >= 0; i--) {
            this.vertex(buffer, px + cx[i], py, pz + cz[i], us[i], vs[i], fade, light);
         }
      }
   }

   private void vertex(VertexConsumer buffer, float x, float y, float z, float u, float v, float alphaMul, int light) {
      buffer.addVertex(x, y, z)
         .setUv(u, v)
         .setColor(this.rCol, this.gCol, this.bCol, this.alpha * alphaMul)
         .setLight(light);
   }

   public static final class Provider implements ParticleProvider<SimpleParticleType> {
      private final SpriteSet sprites;

      public Provider(SpriteSet sprites) {
         this.sprites = sprites;
      }

      public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xd, double yd, double zd) {
         return new VomitParticle(level, x, y, z, xd, yd, zd, this.sprites);
      }
   }
}
