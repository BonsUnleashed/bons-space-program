package bons.spaceprogram.europa;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * forge:add_spawns with the weight taken from the common config (weight_key), so weights are config keys.
 * JSON: {"type": "bons_space_program:configured_spawns", "biomes": "#tag", "entity": "id", "weight_key": "glimmerfin",
 * "min_count": 5, "max_count": 9}. The mob category is the entity type's own category.
 */
public record ConfiguredSpawns(HolderSet<Biome> biomes, EntityType<?> entity, String weightKey, int minCount, int maxCount)
        implements BiomeModifier {

    public static final Codec<ConfiguredSpawns> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.f_47432_.fieldOf("biomes").forGetter(ConfiguredSpawns::biomes),                 // Biome.LIST_CODEC
            ForgeRegistries.ENTITY_TYPES.getCodec().fieldOf("entity").forGetter(ConfiguredSpawns::entity),
            Codec.STRING.fieldOf("weight_key").forGetter(ConfiguredSpawns::weightKey),
            Codec.INT.fieldOf("min_count").forGetter(ConfiguredSpawns::minCount),
            Codec.INT.fieldOf("max_count").forGetter(ConfiguredSpawns::maxCount)
    ).apply(i, ConfiguredSpawns::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.ADD || !this.biomes.m_203333_(biome)) {          // HolderSet.contains
            return;
        }
        int weight = EuropaConfig.weight(this.weightKey);
        if (weight < 0) {
            LogUtils.getLogger().warn("[bons_space_program] unknown weight_key '{}' in a configured_spawns biome modifier", this.weightKey);
            return;
        }
        if (weight == 0) {
            return;
        }
        int min = Math.max(1, this.minCount);
        int max = Math.max(min, this.maxCount);
        // getMobSpawnSettings().addSpawn(category, new SpawnerData(type, weight, min, max))
        builder.getMobSpawnSettings().m_48376_(this.entity.m_20674_(), new MobSpawnSettings.SpawnerData(this.entity, weight, min, max));
    }

    @Override
    public Codec<? extends BiomeModifier> codec() {
        return EuropaLife.CONFIGURED_SPAWNS.get();
    }
}
