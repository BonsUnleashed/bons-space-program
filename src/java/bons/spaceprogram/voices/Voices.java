package bons.spaceprogram.voices;

import bons.spaceprogram.thirdkind.CreatureEntity;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/**
 * X7 "Voices that carry" (2.6.18, space sweep 7 lane voices; the owner 2026-11-22 "DO IT ALL!"). Every animal of ours gets
 * an ambient call, a hurt and a death sound of its own, heard as far as it is big (the big ones 48-64 blocks, the small
 * ones 16-24), the big walkers footfalls (a Strider herd rumbles), the Jovian Bell's strike cracks 80 blocks, and the
 * Thornback stops sounding like a horse. All of it is vanilla 1.20.1 sounds with pitch and volume (sounds.json, written
 * by tools/s7_voices.py with the numbers of VoiceTable): no audio file.
 *
 * <p>Registered without touching any other class (Forge scans this subscriber, as living/LivingBlocks): our voice.*
 * events as FIXED range events, so the server sends each as far as its sounds.json attenuation lets the client hear it
 * (a variable range event is sent 16 x volume blocks, whatever the client could hear). The creature classes reach it
 * through one-line hooks (the lane's patches: CreatureEntity, Thornback, EuropaLife.sound, Ecology, CreatureRenderer);
 * every hook falls back to the sound the class played before when this table has nothing for it. Look round (2026-11-23):
 * every vanilla sound an animal of ours plays, from its clips' keyframe cues or from its class (own()), has a copy here
 * (voice.<entity>.cue_*): the same vanilla sound, vanilla's variable range, a subtitle naming the animal. Nothing here ticks:
 * vanilla's own ambient timer, hurt, death and step calls decide when a sound plays. Range is never above 80 blocks,
 * the voice of vanilla's loudest mobs (Ghast and Ender Dragon, volume 5), except the Choir Spindle's dusk chord: 100,
 * the reach the proposal promised for the dusk chorus (A12 c; owner call chorus-range, 2026-11-28).
 */
@Mod.EventBusSubscriber(modid = Voices.NS, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Voices {
    static final String NS = "bons_space_program";
    public static final String AMBIENT = "ambient", HURT = "hurt", DEATH = "death", FOOTFALL = "footfall", ANGRY = "angry",
            EAT = "eat", BREATHE = "breathe", JUMP = "jump";
    /** voice.* path -> our event (created here, registered in register()). */
    private static final Map<String, SoundEvent> EVENTS = new LinkedHashMap<>();
    /** "<entity id>.<kind>" -> our event. */
    private static final Map<String, SoundEvent> HOOKS = new HashMap<>();
    /** existing event paths of ours (Europa's natives) -> their fixed range. */
    private static final Map<String, Float> FIXED = new HashMap<>();
    private static final Map<String, Integer> INTERVALS = new HashMap<>();
    /** entity id (path in our namespace, "" for another mod's) per type, filled on first use. */
    private static final Map<EntityType<?>, String> IDS = new ConcurrentHashMap<>();
    /** X5 and lane companions (A14 c, Q13 b): set true at mod construction, on both sides, by the code that replaces the
     *  1 in 3 / 5 / 8 roll with a visible count; the Jade line then always reads "Tamed with <culture>, <n> feeds"
     *  (feeds given from the creature's save key XenoTrust, 0 when absent). False (2.6.17's roll): "1 in <n>" unless the
     *  creature's save data has XenoTrust. */
    public static volatile boolean tamingCount;

    /** "<entity id>|<vanilla event path>" -> our copy of that vanilla event (look round, 2026-11-23). */
    private static final Map<String, SoundEvent> PAIRS = new HashMap<>();

    static {
        for (int i = 0; i < VoiceTable.PATHS.length; i++) {
            ResourceLocation id = new ResourceLocation(NS, VoiceTable.PATHS[i]);
            float range = VoiceTable.RANGES[i];
            // a voice that carries: a fixed range; a copy of a vanilla event (range 0): vanilla's variable range
            SoundEvent s = range > 0 ? SoundEvent.m_262856_(id, range) : SoundEvent.m_262824_(id);   // createFixed / VariableRangeEvent
            EVENTS.put(VoiceTable.PATHS[i], s);
            if (VoiceTable.HOOKS[i] != null) HOOKS.put(VoiceTable.HOOKS[i], s);
            if (VoiceTable.PAIRS[i] != null) PAIRS.put(VoiceTable.PAIRS[i], s);
        }
        for (int i = 0; i < VoiceTable.FIXED_PATHS.length; i++) FIXED.put(VoiceTable.FIXED_PATHS[i], VoiceTable.FIXED_RANGES[i]);
        for (int i = 0; i < VoiceTable.INTERVAL_IDS.length; i++) INTERVALS.put(VoiceTable.INTERVAL_IDS[i], VoiceTable.INTERVAL_TICKS[i]);
    }

    private Voices() {
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.SOUND_EVENTS, helper -> EVENTS.forEach((path, s) -> helper.register(new ResourceLocation(NS, path), s)));
    }

    /** Our entity id of e ("cradleback", "thornback", ...), or "" for another mod's entity. */
    static String id(Entity e) {
        if (e instanceof CreatureEntity c && c.species != null) return c.species.id;
        return IDS.computeIfAbsent(e.m_6095_(), t -> {                                  // getType
            ResourceLocation key = EntityType.m_20613_(t);                              // EntityType.getKey
            return key == null || !NS.equals(key.m_135827_()) ? "" : key.m_135815_();
        });
    }

    /** The hooks' one call: this entity's voice of the given kind, or the fallback (the class's own sound before X7). */
    public static SoundEvent sound(Entity e, String kind, SoundEvent fallback) {
        SoundEvent s = HOOKS.get(id(e) + '.' + kind);
        return s != null ? s : fallback;
    }

    /** Look round (2026-11-23): a vanilla sound an animal of ours plays in its class (eating, a saddle, wing beats, a
     *  product left, a startle) becomes our copy of it: the same sound, its subtitle naming the animal ("Bellback eats"
     *  instead of "Eating", "Veilwing flaps its wings" instead of "Dragon flaps"); any other sound stays as it was. */
    public static SoundEvent own(Entity e, SoundEvent vanilla) {
        if (vanilla == null) return null;
        ResourceLocation key = vanilla.m_11660_();                                            // getLocation
        if (!"minecraft".equals(key.m_135827_())) return vanilla;
        SoundEvent s = PAIRS.get(id(e) + '|' + key.m_135815_());
        return s != null ? s : vanilla;
    }

    /** Ticks between ambient calls (Mob.getAmbientSoundInterval): longer for the big ones, whose calls carry. */
    public static int interval(Entity e, int fallback) {
        Integer t = INTERVALS.get(id(e));
        return t != null ? t : fallback;
    }

    /** An elder (lane herds, A11 b: hitbox and model 1.5 to 2 times its kind's) calls deeper: pitch / sqrt(scale). The
     *  scale is read from the hitbox, so this works with or without the herds lane's classes; a calf keeps vanilla's
     *  higher voice. */
    public static float pitch(CreatureEntity c, float pitch) {
        if (c.species == null || c.m_6162_() || c.species.width <= 0) return pitch;           // isBaby
        float scale = c.m_20205_() / c.species.width;                                         // getBbWidth
        return scale > 1.05F ? pitch / (float) Math.sqrt(scale) : pitch;
    }

    /** A big walker's footfall on top of the block's own step (CreatureEntity.playStepSound: vanilla calls it every 1.67
     *  blocks walked, on the server, so the herd is heard when it is out of sight too); none while wading. */
    public static void footfall(LivingEntity e) {
        SoundEvent s = HOOKS.get(id(e) + ".footfall");
        if (s != null && !e.m_20069_()) e.m_5496_(s, 1F, e.m_6100_());                        // isInWater, playSound, getVoicePitch
    }

    /** The Thornback's step (it replaces AbstractHorse.playStepSound, the hoofbeats and the ridden gallop with its
     *  snort): its armoured footfall, now and then a snort when ridden; nothing in liquids, as the horse. */
    public static boolean step(LivingEntity e, BlockPos pos, BlockState state) {
        SoundEvent s = HOOKS.get(id(e) + ".footfall");
        if (s == null) return false;
        if (state.m_278721_()) return true;                                                   // liquid()
        boolean ridden = e.m_20160_();                                                        // isVehicle
        e.m_5496_(s, ridden ? .8F : .6F, .9F + e.m_217043_().m_188501_() * .2F);
        SoundEvent breathe = HOOKS.get(id(e) + ".breathe");
        if (ridden && breathe != null && e.m_217043_().m_188503_(12) == 0) e.m_5496_(breathe, .6F, 1F);
        return true;
    }

    /** The Thornback's jump (AbstractHorse.playJumpSound: vanilla's horse jump at 0.4). */
    public static boolean jump(LivingEntity e) {
        SoundEvent s = HOOKS.get(id(e) + ".jump");
        if (s == null) return false;
        e.m_5496_(s, .4F, 1F);
        return true;
    }

    /** Europa's natives (EuropaLife.sound): a fixed range for the voices that carry (VoiceTable.FIXED_PATHS, matched by
     *  the attenuation in sounds.json), vanilla's variable range for every other id, as before. */
    public static SoundEvent event(ResourceLocation id) {
        Float range = NS.equals(id.m_135827_()) ? FIXED.get(id.m_135815_()) : null;
        return range != null ? SoundEvent.m_262856_(id, range) : SoundEvent.m_262824_(id);       // fixed / variable range
    }

    /** The Jovian Bell's strike (Ecology.discharge): its lightning's crack heard 80 blocks away. */
    public static SoundEvent strike(SoundEvent fallback) {
        SoundEvent s = EVENTS.get("voice.jovian_bell.strike");
        return s != null ? s : fallback;
    }

    /** The Choir Spindle's dusk chord (lane herds, Ecology.chorus): heard 100 blocks away (A12 c, "heard a hundred blocks
     *  away"; VoiceTable's range and sounds.json's attenuation both say 100). */
    public static SoundEvent chord(SoundEvent fallback) {
        SoundEvent s = EVENTS.get("voice.choir_spindle.chord");
        return s != null ? s : fallback;
    }
}
