package com.example.zombiepursuit;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import java.util.function.Supplier;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class DiscLoot {
   private DiscLoot() {
   }

   @SubscribeEvent
   public static void onLootTableLoad(LootTableLoadEvent event) {
      if ((Boolean)ZombiePursuitConfig.ENABLE_DISC_LOOT.get()) {
         ResourceLocation name = event.getName();
         Set<String> allowed = new HashSet<>((Collection<? extends String>)ZombiePursuitConfig.DISC_LOOT_TABLES.get());
         if (allowed.contains(name.toString())) {
            addDisc(
               event,
               ZombiePursuitItems.RE_YOUR_BRAINS_DISC,
               ((Double)ZombiePursuitConfig.RE_YOUR_BRAINS_DISC_CHANCE.get()).floatValue(),
               "re_your_brains_disc"
            );
            addDisc(event, ZombiePursuitItems.ONE_BAD_MAN_DISC, ((Double)ZombiePursuitConfig.ONE_BAD_MAN_DISC_CHANCE.get()).floatValue(), "one_bad_man_disc");
            addDisc(
               event, ZombiePursuitItems.MIDNIGHT_RIDE_DISC, ((Double)ZombiePursuitConfig.MIDNIGHT_RIDE_DISC_CHANCE.get()).floatValue(), "midnight_ride_disc"
            );
         }
      }
   }

   private static void addDisc(LootTableLoadEvent event, Supplier<Item> disc, float chance, String poolName) {
      if (!(chance <= 0.0F)) {
         event.getTable()
            .addPool(
               LootPool.lootPool()
                  .name("zombies_are_runners_" + poolName)
                  .setRolls(ConstantValue.exactly(1.0F))
                  .when(LootItemRandomChanceCondition.randomChance(chance))
                  .add(LootItem.lootTableItem((ItemLike)disc.get()))
                  .build()
            );
      }
   }
}
