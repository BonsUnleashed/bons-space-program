package bons.spaceprogram.thirdkind;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * A11 a (2.6.18, space sweep 7 lane herds, FA-26): the herd director. Within minutes of stepping out on a living world a
 * player meets one herd worth looking at (a flight of Cathedral Rays over Saturn's deck, a Strider file in a Hollows
 * cathedral, a Bell fleet over Jupiter's decks), beside the 20 places of natural spawning. Modelled on
 * compat/SpaceFauna (round, group, free-spot search, despawn beyond a distance unless kept):
 * <ol>
 * <li>every herd_director_interval_ticks (200) per world: the despawn pass, then one round per player (alive, not
 * spectating);</li>
 * <li>a round counts the director's animals within the despawn distance of the player (all herds, and per herd); while
 * the player's total is under herd_director_cap_per_player (10) and the world's under herd_director_world_cap (120), each
 * herd of that world under its cap is placed with its chance;</li>
 * <li>a spot 24-64 blocks from the player in an entity-ticking chunk: on the ground (the surface when it is within 24
 * blocks of the player's height, else the floor nearest the player's height: the Hollows), in the air 10-24 blocks over
 * the ground below (flyers and floaters) or in water; the biome there must list the animal in its spawn settings (so
 * the Mars surface, whose lists are empty, never gets one), the box must be free and dry, and ours must pass their own
 * placement rule (WildLife.canSpawn);</li>
 * <li>each member goes through Forge's finalize-spawn event as a NATURAL spawn (WildLife marks ours wild, with their
 * morph), is tagged bons_herd and is persistent: it takes none of the 20 places (the natural spawner leaves persistent
 * mobs out of its count) and no despawn rule of another mod (Respawning Animals discards non-persistent CREATUREs 128
 * blocks from a player) removes it; this director does, once no player is within the despawn distance;</li>
 * <li>in a group of three or more of a herd species the first member is the elder (A11 b), and one member in five of a
 * grazing herd is a calf (A11 c).</li>
 * </ol>
 * Never on the Moon, Pluto, Mars' surface or in the star systems, whatever the config lists. Cost: per world one walk of
 * its entity list every 200 ticks (as SpaceFauna), per player one box query; at most a few block columns per placement.
 */
@Mod.EventBusSubscriber(modid = XenoMod.ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HerdDirector {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /** Entity tag (saved with the entity) on every animal the director placed and still owns. */
    public static final String TAG = "bons_herd";
    /** Worlds the director never places anything in (owner decisions: lifeless Moon, Pluto, no life in space). */
    static final Set<String> FORBIDDEN = Set.of("cosmos:earth_moon", "cosmos:plutowastelands", "cosmos:solar_system",
            "cosmos:alpha_system", "cosmos:b_1400_centauri", "cosmos:gaia_bh_1");
    /** Mars: only the Hollows (no sky above the spot); its surface stays lifeless. */
    static final String MARS = "cosmos:marslands";
    /** Herd species of ours: elders in groups of three or more (A11 b). */
    static final Set<String> ELDER_SPECIES = Set.of("suture_strider", "rift_hopper", "cradleback", "lode_grazer", "haze_comb",
            "silt_pilgrim", "pavement_crawler", "cathedral_ray", "jovian_bell");
    /** Grazing herds: one member in five is a calf (A11 c, FA-15). */
    static final Set<String> CALF_SPECIES = Set.of("suture_strider", "rift_hopper", "cradleback", "lode_grazer", "haze_comb",
            "silt_pilgrim");

    record Herd(String dim, ResourceLocation id, EntityType<?> type, int cap, int min, int max, int chance) {
    }

    private static List<? extends String> source;
    private static Map<String, List<Herd>> byWorld = Map.of();
    private static final Set<String> warned = new HashSet<>();
    /** Rig counters (since the server started): placed, removed by distance, released (kept by a player). */
    static long placed, removed, released, rounds;
    static final Map<String, Integer> loadedPerWorld = new HashMap<>();

    private HerdDirector() {
    }

    // ------------------------------------------------------------------ config

    static Map<String, List<Herd>> herds() {
        List<? extends String> s = WildConfig.herds();
        if (s != source) {
            Map<String, List<Herd>> out = new LinkedHashMap<>();
            for (String row : s) {
                try {
                    String[] p = row.split(",");
                    String dim = p[0].trim();
                    ResourceLocation id = bons.spaceprogram.wildlife.Kind.resolve(p[1].trim());
                    if (FORBIDDEN.contains(dim)) {
                        warn(row, "a lifeless world by the owner's decision: never");
                        continue;
                    }
                    EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(id);
                    if (type == null || !id.equals(ForgeRegistries.ENTITY_TYPES.getKey(type))) {
                        warn(row, "entity not installed: skipped");
                        continue;
                    }
                    int cap = Math.max(1, Integer.parseInt(p[2].trim()));
                    int min = Math.max(1, Integer.parseInt(p[3].trim()));
                    int max = Math.max(min, Integer.parseInt(p[4].trim()));
                    int chance = Math.max(0, Math.min(100, Integer.parseInt(p[5].trim())));
                    out.computeIfAbsent(dim, k -> new ArrayList<>()).add(new Herd(dim, id, type, cap, min, max, chance));
                } catch (RuntimeException e) {
                    warn(row, "not understood (" + e + ")");
                }
            }
            byWorld = out;
            source = s;
        }
        return byWorld;
    }

    private static void warn(String row, String why) {
        if (warned.add(row)) {
            LOG.info("Bons Space Program [wildlife]: herd_director_herds entry '{}': {}", row, why);
        }
    }

    // ------------------------------------------------------------------ the round

    @SubscribeEvent
    public static void levelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        if (level.m_46467_() % WildConfig.interval() != 0) {
            return;
        }
        String dim = level.m_46472_().m_135782_().toString();
        List<Herd> list = WildConfig.director() ? herds().get(dim) : null;
        boolean listed = list != null && !list.isEmpty();
        if (!listed && loadedPerWorld.getOrDefault(dim, 0) == 0) {
            return;   // nothing of ours can be in this world (the despawn pass below found none the last time either)
        }
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer p : level.m_6907_()) {
            if (p.m_6084_() && !p.m_5833_()) {
                players.add(p);
            }
        }
        int loaded = despawn(level, players);
        loadedPerWorld.put(dim, loaded);
        if (!listed || players.isEmpty()) {
            return;
        }
        rounds++;
        for (ServerPlayer p : players) {
            if (loaded >= WildConfig.worldCap()) {
                break;
            }
            loaded += round(level, p.m_20182_(), list, false, null);
        }
    }

    /** Whether the director owns this mob (its tag; ours keep the flag in a field too). */
    static boolean owned(Entity e) {
        return e instanceof CreatureEntity c ? c.directed() : e instanceof Mob && e.m_19880_().contains(TAG);
    }

    /**
     * A player's mark on it: named, tamed or owned, being tamed (trust hearts), leashed, saddled, ridden by a player, or
     * riding something that is no animal (a player's boat or cart). Such an animal is the director's no more.
     * 2.8.7 (bug sweep B2, B6, B7): trust hearts count (Trust promises a wild animal with hearts is never despawned; the
     * director deleted it, and the cultures fed with it); any OwnableEntity with an owner counts (the Thornback is a
     * Horse, never a TamableAnimal: a tamed one not yet saddled, named or leashed was deleted); riding counts only with
     * a player aboard or for a vehicle that is no animal (a wild Thimblemaw on a director Lode Grazer had the grazer
     * released for good, and the director placed more).
     */
    static boolean kept(Mob mob) {
        if (mob.m_8077_() || mob.m_21523_()) {
            return true;
        }
        if (mob.m_146862_(e -> e instanceof net.minecraft.world.entity.player.Player)) {
            return true;
        }
        Entity vehicle = mob.m_20202_();
        if (vehicle != null && !(vehicle instanceof Mob)) {
            return true;
        }
        if (mob instanceof TamableAnimal t && t.m_21824_()) {
            return true;
        }
        if (mob instanceof net.minecraft.world.entity.OwnableEntity o && o.m_21805_() != null) {
            return true;
        }
        if (mob instanceof CreatureEntity c && c.isWild() && bons.spaceprogram.companions.Trust.feeds(c) > 0) {
            return true;
        }
        return mob instanceof Saddleable s && s.m_6254_();
    }

    /** Lets go of a mob a player kept: no tag, ours leave the director's care (a tamed one is persistent as a pet). */
    static void release(Mob mob) {
        mob.m_20137_(TAG);
        if (mob instanceof CreatureEntity c) {
            c.setDirected(false);
        }
        released++;
    }

    /** T6-M (2.6.18): the rig's switch. While it is on, each despawn pass writes one verdict per animal it owns (world, entity
     *  id, type, kept / sky / near / gone, distance to the nearest player) into TRACED for the rig's fixture to read and
     *  clear in the same tick. Off in play: one boolean read per animal and pass, nothing kept. */
    public static boolean trace;
    public static final List<String> TRACED = new ArrayList<>();

    private static void note(ServerLevel level, Mob mob, String verdict, List<ServerPlayer> players) {
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : players) {
            best = Math.min(best, mob.m_20275_(p.m_20185_(), p.m_20186_(), p.m_20189_()));
        }
        TRACED.add(level.m_46472_().m_135782_().m_135815_() + " " + mob.m_19879_() + " " + ForgeRegistries.ENTITY_TYPES.getKey(mob.m_6095_()).m_135815_()
                + " " + verdict + " " + (best == Double.MAX_VALUE ? "-" : String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(best))));
    }

    /** Removes the director's animals no player is near; returns how many it still owns in this world. */
    static int despawn(ServerLevel level, List<ServerPlayer> players) {
        double d = WildConfig.despawn();
        double d2 = d * d;
        boolean mars = MARS.equals(level.m_46472_().m_135782_().toString());
        List<Mob> gone = new ArrayList<>();
        int owned = 0;
        for (Entity e : level.m_8583_()) {
            if (!(e instanceof Mob mob) || !owned(mob)) {
                continue;
            }
            if (kept(mob)) {
                if (trace) {
                    note(level, mob, "kept", players);
                }
                release(mob);
                continue;
            }
            // Mars' surface has no life: one that found its way under the open sky (a pit, a chasm the terrain opened)
            // is gone at the next pass (rig 3: a few of the Hollows' herds stood where they saw the sky)
            if (mars && level.m_45527_(mob.m_20183_())) {
                if (trace) {
                    note(level, mob, "sky", players);
                }
                gone.add(mob);
                continue;
            }
            boolean near = false;
            for (ServerPlayer p : players) {
                if (mob.m_20275_(p.m_20185_(), p.m_20186_(), p.m_20189_()) <= d2) {
                    near = true;
                    break;
                }
            }
            if (trace) {
                note(level, mob, near ? "near" : "gone", players);
            }
            if (near) {
                owned++;
            } else {
                gone.add(mob);
            }
        }
        for (Mob mob : gone) {
            mob.m_146870_();
        }
        removed += gone.size();
        return owned;
    }

    /** The box around the sphere the per-player caps count in: the despawn sphere (rig 1: a box only half as tall let Rays on
     *  a deck far below go uncounted, and Saturn reached 10 Rays against a herd cap of 6). */
    static AABB area(Vec3 at) {
        double d = WildConfig.despawn();
        return new AABB(at.f_82479_ - d, at.f_82480_ - d, at.f_82481_ - d, at.f_82479_ + d, at.f_82480_ + d, at.f_82481_ + d);
    }

    /** The director's animals within the despawn distance of a position (what its caps count). */
    static List<Mob> near(ServerLevel level, Vec3 at) {
        double d2 = (double) WildConfig.despawn() * WildConfig.despawn();
        return level.m_6443_(Mob.class, area(at), m -> owned(m) && m.m_20238_(at) <= d2);
    }

    /** One round around a position (a player, or the rig). force = every herd under its cap is tried, whatever its chance.
     *  Returns how many animals it placed. */
    static int round(ServerLevel level, Vec3 at, List<Herd> list, boolean force, Map<String, Integer> report) {
        RandomSource random = level.f_46441_;
        List<Mob> mine = near(level, at);
        int total = mine.size();
        int room = WildConfig.perPlayer() - total;
        if (room <= 0) {
            return 0;
        }
        List<Herd> order = new ArrayList<>(list);
        Collections.shuffle(order, new java.util.Random(random.m_188505_()));
        // T6 follow-up (2.6.18): a player with no herd of the director's yet near them is not left to the chance roll, and the
        // spot search gets 16 tries instead of 8 (T6-S, a loaded arm: Europa's first Pilgrim file came after 31 passes,
        // 6282 ticks; elsewhere 287-2020): the first herd comes within a pass or two of the ground being ready
        boolean first = total == 0;
        int made = 0;
        for (Herd h : order) {
            if (room <= 0) {
                break;
            }
            int have = 0;
            for (Mob m : mine) {
                if (m.m_6095_() == h.type()) {
                    have++;
                }
            }
            if (have >= h.cap() || !force && !first && random.m_188503_(100) >= h.chance()) {
                continue;
            }
            int want = Math.min(Math.min(h.cap() - have, room), h.min() + (h.max() > h.min() ? random.m_188503_(h.max() - h.min() + 1) : 0));
            if (want < h.min()) {
                continue;   // whole herds only: a herd of one is no sight
            }
            int n = group(level, at, h, want, random, first ? 16 : 8);
            if (first && n > 0) {
                made += n;
                room -= n;
                if (report != null) {
                    report.merge(h.id().toString(), n, Integer::sum);
                }
                break;   // one herd for a newcomer; the others come with their chances as before
            }
            made += n;
            room -= n;
            if (report != null) {
                report.merge(h.id().toString(), n, Integer::sum);
            }
        }
        placed += made;
        return made;
    }

    /** The animal's placement kind: ours from WildTable, other mods' animals walk (ON_GROUND). */
    static String placement(Herd h) {
        String ns = h.id().m_135827_();
        if (XenoMod.ID.equals(ns)) {
            String p = WildTable.PLACEMENT.get(h.id().m_135815_());
            return p == null ? "ON_GROUND" : p;
        }
        return "ON_GROUND";
    }

    private static int group(ServerLevel level, Vec3 at, Herd h, int want, RandomSource random, int tries) {
        String placement = placement(h);
        for (int attempt = 0; attempt < tries; attempt++) {
            double angle = random.m_188500_() * Math.PI * 2.0;
            double dist = 24.0 + random.m_188500_() * 40.0;
            double x = at.f_82479_ + Math.cos(angle) * dist;
            double z = at.f_82481_ + Math.sin(angle) * dist;
            BlockPos spot = spot(level, h, placement, x, at.f_82480_, z, random);
            if (spot == null) {
                continue;
            }
            int made = 0;
            HerdData herd = HerdData.director();   // ours: no rolls (this picks the elder and the calves)
            SpawnGroupData foreign = null;         // another mod's animal: its own group data, member to member
            boolean elder = WildConfig.elders() && want >= 3 && ELDER_SPECIES.contains(h.id().m_135815_())
                    && XenoMod.ID.equals(h.id().m_135827_());
            boolean calves = WildConfig.calves() && CALF_SPECIES.contains(h.id().m_135815_()) && XenoMod.ID.equals(h.id().m_135827_());
            for (int i = 0; i < want; i++) {
                BlockPos pos = spot;
                if (i > 0) {
                    pos = spot(level, h, placement, spot.m_123341_() + random.m_188500_() * 7.0 - 3.5,
                            spot.m_123342_(), spot.m_123343_() + random.m_188500_() * 7.0 - 3.5, random, 4);
                    if (pos == null) {
                        continue;
                    }
                }
                Entity e = h.type().m_20615_(level);
                if (!(e instanceof Mob mob)) {
                    return made;
                }
                float yaw = random.m_188501_() * 360.0F;
                double px = pos.m_123341_() + 0.5, py = pos.m_123342_(), pz = pos.m_123343_() + 0.5;
                mob.m_7678_(px, py, pz, yaw, 0.0F);
                if (!mob.m_6914_(level)) {
                    continue;
                }
                boolean ours = mob instanceof CreatureEntity;
                SpawnGroupData next = ForgeEventFactory.onFinalizeSpawn(mob, level, level.m_6436_(pos), MobSpawnType.NATURAL,
                        ours ? herd : foreign, null);
                if (mob.isSpawnCancelled()) {
                    continue;
                }
                if (!ours) {
                    foreign = next;
                }
                mob.m_7678_(px, py, pz, yaw, 0.0F);
                mob.m_20049_(TAG);
                mob.m_21530_();
                if (mob instanceof CreatureEntity c) {
                    c.setDirected(true);
                    if (elder && made == 0) {
                        c.becomeElder(level, 1.5F + random.m_188501_() * 0.5F);
                    } else if (calves && made > 0 && random.m_188503_(5) == 0 && mob instanceof AgeableMob young) {
                        young.m_146762_(-24000);
                    }
                }
                level.m_47205_(mob);
                made++;
            }
            return made;
        }
        return 0;
    }

    private static BlockPos spot(ServerLevel level, Herd h, String placement, double x, double y, double z, RandomSource random) {
        return spot(level, h, placement, x, y, z, random, 24);
    }

    /** A free spot for this herd near (x, z) and height y, or null. reach = how far up and down from y to look. */
    static BlockPos spot(ServerLevel level, Herd h, String placement, double x, double y, double z, RandomSource random, int reach) {
        BlockPos column = BlockPos.m_274561_(x, y, z);
        if (!level.m_46749_(column) || !level.m_143340_(column)) {
            return null;
        }
        int bx = column.m_123341_(), bz = column.m_123343_();
        BlockPos pos = switch (placement) {
            case "NO_RESTRICTIONS" -> air(level, bx, (int) Math.floor(y), bz, random, reach);
            case "IN_WATER" -> water(level, bx, (int) Math.floor(y), bz, reach);
            default -> ground(level, bx, (int) Math.floor(y), bz, reach);
        };
        if (pos == null || !allowedHere(level, h, pos)) {
            return null;
        }
        AABB box = h.type().m_20585_(pos.m_123341_() + 0.5, pos.m_123342_(), pos.m_123343_() + 0.5);
        if (!level.m_45772_(box)) {
            return null;
        }
        if (!"IN_WATER".equals(placement) && level.m_46855_(box)) {
            return null;
        }
        if (XenoMod.ID.equals(h.id().m_135827_()) && !WildLife.canSpawn(h.id().m_135815_(), placement, level, MobSpawnType.NATURAL, pos)) {
            return null;
        }
        return pos;
    }

    /** The owner decisions and the biome's own list: the biome at pos must name the animal in its spawn settings. */
    static boolean allowedHere(ServerLevel level, Herd h, BlockPos pos) {
        String dim = level.m_46472_().m_135782_().toString();
        if (FORBIDDEN.contains(dim)) {
            return false;
        }
        if (MARS.equals(dim) && level.m_45527_(pos)) {
            return false;   // Mars' surface has no life; the Hollows keep theirs
        }
        MobSpawnSettings settings = level.m_204166_(pos).m_203334_().m_47518_();
        MobCategory category = h.type().m_20674_();
        for (MobSpawnSettings.SpawnerData d : settings.m_151798_(category).m_146338_()) {
            if (d.f_48404_ == h.type()) {
                return true;
            }
        }
        return false;
    }

    /** Standing room on a floor: the surface when it is near the player's height, else the floor nearest that height. */
    private static BlockPos ground(ServerLevel level, int x, int y, int z, int reach) {
        int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(top - y) <= reach && stand(level, new BlockPos(x, top, z))) {
            return new BlockPos(x, top, z);
        }
        for (int d = 0; d <= reach; d++) {
            for (int s = -1; s <= 1; s += 2) {
                BlockPos p = new BlockPos(x, y + d * s, z);
                if (stand(level, p)) {
                    return p;
                }
                if (d == 0) {
                    break;
                }
            }
        }
        return null;
    }

    private static boolean stand(ServerLevel level, BlockPos feet) {
        if (feet.m_123342_() <= level.m_141937_() || feet.m_123342_() >= level.m_151558_() - 2) {
            return false;
        }
        BlockPos floor = feet.m_7495_();
        return level.m_46859_(feet) && level.m_46859_(feet.m_7494_()) && level.m_8055_(floor).m_60783_(level, floor, Direction.UP);
    }

    /** Air 10-24 blocks over the first ground below (y + 24 down to y - 64): flyers and floaters over a deck or a floor. */
    private static BlockPos air(ServerLevel level, int x, int y, int z, RandomSource random, int reach) {
        int start = Math.min(level.m_151558_() - 4, y + Math.max(8, reach));
        for (int yy = start; yy > Math.max(level.m_141937_(), y - 64); yy--) {
            BlockPos p = new BlockPos(x, yy, z);
            if (!level.m_8055_(p).m_60795_()) {
                int hover = yy + 10 + random.m_188503_(15);
                BlockPos at = new BlockPos(x, Math.min(hover, start), z);
                return level.m_46859_(at) && at.m_123342_() > yy + 4 ? at : null;
            }
        }
        return null;
    }

    private static BlockPos water(ServerLevel level, int x, int y, int z, int reach) {
        for (int d = 0; d <= reach; d++) {
            BlockPos p = new BlockPos(x, y - d, z);
            if (level.m_6425_(p).m_205070_(FluidTags.f_13131_) && level.m_6425_(p.m_7494_()).m_205070_(FluidTags.f_13131_)) {
                return p;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ rigs and admins

    /** One forced round at a position (every herd under its cap tries once): "herds round <dim> at x y z: placed n {...}". */
    public static String force(ServerLevel level, BlockPos at) {
        List<Herd> list = herds().get(level.m_46472_().m_135782_().toString());
        if (list == null || list.isEmpty()) {
            return "herds round " + level.m_46472_().m_135782_() + ": no herds listed for this world";
        }
        Map<String, Integer> report = new LinkedHashMap<>();
        int n = round(level, Vec3.m_82512_(at), list, true, report);
        return "herds round " + level.m_46472_().m_135782_() + " at " + at.m_123341_() + " " + at.m_123342_() + " " + at.m_123343_()
                + ": placed " + n + " " + report;
    }

    /** The director's animals around a position, per type, and the counters. */
    public static String census(ServerLevel level, BlockPos at) {
        Map<String, Integer> per = new java.util.TreeMap<>();
        int elders = 0, calves = 0;
        for (Mob m : near(level, Vec3.m_82512_(at))) {
            per.merge(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(m.m_6095_())), 1, Integer::sum);
            if (m instanceof CreatureEntity c && c.elder()) {
                elders++;
            }
            if (m.m_6162_()) {
                calves++;
            }
        }
        int total = per.values().stream().mapToInt(Integer::intValue).sum();
        return "herds census " + level.m_46472_().m_135782_() + " near " + at.m_123341_() + " " + at.m_123342_() + " " + at.m_123343_()
                + ": total=" + total + " elders=" + elders + " calves=" + calves + " " + per + " world_loaded="
                + loadedPerWorld.getOrDefault(level.m_46472_().m_135782_().toString(), 0) + " placed=" + placed + " removed=" + removed
                + " released=" + released + " rounds=" + rounds;
    }
}
