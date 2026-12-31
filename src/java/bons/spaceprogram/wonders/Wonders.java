package bons.spaceprogram.wonders;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.worlds.WorldsConfig;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * The wonders (2.11.0; the owner: "massively expand the exploration aspect allowing the player to stumble into some truly
 * astonishing things"): large places on every world and adrift in the star systems. Structures of type
 * {@code bons_space_program:wonder}; blocks in {@link WonderModel}, seating in {@link WonderSeat}.
 *
 * <p>This class is what a wonder does while someone is there: its name on the screen on the first visit, its voice, the
 * air and gravity of its rooms. Loaded chunks carry references to the structures that reach them, so nothing is saved
 * besides each player's list of wonders seen, and a wonder found by old chunks works like a new one. 2.13.0: with Distant
 * Horizons a wonder is seen from afar before anyone has been there ({@link WonderSight}).
 */
public final class Wonders {
    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.f_256938_, BonsSpaceProgram.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.f_256786_, BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<StructureType<WonderStructure>> WONDER = TYPES.register("wonder", () -> () -> WonderStructure.CODEC);
    public static final RegistryObject<StructurePieceType> PIECE =
            PIECES.register("wonder", () -> (StructurePieceType.ContextlessType) WonderPiece::new);

    private static final String SEEN = "bons_space_program_wonders";
    /** 2.16.0: the name of a derelict ship with a passenger ends so. It is announced like the empty one: nothing gives it away. */
    private static final String ABOARD = "_b";
    /** A wonder already seen says its name again after this long (ticks). */
    private static final long AGAIN = 24000L;

    /** A box in the world. */
    private record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
        boolean holds(int x, int y, int z) {
            return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
        }

        /** Distance from a point to the box, 0 inside. */
        double from(double x, double y, double z) {
            double dx = Math.max(0.0, Math.max(x0 - x, x - x1 - 1));
            double dy = Math.max(0.0, Math.max(y0 - y, y - y1 - 1));
            double dz = Math.max(0.0, Math.max(z0 - z, z - z1 - 1));
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    private record Room(Box box, boolean air, float gravity) {
    }

    /** A wonder that stands in a loaded part of a world. */
    private record Active(WonderStructure wonder, Box box, Room[] rooms, double heartX, double heartY, double heartZ) {
    }

    private record Ref(ServerLevel level, WonderStructure wonder, long start) {
    }

    private record Key(ResourceKey<Level> level, String wonder, long start) {
    }

    private static final Active[] NONE = new Active[0];
    /** Replaced as a whole when a wonder is added: read by the environment checks of every loaded chunk. */
    private static volatile Map<ResourceKey<Level>, Active[]> active = Map.of();
    private static final Set<Key> KNOWN = ConcurrentHashMap.newKeySet();
    private static final ConcurrentLinkedQueue<Ref> PENDING = new ConcurrentLinkedQueue<>();
    private static final Map<ServerPlayer, Map<Active, Long>> VOICES = new WeakHashMap<>();
    private static final AtomicLong SEATED = new AtomicLong();
    private static final AtomicLong REFUSED = new AtomicLong();
    private static final AtomicLong TILES = new AtomicLong();
    private static final AtomicLong BLOCKS = new AtomicLong();
    private static final AtomicLong NANOS = new AtomicLong();
    private static final AtomicLong WORST = new AtomicLong();

    private Wonders() {
    }

    public static void init(IEventBus mod) {
        TYPES.register(mod);
        PIECES.register(mod);
        MinecraftForge.EVENT_BUS.addListener(Wonders::addReloadListener);
        MinecraftForge.EVENT_BUS.addListener(Wonders::chunkLoaded);
        MinecraftForge.EVENT_BUS.addListener(Wonders::serverTick);
        MinecraftForge.EVENT_BUS.addListener(Wonders::serverStopped);
    }

    static boolean enabled() {
        return WorldsConfig.wonders();
    }

    static void addReloadListener(AddReloadListenerEvent event) {
        event.addListener(new SimplePreparableReloadListener<Object>() {
            @Override
            protected Object m_5944_(ResourceManager manager, ProfilerFiller profiler) {
                return SEEN;
            }

            @Override
            protected void m_5787_(Object prepared, ResourceManager manager, ProfilerFiller profiler) {
                WonderModel.clear();
                forgetPlans();
            }
        });
    }

    /** Where wonders stand has to be worked out again (data reload, space size). */
    public static void forgetPlans() {
        WonderSight.clear(ServerLifecycleHooks.getCurrentServer());
        WonderEcho.clear();
        WonderGround.clear();
    }

    /** 2.13.0: the mod that draws far terrain has opened a level (compat.DhFarView). */
    public static void farView(FarView view) {
        WonderSight.use(view);
    }

    /** 2.14.0 (T4), ArrivalPacketMixin: a movement packet of {@code player} was handled with no teleport pending. */
    public static void clientMoved(net.minecraft.server.level.ServerPlayer player) {
        WonderSight.clientMoved(player);
    }

    /** 2.13.0: what the far view has done so far, for the operator command and the rig. */
    public static List<String> farViews() {
        return WonderSight.describe();
    }

    // ---------------------------------------------------------------- which wonders are loaded

    static void chunkLoaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Map<Structure, LongSet> references = event.getChunk().m_62769_();
        if (references.isEmpty()) {
            return;
        }
        for (Map.Entry<Structure, LongSet> e : references.entrySet()) {
            if (e.getKey() instanceof WonderStructure wonder) {
                for (LongIterator it = e.getValue().iterator(); it.hasNext(); ) {
                    long start = it.nextLong();
                    if (KNOWN.add(new Key(level.m_46472_(), wonder.wonder, start))) {
                        PENDING.add(new Ref(level, wonder, start));
                    }
                }
            }
        }
    }

    private static void resolve(Ref ref) {
        ChunkPos at = new ChunkPos(ref.start());
        ChunkAccess chunk = ref.level().m_7726_().m_7131_(at.f_45578_, at.f_45579_);
        if (chunk == null) {
            chunk = ref.level().m_46819_(at.f_45578_, at.f_45579_, ChunkStatus.f_62315_);
        }
        StructureStart start = chunk.m_213652_(ref.wonder());
        if (start == null || !start.m_73603_()) {
            return;
        }
        for (StructurePiece p : start.m_73602_()) {
            if (p instanceof WonderPiece piece) {
                add(ref.level().m_46472_(), activate(ref.wonder(), piece.origin(), piece.turn()));
                return;
            }
        }
    }

    private static Active activate(WonderStructure w, BlockPos o, Rotation r) {
        List<Room> rooms = new ArrayList<>();
        for (WonderStructure.Zone z : w.presence.zones()) {
            rooms.add(new Room(box(w, o, r, z.box().get(0), z.box().get(1), z.box().get(2), z.box().get(3), z.box().get(4), z.box().get(5)),
                    z.air(), z.gravity().orElse(Float.NaN)));
        }
        List<Integer> h = w.presence.heart();
        return new Active(w, box(w, o, r, 0, 0, 0, w.width() - 1, w.height() - 1, w.depth() - 1), rooms.toArray(new Room[0]),
                o.m_123341_() + Turn.px(r, h.get(0) + 0.5, h.get(2) + 0.5, w.width(), w.depth()), o.m_123342_() + h.get(1) + 0.5,
                o.m_123343_() + Turn.pz(r, h.get(0) + 0.5, h.get(2) + 0.5, w.width(), w.depth()));
    }

    private static Box box(WonderStructure w, BlockPos o, Rotation r, int x0, int y0, int z0, int x1, int y1, int z1) {
        int ax = Turn.x(r, x0, z0, w.width(), w.depth());
        int az = Turn.z(r, x0, z0, w.width(), w.depth());
        int bx = Turn.x(r, x1, z1, w.width(), w.depth());
        int bz = Turn.z(r, x1, z1, w.width(), w.depth());
        return new Box(o.m_123341_() + Math.min(ax, bx), o.m_123342_() + y0, o.m_123343_() + Math.min(az, bz),
                o.m_123341_() + Math.max(ax, bx), o.m_123342_() + y1, o.m_123343_() + Math.max(az, bz));
    }

    private static void add(ResourceKey<Level> level, Active a) {
        Map<ResourceKey<Level>, Active[]> next = new java.util.HashMap<>(active);
        Active[] old = next.getOrDefault(level, NONE);
        Active[] now = java.util.Arrays.copyOf(old, old.length + 1);
        now[old.length] = a;
        next.put(level, now);
        active = Map.copyOf(next);
        BonsSpaceProgram.LOG.debug("Bons Space Program [wonders]: {} is loaded in {}", a.wonder().wonder, level.m_135782_());
    }

    // ---------------------------------------------------------------- air, warmth and gravity of its rooms

    /** Breathable, room-warm air here because a wonder's room holds it (PlanetUndergroundMixin asks after Ad Astra said no). */
    public static boolean air(Level level, BlockPos pos) {
        Map<ResourceKey<Level>, Active[]> all = active;
        if (all.isEmpty()) {
            return false;
        }
        Active[] here = all.get(level.m_46472_());
        if (here == null) {
            return false;
        }
        int x = pos.m_123341_();
        int y = pos.m_123342_();
        int z = pos.m_123343_();
        for (Active a : here) {
            if (a.box().holds(x, y, z)) {
                for (Room room : a.rooms()) {
                    if (room.air() && room.box().holds(x, y, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** 2.16.0: the whole box of the loaded wonder that holds this point, or null (Stowaway: how far its ship reaches). */
    public static AABB around(Level level, BlockPos pos) {
        for (Active a : active.getOrDefault(level.m_46472_(), NONE)) {
            Box b = a.box();
            if (b.holds(pos.m_123341_(), pos.m_123342_(), pos.m_123343_())) {
                return new AABB(b.x0(), b.y0(), b.z0(), b.x1() + 1, b.y1() + 1, b.z1() + 1);
            }
        }
        return null;
    }

    /** Whether any wonder of this level sets a gravity of its own. */
    public static boolean gravityIn(Level level) {
        return !active.isEmpty() && active.containsKey(level.m_46472_());
    }

    /** The gravity (g) of the room at this point, NaN for none (GravityBubbles.override asks after normalizers). */
    public static float gravity(Level level, int x, int y, int z) {
        for (Active a : active.getOrDefault(level.m_46472_(), NONE)) {
            if (a.box().holds(x, y, z)) {
                for (Room room : a.rooms()) {
                    if (!Float.isNaN(room.gravity()) && room.box().holds(x, y, z)) {
                        return room.gravity();
                    }
                }
            }
        }
        return Float.NaN;
    }

    // ---------------------------------------------------------------- arriving

    static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            Ref ref = PENDING.poll();
            if (ref == null) {
                break;
            }
            resolve(ref);
        }
        WonderSight.tick(event.getServer());
        long now = event.getServer().m_129921_();
        if (now % 10 != 3 || active.isEmpty()) {
            return;
        }
        for (Map.Entry<ResourceKey<Level>, Active[]> e : active.entrySet()) {
            ServerLevel level = event.getServer().m_129880_(e.getKey());
            if (level == null || level.m_6907_().isEmpty()) {
                continue;
            }
            for (ServerPlayer player : level.m_6907_()) {
                if (player.m_5833_()) {
                    continue;
                }
                for (Active a : e.getValue()) {
                    double d = a.box().from(player.m_20185_(), player.m_20188_(), player.m_20189_());
                    if (d <= a.wonder().presence.reach()) {
                        arrived(player, a, level.m_46467_());
                        speak(player, a, now);
                    }
                }
            }
        }
    }

    private static void arrived(ServerPlayer player, Active a, long now) {
        CompoundTag data = player.getPersistentData();
        CompoundTag kept = data.m_128469_("PlayerPersisted");             // survives death, as other mods' notes do
        CompoundTag seen = kept.m_128469_(SEEN);
        String id = a.wonder().wonder.endsWith(ABOARD) ? a.wonder().wonder.substring(0, a.wonder().wonder.length() - ABOARD.length()) : a.wonder().wonder;
        boolean first = !seen.m_128441_(id);
        long last = first ? 0L : seen.m_128454_(id);
        if (!first && now >= last && now - last < 200L) {
            return;                                                       // still here: the note is good enough
        }
        seen.m_128356_(id, now);
        kept.m_128365_(SEEN, seen);
        data.m_128365_("PlayerPersisted", kept);
        if (!first && now >= last && now - last < AGAIN || !WorldsConfig.wonderTitles()) {
            return;
        }
        player.f_8906_.m_9829_(new ClientboundSetTitlesAnimationPacket(20, first ? 90 : 50, 30));
        player.f_8906_.m_9829_(new ClientboundSetSubtitleTextPacket(Component.m_237115_("wonder.bons_space_program." + id + ".line")
                .m_130938_(s -> s.m_178520_(0xB8C4D0).m_131155_(true))));
        player.f_8906_.m_9829_(new ClientboundSetTitleTextPacket(Component.m_237115_("wonder.bons_space_program." + id)
                .m_130938_(s -> s.m_178520_(a.wonder().presence.colour()))));
        if (first && WorldsConfig.wonderSounds()) {
            sound(player, "minecraft:block.beacon.power_select", player.m_20185_(), player.m_20188_(), player.m_20189_(), 0.9F, 0.5F);
            sound(player, "minecraft:block.amethyst_block.resonate", player.m_20185_(), player.m_20188_(), player.m_20189_(), 1.0F, 0.6F);
        }
    }

    private static void speak(ServerPlayer player, Active a, long now) {
        WonderStructure.Voice voice = a.wonder().presence.voice().orElse(null);
        if (voice == null || !WorldsConfig.wonderSounds()) {
            return;
        }
        Map<Active, Long> heard = VOICES.computeIfAbsent(player, p -> new java.util.HashMap<>());
        Long last = heard.get(a);
        if (last != null && now >= last && now - last < voice.period()) {
            return;
        }
        heard.put(a, now);
        double dx = a.heartX() - player.m_20185_();
        double dy = a.heartY() - player.m_20188_();
        double dz = a.heartZ() - player.m_20189_();
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double full = a.wonder().presence.reach() + 0.75 * Math.max(a.wonder().width(), a.wonder().depth());
        float volume = (float) (voice.volume() * Math.max(0.15, 1.0 - d / full));
        double near = d < 1.0E-3 ? 0.0 : Math.min(1.0, 4.0 / d);          // from its direction, close enough to be heard
        sound(player, voice.sound(), player.m_20185_() + dx * near, player.m_20188_() + dy * near, player.m_20189_() + dz * near,
                volume, voice.pitch());
    }

    private static void sound(ServerPlayer player, String id, double x, double y, double z, float volume, float pitch) {
        Holder<SoundEvent> sound = Holder.m_205709_(SoundEvent.m_262824_(new ResourceLocation(id)));
        player.f_8906_.m_9829_(new ClientboundSoundPacket(sound, SoundSource.AMBIENT, x, y, z, volume, pitch, player.m_217043_().m_188505_()));
    }

    // ---------------------------------------------------------------- what generation cost

    static void tried(boolean seated) {
        (seated ? SEATED : REFUSED).incrementAndGet();
    }

    static void counted(int blocks, long nanos) {
        TILES.incrementAndGet();
        BLOCKS.addAndGet(blocks);
        NANOS.addAndGet(nanos);
        WORST.accumulateAndGet(nanos, Math::max);
    }

    public static String stats() {
        long tiles = TILES.get();
        return "wonders this run: " + SEATED.get() + " seated, " + REFUSED.get() + " starts refused, " + tiles + " chunks built, "
                + BLOCKS.get() + " blocks, " + NANOS.get() / 1_000_000L + " ms building (" + (tiles == 0 ? 0 : NANOS.get() / tiles / 1000L)
                + " us per chunk, worst " + WORST.get() / 1000L + " us)";
    }

    static void serverStopped(ServerStoppedEvent event) {
        if (SEATED.get() + REFUSED.get() + TILES.get() > 0) {
            BonsSpaceProgram.LOG.info("Bons Space Program [wonders]: {}", stats());
        }
        for (AtomicLong n : List.of(SEATED, REFUSED, TILES, BLOCKS, NANOS, WORST)) {
            n.set(0);
        }
        active = Map.of();
        KNOWN.clear();
        PENDING.clear();
        VOICES.clear();
        WonderSight.use(null);
        WonderSight.clear(null);
        WonderEcho.clear();
        WonderGround.clear();
        WonderModel.clear();
    }

    /** For the operator command and the rig: every loaded wonder of a level and its box. */
    public static List<String> loaded(ServerLevel level) {
        List<String> out = new ArrayList<>();
        Set<Active> done = new HashSet<>();
        for (Active a : active.getOrDefault(level.m_46472_(), NONE)) {
            if (done.add(a)) {
                out.add(a.wonder().wonder + " " + a.box());
            }
        }
        return out;
    }
}
