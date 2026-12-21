package bons.spaceprogram.wildlife;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

// Generated from wildlife/roster.txt. Legacy ids are read-only aliases for saved config rows.
public enum Kind {
    FIRN_AUGER("ad_astra:glacian_ram", "land", MobCategory.CREATURE, .90F, 1.15F, 22, .24, 4, "guard", 0x57949e, 0xffa850),
    TARN_CANDELABRA("alexsmobs:moose", "land", MobCategory.CREATURE, 1.25F, 2.10F, 35, .26, 6, "guard", 0x8c5440, 0xb4ffcf),
    CORNICE_REAVER("alexsmobs:snow_leopard", "land", MobCategory.CREATURE, .92F, .88F, 27, .32, 5, "firn_auger+quiltling+snow_flute+keel_diver", 0x546d92, 0xff7545),
    FANHOOF("blastfromthepast:glaceros", "land", MobCategory.CREATURE, 1.13F, 1.44F, 30, .26, 4, "guard", 0x9283a0, 0xebc153),
    SNOW_FLUTE("blastfromthepast:snowdo", "land", MobCategory.CREATURE, .59F, .86F, 10, .27, 0, "flee", 0xb86550, 0x78ebdc),
    MORAINE_TUSKER("blastfromthepast:frostomper", "land", MobCategory.CREATURE, 1.86F, 2.20F, 68, .19, 9, "guard", 0x58597c, 0xf0a756),
    KEEL_DIVER("fowlplay:penguin", "shore", MobCategory.CREATURE, .55F, .84F, 14, .22, 0, "flee", 0x2c5972, 0xff7458),
    ICEBREAK_MAUL("minecraft:polar_bear", "land", MobCategory.CREATURE, 1.34F, 1.43F, 36, .23, 7, "keel_diver", 0x88b5c9, 0x675ad8),
    QUILTLING("biomancy:thick_fur_sheep", "land", MobCategory.CREATURE, .86F, .97F, 17, .22, 0, "flee", 0xaf7954, 0xc76262),
    DUSK_CHIME("minecraft:bat", "air", MobCategory.AMBIENT, .44F, .38F, 6, .26, 0, "flee", 0x76489f, 0x6dffdb),
    MIRROR_DACE("minecraft:salmon", "water", MobCategory.WATER_AMBIENT, .55F, .36F, 5, .27, 0, "school", 0x297d89, 0xf57e6a),
    REED_BELL("minecraft:frog", "shore", MobCategory.CREATURE, .53F, .47F, 10, .28, 0, "flee", 0x339873, 0xffbe31),
    ABYSS_CHANDELIER("minecraft:glow_squid", "deep", MobCategory.UNDERGROUND_WATER_CREATURE, .87F, .94F, 12, .16, 0, "pulse", 0x524090, 0x54eafa),
    INK_PARASOL("minecraft:squid", "water", MobCategory.WATER_CREATURE, .92F, .89F, 12, .18, 0, "flee", 0x863e6d, 0xf4d3bb),
    BRASS_SHOAL("minecraft:cod", "water", MobCategory.WATER_AMBIENT, .44F, .31F, 5, .25, 0, "school", 0xa25e4b, 0x4ffbd3),
    KILN_STILT("minecraft:strider", "raft", MobCategory.CREATURE, .82F, 1.57F, 22, .23, 0, "graze", 0xa13c30, 0xffde5b),
    SLAG_BARGE("alexsmobs:laviathan", "raft", MobCategory.CREATURE, 1.75F, 1.12F, 50, .17, 7, "guard", 0x635262, 0xffa33c),
    EMBER_SPRAT("netherdepthsupgrade:searing_cod", "lava", MobCategory.WATER_AMBIENT, .48F, .32F, 6, .25, 0, "school", 0xb53825, 0xfff499),
    CLINKER_BLOOM("netherdepthsupgrade:lava_pufferfish", "lava", MobCategory.WATER_AMBIENT, .54F, .50F, 9, .19, 2, "guard", 0x833743, 0xffe57b),
    GLASS_LANCET("netherdepthsupgrade:obsidianfish", "lava", MobCategory.WATER_AMBIENT, .55F, .31F, 7, .3, 0, "flee", 0x423c65, 0xff5634),
    CRUCIBLE_FRY("netherdepthsupgrade:magmacubefish", "lava", MobCategory.WATER_AMBIENT, .40F, .38F, 5, .23, 0, "pulse", 0xe55727, 0xfff495),
    FLARE_RIBBON("netherdepthsupgrade:blazefish", "lava", MobCategory.WATER_AMBIENT, .52F, .32F, 7, .29, 0, "school", 0xdf4925, 0xfff8ac),
    SCORIA_SKIPPER("alexsmobs:stradpole", "lava", MobCategory.WATER_AMBIENT, .46F, .36F, 6, .25, 0, "school", 0x593942, 0xffdf71),
    FORGE_LACE("butterflies:lava", "air", MobCategory.AMBIENT, .39F, .31F, 5, .24, 0, "flee", 0x843041, 0xffe863),
    FLINT_WYVERN("ender_wyrmlings:lava_wyrmling", "air", MobCategory.MONSTER, .97F, .81F, 23, .31, 5, "player", 0x793f35, 0xffd558),
    BASALT_SAW("alexsmobs:bone_serpent", "lava", MobCategory.MONSTER, .91F, .66F, 34, .35, 6, "player", 0x50424b, 0xff6429),
    RAIN_BLADDER("alexsmobs:endergrade", "air", MobCategory.CREATURE, 1.04F, 1.14F, 22, .16, 0, "pulse", 0x6870ad, 0x72f9d1),
    CRESCENT_GULLET("alexsmobs:cosmaw", "air", MobCategory.CREATURE, 1.32F, .83F, 31, .28, 5, "rain_bladder+orbit_shoal", 0x3b538a, 0xf38ebd),
    ORBIT_SHOAL("alexsmobs:cosmic_cod", "air", MobCategory.WATER_AMBIENT, .43F, .34F, 6, .22, 0, "school", 0x456ba8, 0xeec164),
    ISOBAR_KITE("mowziesmobs:naga", "air", MobCategory.MONSTER, 1.54F, .90F, 34, .33, 6, "player", 0x794b97, 0xfdd462),
    SCARLET_CLEAVER("ad_astra:martian_raptor", "land", MobCategory.MONSTER, .91F, 1.31F, 24, .32, 5, "player", 0xac4131, 0x91f3d9),
    FUMAROLE_BOAR("ad_astra:mogler", "land", MobCategory.MONSTER, 1.21F, 1.10F, 31, .24, 6, "player", 0x8c4939, 0xe5f748),
    MARE_SCYTHE("ad_astra:star_crawler", "land", MobCategory.MONSTER, .89F, .59F, 19, .30, 4, "player", 0x696982, 0x89ffdf),
    HOARFROST_CONDOR("alexsmobs:soul_vulture", "air", MobCategory.MONSTER, 1.04F, .81F, 23, .29, 5, "player", 0x695580, 0x66e9e9),
    FERRIC_RACER("brainrotprotocol:cyborgtralalerito", "land", MobCategory.MONSTER, .84F, 1.02F, 24, .30, 4, "player", 0x46648a, 0xff6f48),
    CINDER_BOUNCER("minecraft:magma_cube", "land", MobCategory.MONSTER, .91F, .80F, 19, .27, 4, "player", 0x843030, 0xffe25a),
    FROST_SHARD("yungscavebiomes:ice_cube", "land", MobCategory.MONSTER, .85F, .63F, 18, .26, 4, "player", 0x4566a1, 0xb8fff9),
    LODESTONE_TICK("alexscaves:ferrouslime", "land", MobCategory.MONSTER, .78F, .57F, 20, .25, 4, "player", 0x484e78, 0x71eec5),
    WICK_HUNTER("born_in_chaos_v1:firelight", "air", MobCategory.MONSTER, .63F, .49F, 14, .31, 3, "player", 0x8d3546, 0xfff689),
    HEMOPHAGE("lab:hemophage", "lab", MobCategory.MONSTER, 1.1F, 1.1F, 48, .20, 6, "player", 0x8c2343, 0xff355e),
    CRYOCYTE("lab:cryocyte", "lab", MobCategory.MONSTER, 1.1F, 1.1F, 32, .23, 4, "player", 0x4988be, 0x6cffe9),
    CAUSTIC_CULTURE("lab:caustic_culture", "lab", MobCategory.MONSTER, 1.1F, 1.1F, 32, .23, 4, "player", 0x638440, 0xe6ff44),
    HUSK_COLONY("biomancy:primordial_flesh_blob", "land", MobCategory.MONSTER, .91F, .75F, 25, .23, 4, "player", 0x794455, 0xe8bc53);
    public final String legacy, mode, diet, id;
    public final MobCategory category;
    public final float width, height;
    public final int health, bite, coat, signal;
    public final double speed;
    public final boolean flying, liquid, volcanic, hostile;
    Kind(String legacy, String mode, MobCategory category, float width, float height, int health, double speed,
         int bite, String diet, int coat, int signal) {
        this.id = name().toLowerCase(Locale.ROOT);
        this.legacy = legacy;
        this.mode = mode;
        this.category = category;
        this.width = width;
        this.height = height;
        this.health = health;
        this.speed = speed;
        this.bite = bite;
        this.diet = diet;
        this.coat = coat;
        this.signal = signal;
        flying = mode.equals("air");
        volcanic = mode.equals("lava") || mode.equals("raft");
        liquid = volcanic || mode.equals("water") || mode.equals("deep");
        hostile = category == MobCategory.MONSTER;
    }
    public boolean eats(String id) { return ("+"+diet+"+").contains("+"+id+"+"); }
    public static ResourceLocation resolve(String key) {
        for (Kind k : values()) if (k.legacy.equals(key)) return new ResourceLocation("bons_space_program", k.id);
        return new ResourceLocation(key);
    }
}
