package bons.spaceprogram.extras;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.MobSpawnSettingsBuilder;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

/**
 * Biome modifier {@code bons_space_program:set_spawns} (2.6.17, bug sweep 2026-11-22; the owner: "fix it"): after every
 * other biome modifier (phase AFTER_EVERYTHING), the listed biomes keep exactly the listed spawn entries for each mob
 * the list names. Every other entry of those mobs (any mob category, from any mod) leaves those biomes; other mobs and
 * other biomes are untouched.
 *
 * <p>For a mob whose own mod adds its spawns by a biome tag that its spawn rule also requires. Glacio's penguins: our
 * roster entry (weight 3, groups of 4-8) needs Glacio's biomes in {@code #fowlplay:spawns_penguins}, because Fowl Play's
 * spawn rule refuses penguins outside that tag; the same tag made Fowl Play's own spawn (weight 1, groups of 12-16 in the
 * pack's fowlplay.json5, 16-24 by default) apply there as well, so 2.6.16 listed penguins twice on Glacio. With this
 * modifier only our entry is left there (snowy plains and snowy beaches keep Fowl Play's own).
 *
 * <pre>
 * { "type": "bons_space_program:set_spawns", "biomes": "#bons_space_program:fauna/glacio",
 *   "spawners": [{"type": "fowlplay:penguin", "weight": 3, "minCount": 4, "maxCount": 8}] }
 * </pre>
 */
public record SetSpawnsModifier(HolderSet<Biome> biomes, List<MobSpawnSettings.SpawnerData> spawners) implements BiomeModifier {
    public static final Codec<SetSpawnsModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.f_47432_.fieldOf("biomes").forGetter(SetSpawnsModifier::biomes),                          // Biome.LIST_CODEC
            MobSpawnSettings.SpawnerData.f_48403_.listOf().fieldOf("spawners").forGetter(SetSpawnsModifier::spawners)   // SpawnerData.CODEC
    ).apply(i, SetSpawnsModifier::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.AFTER_EVERYTHING || !biomes.m_203333_(biome)) {          // HolderSet.contains
            return;
        }
        MobSpawnSettingsBuilder spawns = builder.getMobSpawnSettings();
        Set<EntityType<?>> mobs = new HashSet<>();
        for (MobSpawnSettings.SpawnerData d : spawners) {
            mobs.add(d.f_48404_);                                                    // SpawnerData.type
        }
        // Some rows come from the biome owner, or from a third-party biome modifier.
        // Remove the legacy species only where this modifier explicitly sets its successor.
        var types = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES;
        for (var k : bons.spaceprogram.wildlife.Kind.values()) {
            if (k.mode.equals("lab") || !mobs.contains(bons.spaceprogram.wildlife.NativeLife.type(k))) continue;
            var key = new net.minecraft.resources.ResourceLocation(k.legacy);
            if (types.containsKey(key)) mobs.add(types.getValue(key));
        }
        for (MobCategory category : spawns.getSpawnerTypes()) {
            spawns.getSpawner(category).removeIf(d -> mobs.contains(d.f_48404_));
        }
        for (MobSpawnSettings.SpawnerData d : spawners) {
            spawns.m_48376_(d.f_48404_.m_20674_(), d);                              // addSpawn(type.getCategory(), data)
        }
    }

    @Override
    public Codec<? extends BiomeModifier> codec() {
        return CODEC;
    }
}
