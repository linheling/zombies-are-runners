package com.example.zombiepursuit;

import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieStepUp {
   /**
    * Step height for the "walk up a one-block step without jumping" ability.
    *
    * <p>Not 1.0: on Sable physics structures the sub-level collision probe
    * ({@code SubLevelEntityCollision#tryStepUp}) inflates the entity box by 0.1 (0.05 per side) and only tests
    * heights up to {@code maxUpStep()} in 0.0625 increments. At exactly 1.0 the highest probe height is 1.0, the
    * inflated box bottom sits at 0.95 and still overlaps the step's top face, so no free position is ever found
    * and the zombie stalls against the block instead of crossing it. 1.125 is the next Sable probe step (18 x 0.0625), so the probe reaches
    * 1.125 and clears a one-block step with margin; vanilla's own step logic is unaffected because it steps to the real
    * collider height rather than to this value.</p>
    */
   private static final float STEP_HEIGHT = 1.125F;

   private ZombieStepUp() {
   }

   @SubscribeEvent
   public static void onJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         apply(zombie);
      }
   }

   @SubscribeEvent
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && (zombie.tickCount & 31) == 0) {
         apply(zombie);
      }
   }

   private static void apply(Zombie zombie) {
      if ((Boolean)ZombiePursuitConfig.ENABLE_MOD.get() && (Boolean)ZombiePursuitConfig.ENABLE_EASY_STEP_UP.get()) {
         if (zombie.maxUpStep() < STEP_HEIGHT) {
            // 1.20.5 moved step height onto an attribute, so there is no setMaxUpStep anymore.
            net.minecraft.world.entity.ai.attributes.AttributeInstance step =
                    zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
            if (step != null) {
               step.setBaseValue(STEP_HEIGHT);
            }
         }
      }
   }
}
