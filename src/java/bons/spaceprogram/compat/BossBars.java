package bons.spaceprogram.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Sweep item S7: boss bars for the five "Super" bosses of Ad Astra: More Structures. They are ordinary mobs (a corrupted
 * lunarian, martian raptor, zombified mogler, two evokers and an iron golem) with 250 health, a custom name and Glowing;
 * what marks them is their DeathLootTable ad_astra_more_structures:entities/{moon,mars,mercury,venus,glacio}_boss, which
 * also survives a template edit that swaps the mob. Each gets a ServerBossEvent (its name, health as progress) shown
 * to players within 48 blocks who can see it (line of sight, kept 5 seconds after they lose sight while still in
 * range), checked every 10 ticks; removed when it dies, unloads or the player leaves. The bar changes no stats; the
 * floor strike (NightPost.Signal) runs for them whether or not the bars are on.
 */
public final class BossBars {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final double RANGE_SQ = 48.0 * 48.0;
    private static final int LINGER_TICKS = 100;
    private static final Map<ResourceLocation, BossEvent.BossBarColor> BOSSES = Map.of(
            new ResourceLocation("bons_space_program", "entities/last_shift/glacio"), BossEvent.BossBarColor.BLUE,
            new ResourceLocation("bons_space_program", "entities/last_shift/mercury"), BossEvent.BossBarColor.YELLOW,
            new ResourceLocation("bons_space_program", "entities/last_shift/venus"), BossEvent.BossBarColor.GREEN,
            new ResourceLocation("bons_space_program", "entities/last_shift/mars"), BossEvent.BossBarColor.RED,
            new ResourceLocation("ad_astra_more_structures", "entities/moon_boss"), BossEvent.BossBarColor.WHITE,
            new ResourceLocation("ad_astra_more_structures", "entities/mars_boss"), BossEvent.BossBarColor.RED,
            new ResourceLocation("ad_astra_more_structures", "entities/mercury_boss"), BossEvent.BossBarColor.YELLOW,
            new ResourceLocation("ad_astra_more_structures", "entities/venus_boss"), BossEvent.BossBarColor.GREEN,
            new ResourceLocation("ad_astra_more_structures", "entities/glacio_boss"), BossEvent.BossBarColor.BLUE);

    private static final class Bar {
        final NightPost.Signal signal;
        final Mob boss;
        final ServerBossEvent event;
        final Map<ServerPlayer, Integer> lastSeen = new HashMap<>();
        boolean orphan;

        Bar(Mob boss, ServerBossEvent event) {
            this.boss = boss;
            this.signal = new NightPost.Signal(boss);
            this.event = event;
        }
    }

    private static final Map<Entity, Bar> BARS = new IdentityHashMap<>();

    private BossBars() {
    }

    /** EntityJoinLevelEvent (server). */
    static void onJoin(Mob mob) {
        // 2.14.0 (bug sweep T2): a creature may have no loot table at all (the helpers of Mowzie's Mobs' Umvuthana mask, Ice and
        // Fire's Myrmex swarmers), and an unchangeable map throws when it is asked for null: they never came into the world,
        // and one that was loaded or summoned during a tick took the server down.
        ResourceLocation drops = mob.m_5743_();
        BossEvent.BossBarColor color = drops == null ? null : BOSSES.get(drops);
        if (mob.m_19880_().contains("bsp_glacio_post")) color = BossEvent.BossBarColor.BLUE;
        if (color == null || BARS.containsKey(mob)) {
            return;
        }
        ServerBossEvent event = new ServerBossEvent(mob.m_5446_(), color, BossEvent.BossBarOverlay.PROGRESS);
        event.m_142711_(progress(mob));
        BARS.put(mob, new Bar(mob, event));
        LOG.debug("Bons Space Program [compat]: boss bar for {} ({}) at {} {} {} in {}", mob.m_5446_().getString(), mob.m_5743_(),
                (int) mob.m_20185_(), (int) mob.m_20186_(), (int) mob.m_20189_(), mob.m_9236_().m_46472_().m_135782_());
    }

    /** EntityLeaveLevelEvent (death removal, unload, dimension change) and LivingDeathEvent. */
    static void onGone(Entity entity) {
        Bar bar = BARS.remove(entity);
        if (bar != null) {
            bar.event.m_7706_();
        }
    }

    /** ServerTickEvent END. */
    static void tick(int now) {
        if (BARS.isEmpty()) {
            return;
        }
        boolean on = CompatConfig.structureBossBars();
        boolean viewers = now % 10 == 0;
        Iterator<Bar> it = BARS.values().iterator();
        while (it.hasNext()) {
            Bar bar = it.next();
            if (bar.orphan || bar.boss.m_213877_() || !bar.boss.m_6084_()) {
                bar.event.m_7706_();
                it.remove();
                continue;
            }
            bar.signal.tick(bar.boss);
            if (!on) {
                bar.event.m_7706_();
                bar.lastSeen.clear();
            } else {
                bar.event.m_142711_(progress(bar.boss));
                if (viewers) {
                    viewers(bar, now);
                }
            }
        }
    }

    private static void viewers(Bar bar, int now) {
        if (!(bar.boss.m_9236_() instanceof ServerLevel level) || level.m_6815_(bar.boss.m_19879_()) != bar.boss) {
            // not (or no longer) in its level, e.g. a later join listener cancelled it: show nothing; tick() drops it
            bar.event.m_7706_();
            bar.lastSeen.clear();
            bar.orphan = true;
            return;
        }
        for (ServerPlayer player : level.m_6907_()) {
            if (player.m_20280_(bar.boss) <= RANGE_SQ && bar.boss.m_142582_(player)) {
                bar.lastSeen.put(player, now);
                bar.event.m_6543_(player);
            }
        }
        for (ServerPlayer player : new ArrayList<>(bar.event.m_8324_())) {
            Integer seen = bar.lastSeen.get(player);
            if (seen == null || now - seen > LINGER_TICKS || player.m_213877_() || player.m_9236_() != level
                    || player.m_20280_(bar.boss) > RANGE_SQ) {
                bar.event.m_6539_(player);
                bar.lastSeen.remove(player);
            }
        }
    }

    /** PlayerLoggedOutEvent, PlayerChangedDimensionEvent, respawn: drop the player from every bar now. */
    static void forget(ServerPlayer player) {
        for (Bar bar : BARS.values()) {
            bar.event.m_6539_(player);
            bar.lastSeen.remove(player);
        }
    }

    static void clear() {
        BARS.clear();
    }

    private static float progress(Mob mob) {
        float max = mob.m_21233_();
        return max <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, mob.m_21223_() / max));
    }
}
