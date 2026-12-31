package bons.spaceprogram;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Bons Space Program: everything this pack adds to space, in one mod.
 *
 * <ul>
 *   <li>ships: Valkyrien Skies ships in Cosmic Horizons' space and the blocks to fly them (thrusters, gyro, drag inducer,
 *       magnets, magnetic boots, rocket assembler), with CC:Tweaked, Jade, JEI, Create Ponder and a Patchouli guide;</li>
 *   <li>compat: Cosmic Horizons, Ad Astra, Valkyrien Skies and Distant Horizons working together (fixes, planet weather,
 *       gravity bubbles, star-system fauna, Lunarian trades, performance gates);</li>
 *   <li>lifesupport: Ad Astra's oxygen and temperature rules in Cosmic Horizons' worlds, suits with tanks, ship oxygen;</li>
 *   <li>planets: round planets, rings and atmospheres instead of Cosmic Horizons' cubes;</li>
 *   <li>feed: the Thruster Fuel Injector (liquid fuels and Clockwork's gas heat into thrusters and machines);</li>
 *   <li>logistics: Ad Astra space stations in the star systems, cargo rockets, the gas scoop and liquefied gases, the
 *       Space Program advancements;</li>
 *   <li>europa: five species for Europa's ocean; fauna: End, Nether and planet-only creatures and their sites;</li>
 *   <li>thirdkind (2.5.0, was the mod the creature module): the planets' creatures, their samples, cultures and
 *       cuisine, the meteors and labs; its Biomancy line (serums, lab experiments) only with Biomancy; 2.6.10: the
 *       Bellback and Veilwing are our own mounts, so Ice and Fire is no dependency any more;</li>
 *   <li>data: planet terrain (incl. the Martian Hollows), planet life and structures, survival recipes and ores, the
 *       overworld sky, and where the Third Kind creatures live on the planets;</li>
 *   <li>landforms (2.6.18, space sweep 7): terrain function types of our own (craters at every size, landmarks at
 *       chosen places, polygons, long ridges and cliffs, dunes, bands) and two surface conditions;</li>
 *   <li>worldedit (2.8.4): the worldgen edits, delegating structures and structure processors our data used from
 *       Lithostitched, ported from it (MIT), so Lithostitched is no dependency; Clockwork is optional too (feed).</li>
 *   <li>standin (2.21.0): Ad Astra is optional; without it lifesupport keeps the air itself, and the blocks, fluids and data of
 *       Ad Astra's that the planets are made of come along as our own (the built-in pack builtin/no_ad_astra).</li>
 * </ul>
 * Every part is initialised here in a fixed order; none is a mod of its own any more. Install on the server and every
 * client.
 */
@Mod(BonsSpaceProgram.MOD_ID)
public final class BonsSpaceProgram {
    public static final String MOD_ID = "bons_space_program";
    public static final Logger LOG = LogManager.getLogger("Bons Space Program");

    public BonsSpaceProgram() {
        IEventBus mod = FMLJavaModLoadingContext.get().getModEventBus();
        ModLoadingContext context = ModLoadingContext.get();
        context.registerConfig(ModConfig.Type.COMMON, SpaceProgramConfig.COMMON, MOD_ID + "-common.toml");
        context.registerConfig(ModConfig.Type.CLIENT, SpaceProgramConfig.CLIENT, MOD_ID + "-client.toml");
        context.registerConfig(ModConfig.Type.SERVER, SpaceProgramConfig.SERVER, MOD_ID + "-server.toml");
        mod.addListener(BonsSpaceProgram::conditions);
        SpaceTab.register(mod);
        bons.spaceprogram.survey.Fieldwork.register(mod);
        bons.spaceprogram.ships.space.Bridge.register(mod);
        bons.spaceprogram.ships.BonsSpaceShips.init(mod);
        bons.spaceprogram.compat.BonsSpaceCompat.init(mod);
        bons.spaceprogram.lifesupport.BonsLifeSupport.init(mod);
        bons.spaceprogram.planets.BonsRoundPlanets.init(mod);
        bons.spaceprogram.feed.BonsThrusterFeed.init(mod);
        bons.spaceprogram.logistics.Logistics.init(mod);
        bons.spaceprogram.outpost.Outpost.init(mod);   // 2.12.0: weather mast, alien planter, what the gases do in the world
        bons.spaceprogram.frontier.Frontier.init(mod);   // 2.19.0: refuelling on the spot, garden deck, airlocks, bearings, rovers
        bons.spaceprogram.standin.StandIns.init(mod);   // 2.21.0: what the planets need of Ad Astra's, when it is not installed
        bons.spaceprogram.europa.EuropaLife.init(mod);
        bons.spaceprogram.fauna.BonsPlanetFauna.init(mod);
        bons.spaceprogram.thirdkind.XenoMod.init(mod);
        bons.spaceprogram.extras.Extras.init(mod);
        bons.spaceprogram.worlds.Worlds.init(mod);
        bons.spaceprogram.landforms.Landforms.init(mod);
        bons.spaceprogram.worldedit.WorldEdits.init(mod);   // 2.8.4: worldgen edits, delegating structures, processors (was Lithostitched)
        bons.spaceprogram.wildlife.NativeLife.init(mod);
        bons.spaceprogram.species7.Species7.init(mod);   // 2.6.18 (space sweep 7, lane models): A13 animals, A11 f far life
        bons.spaceprogram.mooncaves.MoonCaves.init(mod);   // the Moon's cave biomes and their animals
        bons.spaceprogram.moonhunter.MoonHunter.init(mod);   // the Rille Wraith, hunter of the Moon's caves
        bons.spaceprogram.stowaway.Stowaway.init(mod);   // the Unlisted Passenger, the ship lamp and the shed husk
        SpaceNetwork.register();
        MinecraftForge.EVENT_BUS.addListener(SpaceProgramCommands::register);
    }

    /** 2.21.0: a recipe condition of our own. Not in the constructor: the mods are made side by side, and Forge's list of them is not. */
    private static void conditions(RegisterEvent event) {
        if (event.getRegistryKey().equals(ForgeRegistries.Keys.RECIPE_SERIALIZERS)) {
            CraftingHelper.register(new bons.spaceprogram.compat.OtherInTag.Serializer());
        }
    }
}
