package bons.spaceprogram.extras;

import bons.spaceprogram.BonsSpaceProgram;
import com.mojang.serialization.Codec;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The parts that let this mod change other mods' content without shipping copies of their files: template extras
 * (TemplateExtras), the planet biome modifier (PlanetBiomeModifier), the set-spawns modifier (SetSpawnsModifier, 2.6.17)
 * and the add-loot-table modifier (AddLootTableModifier).
 */
public final class Extras {
    public static final DeferredRegister<Codec<? extends BiomeModifier>> BIOME_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<Codec<PlanetBiomeModifier>> PLANET_BIOME =
            BIOME_MODIFIERS.register("planet_biome", () -> PlanetBiomeModifier.CODEC);
    /** 2.6.17 (bug sweep 2026-11-22): Glacio's penguins listed once (data/bons_space_program/forge/biome_modifier/fauna/glacio_fowlplay.json). */
    public static final RegistryObject<Codec<SetSpawnsModifier>> SET_SPAWNS =
            BIOME_MODIFIERS.register("set_spawns", () -> SetSpawnsModifier.CODEC);
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<Codec<AddLootTableModifier>> ADD_LOOT_TABLE =
            LOOT_MODIFIERS.register("add_loot_table", () -> AddLootTableModifier.CODEC);

    private Extras() {
    }

    public static void init(IEventBus mod) {
        BIOME_MODIFIERS.register(mod);
        LOOT_MODIFIERS.register(mod);
        TemplateExtras.init();
        // 2.6.12 (space sweep 6 L3-07): hooks whose count was short when they were woven are counted (and warned about) now
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                (net.minecraftforge.event.server.ServerStartedEvent event) -> bons.spaceprogram.extras.mixin.Plugin.verifyLate());
    }
}
