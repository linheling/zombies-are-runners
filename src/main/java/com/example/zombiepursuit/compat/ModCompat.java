package com.example.zombiepursuit.compat;

import net.neoforged.fml.ModList;

public final class ModCompat {
   public static final String CRAWLMOD_ID = "crawlmod";
   public static final boolean CRAWLMOD_LOADED = ModList.get().isLoaded("crawlmod");
   public static final String ENHANCEDAI_ID = "enhancedai";
   public static final boolean ENHANCEDAI_LOADED = ModList.get().isLoaded("enhancedai");

   private ModCompat() {
   }
}
