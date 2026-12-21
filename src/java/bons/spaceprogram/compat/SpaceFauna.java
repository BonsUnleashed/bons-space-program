package bons.spaceprogram.compat;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L9 (Ad Astra sweep): life in Cosmic Horizons' four star systems. Vanilla natural spawning picks heights from the world
 * bottom to the surface, which there is the invisible floor at y -495, 500 blocks below where players fly; endergrades
 * and cosmaws also need a block below. So this spawns around each player instead (research/creatures.md "L9"):
 * <ol>
 * <li>every space_fauna_interval_ticks, per player (alive, not spectating) and species: count that species within 64
 * blocks sideways and 32 up or down (the cap);</li>
 * <li>pick a free spot 24-64 blocks away at the player's height +-16, in an entity-ticking chunk, clear of the mob's
 * box and not within 8 blocks of a Valkyrien Skies ship;</li>
 * <li>create the mob, Mob.checkSpawnObstruction (Ad Astra's airless spawn rule + no overlap), Forge's FinalizeSpawn
 * event (Bad Mobs and other spawn listeners see a NATURAL spawn; the group data makes a cosmic cod school follow its
 * leader), back to the chosen spot (a NATURAL cosmic cod would otherwise move itself toward the ground);</li>
 * <li>add it with its passengers, marked with the persistent tag bons_space_fauna (+ its spawn height);</li>
 * <li>the marked ones vanish once no player is within space_fauna_despawn_distance, unless named, tamed, saddled,
 * leashed, riding, ridden, persistent or bucketed (cosmic cod).</li>
 * </ol>
 * Alex's Mobs' endergrade and cosmaw wander toward "the ground below" (RandomFlyGoal): with none, toward the world's sea
 * level, which in the flat star systems is near y -60, so they dove away from the player within seconds (rig C14,
 * 2026-10-13). On the marked ones that goal is replaced by a hover-wander around their spawn height (+-12). Cosmic cod
 * come only as whole schools (at least groupMin): a lone cod has no leader and Alex's Mobs' idle walk for it is biased
 * downward (nextInt(4) - 2), so it sank 80+ blocks in 30 s. Their Ad
 * an assistant survival tags (can_survive_in_space + lives_without_oxygen) ship in this jar. /spacefauna drives one round around
 * any position (rigs: FakePlayers are not players for spawning).
 */
public final class SpaceFauna {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    public static final String TAG = "bons_space_fauna";
    public static final String TAG_Y = "bons_space_fauna_y";
    private static final TagKey<EntityType<?>> SPACE = TagKey.m_203882_(Registries.f_256939_, new ResourceLocation("ad_astra", "can_survive_in_space"));
    private static final TagKey<EntityType<?>> AIRLESS = TagKey.m_203882_(Registries.f_256939_, new ResourceLocation("ad_astra", "lives_without_oxygen"));

    record Species(ResourceLocation id, EntityType<?> type, int cap, int groupMin, int groupMax, int chance) {
    }

    private static List<? extends String> speciesSource;
    private static List<Species> species = List.of();
    private static List<? extends String> dimsSource;
    private static Set<String> dims = Set.of();
    private static int deaths;
    private static String lastDeath = "-";

    private SpaceFauna() {
    }

    private static void refresh() {
        List<? extends String> s = CompatConfig.spaceFaunaSpecies();
        if (s != speciesSource) {
            List<Species> out = new ArrayList<>();
            for (String row : s) {
                try {
                    String[] p = row.split(",");
                    ResourceLocation id = bons.spaceprogram.wildlife.Kind.resolve(p[0].trim());
                    EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(id);
                    if (type == null || !id.equals(ForgeRegistries.ENTITY_TYPES.getKey(type))) {
                        LOG.warn("Bons Space Program [compat]: space_fauna_species entity {} is not installed; skipped", id);
                        continue;
                    }
                    int cap = Math.max(1, Integer.parseInt(p[1].trim()));
                    int min = Math.max(1, Integer.parseInt(p[2].trim()));
                    int max = Math.max(min, Integer.parseInt(p[3].trim()));
                    int chance = Math.max(0, Math.min(100, Integer.parseInt(p[4].trim())));
                    out.add(new Species(id, type, cap, min, max, chance));
                } catch (RuntimeException e) {
                    LOG.warn("Bons Space Program [compat]: space_fauna_species entry '{}' not understood ({})", row, e.toString());
                }
            }
            species = List.copyOf(out);
            speciesSource = s;
        }
        List<? extends String> d = CompatConfig.spaceFaunaDimensions();
        if (d != dimsSource) {
            dims = Set.copyOf(d);
            dimsSource = d;
        }
    }

    public static boolean active(ServerLevel level) {
        if (!CompatConfig.spaceFauna()) {
            return false;
        }
        refresh();
        return dims.contains(level.m_46472_().m_135782_().toString());
    }

    /**
     * 2.6.12 (K7c): one of the worlds the fauna spawns in, whether the spawner is on or not (a creature it made before
     * space_fauna was switched off still gets its hover goal back when it loads).
     */
    private static boolean faunaWorld(ServerLevel level) {
        List<? extends String> d = CompatConfig.spaceFaunaDimensions();   // the world list only: no species parse (and no
        if (d != dimsSource) {                                            // warnings about them) while the fauna is off
            dims = Set.copyOf(d);
            dimsSource = d;
        }
        return dims.contains(level.m_46472_().m_135782_().toString());
    }

    static void levelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        int interval = CompatConfig.spaceFaunaInterval();
        if (level.m_46467_() % interval != 0 || !active(level)) {
            return;
        }
        List<Vec3> anchors = new ArrayList<>();
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer p : level.m_6907_()) {
            if (p.m_6084_() && !p.m_5833_()) {
                players.add(p);
                anchors.add(p.m_20182_());
            }
        }
        if (players.isEmpty()) {
            return;
        }
        int gone = despawn(level, anchors);
        int born = 0;
        for (ServerPlayer p : players) {
            born += round(level, p.m_20182_(), false, null, null);
        }
        if (born > 0 || gone > 0) {
            LOG.debug("Bons Space Program [compat]: space fauna in {}: {} spawned, {} despawned", level.m_46472_().m_135782_(), born, gone);
        }
    }

    private static AABB capBox(Vec3 at) {
        return new AABB(at.f_82479_ - 64, at.f_82480_ - 32, at.f_82481_ - 64, at.f_82479_ + 64, at.f_82480_ + 32, at.f_82481_ + 64);
    }

    /** One spawn round around a position (a player, or /spacefauna); force = every species tries regardless of chance. */
    static int round(ServerLevel level, Vec3 at, boolean force, Map<String, Integer> report, double[] yRange) {
        refresh();
        RandomSource random = level.f_46441_;
        AABB box = capBox(at);
        int total = 0;
        for (Species s : species) {
            int have = level.m_142425_(s.type(), box, e -> e.m_6084_()).size();
            if (have >= s.cap() || !force && random.m_188503_(100) >= s.chance()) {
                continue;
            }
            int want = Math.min(s.cap() - have, s.groupMin() + (s.groupMax() > s.groupMin() ? random.m_188503_(s.groupMax() - s.groupMin() + 1) : 0));
            if (want < s.groupMin()) {
                continue;   // no partial schools: a lone cosmic cod has no leader and Alex's Mobs' idle walk sinks it (rig C14)
            }
            int made = group(level, at, s, want, random, yRange);
            total += made;
            if (report != null) {
                report.merge(s.id().toString(), made, Integer::sum);
            }
        }
        return total;
    }

    private static int group(ServerLevel level, Vec3 at, Species s, int want, RandomSource random, double[] yRange) {
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = random.m_188500_() * Math.PI * 2.0;
            double dist = 24.0 + random.m_188500_() * 40.0;
            double x = at.f_82479_ + Math.cos(angle) * dist;
            double z = at.f_82481_ + Math.sin(angle) * dist;
            double y = at.f_82480_ + (random.m_188500_() * 32.0 - 16.0);
            if (!free(level, s.type(), x, y, z)) {
                continue;
            }
            int made = 0;
            SpawnGroupData data = null;
            for (int i = 0; i < want; i++) {
                double mx = i == 0 ? x : x + (random.m_188500_() * 6.0 - 3.0);
                double my = i == 0 ? y : y + (random.m_188500_() * 4.0 - 2.0);
                double mz = i == 0 ? z : z + (random.m_188500_() * 6.0 - 3.0);
                if (i > 0 && !free(level, s.type(), mx, my, mz)) {
                    continue;
                }
                Entity e = s.type().m_20615_(level);
                if (!(e instanceof Mob mob)) {
                    return made;
                }
                float yaw = random.m_188501_() * 360.0F;
                mob.m_7678_(mx, my, mz, yaw, 0.0F);
                if (!mob.m_6914_(level)) {
                    continue;
                }
                BlockPos pos = BlockPos.m_274561_(mx, my, mz);
                SpawnGroupData next = ForgeEventFactory.onFinalizeSpawn(mob, level, level.m_6436_(pos), MobSpawnType.NATURAL, data, null);
                if (mob.isSpawnCancelled()) {
                    continue;
                }
                if (next != null) {
                    data = next;
                }
                mob.m_7678_(mx, my, mz, yaw, 0.0F);
                mob.getPersistentData().m_128379_(TAG, true);
                mob.getPersistentData().m_128347_(TAG_Y, my);
                hover(mob, my);
                level.m_47205_(mob);
                made++;
                if (yRange != null) {
                    yRange[0] = Math.min(yRange[0], my);
                    yRange[1] = Math.max(yRange[1], my);
                }
            }
            return made;
        }
        return 0;
    }

    private static boolean free(ServerLevel level, EntityType<?> type, double x, double y, double z) {
        BlockPos pos = BlockPos.m_274561_(x, y, z);
        if (!level.m_46739_(pos) || !level.m_143340_(pos)) {
            return false;
        }
        AABB box = type.m_20585_(x, y, z);
        return level.m_45772_(box) && !ShipGravity.nearShip(level, box.m_82400_(8.0));
    }

    // ------------------------------------------------------------------ hover instead of diving to the "ground"

    /** Replaces Alex's Mobs' RandomFlyGoal (seeks the ground below) with a wander around the spawn height. */
    static void hover(Mob mob, double anchorY) {
        List<WrappedGoal> replace = new ArrayList<>();
        for (WrappedGoal w : mob.f_21345_.m_148105_()) {
            Goal g = w.m_26015_();
            if (g.getClass().getSimpleName().equals("RandomFlyGoal") && g.getClass().getName().startsWith("com.github.alexthe666.alexsmobs.")) {
                replace.add(w);
            }
        }
        for (WrappedGoal w : replace) {
            mob.f_21345_.m_25363_(w.m_26015_());
            mob.f_21345_.m_25352_(w.m_26012_(), new Hover(mob, anchorY));
        }
    }

    /** EntityJoinLevelEvent (server): a marked mob loaded back from disk gets its hover goal again (no-op if it has it). */
    static void onJoin(EntityJoinLevelEvent event) {
        // 2.6.12 (space sweep 6 K7c): only in the fauna's own worlds. Forge's getPersistentData creates the ForgeData tag it
        // reads, so asking every mob of every world gave each one an empty ForgeData tag in its save, with space_fauna off too
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof Mob mob && faunaWorld(level)
                && mob.getPersistentData().m_128471_(TAG)) {
            double y = mob.getPersistentData().m_128441_(TAG_Y) ? mob.getPersistentData().m_128459_(TAG_Y) : mob.m_20186_();
            hover(mob, y);
        }
    }

    /**
     * LivingDeathEvent: deaths of the spawner's own creatures with no attacker (air, cold, heat, the void: what the Ad
     * an assistant tags must prevent); the census reports them, the rig expects none. Kills by mobs (cosmaws hunt cosmic cod)
     * or players are not counted.
     */
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity().m_9236_() instanceof ServerLevel level && faunaWorld(level)   // 2.6.12 (K7c), as onJoin
                && event.getEntity().getPersistentData().m_128471_(TAG) && event.getSource().m_7639_() == null) {
            deaths++;
            lastDeath = EntityType.m_20613_(event.getEntity().m_6095_()) + " by " + event.getSource().m_19385_();
        }
    }

    static final class Hover extends Goal {
        private final Mob mob;
        private final double anchorY;

        Hover(Mob mob, double anchorY) {
            this.mob = mob;
            this.anchorY = anchorY;
            m_7021_(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean m_8036_() {
            return !mob.m_21566_().m_24995_() || mob.m_217043_().m_188503_(60) == 0;
        }

        @Override
        public boolean m_8045_() {
            return false;
        }

        @Override
        public void m_8056_() {
            RandomSource r = mob.m_217043_();
            double x = mob.m_20185_() + r.m_188500_() * 24.0 - 12.0;
            double z = mob.m_20189_() + r.m_188500_() * 24.0 - 12.0;
            double y = Math.max(anchorY - 12.0, Math.min(anchorY + 12.0, mob.m_20186_() + r.m_188500_() * 8.0 - 4.0));
            mob.m_21566_().m_6849_(x, y, z, 1.0);
        }
    }

    /** The spawner's own creatures with no anchor within the despawn distance leave (unless kept, see the class). */
    static int despawn(ServerLevel level, List<Vec3> anchors) {
        double d = CompatConfig.spaceFaunaDespawnDistance();
        double d2 = d * d;
        List<Entity> gone = new ArrayList<>();
        for (Entity e : level.m_8583_()) {
            if (e instanceof Mob mob && mob.getPersistentData().m_128471_(TAG) && !keep(mob)) {
                boolean near = false;
                for (Vec3 a : anchors) {
                    if (mob.m_20275_(a.f_82479_, a.f_82480_, a.f_82481_) <= d2) {
                        near = true;
                        break;
                    }
                }
                if (!near) {
                    gone.add(mob);
                }
            }
        }
        for (Entity e : gone) {
            e.m_146870_();
        }
        return gone.size();
    }

    static boolean keep(Mob mob) {
        if (mob.m_21532_() || mob.m_8023_() || mob.m_8077_() || mob.m_21523_() || mob.m_20159_() || mob.m_20160_()) {
            return true;
        }
        if (mob instanceof TamableAnimal t && t.m_21824_()) {
            return true;
        }
        return mob instanceof Saddleable s && s.m_6254_();
    }

    // ------------------------------------------------------------------ /spacefauna (rigs and admins)

    public static String cycle(ServerLevel level, BlockPos at, boolean force) {
        if (!CompatConfig.spaceFauna()) {
            return "fauna off (space_fauna = false)";
        }
        Map<String, Integer> report = new LinkedHashMap<>();
        double[] yRange = {Double.MAX_VALUE, -Double.MAX_VALUE};
        int n = round(level, Vec3.m_82512_(at), force, report, yRange);
        String ys = n == 0 ? "" : String.format(java.util.Locale.ROOT, " spawn_y=%.1f..%.1f", yRange[0], yRange[1]);
        return "fauna cycle " + level.m_46472_().m_135782_() + " at " + at.m_123341_() + " " + at.m_123342_() + " " + at.m_123343_() + ": spawned " + n + " "
                + report + ys;
    }

    /** Counts per species within the radius, in the cap box around the position, Ad Astra tags, deaths so far. */
    public static String census(ServerLevel level, BlockPos at, int radius) {
        refresh();
        AABB box = new AABB(at).m_82400_(radius);
        AABB cap = capBox(Vec3.m_82512_(at));
        StringBuilder out = new StringBuilder("fauna census " + level.m_46472_().m_135782_() + " r" + radius + ":");
        StringBuilder caps = new StringBuilder(" capbox:");
        StringBuilder tags = new StringBuilder(" tags:");
        StringBuilder heights = new StringBuilder(" heights:");
        Set<Integer> seen = new HashSet<>();
        int tagged = 0;
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (Species s : species) {
            List<? extends Entity> found = level.m_142425_(s.type(), box, e -> e.m_6084_());
            out.append(' ').append(s.id().m_135815_()).append('=').append(found.size());
            double lo = Double.MAX_VALUE;
            double hi = -Double.MAX_VALUE;
            for (Entity e : found) {
                lo = Math.min(lo, e.m_20186_());
                hi = Math.max(hi, e.m_20186_());
                if (seen.add(e.m_19879_())) {
                    tagged += e.getPersistentData().m_128471_(TAG) ? 1 : 0;
                    minY = Math.min(minY, e.m_20186_());
                    maxY = Math.max(maxY, e.m_20186_());
                }
            }
            heights.append(' ').append(s.id().m_135815_()).append('=')
                    .append(found.isEmpty() ? "-" : String.format(java.util.Locale.ROOT, "%.1f..%.1f", lo, hi));
            caps.append(' ').append(s.id().m_135815_()).append('=').append(level.m_142425_(s.type(), cap, e -> e.m_6084_()).size()).append('/').append(s.cap());
            tags.append(' ').append(s.id().m_135815_()).append('=').append(s.type().m_204039_(SPACE) ? "space" : "-").append('+')
                    .append(s.type().m_204039_(AIRLESS) ? "air" : "-");
        }
        out.append(" tagged=").append(tagged);
        if (!seen.isEmpty()) {
            out.append(String.format(java.util.Locale.ROOT, " y=%.1f..%.1f", minY, maxY));
        }
        out.append(caps).append(tags).append(heights).append(" deaths=").append(deaths).append(" last=").append(lastDeath);
        return out.toString();
    }

    public static String despawnAround(ServerLevel level, BlockPos at) {
        int n = despawn(level, List.of(Vec3.m_82512_(at)));
        return "fauna despawn " + level.m_46472_().m_135782_() + " (anchor " + at.m_123341_() + " " + at.m_123342_() + " " + at.m_123343_() + "): removed " + n;
    }
}
