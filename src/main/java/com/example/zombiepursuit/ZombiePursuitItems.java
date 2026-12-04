package com.example.zombiepursuit;

import java.util.function.Supplier;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Music discs.
 *
 * <p>1.21 dropped {@code RecordItem}: a "record" is now a plain {@link Item} carrying the
 * {@link DataComponents#JUKEBOX_PLAYABLE} component, which points at a {@link JukeboxSong} registry entry
 * defined by datapack JSON ({@code data/zombie_pursuit/jukebox_song/*.json}). Length, comparator output and
 * description therefore live in data, not in code — keep the two in sync with the constants below.</p>
 */
public final class ZombiePursuitItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(ZombiePursuitMod.ASSETS_ID);

    public static final int RE_YOUR_BRAINS_COMPARATOR = 13;
    public static final int MIDNIGHT_RIDE_COMPARATOR = 14;
    public static final int ONE_BAD_MAN_COMPARATOR = 15;

    public static final int RE_YOUR_BRAINS_LENGTH_TICKS = 5652;
    public static final int MIDNIGHT_RIDE_LENGTH_TICKS = 3821;
    public static final int ONE_BAD_MAN_LENGTH_TICKS = 3642;

    public static final ResourceKey<JukeboxSong> RE_YOUR_BRAINS_SONG = song("re_your_brains");
    public static final ResourceKey<JukeboxSong> MIDNIGHT_RIDE_SONG = song("midnight_ride");
    public static final ResourceKey<JukeboxSong> ONE_BAD_MAN_SONG = song("one_bad_man");

    public static final DeferredItem<Item> RE_YOUR_BRAINS_DISC =
            disc("re_your_brains_disc", RE_YOUR_BRAINS_SONG);
    public static final DeferredItem<Item> MIDNIGHT_RIDE_DISC =
            disc("midnight_ride_disc", MIDNIGHT_RIDE_SONG);
    public static final DeferredItem<Item> ONE_BAD_MAN_DISC =
            disc("one_bad_man_disc", ONE_BAD_MAN_SONG);

    private ZombiePursuitItems() {
    }

    private static ResourceKey<JukeboxSong> song(String name) {
        return ResourceKey.create(Registries.JUKEBOX_SONG,
                ResourceLocation.fromNamespaceAndPath(ZombiePursuitMod.ASSETS_ID, name));
    }

    private static DeferredItem<Item> disc(String name, ResourceKey<JukeboxSong> song) {
        return ITEMS.register(name, () -> new Item(new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.RARE)
                .jukeboxPlayable(song)));
    }

    /** Playback length in ticks of one of our discs, or {@code -1} for anything else. */
    public static int lengthOf(Item item) {
        if (item == RE_YOUR_BRAINS_DISC.get()) {
            return RE_YOUR_BRAINS_LENGTH_TICKS;
        }
        if (item == MIDNIGHT_RIDE_DISC.get()) {
            return MIDNIGHT_RIDE_LENGTH_TICKS;
        }
        return item == ONE_BAD_MAN_DISC.get() ? ONE_BAD_MAN_LENGTH_TICKS : -1;
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    public static void onBuildTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(RE_YOUR_BRAINS_DISC.get());
            event.accept(MIDNIGHT_RIDE_DISC.get());
            event.accept(ONE_BAD_MAN_DISC.get());
        }
    }

    public static Supplier<Item> reYourBrainsDisc() {
        return RE_YOUR_BRAINS_DISC;
    }
}
