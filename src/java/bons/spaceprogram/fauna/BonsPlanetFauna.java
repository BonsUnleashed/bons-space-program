package bons.spaceprogram.fauna;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The fauna part of Bons Space Program (was Bons Planet Fauna 1.0.0): the owner's End, Nether, Born in Chaos, Monster
 * Expansion and Brainrot Protocol picks for the Cosmic Horizons planets (2026-10-14). Almost everything is data (spawn
 * lists, survival tags, structure copies, the Earth switch-offs of the three planet-only mods). Born in Chaos, Monster
 * Expansion and Brainrot Protocol are optional: their entries and hooks apply only when they are installed. The code does
 * three things data cannot:
 *
 * <ul>
 *   <li>Born in Chaos' spawn rules for the dark vortex, fallen chaos knight, lifestealer and nightmare stalker require the
 *       overworld; for Cosmic Horizons planets the BicSpawnRule mixins answer with the mod's own remaining conditions.
 *       Its naughtiness Krampus summons, zombie maggots and real-date seasonal events never run (planet-only mod).</li>
 *   <li>Spawn placements for two creatures that register none (lava wyrmling, Tralalerito bot), which would otherwise
 *       spawn anywhere in the column, mid-air included.</li>
 *   <li>The structure type {@code bons_space_program:cave_floor_anchor} (Rakoth in the Martian aeronos cathedrals).</li>
 * </ul>
 */
public final class BonsPlanetFauna {
    public static final String MOD_ID = bons.spaceprogram.BonsSpaceProgram.MOD_ID;

    private static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES = DeferredRegister.create(Registries.f_256938_, MOD_ID);
    public static final RegistryObject<StructureType<CaveFloorAnchorStructure>> CAVE_FLOOR_ANCHOR =
            STRUCTURE_TYPES.register("cave_floor_anchor", () -> () -> CaveFloorAnchorStructure.CODEC);

    private static final String PROCEDURES = "net.mcreator.borninchaosv.procedures.";

    private BonsPlanetFauna() {
    }

    public static void init(IEventBus modBus) {
        STRUCTURE_TYPES.register(modBus);
        modBus.addListener(BonsPlanetFauna::onSpawnPlacements);
        modBus.addListener(BonsPlanetFauna::onLoadComplete);
        MinecraftForge.EVENT_BUS.addListener(BonsPlanetFauna::onServerStopping);
        MinecraftForge.EVENT_BUS.addListener(PlanetRules::onPlacementCheck);
        MinecraftForge.EVENT_BUS.addListener(PlanetRules::onPositionCheck);
    }

    private static void onSpawnPlacements(SpawnPlacementRegisterEvent event) {
        codInWater(event);
    }

    /**
     * Alex's Mobs registers no placement for the cosmic cod (any spot). On Cosmic Horizons planets it now needs water at
     * the spot (Europa's ocean and vents, E9; CosmicCodWaterSpawnMixin lets it spawn in liquid there); elsewhere it
     * keeps spawning anywhere, as before.
     */
    @SuppressWarnings("unchecked")
    private static void codInWater(SpawnPlacementRegisterEvent event) {
        EntityType<?> cod = PlanetRules.cosmicCod();
        if (cod == null) {
            return;
        }
        SpawnPlacements.SpawnPredicate<Mob> rule = (t, level, reason, pos, random) ->
                !PlanetRules.onPlanet(level) || level.m_6425_(pos).m_205070_(net.minecraft.tags.FluidTags.f_13131_);
        event.register((EntityType<Mob>) cod, SpawnPlacements.Type.NO_RESTRICTIONS, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, rule,
                SpawnPlacementRegisterEvent.Operation.REPLACE);
        PlanetRules.LOG.info("Bons Space Program [fauna]: spawn placement for alexsmobs:cosmic_cod = in water on the planets");
    }

    private static boolean hooked(String cls, String suffix) {
        try {
            // Mixin prefixes merged handler names, so match the suffix; no class initialisation.
            for (java.lang.reflect.Method m : Class.forName(cls, false, BonsPlanetFauna.class.getClassLoader()).getDeclaredMethods()) {
                if (m.getName().endsWith(suffix)) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            PlanetRules.LOG.warn("Bons Space Program [fauna]: could not inspect {}: {}", cls, e.toString());
        }
        return false;
    }

    private static void onLoadComplete(FMLLoadCompleteEvent event) {
        String[][] checks = {
                {"DarkVortexSProcedure", "bonsFauna$planetRule"},
                {"FallenChaosKnightSProcedure", "bonsFauna$planetRule"},
                {"LifestealerSpawnProProcedure", "bonsFauna$planetRule"},
                {"NightmareStalkerNaturalnoieUsloviiePoiavlieniiaSushchnostiProcedure", "bonsFauna$planetRule"},
                {"KillinganimalsProcedure", "bonsFauna$noKrampus"},
                {"KillingVillagersProcedure", "bonsFauna$noKrampus"},
                {"ZombieMaggotsProcedure", "bonsFauna$noMaggots"},
                {"HalloweenEventSpawnProcedure", "bonsFauna$noSeasonalGear"},
                {"ChillingHorrorEventSpawnProcedure", "bonsFauna$noSeasonalGear"},
                {"ChaoticSpringEventSpawnProcedure", "bonsFauna$noSeasonalGear"}};
        if (ModList.get().isLoaded("alexsmobs")) {
            PlanetRules.LOG.info("Bons Space Program [fauna]: cosmic cod water-spawn hook merged: {}; water-life hook merged: {}",
                    hooked("net.minecraft.world.entity.Mob", "bonsFauna$codInWater"),
                    hooked("com.github.alexthe666.alexsmobs.entity.EntityCosmicCod", "bonsFauna$codLivesInWater"));
        }
        if (!ModList.get().isLoaded("born_in_chaos_v1")) {
            PlanetRules.LOG.info("Bons Space Program [fauna]: Born in Chaos not installed; its planet hooks are off");
            return;
        }
        int merged = 0;
        StringBuilder missing = new StringBuilder();
        for (String[] c : checks) {
            if (hooked(PROCEDURES + c[0], c[1])) {
                merged++;
            } else {
                missing.append(' ').append(c[0]);
            }
        }
        PlanetRules.LOG.info("Bons Space Program [fauna]: Born in Chaos hooks merged {}/{}{}", merged, checks.length,
                missing.length() == 0 ? "" : " (missing:" + missing + ")");
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        PlanetRules.LOG.info("Bons Space Program [fauna]: {}", PlanetRules.summary());
    }
}
