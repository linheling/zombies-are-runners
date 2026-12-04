package com.example.zombiepursuit;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Clientbound effects channel.
 *
 * <p>1.20.1 used a {@code SimpleChannel} with hand rolled encode/decode. NeoForge 1.21.1 wants
 * {@link CustomPacketPayload} records with a {@link StreamCodec}, registered through
 * {@link RegisterPayloadHandlersEvent}.</p>
 *
 * <p>The handlers do not touch client classes directly: they push into the {@link ClientHooks} sinks, which
 * the client bootstrap fills in. That keeps this class loadable on a dedicated server.</p>
 */
public final class ZombiePursuitNetwork {
    /** Bumped whenever the payload layout changes; clients on another version are rejected. */
    private static final String PROTOCOL_VERSION = "3";

    private ZombiePursuitNetwork() {
    }

    // ---------------------------------------------------------------- payloads

    public record SandSplashPayload(boolean oil) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<SandSplashPayload> TYPE =
                new CustomPacketPayload.Type<>(id("sand_splash"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SandSplashPayload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, SandSplashPayload::oil, SandSplashPayload::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record HordeMusicPayload(int tier) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<HordeMusicPayload> TYPE =
                new CustomPacketPayload.Type<>(id("horde_music"));

        public static final StreamCodec<RegistryFriendlyByteBuf, HordeMusicPayload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, HordeMusicPayload::tier, HordeMusicPayload::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ClownMusicPayload(boolean playing) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ClownMusicPayload> TYPE =
                new CustomPacketPayload.Type<>(id("clown_music"));

        public static final StreamCodec<RegistryFriendlyByteBuf, ClownMusicPayload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, ClownMusicPayload::playing, ClownMusicPayload::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record BeatenMusicPayload(boolean playing) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<BeatenMusicPayload> TYPE =
                new CustomPacketPayload.Type<>(id("beaten_music"));

        public static final StreamCodec<RegistryFriendlyByteBuf, BeatenMusicPayload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, BeatenMusicPayload::playing, BeatenMusicPayload::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ---------------------------------------------------------------- registration

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToClient(SandSplashPayload.TYPE, SandSplashPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientHooks.sandSplash.accept(payload.oil())));
        registrar.playToClient(HordeMusicPayload.TYPE, HordeMusicPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientHooks.hordeMusic.accept(payload.tier())));
        registrar.playToClient(ClownMusicPayload.TYPE, ClownMusicPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientHooks.clownMusic.accept(payload.playing())));
        registrar.playToClient(BeatenMusicPayload.TYPE, BeatenMusicPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientHooks.beatenMusic.accept(payload.playing())));
    }

    // ---------------------------------------------------------------- senders

    public static void sendSandSplash(ServerPlayer player, boolean oil) {
        PacketDistributor.sendToPlayer(player, new SandSplashPayload(oil));
    }

    public static void sendHordeMusic(ServerPlayer player, int tier) {
        PacketDistributor.sendToPlayer(player, new HordeMusicPayload(tier));
    }

    public static void sendClownMusic(ServerPlayer player, boolean playing) {
        PacketDistributor.sendToPlayer(player, new ClownMusicPayload(playing));
    }

    public static void sendBeatenMusic(ServerPlayer player, boolean playing) {
        PacketDistributor.sendToPlayer(player, new BeatenMusicPayload(playing));
    }

    // ---------------------------------------------------------------- client sinks

    /**
     * Filled in by the client bootstrap. Default no-ops so the class is safe to load on a dedicated server.
     */
    public static final class ClientHooks {
        public static Consumer<Boolean> sandSplash = oil -> {
        };
        public static IntConsumer hordeMusic = tier -> {
        };
        public static Consumer<Boolean> clownMusic = playing -> {
        };
        public static Consumer<Boolean> beatenMusic = playing -> {
        };

        private ClientHooks() {
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ZombiePursuitMod.ASSETS_ID, path);
    }
}
