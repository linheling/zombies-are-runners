package com.example.zombiepursuit;

import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ZombiePursuitSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, ZombiePursuitMod.ASSETS_ID);

    public static final Supplier<SoundEvent> ZOMBIE_AMBIENT = register("zombie_ambient");
    public static final Supplier<SoundEvent> ZOMBIE_RAGE = register("zombie_rage");
    public static final Supplier<SoundEvent> ZOMBIE_ALERT = register("zombie_alert");
    public static final Supplier<SoundEvent> ZOMBIE_HURT = register("zombie_hurt");
    public static final Supplier<SoundEvent> ZOMBIE_DEATH = register("zombie_death");
    public static final Supplier<SoundEvent> ZOMBIE_ATTACK = register("zombie_attack");
    public static final Supplier<SoundEvent> ZOMBIE_STEP_WALK = register("zombie_step_walk");
    public static final Supplier<SoundEvent> ZOMBIE_STEP_RUN = register("zombie_step_run");
    public static final Supplier<SoundEvent> ZOMBIE_IGNITE = register("zombie_ignite");
    public static final Supplier<SoundEvent> MEGA_MOB_INCOMING = registerFixedRange("mega_mob_incoming", 30.0F);
    public static final Supplier<SoundEvent> HORDE_THEME = register("horde_theme");
    public static final Supplier<SoundEvent> DESERT_HORDE_THEME = register("desert_horde_theme");
    public static final Supplier<SoundEvent> RAIN_HORDE_THEME = register("rain_horde_theme");
    public static final Supplier<SoundEvent> SWAMP_HORDE_THEME = register("swamp_horde_theme");
    public static final Supplier<SoundEvent> JUNGLE_HORDE_THEME = register("jungle_horde_theme");
    public static final Supplier<SoundEvent> FOREST_HORDE_THEME = register("forest_horde_theme");
    public static final Supplier<SoundEvent> COLD_HORDE_THEME = register("cold_horde_theme");
    public static final Supplier<SoundEvent> CEDA_DEFLATE = register("ceda_suit_deflate");
    public static final Supplier<SoundEvent> CLOWN_STEP = registerFixedRange("clown_step", 12.0F);
    public static final Supplier<SoundEvent> CLOWN_DAMAGED = registerFixedRange("clown_damaged", 14.0F);
    public static final Supplier<SoundEvent> CLOWN_THEME = register("not_a_laughing_matter");
    public static final Supplier<SoundEvent> BEATEN_THEME = register("zombies_rules");
    public static final Supplier<SoundEvent> RE_YOUR_BRAINS = register("re_your_brains");
    public static final Supplier<SoundEvent> MIDNIGHT_RIDE = register("midnight_ride");
    public static final Supplier<SoundEvent> ONE_BAD_MAN = register("one_bad_man");

    private ZombiePursuitSounds() {
    }

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }

    private static Supplier<SoundEvent> register(String name) {
        return SOUND_EVENTS.register(name,
                () -> SoundEvent.createVariableRangeEvent(id(name)));
    }

    private static Supplier<SoundEvent> registerFixedRange(String name, float range) {
        return SOUND_EVENTS.register(name,
                () -> SoundEvent.createFixedRangeEvent(id(name), range));
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ZombiePursuitMod.ASSETS_ID, path);
    }
}
