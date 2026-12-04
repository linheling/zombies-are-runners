package com.example.zombiepursuit;

import java.util.function.Supplier;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Per-entity state for the port.
 *
 * <p>1.20.1 Forge handed out a free-form {@code getPersistentData()} {@link CompoundTag} plus a runtime
 * {@code SynchedEntityData#define} hack for the values the client has to read. Neither survives into NeoForge
 * 1.21.1, so both are modelled as {@linkplain AttachmentType data attachments}:</p>
 *
 * <ul>
 *   <li>{@link #STATE} — server-side scratch/behaviour state, serialized with the entity (never synced).</li>
 *   <li>{@link #SYNCED} — the {@linkplain ZombieChannel channel} values, serialized <em>and</em> synced, so
 *       renderers and animations can read them on the client.</li>
 * </ul>
 *
 * <p>Keeping {@code STATE} as a {@link CompoundTag} means every behaviour class keeps the original NBT keys
 * verbatim; only the accessor call site changes ({@code entity.getPersistentData()} becomes {@link #of(Entity)}).</p>
 */
public final class ZombiePursuitData {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ZombiePursuitMod.MOD_ID);

    /** Server-side scratch state, serialized with the entity (was Forge's {@code getPersistentData()}). */
    public static final Supplier<AttachmentType<CompoundTag>> STATE = ATTACHMENTS.register("state",
            () -> AttachmentType.<CompoundTag>builder((java.util.function.Supplier<CompoundTag>) CompoundTag::new)
                    .serialize(CompoundTag.CODEC)
                    .build());

    /** Channel values: serialized with the entity and mirrored to tracking clients. */
    public static final Supplier<AttachmentType<CompoundTag>> SYNCED = ATTACHMENTS.register("synced",
            () -> AttachmentType.<CompoundTag>builder((java.util.function.Supplier<CompoundTag>) CompoundTag::new)
                    .serialize(CompoundTag.CODEC)
                    .sync(ByteBufCodecs.COMPOUND_TAG)
                    .build());

    private ZombiePursuitData() {
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    /** Replacement for {@code entity.getPersistentData()}. */
    public static CompoundTag of(Entity entity) {
        return entity.getData(STATE);
    }

    /** Replacement for {@code entity.getEntityData()} when used as a {@link ZombieChannel} container. */
    public static Sync synced(Entity entity) {
        return new Sync(entity);
    }

    /**
     * Facade with the same shape as the old {@code SynchedEntityData} calls ({@code hasItem} / {@code define} /
     * {@code get} / {@code set}) so the ported call sites stay recognisable.
     */
    public static final class Sync {
        private final Entity entity;

        private Sync(Entity entity) {
            this.entity = entity;
        }

        public <T> boolean hasItem(ZombieChannel<T> channel) {
            return entity.getData(SYNCED).contains(channel.key);
        }

        public <T> void define(ZombieChannel<T> channel, T value) {
            CompoundTag tag = entity.getData(SYNCED);
            if (!tag.contains(channel.key)) {
                write(tag, channel, value);
            }
        }

        public <T> T get(ZombieChannel<T> channel) {
            CompoundTag tag = entity.getData(SYNCED);
            if (!tag.contains(channel.key)) {
                return channel.defaultValue;
            }
            if (channel.defaultValue instanceof Boolean) {
                return (T) Boolean.valueOf(tag.getBoolean(channel.key));
            }
            if (channel.defaultValue instanceof Integer) {
                return (T) Integer.valueOf(tag.getInt(channel.key));
            }
            return channel.defaultValue;
        }

        public <T> void set(ZombieChannel<T> channel, T value) {
            // Behaviour code writes these every tick (e.g. the chase flag); only touch the attachment when the
            // value actually changes, otherwise NeoForge would push a sync packet per zombie per tick.
            if (java.util.Objects.equals(get(channel), value)) {
                return;
            }
            // Copy before storing so the attachment actually changes and NeoForge sends the sync packet.
            CompoundTag tag = entity.getData(SYNCED).copy();
            write(tag, channel, value);
            entity.setData(SYNCED, tag);
        }

        private <T> void write(CompoundTag tag, ZombieChannel<T> channel, T value) {
            if (value instanceof Boolean) {
                tag.putBoolean(channel.key, (Boolean) value);
            } else if (value instanceof Integer) {
                tag.putInt(channel.key, (Integer) value);
            }
        }
    }
}
