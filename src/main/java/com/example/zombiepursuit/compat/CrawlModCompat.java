package com.example.zombiepursuit.compat;

import java.lang.reflect.Method;
import java.util.Optional;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

public final class CrawlModCompat {
   private static final String CAPABILITY_CLASS = "com.crawlmod.capability.CrawlCapability";
   private static Method getMethod;
   private static Method isCrawlingMethod;
   private static Method setCrawlingMethod;
   private static boolean resolved;
   private static boolean available;

   private CrawlModCompat() {
   }

   private static void resolve() {
      if (!resolved) {
         resolved = true;

         try {
            Class<?> capClass = Class.forName("com.crawlmod.capability.CrawlCapability");
            getMethod = capClass.getMethod("get", LivingEntity.class);
            isCrawlingMethod = capClass.getMethod("isCrawling");
            setCrawlingMethod = capClass.getMethod("setCrawling", boolean.class);
            available = true;
         } catch (Throwable var1) {
            available = false;
            getMethod = null;
            isCrawlingMethod = null;
            setCrawlingMethod = null;
         }
      }
   }

   private static Optional<Object> getCapability(Mob mob) {
      resolve();
      if (available && getMethod != null) {
         try {
            Object result = getMethod.invoke(null, mob);
            if (result instanceof Optional) {
               return (Optional<Object>)result;
            }
         } catch (Throwable var3) {
         }

         return Optional.empty();
      } else {
         return Optional.empty();
      }
   }

   public static boolean isCrawling(Mob mob) {
      return !ModCompat.CRAWLMOD_LOADED ? false : getCapability(mob).map(cap -> {
         try {
            if (isCrawlingMethod.invoke(cap) instanceof Boolean b && b) {
               return true;
            }

            return false;
         } catch (Throwable var3) {
            return false;
         }
      }).orElse(false);
   }

   public static void stopCrawling(Mob mob) {
      if (ModCompat.CRAWLMOD_LOADED) {
         getCapability(mob).ifPresent(cap -> {
            try {
               setCrawlingMethod.invoke(cap, false);
            } catch (Throwable var2) {
            }
         });
      }
   }
}
