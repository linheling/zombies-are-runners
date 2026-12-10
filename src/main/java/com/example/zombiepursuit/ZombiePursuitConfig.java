package com.example.zombiepursuit;

import java.util.Arrays;
import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.Builder;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;

public final class ZombiePursuitConfig {
   public static final ModConfigSpec SPEC;
   public static final BooleanValue ENABLE_MOD;
   public static final ConfigValue<List<? extends String>> ZOMBIE_BEHAVIOR_ENTITIES;
   public static final ConfigValue<List<? extends String>> HUSK_BEHAVIOR_ENTITIES;
   public static final BooleanValue ENABLE_CHASING;
   public static final BooleanValue ENABLE_CLIMBING;
   public static final BooleanValue ENABLE_LEDGE_GRAB;
   public static final BooleanValue ENABLE_EASY_STEP_UP;
   public static final BooleanValue ENABLE_STRUCTURE_SUPPORT;
   public static final BooleanValue ENABLE_CRAWL_THROUGH_GAPS;
   public static final BooleanValue ENABLE_HEARING;
   public static final DoubleValue HEARING_BREAK_RADIUS;
   public static final DoubleValue HEARING_PLACE_RADIUS;
   public static final DoubleValue HEARING_RUN_RADIUS;
   public static final IntValue HEARING_RUN_INTERVAL_TICKS;
   public static final DoubleValue HEARING_LOCK_ON_RADIUS;
   public static final IntValue HEARING_INVESTIGATE_SECONDS;
   public static final BooleanValue ENABLE_GLASS_BREAKING;
   public static final BooleanValue ENABLE_BURNING_PANIC;
   public static final BooleanValue ENABLE_MELEE_ATTACKS;
   public static final BooleanValue ENABLE_MEGA_ALERT;
   public static final BooleanValue ENABLE_PARKOUR;
   public static final BooleanValue ENABLE_AGGRESSIVE_PATHFINDING;
   public static final BooleanValue ENABLE_DOOR_BREAKING;
   public static final BooleanValue CLEAR_SPAWN_WEAPONS;
   public static final BooleanValue ENABLE_HUMAN_SWIMMING;
   public static final BooleanValue ENABLE_VANILLA_RANGED_WEAPONS;
   public static final DoubleValue CALM_SPEED;
   public static final DoubleValue CHASE_SPEED;
   public static final DoubleValue BURNING_SPEED;
   public static final BooleanValue ENABLE_HORDE_MUSIC;
   public static final DoubleValue QUIET_MUSIC_VOLUME;
   public static final DoubleValue LOUD_MUSIC_VOLUME;
   public static final BooleanValue ENABLE_RIOT_ZOMBIE;
   public static final DoubleValue RIOT_ZOMBIE_SPAWN_CHANCE;
   public static final BooleanValue ENABLE_JIMMY_GIBBS;
   public static final DoubleValue JIMMY_GIBBS_SPAWN_CHANCE;
   public static final BooleanValue ENABLE_CEDA_ZOMBIE;
   public static final DoubleValue CEDA_ZOMBIE_SPAWN_CHANCE;
   public static final BooleanValue ENABLE_CLOWN_ZOMBIE;
   public static final DoubleValue CLOWN_ZOMBIE_SPAWN_CHANCE;
   public static final DoubleValue CLOWN_GATHER_RADIUS;
   public static final BooleanValue ENABLE_WORKER_ZOMBIE;
   public static final DoubleValue WORKER_ZOMBIE_SPAWN_CHANCE;
   public static final BooleanValue ENABLE_BEATEN_MUSIC;
   public static final IntValue BEATEN_MUSIC_ZOMBIES;
   public static final DoubleValue BEATEN_MUSIC_RADIUS;
   public static final DoubleValue BEATEN_MUSIC_VOLUME;
   public static final BooleanValue ENABLE_HUSK_CRAWL;
   public static final DoubleValue HUSK_STAND_UP_DISTANCE;
   public static final DoubleValue HUSK_CRAWL_SPEED_BONUS;
   public static final BooleanValue ENABLE_ENHANCED_ANIMATIONS;
   public static final BooleanValue ENABLE_SICK_ZOMBIES;
   public static final IntValue SICK_EPISODE_INTERVAL_SECONDS;
   public static final BooleanValue ENABLE_SICK_LIE_DOWN;
   public static final BooleanValue ENABLE_SICK_WALL_LEAN;
   public static final BooleanValue ENABLE_SICK_VOMIT;
   public static final BooleanValue ENABLE_SICK_SIT;
   public static final BooleanValue ENABLE_ZOMBIE_FIGHTS;
   public static final IntValue FIGHT_INTERVAL_SECONDS;
   public static final IntValue FIGHT_DURATION_SECONDS;
   public static final DoubleValue FIGHT_DAMAGE;
   public static final DoubleValue FIGHT_PLAYER_NOTICE_DISTANCE;
   public static final BooleanValue ENABLE_FALLEN_SURVIVOR;
   public static final DoubleValue FALLEN_SURVIVOR_SPAWN_CHANCE;
   public static final DoubleValue FALLEN_SURVIVOR_HEALTH_MULTIPLIER;
   public static final DoubleValue FALLEN_SURVIVOR_AGGRESSIVE_CHANCE;
   public static final DoubleValue FALLEN_SURVIVOR_FLEE_SPEED_MULTIPLIER;
   public static final DoubleValue FALLEN_SURVIVOR_FLEE_GIVE_UP_DISTANCE;
   public static final IntValue FALLEN_SURVIVOR_LOSE_SIGHT_TICKS;
   public static final BooleanValue ENABLE_LONG_MEMORY;
   public static final IntValue MEMORY_SECONDS;
   public static final DoubleValue MEMORY_DISTANCE;
   public static final BooleanValue ENABLE_DISC_LOOT;
   public static final DoubleValue RE_YOUR_BRAINS_DISC_CHANCE;
   public static final DoubleValue ONE_BAD_MAN_DISC_CHANCE;
   public static final DoubleValue MIDNIGHT_RIDE_DISC_CHANCE;
   public static final ConfigValue<List<? extends String>> DISC_LOOT_TABLES;
   public static final BooleanValue ENABLE_FLOW_FIELD;
   public static final IntValue FLOW_FIELD_RADIUS;
   public static final IntValue FLOW_FIELD_MAX_NODES;
   public static final IntValue FLOW_FIELD_MIN_REBUILD_TICKS;
   public static final IntValue FLOW_FIELD_RESCAN_TICKS;
   public static final BooleanValue DEBUG_FLOW_FIELD;
   public static final BooleanValue ENABLE_PATH_BUDGET;
   public static final DoubleValue PATH_BUDGET_MULTIPLIER;
   public static final IntValue PATH_BUDGET_STALL_TICKS;
   public static final BooleanValue DEBUG_PATH_BUDGET;

   private ZombiePursuitConfig() {
   }

   static {
      Builder builder = new Builder();
      builder.push("general");
      ENABLE_MOD = builder.comment("Master switch: enable all Zombies Are Runners behavior.").define("enableMod", true);
      ZOMBIE_BEHAVIOR_ENTITIES = builder.comment(
            new String[]{
               "Whitelist: only these entity IDs get runner skills.",
               "Empty list = every entity that extends Zombie.",
               "Examples: minecraft:zombie, minecraft:husk, minecraft:drowned."
            }
         )
         .defineList("zombieBehaviorEntities", List.of(), o -> o instanceof String);
      HUSK_BEHAVIOR_ENTITIES = builder.comment(new String[]{"Entity IDs with husk-like behavior (sand splash, Jimmy).", "Empty list = only minecraft:husk."})
         .defineList("huskBehaviorEntities", List.of(), o -> o instanceof String);
      builder.pop();
      builder.push("abilities");
      ENABLE_CHASING = builder.comment("Enable zombie chasing behavior.").define("enableChasing", true);
      ENABLE_CLIMBING = builder.comment("Enable climbing fences, walls and iron bars.").define("enableClimbing", true);
      ENABLE_LEDGE_GRAB = builder.comment("Enable jumping to and grabbing higher ledges.").define("enableLedgeGrab", true);
      ENABLE_EASY_STEP_UP = builder.comment("Zombies walk up a one-block step without jumping (step height 1.125 instead of 0.6).")
         .define("enableEasyStepUp", true);
      ENABLE_STRUCTURE_SUPPORT = builder
         .comment("Treat Sable physics-structure (sub-level) blocks like world blocks for climbing, ledge grab, parkour and sight.")
         .comment("Requires Sable to be installed; without it this option does nothing.")
         .define("enableStructureSupport", true);
      ENABLE_CRAWL_THROUGH_GAPS = builder
         .comment("Zombies crouch and crawl through 1 or 1.5 block high openings instead of getting stuck at them.")
         .comment("Uses the husk crawl pose and hitbox; applies to every zombie, not just husks.")
         .define("enableCrawlThroughGaps", true);
      ENABLE_GLASS_BREAKING = builder.comment("Enable zombies breaking glass while chasing.").define("enableGlassBreaking", true);
      ENABLE_BURNING_PANIC = builder.comment("Enable zombies panicking while burning.").define("enableBurningPanic", true);
      ENABLE_MELEE_ATTACKS = builder.comment("Enable custom zombie melee attack timing.").define("enableMeleeAttacks", true);
      ENABLE_MEGA_ALERT = builder.comment("Enable mega mob incoming alert.").define("enableMegaAlert", true);
      ENABLE_PARKOUR = builder.comment("Enable parkour while chasing.").define("enableParkour", true);
      ENABLE_AGGRESSIVE_PATHFINDING = builder.comment("Enable aggressive pathfinding.").define("enableAggressivePathfinding", true);
      ENABLE_DOOR_BREAKING = builder.comment("Enable door breaking on any difficulty.").define("enableDoorBreaking", true);
      CLEAR_SPAWN_WEAPONS = builder.comment("Strip weapons when a zombie spawns.").define("clearSpawnWeapons", true);
      builder.pop();
      builder.push("hearing");
      ENABLE_HEARING = builder
         .comment("Zombies are drawn to noise: breaking, placing and sprinting attract them even without line of sight.")
         .define("enableHearing", true);
      HEARING_BREAK_RADIUS = builder.comment("Radius (blocks) in which breaking a block is heard.")
         .defineInRange("breakRadius", 24.0, 4.0, 64.0);
      HEARING_PLACE_RADIUS = builder.comment("Radius (blocks) in which placing a block is heard.")
         .defineInRange("placeRadius", 18.0, 4.0, 64.0);
      HEARING_RUN_RADIUS = builder.comment("Radius (blocks) in which a sprinting player is heard.")
         .defineInRange("runRadius", 12.0, 4.0, 64.0);
      HEARING_RUN_INTERVAL_TICKS = builder.comment("How often (ticks) a sprinting player emits a footstep noise.")
         .defineInRange("runIntervalTicks", 10, 2, 40);
      HEARING_LOCK_ON_RADIUS = builder
         .comment("Within this radius the noise is close enough for a zombie to lock on to the source directly;")
         .comment("beyond it the zombie only walks over to investigate the spot.")
         .defineInRange("lockOnRadius", 12.0, 2.0, 48.0);
      HEARING_INVESTIGATE_SECONDS = builder.comment("How long (seconds) a zombie keeps investigating a noise it could not see.")
         .defineInRange("investigateSeconds", 8, 2, 30);
      builder.pop();
      builder.push("notInLeft4Dead");
      ENABLE_HUMAN_SWIMMING = builder.comment("Player-like swimming; do not convert into Drowned.").define("enableHumanSwimming", false);
      ENABLE_VANILLA_RANGED_WEAPONS = builder.comment("Zombies can use bows, crossbows and throw a trident.").define("enableVanillaRangedWeapons", false);
      builder.pop();
      builder.push("movement");
      CALM_SPEED = builder.defineInRange("calmSpeed", 0.11, 0.05, 1.0);
      CHASE_SPEED = builder.defineInRange("chaseSpeed", 0.38, 0.05, 1.0);
      BURNING_SPEED = builder.defineInRange("burningSpeed", 0.2, 0.05, 1.0);
      builder.pop();
      builder.push("hordeMusic");
      ENABLE_HORDE_MUSIC = builder.define("enableHordeMusic", true);
      QUIET_MUSIC_VOLUME = builder.defineInRange("quietMusicVolume", 0.4, 0.0, 1.0);
      LOUD_MUSIC_VOLUME = builder.defineInRange("loudMusicVolume", 0.75, 0.0, 1.0);
      builder.pop();
      builder.push("riotZombie");
      ENABLE_RIOT_ZOMBIE = builder.define("enableRiotZombie", true);
      RIOT_ZOMBIE_SPAWN_CHANCE = builder.defineInRange("riotZombieSpawnChance", 0.05, 0.0, 1.0);
      builder.pop();
      builder.push("jimmyGibbsJunior");
      ENABLE_JIMMY_GIBBS = builder.define("enableJimmyGibbsJunior", true);
      JIMMY_GIBBS_SPAWN_CHANCE = builder.defineInRange("jimmyGibbsSpawnChance", 0.01, 0.0, 1.0);
      builder.pop();
      builder.push("cedaZombie");
      ENABLE_CEDA_ZOMBIE = builder.define("enableCedaZombie", true);
      CEDA_ZOMBIE_SPAWN_CHANCE = builder.defineInRange("cedaZombieSpawnChance", 0.05, 0.0, 1.0);
      builder.pop();
      builder.push("clownZombie");
      builder.comment("Taiga clown: attracts inactive undead while chasing; replaces horde music.");
      ENABLE_CLOWN_ZOMBIE = builder.comment("Enable clown zombies in taiga biomes.").define("enableClownZombie", true);
      CLOWN_ZOMBIE_SPAWN_CHANCE = builder.comment("Chance for a taiga zombie to become a clown (default 10%).")
         .defineInRange("clownZombieSpawnChance", 0.1, 0.0, 1.0);
      CLOWN_GATHER_RADIUS = builder.comment("Radius in which inactive undead run to an aggressive clown.").defineInRange("clownGatherRadius", 30.0, 4.0, 64.0);
      builder.pop();
      builder.push("workerZombie");
      ENABLE_WORKER_ZOMBIE = builder.comment("Enable worker zombies (anywhere, own skin, not attracted by clown).").define("enableWorkerZombie", true);
      WORKER_ZOMBIE_SPAWN_CHANCE = builder.comment("Chance for a zombie to become a worker (default 8%).")
         .defineInRange("workerZombieSpawnChance", 0.08, 0.0, 1.0);
      builder.pop();
      builder.push("beatenMusic");
      builder.comment("Quiet theme (zombies_rules) for a player who is being beaten by a group of zombies.");
      ENABLE_BEATEN_MUSIC = builder.comment("Enable the zombies_rules music.").define("enableBeatenMusic", true);
      BEATEN_MUSIC_ZOMBIES = builder.comment("How many zombies must be on the player at once.").defineInRange("beatenMusicZombies", 5, 2, 50);
      BEATEN_MUSIC_RADIUS = builder.comment("Zombies targeting the player closer than this many blocks count as beating him.")
         .defineInRange("beatenMusicRadius", 4.0, 1.5, 16.0);
      BEATEN_MUSIC_VOLUME = builder.comment("Music volume (kept quiet on purpose).").defineInRange("beatenMusicVolume", 0.25, 0.0, 1.0);
      builder.pop();
      builder.push("husk");
      builder.comment("Husks run at the player on all fours (1 block tall) and stand up to hit.");
      ENABLE_HUSK_CRAWL = builder.comment("Enable the on-all-fours run.").define("enableHuskCrawl", true);
      HUSK_STAND_UP_DISTANCE = builder.comment(
            "Stand up when the target is closer than this many blocks (1.0 = at the last moment). Husks crawl at any distance farther than this."
         )
         .defineInRange("huskStandUpDistance", 1.0, 0.5, 32.0);
      HUSK_CRAWL_SPEED_BONUS = builder.comment("Extra speed while running on all fours (0.4 = +40%).").defineInRange("huskCrawlSpeedBonus", 0.4, 0.0, 2.0);
      builder.pop();
      builder.push("animations");
      ENABLE_ENHANCED_ANIMATIONS = builder.comment(
            "Sick shamble when calm (sway, drooped head, loose arms, dragging leg) and a leaning, twisting sprint when chasing. Client side."
         )
         .define("enableEnhancedAnimations", true);
      builder.pop();
      builder.push("sickZombies");
      builder.comment("Idle zombies sometimes have a sick episode: clutch their stomach, grab their head, lean on a wall, collapse or throw up.");
      ENABLE_SICK_ZOMBIES = builder.comment("Enable sick episodes for idle zombies.").define("enableSickZombies", true);
      SICK_EPISODE_INTERVAL_SECONDS = builder.comment("Average time between episodes of one idle zombie, in seconds.")
         .defineInRange("sickEpisodeIntervalSecondsV3", 22, 3, 600);
      ENABLE_SICK_LIE_DOWN = builder.comment("Zombies may collapse and lie on the ground for a while.").define("enableSickLieDown", true);
      ENABLE_SICK_WALL_LEAN = builder.comment("Zombies next to a wall may lean on it to keep their balance.").define("enableSickWallLean", true);
      ENABLE_SICK_VOMIT = builder.comment("Zombies may throw up (pixel vomit particles).").define("enableSickVomit", true);
      ENABLE_SICK_SIT = builder.comment("Zombies may sit down on the ground for a while and get up heavily.").define("enableSickSit", true);
      builder.pop();
      builder.push("zombieFights");
      builder.comment("Now and then two idle zombies brawl. They stop as soon as they notice a player.");
      ENABLE_ZOMBIE_FIGHTS = builder.comment("Enable zombie vs zombie fights.").define("enableZombieFights", true);
      FIGHT_INTERVAL_SECONDS = builder.comment("Average time (seconds) between fights of one idle zombie that has a neighbour.")
         .defineInRange("fightIntervalSeconds", 400, 10, 3600);
      FIGHT_DURATION_SECONDS = builder.comment("Max length of one fight in seconds.").defineInRange("fightDurationSeconds", 12, 3, 60);
      FIGHT_DAMAGE = builder.comment("Max damage per hit between fighting zombies (fighters never kill each other).")
         .defineInRange("fightDamage", 1.0, 0.0, 6.0);
      FIGHT_PLAYER_NOTICE_DISTANCE = builder.comment("A fight ends (and the fighters turn on the player) when a visible player is closer than this.")
         .defineInRange("fightPlayerNoticeDistance", 24.0, 4.0, 64.0);
      builder.pop();
      builder.push("fallenSurvivor");
      builder.comment("Fallen survivor: 3x HP, fireproof, ignores pipe bombs and bile, drops a pipe bomb and a molotov, runs away from players.");
      ENABLE_FALLEN_SURVIVOR = builder.comment("Enable fallen survivor zombies.").define("enableFallenSurvivor", true);
      FALLEN_SURVIVOR_SPAWN_CHANCE = builder.comment("Chance for a zombie to become a fallen survivor (default 4%).")
         .defineInRange("fallenSurvivorSpawnChance", 0.04, 0.0, 1.0);
      FALLEN_SURVIVOR_HEALTH_MULTIPLIER = builder.comment("Max health multiplier compared to a normal zombie.")
         .defineInRange("fallenSurvivorHealthMultiplier", 3.0, 1.0, 50.0);
      FALLEN_SURVIVOR_AGGRESSIVE_CHANCE = builder.comment(
            "When a player is spotted: chance to attack (and flee once hurt). Otherwise it flees right away. Default 50/50."
         )
         .defineInRange("fallenSurvivorAggressiveChance", 0.5, 0.0, 1.0);
      FALLEN_SURVIVOR_FLEE_SPEED_MULTIPLIER = builder.comment("Flee speed relative to chase speed.")
         .defineInRange("fallenSurvivorFleeSpeedMultiplier", 1.0, 0.1, 3.0);
      FALLEN_SURVIVOR_FLEE_GIVE_UP_DISTANCE = builder.comment("Stop fleeing when the player is farther than this many blocks.")
         .defineInRange("fallenSurvivorFleeGiveUpDistance", 48.0, 16.0, 128.0);
      FALLEN_SURVIVOR_LOSE_SIGHT_TICKS = builder.comment(
            "Stop fleeing after this many ticks without line of sight to the player (and 12+ blocks away). 20 ticks = 1 second."
         )
         .defineInRange("fallenSurvivorLoseSightTicks", 100, 20, 600);
      builder.pop();
      builder.push("memory");
      builder.comment("Zombies keep hunting a player they can no longer see (vanilla forgets after ~3 seconds).");
      ENABLE_LONG_MEMORY = builder.comment("Enable long target memory.").define("enableLongMemory", true);
      MEMORY_SECONDS = builder.comment("How long (seconds) a zombie keeps chasing a player it cannot see. 0 = never forget (while within memoryDistance).")
         .defineInRange("memorySeconds", 300, 0, 86400);
      MEMORY_DISTANCE = builder.comment(
            "Max distance (blocks) at which a zombie still remembers the player. Vanilla is 35. Bigger values = heavier pathfinding."
         )
         .defineInRange("memoryDistance", 64.0, 16.0, 128.0);
      builder.pop();
      builder.push("discLoot");
      ENABLE_DISC_LOOT = builder.comment("Add the music discs to dungeon chests.").define("enableDiscLoot", true);
      RE_YOUR_BRAINS_DISC_CHANCE = builder.comment("Chance per chest to contain the Re: Your Brains disc (default 3%).")
         .defineInRange("reYourBrainsChance", 0.03, 0.0, 1.0);
      ONE_BAD_MAN_DISC_CHANCE = builder.comment("Chance per chest to contain the One Bad Man disc (default 1%).")
         .defineInRange("oneBadManChance", 0.01, 0.0, 1.0);
      MIDNIGHT_RIDE_DISC_CHANCE = builder.comment("Chance per chest to contain the Midnight Ride disc (default 1%).")
         .defineInRange("midnightRideChance", 0.01, 0.0, 1.0);
      DISC_LOOT_TABLES = builder.comment("Loot tables (chests) that can contain the discs.")
         .defineList(
            "lootTables",
            Arrays.asList(
               "minecraft:chests/simple_dungeon",
               "minecraft:chests/abandoned_mineshaft",
               "minecraft:chests/stronghold_corridor",
               "minecraft:chests/stronghold_crossing",
               "minecraft:chests/stronghold_library",
               "minecraft:chests/desert_pyramid",
               "minecraft:chests/jungle_temple",
               "minecraft:chests/woodland_mansion",
               "minecraft:chests/ancient_city",
               "minecraft:chests/ancient_city_ice_box",
               "minecraft:chests/nether_bridge",
               "minecraft:chests/bastion_treasure",
               "minecraft:chests/bastion_other",
               "minecraft:chests/bastion_bridge",
               "minecraft:chests/bastion_hoglin_stable",
               "minecraft:chests/end_city_treasure",
               "minecraft:chests/pillager_outpost"
            ),
            o -> o instanceof String
         );
      builder.pop();
      builder.push("flowfield");
      builder.comment("EXPERIMENTAL: replace the per-zombie A* dispatch with one shared distance field");
      builder.comment("rooted at the player, refreshed on a quantised anchor. Off by default: the field is only a");
      builder.comment("routing layer, and the vanilla melee goal still owns the last few blocks and the damage.");
      ENABLE_FLOW_FIELD = builder.comment("Steer chasing zombies from a shared flow field instead of their own A* search.")
         .define("enableFlowField", false);
      FLOW_FIELD_RADIUS = builder
         .comment("Half-extent (blocks) of the field box around the player. Field node count grows with its square;")
         .comment("a rebuild covers this whole box, so a bigger radius only pays off with more zombies inside it.")
         .defineInRange("flowFieldRadius", 32, 8, 96);
      FLOW_FIELD_MAX_NODES = builder.comment("Hard cap on nodes expanded per rebuild. Reaching it truncates the field, never stalls it.")
         .defineInRange("flowFieldMaxNodes", 12000, 1000, 200000);
      FLOW_FIELD_MIN_REBUILD_TICKS = builder
         .comment("Minimum ticks between two rebuilds. This is the amortisation knob: a rebuild costs the whole box,")
         .comment("and smaller values make the field approach (and eventually exceed) the cost it replaces.")
         .defineInRange("flowFieldMinRebuildTicks", 4, 1, 100);
      FLOW_FIELD_RESCAN_TICKS = builder.comment("How long (ticks) a zombie keeps a route before asking the field for a new one.")
         .defineInRange("flowFieldRescanTicks", 20, 5, 200);
      DEBUG_FLOW_FIELD = builder.comment("Log flow field counters (builds / expansions / steers / fallbacks) every 200 ticks.")
         .define("debugFlowField", false);
      builder.pop();
      builder.push("pathing");
      builder.comment("Pathfinder budget scaling. NeoForge bakes maxVisitedNodes = floor(FOLLOW_RANGE * 16) into each");
      builder.comment("zombie's PathFinder once (560 nodes for FOLLOW_RANGE 35); this shrinks it for zombies whose");
      builder.comment("searches keep failing to reach their target, instead of shortening the hunting range itself.");
      ENABLE_PATH_BUDGET = builder
         .comment("Scale the pathfinder node budget down for zombies that keep failing to reach their target.")
         .define("enablePathBudgetScaling", true);
      PATH_BUDGET_MULTIPLIER = builder
         .comment("Multiplier applied while stalled. 0.686 turns 560 nodes into 384 (the value measured in HANDOVER §4.12:")
         .comment("block queries per search -5.9%, tick CPU -7.4%). 1.0 disables the effect.")
         .defineInRange("pathBudgetMultiplier", 0.686, 0.3, 1.0);
      PATH_BUDGET_STALL_TICKS = builder
         .comment("How long (ticks) a chasing zombie may make no progress before its budget drops. Progress is measured")
         .comment("as distance travelled, so a long but walkable path is never punished, and the scripted movement")
         .comment("phases (climbing, ledge grab, parkour, crawl, duck, swim, sick) are exempt.")
         .defineInRange("pathBudgetStallTicks", 60, 20, 400);
      DEBUG_PATH_BUDGET = builder.comment("Log every budget engage/release.").define("debugPathBudget", false);
      builder.pop();
      SPEC = builder.build();
   }
}