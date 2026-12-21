package bons.spaceprogram.thirdkind;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 2.6.18 (space sweep 7, lane herds; the owner's call mars-other-monsters = yes, a repair of his standing rule "Mars'
 * surface is lifeless, the Hollows keep their life"): the world places no mob of ANY mod under Mars' open sky. AN refused
 * our own animals there (WildLife.canSpawn); Ad Astra's martian raptor and every other type in Mars' spawn lists could
 * still be placed on pit floors, carver floors and rims at night.
 *
 * <p>The rule: in cosmos:marslands only, for the reasons by which the world places a mob by itself
 * (WildLife.worldPlaced: NATURAL, CHUNK_GENERATION, REINFORCEMENT, PATROL, EVENT), at a spot that sees the sky
 * (Ecology.marsSky, the same predicate as AN: skylight shafts and pit floors that see the sky count as the sky; the
 * Hollows under rock are untouched). Spawners, spawn eggs, commands, breeding, structures, conversions, summons, jockeys,
 * buckets and dispensers are never refused. A mob that walks out under the sky is left alone (only placing is refused).
 *
 * <p>Which Forge 47 hook sees which path (read from the 47.4.28 classes: the patched server jar and the universal jar):
 * <ul>
 * <li>SpawnPlacementCheck, posted by SpawnPlacements.checkSpawnRules for EVERY type (one without placement data too):
 * the natural spawner (NaturalSpawner.isValidSpawnPostitionForType, NATURAL), chunk generation
 * (spawnMobsForChunkGeneration, CHUNK_GENERATION, the level a WorldGenRegion), zombie reinforcements (Zombie.hurt,
 * REINFORCEMENT), and any mod spawner that asks the same rule. Refused here before the mob is even made.</li>
 * <li>PositionCheck, posted by ForgeEventFactory.checkSpawnPosition: the natural spawner (isValidPositionForMob,
 * NATURAL), chunk generation (CHUNK_GENERATION), and mods that call it.</li>
 * <li>FinalizeSpawn, posted by ForgeEventFactory.onFinalizeSpawn, to which Forge's coremod (method_redirector.js with
 * finalize_spawn_targets.json) turns every Mob.finalizeSpawn call in the vanilla classes that place mobs: the natural
 * spawner, chunk generation, PatrolSpawner (PATROL), Raid (EVENT), PhantomSpawner, CatSpawner, VillageSiege, Zombie and
 * EntityType.create (so WanderingTraderSpawner's EVENT and every mod's EntityType.spawn with a reason), and mods that
 * call onFinalizeSpawn. Cancelling the spawn marks the mob (Mob.setSpawnCancelled): Forge's own join listener
 * (ForgeInternalHandler.builtinMobSpawnBlocker) drops it from ServerLevel.addFreshEntity, WorldGenRegion.addFreshEntity
 * drops it at chunk generation. On Mars the vanilla custom spawners never run (only the overworld has them) and its
 * dimension type has no raids, so PATROL and EVENT can only come from mods.</li>
 * </ul>
 * Not seen by any Forge hook: a mod that calls Mob.finalizeSpawn itself in its own spawner (the coremod rewrites vanilla
 * classes only) without asking checkSpawnRules or checkSpawnPosition.
 *
 * <p>Cost: per spawn attempt, in every world, one level-class test and one ResourceKey comparison (identity first; no
 * allocation); on Mars only, the reason test and one sky-light read.
 */
@Mod.EventBusSubscriber(modid = XenoMod.ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MarsSkyRule {
    private MarsSkyRule() {
    }

    /** Mars' surface world, cosmos:marslands (HerdDirector.MARS). ResourceKey.equals is identity first, then the names. */
    static final ResourceKey<Level> MARS = ResourceKey.m_135785_(Registries.f_256858_, new ResourceLocation(HerdDirector.MARS));

    /** Rig control only: the fixture's full-pack watch runs the same jar with the rule off (as HerdDirector.trace, nothing
     *  in the mod writes it). */
    public static boolean off;

    /** The world of a spawn check: the ServerLevel for natural spawning, a WorldGenRegion's level for chunk generation. */
    static Level worldOf(LevelAccessor level) {
        return level instanceof Level l ? l : level instanceof ServerLevelAccessor s ? s.m_6018_() : null;
    }

    /** Whether a check's world is Mars' surface world: the first, cheap test of every hook below. */
    static boolean onMars(LevelAccessor level) {
        Level world = worldOf(level);
        return world != null && MARS.equals(world.m_46472_());
    }

    /** Ecology.marsSky's test: a spot on Mars that sees the sky. */
    static boolean marsSky(Level level, BlockPos pos) {
        return MARS.equals(level.m_46472_()) && level.m_45527_(pos);
    }

    static boolean marsSky(LevelAccessor level, BlockPos pos) {
        return onMars(level) && level.m_45527_(pos);
    }

    /** The natural spawner, chunk generation, reinforcements: refused before the mob exists (LOWEST: our answer is the last). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void placement(MobSpawnEvent.SpawnPlacementCheck event) {
        ServerLevelAccessor level = event.getLevel();
        if (!off && onMars(level) && WildLife.worldPlaced(event.getSpawnType()) && Ecology.marsSky(level, event.getPos()))
            event.setResult(Event.Result.DENY);
    }

    /** Forge's position check (the natural spawner, chunk generation, mods that ask it). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void position(MobSpawnEvent.PositionCheck event) {
        ServerLevelAccessor level = event.getLevel();
        if (!off && onMars(level) && WildLife.worldPlaced(event.getSpawnType()) && Ecology.marsSky(level, event.getEntity().m_20183_()))
            event.setResult(Event.Result.DENY);
    }

    /** Every finalize-spawn the coremod routes through Forge (patrols, events, phantoms, EntityType.spawn...): the spawn is
     *  cancelled, and the event too, so neither finalizeSpawn nor the listeners after this one make riders, jockeys or gear
     *  for a mob that never joins. HIGHEST and receiveCanceled: first, and also after another listener's cancel. */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void finalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        ServerLevelAccessor level = event.getLevel();
        if (off || !onMars(level) || !WildLife.worldPlaced(event.getSpawnType())) return;
        Mob mob = event.getEntity();
        // a mob already in the world cannot be cancelled (Forge throws); vanilla finalizes before adding, always
        if (mob.isAddedToWorld() || !Ecology.marsSky(level, mob.m_20183_())) return;
        event.setSpawnCancelled(true);
        event.setCanceled(true);
    }
}
