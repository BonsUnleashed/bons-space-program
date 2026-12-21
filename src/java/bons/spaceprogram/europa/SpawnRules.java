package bons.spaceprogram.europa;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Spawn placement predicates (registered with SpawnPlacementRegisterEvent, REPLACE). Vanilla's fish rule only allows
 * the 13 blocks under sea level; these rules use depth bands, water room and darkness instead. Natural and
 * chunk-generation spawns get the full checks; spawners only need water. Cheap tests come first; the Hollow Lurker's
 * entity search only runs after its 1-in-N rarity roll.
 */
public final class SpawnRules {
    private SpawnRules() {
    }

    public static boolean water(LevelAccessor level, BlockPos pos) {
        return level.m_6425_(pos).m_205070_(FluidTags.f_13131_);                    // getFluidState(pos).is(WATER)
    }

    public static boolean natural(MobSpawnType reason) {
        return reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION;
    }

    public static boolean band(BlockPos pos, ForgeConfigSpec.IntValue min, ForgeConfigSpec.IntValue max) {
        int y = pos.m_123342_();
        return y >= min.get() && y <= max.get();
    }

    public static boolean dark(ServerLevelAccessor level, BlockPos pos) {
        return level.m_45517_(LightLayer.SKY, pos) <= EuropaConfig.MAX_SKY_LIGHT.get();   // getBrightness(SKY, pos)
    }

    /** Water r blocks away in the four horizontal directions and 2 blocks above and below. */
    public static boolean openWater(LevelAccessor level, BlockPos pos, int r) {
        return water(level, pos.m_122030_(r)) && water(level, pos.m_122025_(r)) && water(level, pos.m_122020_(r))
                && water(level, pos.m_122013_(r)) && water(level, pos.m_6630_(2)) && water(level, pos.m_6625_(2));
    }

    /** A sturdy floor within `depth` blocks below pos, with only water in between. */
    public static boolean floorBelow(LevelAccessor level, BlockPos pos, int depth) {
        BlockPos.MutableBlockPos p = pos.m_122032_();
        for (int i = 0; i < depth; i++) {
            p.m_122173_(Direction.DOWN);
            BlockState state = level.m_8055_(p);
            if (state.m_60819_().m_205070_(FluidTags.f_13131_)) {
                continue;
            }
            return state.m_60783_(level, p, Direction.UP);                         // isFaceSturdy(UP)
        }
        return false;
    }

    public static boolean glimmerfin(EntityType<Glimmerfin> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (!water(level, pos)) {
            return false;
        }
        return !natural(reason) || band(pos, EuropaConfig.GLIMMERFIN_MIN_Y, EuropaConfig.GLIMMERFIN_MAX_Y) && dark(level, pos);
    }

    public static boolean rimeDrifter(EntityType<RimeDrifter> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (!water(level, pos)) {
            return false;
        }
        return !natural(reason) || band(pos, EuropaConfig.DRIFTER_MIN_Y, EuropaConfig.DRIFTER_MAX_Y) && dark(level, pos)
                && water(level, pos.m_6630_(1)) && water(level, pos.m_6625_(3));
    }

    public static boolean tidewing(EntityType<Tidewing> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (!water(level, pos)) {
            return false;
        }
        return !natural(reason) || band(pos, EuropaConfig.TIDEWING_MIN_Y, EuropaConfig.TIDEWING_MAX_Y) && dark(level, pos)
                && openWater(level, pos, 3);
    }

    public static boolean ventcrawler(EntityType<Ventcrawler> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (!water(level, pos)) {
            return false;
        }
        return !natural(reason) || band(pos, EuropaConfig.CRAWLER_MIN_Y, EuropaConfig.CRAWLER_MAX_Y) && floorBelow(level, pos, 4)
                && dark(level, pos);
    }

    /** The Hollow Lurker's placement rules without the time gate, the roll and the spacing search (used by the rig fixture). */
    public static boolean lurkerPlacement(ServerLevelAccessor level, BlockPos pos) {
        return water(level, pos) && band(pos, EuropaConfig.LURKER_MIN_Y, EuropaConfig.LURKER_MAX_Y) && dark(level, pos) && openWater(level, pos, 3);
    }

    /** Per dimension: game time before which no natural Hollow Lurker may spawn (in memory; a restart re-arms it). */
    private static final Map<ResourceKey<Level>, Long> NEXT_LURKER = new ConcurrentHashMap<>();

    public static boolean hollowLurker(EntityType<HollowLurker> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (!water(level, pos)) {
            return false;
        }
        if (!natural(reason)) {
            return true;
        }
        if (level.m_46791_() == Difficulty.PEACEFUL || !band(pos, EuropaConfig.LURKER_MIN_Y, EuropaConfig.LURKER_MAX_Y)) {
            return false;
        }
        ServerLevel server = level.m_6018_();                                       // getLevel()
        long now = server.m_46467_();                                                // getGameTime()
        int cooldown = EuropaConfig.HOLLOW_LURKER_COOLDOWN.get() * 20;
        ResourceKey<Level> dim = server.m_46472_();                                  // dimension()
        Long next = NEXT_LURKER.get(dim);
        // First check of a session, or a stale gate from another world in the same JVM (single-player world switch:
        // the map is static and game times differ per world): arm a random wait of up to one cooldown.
        if (cooldown > 0 && (next == null || next - now > 2L * cooldown + 20L)) {
            NEXT_LURKER.put(dim, now + random.m_188503_(cooldown + 1));
            return false;
        }
        if (cooldown > 0 && now < next) {
            return false;
        }
        if (random.m_188503_(EuropaConfig.HOLLOW_LURKER_CHANCE.get()) != 0 || !lurkerPlacement(level, pos)) {
            return false;
        }
        int r = EuropaConfig.HOLLOW_LURKER_SPACING.get();
        // getEntitiesOfClass(HollowLurker.class, new AABB(pos).inflate(r, 48, r), any)
        if (r > 0 && !level.m_6443_(HollowLurker.class, new AABB(pos).m_82377_(r, 48.0D, r), e -> true).isEmpty()) {
            return false;
        }
        if (cooldown > 0) {
            NEXT_LURKER.put(dim, now + cooldown + random.m_188503_(cooldown + 1));
        }
        return true;
    }
}
