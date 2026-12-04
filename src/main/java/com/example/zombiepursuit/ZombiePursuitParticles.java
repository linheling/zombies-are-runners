package com.example.zombiepursuit;

import java.util.function.Supplier;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ZombiePursuitParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, ZombiePursuitMod.ASSETS_ID);

    public static final Supplier<SimpleParticleType> VOMIT =
            PARTICLES.register("vomit", () -> new SimpleParticleType(false));

    private ZombiePursuitParticles() {
    }

    public static void register(IEventBus modBus) {
        PARTICLES.register(modBus);
    }
}
