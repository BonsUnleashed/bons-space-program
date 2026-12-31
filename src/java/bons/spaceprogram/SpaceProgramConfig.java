package bons.spaceprogram;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Bons Space Program's three config files, one section per part of the mod:
 * <ul>
 *   <li>bons_space_program-common.toml (both sides): [ships], [compat], [life_support], [planets], [feed], [stations],
 *       [cargo], [scoop], [advancements], [europa], [wildlife] (2.6.18);</li>
 *   <li>bons_space_program-client.toml: [ships], [planets], [shaders] (2.6.8);</li>
 *   <li>serverconfig/bons_space_program-server.toml (per world, seeded from defaultconfigs/, sent to clients at login):
 *       [ships], [compat], [worlds].</li>
 * </ul>
 * The modules keep their own value fields and accessors; this class only decides where each key lives. Built before any
 * module runs (BonsSpaceProgram registers it first), so no module reads a value of an unbuilt spec.
 */
public final class SpaceProgramConfig {
    public static final ForgeConfigSpec COMMON;
    public static final ForgeConfigSpec CLIENT;
    public static final ForgeConfigSpec SERVER;

    static {
        ForgeConfigSpec.Builder common = new ForgeConfigSpec.Builder();
        common.comment("Space ships: chat and HUD hints (both sides).").push("ships");
        bons.spaceprogram.ships.ShipsConfig.defineCommon(common);
        common.pop();
        common.comment("Cosmic Horizons, Ad Astra, Valkyrien Skies and Distant Horizons working together; fixes, planet weather,",
                "gravity, star-system fauna, Lunarian trades.").push("compat");
        bons.spaceprogram.compat.CompatConfig.define(common);
        common.pop();
        common.comment(bons.spaceprogram.lifesupport.Air.AD_ASTRA
                        ? "Ad Astra's oxygen and temperature rules in Cosmic Horizons' worlds, suits, ship oxygen, Mars' warm depths."
                        : "Air and temperature in Cosmic Horizons' worlds, suits, ships' cabins, Mars' warm depths.")
                .push("life_support");
        bons.spaceprogram.lifesupport.LifeConfig.define(common);
        if (!bons.spaceprogram.lifesupport.Air.AD_ASTRA) {   // 2.21.0: our own Oxygen Distributor and gauge
            bons.spaceprogram.lifesupport.LifeConfig.defineRooms(common);
        }
        common.pop();
        common.comment("Round planets: entering a planet follows its round shape (set the same on the server and every client).")
                .push("planets");
        bons.spaceprogram.planets.RoundConfig.defineCommon(common);
        common.pop();
        common.comment("The Thruster Fuel Injector.").push("feed");
        bons.spaceprogram.feed.FeedConfig.define(common);
        common.pop();
        bons.spaceprogram.logistics.SpaceConfig.define(common);   // [stations], [cargo], [scoop], [advancements]
        bons.spaceprogram.outpost.OutpostConfig.define(common);   // 2.12.0: [greenhouse], [gases]
        bons.spaceprogram.frontier.FrontierConfig.define(common);   // 2.19.0: [refuel], [garden_deck], [airlocks], [bearings], [rovers]
        common.comment("Europa's ocean life.").push("europa");
        bons.spaceprogram.europa.EuropaConfig.define(common);
        common.pop();
        // 2.6.18 (space sweep 7, lane herds): the herd director, elders, calves, colonies and the wild behaviours
        common.comment("The planets' wildlife: the herd director and the herds' life.").push("wildlife");
        bons.spaceprogram.thirdkind.WildConfig.define(common);
        common.pop();
        COMMON = common.build();

        ForgeConfigSpec.Builder client = new ForgeConfigSpec.Builder();
        client.push("ships");
        bons.spaceprogram.ships.ShipsConfig.defineClient(client);
        client.pop();
        client.comment("How the round planets are drawn.").push("planets");
        bons.spaceprogram.planets.RoundConfig.defineClient(client);
        client.pop();
        // 2.6.8 (space sweep 5 T2; first built for 2.6.5, which was parked)
        client.comment("Shader packs (Oculus): the worlds' shaders built at the title screen.").push("shaders");
        bons.spaceprogram.compat.ShaderWarmupConfig.define(client);
        client.pop();
        // 2.12.0 (N1 and "we need some background music / ambiance in space")
        client.comment("What space sounds like: engines, machines, music, ambience.").push("sounds");
        bons.spaceprogram.sound.SoundConfig.define(client);
        client.pop();
        CLIENT = client.build();

        ForgeConfigSpec.Builder server = new ForgeConfigSpec.Builder();
        server.comment("Space ships (per world). Section and key names follow Starlance's config.").push("ships");
        bons.spaceprogram.ships.ShipsConfig.defineServer(server);
        server.pop();
        server.comment("Compat switches both sides use (per world; Forge sends the server's values to every client at login).")
                .push("compat");
        bons.spaceprogram.compat.CompatConfig.defineServer(server);
        server.pop();
        server.comment("New worlds content: the derelict observatory at Gaia BH-1 (per world).").push("worlds");
        bons.spaceprogram.worlds.WorldsConfig.defineServer(server);
        server.pop();
        SERVER = server.build();
    }

    private SpaceProgramConfig() {
    }
}
