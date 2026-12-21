package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.client.AirParticle.Style;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

/**
 * 2.6.18 (space sweep 7 X11): which mote a biome's ambient particle becomes. The biomes name only the type
 * (data/bons_space_program/forge/biome_modifier/air/*.json: air_mote, air_glint or air_ember with a probability); the
 * look comes from this table by the biome at the spawn point, so one type serves several worlds. A biome not in the table
 * (a /particle command, another mod's biome) gets the type's plain default. The Moon's dust shows only in sunlight: in
 * open air (sky light 15) while the Moon's day is bright (ClientLevel.getSkyDarken above 0.45); elsewhere the spawn is
 * dropped. Colours are linear 0..1 RGB, sizes are the sprite's half-width in blocks.
 */
public final class AirStyles {
    private static float[] rgb(int hex) {
        return new float[] {((hex >> 16) & 0xFF) / 255F, ((hex >> 8) & 0xFF) / 255F, (hex & 0xFF) / 255F};
    }

    private static float[][] ramp(int... hexes) {
        float[][] out = new float[hexes.length][];
        for (int i = 0; i < hexes.length; i++) {
            out[i] = rgb(hexes[i]);
        }
        return out;
    }

    private static Style hang(float[][] colours, float size, int life, boolean sunlit, float speed) {
        return new Style(colours, null, AirParticle.HANG, size * 0.6F, size, life, life * 2, 0.45F, 0.8F, false, false, sunlit,
                AirParticle.SOFT, speed);
    }

    private static Style flakes(float[][] colours) {
        return new Style(colours, null, AirParticle.SINK, 0.035F, 0.06F, 100, 180, 0.5F, 0.85F, false, false, false, AirParticle.FLAKE, 1F);
    }

    private static Style crystals(float[][] colours) {
        return new Style(colours, null, AirParticle.SINK, 0.03F, 0.05F, 80, 150, 0.6F, 0.95F, false, true, false, AirParticle.FRAMES, 0.7F);
    }

    // ---- air_mote
    /** The Moon: slow grey dust hanging in the sunlight (regolith greys). */
    static final Style MOON_DUST = hang(ramp(0x9e9ea3, 0xb7b7bb, 0x8a8a90, 0xc9c8c4), 0.045F, 90, true, 0.5F);
    /** Jupiter: ammonia flakes, cream to buff (its high cloud tint, art/gas.py). */
    static final Style JUPITER_FLAKES = flakes(ramp(0xf3e6c8, 0xe9d4ae, 0xfff4de));
    /** Saturn: paler, golder flakes. */
    static final Style SATURN_FLAKES = flakes(ramp(0xf4ead0, 0xecdcb0, 0xfff6e0));
    /** J-1407b: rose-cream flakes. */
    static final Style J1407B_FLAKES = flakes(ramp(0xf6d8de, 0xeec2cc, 0xfff0f2));
    /** Europa: marine snow sinking through the dark water, seen where the lamps light it. */
    static final Style MARINE_SNOW = new Style(ramp(0xd8e2e6, 0xc6d4dc, 0xe8eef0), null, AirParticle.SINK, 0.018F, 0.032F, 140, 220,
            0.45F, 0.75F, false, false, false, AirParticle.SOFT, 0.5F);
    /** Mars' rift chasms: lilac-grey dust (rift whisker greys, ART_DIRECTION). */
    static final Style RIFT_DUST = hang(ramp(0x8a8ab0, 0xa09cb8, 0x7c7898), 0.04F, 80, false, 0.6F);
    /** Mars' brine sea: pale teal-white salt motes over and in the brine. */
    static final Style BRINE_MOTES = hang(ramp(0xcfe9ef, 0xbfe0dc, 0xe6f4f2), 0.03F, 90, false, 0.6F);
    // ---- air_glint
    /** J-1900: nickel glitter, silver to pale gold, twinkling. */
    static final Style NICKEL_GLITTER = new Style(ramp(0xd8d4c8, 0xe8dcb0, 0xc8ccd0), null, AirParticle.HANG, 0.03F, 0.05F, 50, 100,
            0.6F, 0.95F, false, true, false, AirParticle.FRAMES, 0.4F);
    /** Uranus: pale cyan ice crystals. */
    static final Style URANUS_ICE = crystals(ramp(0xd6f6f4, 0xbfeeee, 0xf0ffff));
    /** Neptune: pale blue ice crystals. */
    static final Style NEPTUNE_ICE = crystals(ramp(0xc2d2fa, 0xa8bef4, 0xe8f0ff));
    // ---- air_ember
    /** Mars' lava tubes: embers rising from the lava, hot gold cooling to dull red. */
    static final Style TUBE_EMBERS = new Style(ramp(0xffe08a, 0xffc060, 0xffb050), rgb(0xa02810), AirParticle.RISE, 0.025F, 0.045F, 30, 70,
            0.7F, 1.0F, true, false, false, AirParticle.FRAMES, 1F);
    // ---- JU6 (LightningBlooms): a colony's flare and its sparks (the colony's amber, art/gas.py)
    static final Style BLOOM_FLARE = new Style(ramp(0xffd07a, 0xf2aa48, 0xfff0c4), null, AirParticle.FLARE, 0.75F, 1.05F, 18, 24,
            0.75F, 0.9F, true, false, false, AirParticle.SOFT, 1F);
    static final Style BLOOM_SPARK = new Style(ramp(0xfff4d0, 0xffe090, 0xffffff), rgb(0xff8a2a), AirParticle.SPARK, 0.035F, 0.06F, 12, 22,
            0.8F, 1.0F, true, true, false, AirParticle.FRAMES, 1F);

    // ---- 2.6.18 (space sweep 7, lane air_big): A17 / A18. Spawned by code (AirParticle.make), never by a biome, except
    // SKYLIGHT_GOLD (HO8, the skylight pits' own mote).
    /** HO8 (flora lane's light shafts): slow warm-gold motes drifting down the skylight pits, lit like dust in a sunbeam. */
    static final Style SKYLIGHT_GOLD = new Style(ramp(0xffe7b0, 0xf8dc9a, 0xfff2d2), null, AirParticle.SINK, 0.025F, 0.045F, 120, 220,
            0.55F, 0.9F, false, false, false, AirParticle.SOFT, 0.35F);
    /** A18 a: Glacio's ice storm: grains of ice streaming sideways over the snow. */
    static final Style ICE_GRAIN = new Style(ramp(0xeef6ff, 0xdce8f6, 0xffffff), null, AirParticle.DRIFT, 0.018F, 0.032F, 24, 42,
            0.55F, 0.85F, false, false, false, AirParticle.SOFT, 1F);
    /** A18 a: diamond rain glinting where it lands on a deck: a small bounce and a twinkle. */
    static final Style DIAMOND_GLINT = new Style(ramp(0xe8ffff, 0xc8f4ff, 0xffffff), null, AirParticle.SPARK, 0.025F, 0.04F, 8, 16,
            0.8F, 1.0F, false, true, false, AirParticle.FRAMES, 1F);
    /** A18 a / g: acid steam where the acid storm lands, and the rocks steaming after it. */
    // 2.6.18 photo review: Minecraft's particle shader drops fragments under alpha 0.1, so the faint puffs below lost most
    // of their sprite (the dawn vapour all of it): their alphas rise, sizes a little
    static final Style ACID_STEAM = new Style(ramp(0xece8d4, 0xdedcc6, 0xf4f0e0), null, AirParticle.PUFF, 0.12F, 0.24F, 28, 56,
            0.24F, 0.40F, false, false, false, AirParticle.SOFT, 1F);
    /** A18 g: Mars after a dust storm: pale dust settling out of the air. */
    static final Style SETTLING_DUST = new Style(ramp(0xe8d4ba, 0xdcc4a4, 0xf2e4ce), null, AirParticle.SINK, 0.02F, 0.038F, 110, 190,
            0.4F, 0.7F, false, false, false, AirParticle.SOFT, 0.5F);
    /** A18 b: grains of cloud streaming past in a squall (darker than the giants' flakes). */
    static final Style SQUALL_JUPITER = squall(ramp(0xb89870, 0xa07c58, 0xc8ac88));
    static final Style SQUALL_SATURN = squall(ramp(0xc8b078, 0xb49a60, 0xd8c494));
    static final Style SQUALL_J1407B = squall(ramp(0xc08890, 0xa87078, 0xd0a0a8));
    /** A17 a: a dust devil's grains (the dust storm's colours, a little paler), circling its axis. */
    static final Style DEVIL_GRAIN = new Style(ramp(0xe0a874, 0xd09868, 0xecbc8c, 0xc08a5c), null, AirParticle.SWIRL, 0.02F, 0.04F, 40, 80,
            0.4F, 0.75F, false, false, false, AirParticle.SOFT, 1F);
    /** A17 a: the spray of grains a passing dust devil throws at you. */
    static final Style DEVIL_SPRAY = new Style(ramp(0xe0a874, 0xd09868, 0xecbc8c), null, AirParticle.DRIFT, 0.02F, 0.035F, 18, 34,
            0.45F, 0.8F, false, false, false, AirParticle.SOFT, 1F);
    /** A17 e: the Moon's charged regolith glittering at sunrise and sunset, close to the ground. */
    static final Style CHARGED_GLITTER = new Style(ramp(0xe8f0ff, 0xd0dcf4, 0xffffff), null, AirParticle.HANG, 0.02F, 0.034F, 20, 40,
            0.6F, 1.0F, false, true, false, AirParticle.FRAMES, 0.3F);
    /** A17 e: grains of charged dust hopping off the surface and falling back. */
    static final Style CHARGED_HOP = new Style(ramp(0xb8b8be, 0xc8c8cc, 0xa8a8b0), null, AirParticle.SPARK, 0.015F, 0.025F, 14, 26,
            0.5F, 0.85F, false, false, false, AirParticle.SOFT, 1F);
    /** A17 f: lava spatter thrown up by the breathing lava sea. */
    // 2.6.18 photo review: bigger, and cooling only to a bright orange-red (cooling to dark red they read as dark specks)
    static final Style LAVA_SPATTER = new Style(ramp(0xfff0a0, 0xffd060, 0xffe080), rgb(0xe05818), AirParticle.SPARK, 0.07F, 0.13F, 16, 30,
            0.9F, 1.0F, true, false, false, AirParticle.FRAMES, 1F);
    // A17 g fumarole steam, A17 b dawn vapour, A4 plume-foot vapour and A10 spring steam are SoftPuffs since the photo
    // review of session C6 (as particles they darkened the pack's haze behind them): their looks are in Fumaroles,
    // DawnVapour and PlumesAndSprings
    /** A18 c: the cathedral's spore fall: slow glowing spores, teal and gold. */
    static final Style SPORE_FALL = new Style(ramp(0x9ff0d8, 0x7ee0c8, 0xffe9a0, 0xc8f8e8), null, AirParticle.SINK, 0.04F, 0.065F, 140, 240,
            0.7F, 1.0F, true, true, false, AirParticle.SOFT, 0.45F);
    /** The cathedral's everyday spores (its ambient particle, not the dusk spore fall): fewer, dimmer, glowing, twinkling. */
    static final Style CATHEDRAL_SPORES = new Style(ramp(0x9ff0d8, 0x7ee0c8, 0xffe9a0), null, AirParticle.SINK, 0.025F, 0.04F, 140, 240,
            0.5F, 0.85F, true, true, false, AirParticle.FRAMES, 0.4F);
    /** A18 c: a bulb's pulse during the spore fall (the JU6 flare in the cathedral's teal). */
    static final Style BULB_PULSE = new Style(ramp(0x9ff0d8, 0xb8f8e4, 0xe0fff4), null, AirParticle.FLARE, 0.55F, 0.8F, 16, 22,
            0.55F, 0.75F, true, false, false, AirParticle.SOFT, 1F);
    /** A17 d: dust thrown up at the foot of a rockfall (grey regolith). */
    // 2.6.18 photo review (session C4): grey on the grey regolith did not read: a darker, shadowed dust, bigger, denser
    static final Style ROCK_DUST = new Style(ramp(0x7a7672, 0x6c6864, 0x86827e), null, AirParticle.PUFF, 0.4F, 0.7F, 40, 70,
            0.5F, 0.7F, false, false, false, AirParticle.SOFT, 1F);
    /** A4 (outer_engine's plumes): ice grains thrown up at the foot of a Europa plume, falling back and glittering. */
    // 2.6.18 photo review (session H: the feet and springs ran, 7645 puffs / 2026 steam, and did not read): all larger,
    // denser; the steam a little grey so it shows against snow as well as against the sky
    static final Style PLUME_GRAIN = new Style(ramp(0xf4f8ff, 0xdde9f7, 0xffffff), null, AirParticle.SPARK, 0.05F, 0.09F, 36, 56,
            0.75F, 1.0F, false, true, false, AirParticle.FRAMES, 1F);

    private static Style squall(float[][] colours) {
        return new Style(colours, null, AirParticle.DRIFT, 0.03F, 0.055F, 30, 55, 0.5F, 0.85F, false, false, false, AirParticle.FLAKE, 1F);
    }

    private static final Map<ResourceLocation, Style> MOTES = Map.of(
            new ResourceLocation("cosmos", "earth_moon_land"), MOON_DUST,
            new ResourceLocation("bons_space_program", "lunar_maria"), MOON_DUST,
            new ResourceLocation("cosmos", "jupiter_gas_lands"), JUPITER_FLAKES,
            new ResourceLocation("cosmos", "saturn_gas_lands"), SATURN_FLAKES,
            new ResourceLocation("cosmos", "j_1407b_gas_lands"), J1407B_FLAKES,
            new ResourceLocation("bons_space_program", "europa_ocean"), MARINE_SNOW,
            new ResourceLocation("bons_space_program", "europa_vents"), MARINE_SNOW,
            new ResourceLocation("bons_space_program", "mars_rift_chasms"), RIFT_DUST,
            new ResourceLocation("bons_space_program", "mars_brine_sea"), BRINE_MOTES,
            // 2.6.18 (lane air_big, HO8): the skylight pits' gold motes in the light shafts
            new ResourceLocation("bons_space_program", "mars_skylight_pits"), SKYLIGHT_GOLD);
    private static final Map<ResourceLocation, Style> GLINTS = Map.of(
            new ResourceLocation("cosmos", "nickel_wastelands"), NICKEL_GLITTER,
            new ResourceLocation("cosmos", "nickle_yard"), NICKEL_GLITTER,
            new ResourceLocation("bons_space_program", "meteoric_iron_fields"), NICKEL_GLITTER,
            new ResourceLocation("cosmos", "uranus_gas_lands"), URANUS_ICE,
            new ResourceLocation("cosmos", "neptune_gas_lands"), NEPTUNE_ICE,
            // 2.6.18 photo review: the cathedral's ambient particle was vanilla's spore_blossom_air, lit by the hall's dark
            // (black squares in session B); now its own glowing spores (biome modifier air/mars_cathedral_spores.json)
            new ResourceLocation("bons_space_program", "mars_aeronos_cathedral"), CATHEDRAL_SPORES);
    private static final Map<ResourceLocation, Style> EMBERS = Map.of(
            new ResourceLocation("bons_space_program", "mars_lava_tubes"), TUBE_EMBERS);

    private AirStyles() {
    }

    /** The style for a spawn of {@code kind} at x, y, z, or null when it should not appear (the Moon's dust out of sunlight). */
    static Style style(int kind, ClientLevel level, double x, double y, double z) {
        BlockPos pos = BlockPos.m_274561_(x, y, z);
        Holder<Biome> biome = level.m_204166_(pos);
        ResourceLocation id = biome.m_203543_().map(ResourceKey::m_135782_).orElse(null);
        Map<ResourceLocation, Style> table = kind == AirParticle.KIND_GLINT ? GLINTS : kind == AirParticle.KIND_EMBER ? EMBERS : MOTES;
        Style s = id == null ? null : table.get(id);
        if (s == null) {
            s = kind == AirParticle.KIND_GLINT ? NICKEL_GLITTER : kind == AirParticle.KIND_EMBER ? TUBE_EMBERS : RIFT_DUST;
        }
        if (s.sunlit() && !(level.m_45527_(pos) && level.m_104805_(1.0F) > 0.45F)) {
            return null;   // canSeeSky, getSkyDarken: the Moon's dust shows in its sunlight only
        }
        return s;
    }
}
