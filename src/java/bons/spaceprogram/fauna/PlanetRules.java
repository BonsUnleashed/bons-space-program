package bons.spaceprogram.fauna;

import java.util.concurrent.atomic.AtomicLongArray;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Born in Chaos' spawn rules, answered for Cosmic Horizons planets. The mod's own rules (procedures) are
 * {@code gamerule && light rule && dimension == overworld && biome in #is_overworld / #terralith:all_terralith_biomes
 * && not deep dark / mushroom fields}, plus a world day-time floor for the lifestealer (228400) and the nightmare
 * stalker (61000). On a planet the dimension and biome parts can never pass, so this keeps everything else: the
 * gamerule, the light rule (open sky: raw light 4 or less; under cover: 0) and the day-time floor. Where the creatures
 * may appear is decided by this jar's spawn lists (Pluto only); everywhere else they have no spawn entry at all.
 */
public final class PlanetRules {
    public static final Logger LOG = LoggerFactory.getLogger("BonsPlanetFauna");
    public static final int DARK_VORTEX = 0;
    public static final int FALLEN_CHAOS_KNIGHT = 1;
    public static final int LIFESTEALER = 2;
    public static final int NIGHTMARE_STALKER = 3;
    private static final String[] NAMES = {"dark_vortex", "fallen_chaos_knight", "lifestealer", "nightmare_stalker"};
    private static final AtomicLongArray ASKED = new AtomicLongArray(NAMES.length);
    private static final AtomicLongArray PASSED = new AtomicLongArray(NAMES.length);

    private PlanetRules() {
    }

    /** The server level behind a spawn check (natural spawning passes the ServerLevel, chunk generation a WorldGenRegion). */
    public static Level level(LevelAccessor world) {
        if (world instanceof Level level) {
            return level;
        }
        if (world instanceof WorldGenLevel region) {
            return region.m_6018_();
        }
        return null;
    }

    private static volatile net.minecraft.world.entity.EntityType<?> cosmicCod;
    private static volatile boolean cosmicCodLooked;

    /** Alex's Mobs' cosmic cod, looked up once (null when Alex's Mobs is absent). */
    public static net.minecraft.world.entity.EntityType<?> cosmicCod() {
        if (!cosmicCodLooked) {
            net.minecraft.resources.ResourceLocation key = new net.minecraft.resources.ResourceLocation("alexsmobs", "cosmic_cod");
            cosmicCod = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.containsKey(key)
                    ? net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(key) : null;
            cosmicCodLooked = true;
        }
        return cosmicCod;
    }

    public static boolean isCosmicCod(net.minecraft.world.entity.Entity entity) {
        net.minecraft.world.entity.EntityType<?> cod = cosmicCod();
        return cod != null && entity.m_6095_() == cod;
    }

    /** True in a Cosmic Horizons dimension (the planets: namespace "cosmos"). */
    public static boolean onPlanet(LevelAccessor world) {
        Level level = level(world);
        return level != null && "cosmos".equals(level.m_46472_().m_135782_().m_135827_());
    }

    /** Born in Chaos' darkness rule, verbatim: under open sky raw light 4 or less, under cover 0. */
    public static boolean dark(LevelAccessor world, double x, double y, double z) {
        BlockPos pos = BlockPos.m_274561_(x, y, z);
        return world.m_46861_(BlockPos.m_274561_(x, y + 1.0, z)) ? world.m_46803_(pos) <= 4 : world.m_46803_(pos) <= 0;
    }

    /**
     * Born in Chaos' "spirits vanish under the sun" (DarcGonProcedure, every tick of a dark vortex): gamerule
     * disappearanceofSpiritsUndertheSun, open sky above, daytime by the world clock, no rain or thunder -> discarded.
     * Pluto has no sunlight but still a clock, so a vortex spawned there by day would vanish at once.
     */
    public static boolean vanishesUnderSun(LevelAccessor world, double x, double y, double z,
                                           GameRules.Key<GameRules.BooleanValue> rule) {
        Level level = level(world);
        return world.m_6106_().m_5470_().m_46207_(rule) && world.m_46861_(BlockPos.m_274561_(x, y + 1.0, z)) && level != null
                && level.m_46461_() && !world.m_6106_().m_6533_() && !world.m_6106_().m_6534_();
    }

    public static boolean answer(int creature, LevelAccessor world, double x, double y, double z,
                                 GameRules.Key<GameRules.BooleanValue> rule, long minDayTime) {
        boolean ok = world.m_6106_().m_5470_().m_46207_(rule) && world.m_8044_() >= minDayTime && dark(world, x, y, z);
        ASKED.incrementAndGet(creature);
        if (ok) {
            PASSED.incrementAndGet(creature);
        }
        return ok;
    }

    /** 2.6.18 (lane herds): animals that spawn in any light on a planet (data: tags/entity_types/fauna/any_light_on_planets). */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> ANY_LIGHT = net.minecraft.tags.TagKey.m_203882_(
            net.minecraft.core.registries.Registries.f_256939_, new net.minecraft.resources.ResourceLocation("bons_space_program", "fauna/any_light_on_planets"));

    private static volatile net.minecraft.world.entity.EntityType<?> shadowWalker;
    private static volatile net.minecraft.world.entity.EntityType<?> firelight;
    private static volatile boolean typesLooked;

    private static void lookTypes() {
        if (!typesLooked) {
            shadowWalker = type("betterend", "shadow_walker");
            firelight = type("born_in_chaos_v1", "firelight");
            typesLooked = true;
        }
    }

    private static net.minecraft.world.entity.EntityType<?> type(String ns, String path) {
        net.minecraft.resources.ResourceLocation key = new net.minecraft.resources.ResourceLocation(ns, path);
        return net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.containsKey(key)
                ? net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(key) : null;
    }

    /**
     * BetterEnd's shadow walker rule adds BCLib's onlyOnValidBlocks, which refuses Pluto's ground (census C1, midnight:
     * placement passed 1 of 1349, strays on the same ground 217 spawns). On Cosmic Horizons planets its placement is
     * decided by vanilla's monster rule instead (difficulty + darkness, the rule strays pass). A result another mod has
     * already set is left alone.
     */
    @SuppressWarnings("unchecked")
    public static void onPlacementCheck(net.minecraftforge.event.entity.living.MobSpawnEvent.SpawnPlacementCheck event) {
        lookTypes();
        if (shadowWalker == null || event.getEntityType() != shadowWalker || event.getResult() != net.minecraftforge.eventbus.api.Event.Result.DEFAULT
                || !onPlanet(event.getLevel())) {
            return;
        }
        boolean ok = net.minecraft.world.entity.monster.Monster.m_219013_(
                (net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.monster.Monster>) event.getEntityType(),
                event.getLevel(), event.getSpawnType(), event.getPos(), event.getRandom());
        event.setResult(ok ? net.minecraftforge.eventbus.api.Event.Result.ALLOW : net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    /**
     * Born in Chaos' firelight is a Monster, so its own spawn check wants darkness, and every planet's dimension type sets
     * monster_spawn_block_light_limit 0: on lava-lit Mercury it never passed (census C1: built 93, accepted 0). On
     * Cosmic Horizons planets the fire bug may spawn in any light; obstruction still applies. A result another mod has
     * already set is left alone.
     */
    public static void onPositionCheck(net.minecraftforge.event.entity.living.MobSpawnEvent.PositionCheck event) {
        lookTypes();
        net.minecraft.world.entity.Mob mob = event.getEntity();
        boolean fire = firelight != null && mob.m_6095_() == firelight;
        // 2.6.18 (space sweep 7, lane herds; wildlife_data X1 item 2): the animals of #bons_space_program:fauna/any_light_on_planets
        // (Glacio's day animals) spawn naturally in any light on a planet. Vanilla's Animal rule (PathfinderMob.checkSpawnRules:
        // the walk target value, the light minus 0.5 away from grass) needs light 10 on Glacio (ambient light 0.3), so they never
        // spawned at night and the night belonged to the Veilkits. Obstruction still applies; their placement rule (floor) too.
        boolean anyLight = !fire && mob.m_6095_().m_204039_(ANY_LIGHT) && (event.getSpawnType() == net.minecraft.world.entity.MobSpawnType.NATURAL
                || event.getSpawnType() == net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION);
        if (!fire && !anyLight || event.getResult() != net.minecraftforge.eventbus.api.Event.Result.DEFAULT
                || !onPlanet(event.getLevel())) {
            return;
        }
        event.setResult(mob.m_6914_(event.getLevel()) ? net.minecraftforge.eventbus.api.Event.Result.ALLOW
                : net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    public static String summary() {
        StringBuilder b = new StringBuilder("Born in Chaos planet spawn checks (passed/asked):");
        for (int i = 0; i < NAMES.length; i++) {
            b.append(' ').append(NAMES[i]).append('=').append(PASSED.get(i)).append('/').append(ASKED.get(i));
        }
        return b.toString();
    }
}
