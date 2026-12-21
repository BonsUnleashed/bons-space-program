package bons.spaceprogram.extras;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.biome.AmbientAdditionsSettings;
import net.minecraft.world.level.biome.AmbientMoodSettings;
import net.minecraft.world.level.biome.AmbientParticleSettings;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.BiomeSpecialEffectsBuilder;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

/**
 * Biome modifier {@code bons_space_program:planet_biome}: the changes this mod makes to another mod's biomes (Cosmic
 * Horizons' planet biomes) without replacing their files: swap air carvers (ours for the vanilla caves) and set ambient
 * effects (music, ambient particle, sky / fog / water colours). Added features use {@code forge:add_features}.
 *
 * <pre>
 * { "type": "bons_space_program:planet_biome", "biomes": "cosmos:martianlands",
 *   "carvers": {"remove": ["minecraft:cave", "minecraft:canyon"], "add": ["bons_space_program:planet_caves"]},
 *   "effects": {"music": {...}, "particle": {...}, "sky_color": 0} }
 * </pre>
 */
public record PlanetBiomeModifier(HolderSet<Biome> biomes, Optional<Carvers> carvers, Optional<Effects> effects) implements BiomeModifier {
    public record Carvers(List<ResourceLocation> remove, List<Holder<ConfiguredWorldCarver<?>>> add) {
        public static final Codec<Carvers> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.f_135803_.listOf().optionalFieldOf("remove", List.of()).forGetter(Carvers::remove),
                ConfiguredWorldCarver.f_64847_.listOf().optionalFieldOf("add", List.of()).forGetter(Carvers::add)
        ).apply(i, Carvers::new));
    }

    /** 2.4.0 (C1, soundscapes): also the ambient loop, the mood sound and the additions, with vanilla's field names. */
    public record Effects(Optional<Music> music, Optional<AmbientParticleSettings> particle, Optional<Integer> skyColor,
                          Optional<Integer> fogColor, Optional<Integer> waterColor, Optional<Integer> waterFogColor,
                          Optional<Holder<SoundEvent>> ambientSound, Optional<AmbientMoodSettings> moodSound,
                          Optional<AmbientAdditionsSettings> additionsSound) {
        public static final Codec<Effects> CODEC = RecordCodecBuilder.create(i -> i.group(
                Music.f_11620_.optionalFieldOf("music").forGetter(Effects::music),
                AmbientParticleSettings.f_47412_.optionalFieldOf("particle").forGetter(Effects::particle),
                Codec.INT.optionalFieldOf("sky_color").forGetter(Effects::skyColor),
                Codec.INT.optionalFieldOf("fog_color").forGetter(Effects::fogColor),
                Codec.INT.optionalFieldOf("water_color").forGetter(Effects::waterColor),
                Codec.INT.optionalFieldOf("water_fog_color").forGetter(Effects::waterFogColor),
                SoundEvent.f_263130_.optionalFieldOf("ambient_sound").forGetter(Effects::ambientSound),
                AmbientMoodSettings.f_47386_.optionalFieldOf("mood_sound").forGetter(Effects::moodSound),
                AmbientAdditionsSettings.f_47371_.optionalFieldOf("additions_sound").forGetter(Effects::additionsSound)
        ).apply(i, Effects::new));
    }

    public static final Codec<PlanetBiomeModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.f_47432_.fieldOf("biomes").forGetter(PlanetBiomeModifier::biomes),
            Carvers.CODEC.optionalFieldOf("carvers").forGetter(PlanetBiomeModifier::carvers),
            Effects.CODEC.optionalFieldOf("effects").forGetter(PlanetBiomeModifier::effects)
    ).apply(i, PlanetBiomeModifier::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.MODIFY || !biomes.m_203333_(biome)) {
            return;
        }
        carvers.ifPresent(c -> {
            List<Holder<ConfiguredWorldCarver<?>>> air = builder.getGenerationSettings().getCarvers(GenerationStep.Carving.AIR);
            air.removeIf(h -> h.m_203543_().map(k -> c.remove().contains(k.m_135782_())).orElse(false));
            for (Holder<ConfiguredWorldCarver<?>> h : c.add()) {
                if (!air.contains(h)) {
                    air.add(h);
                }
            }
        });
        effects.ifPresent(e -> {
            // Forge's builder extends vanilla's BiomeSpecialEffects.Builder; its setters keep the SRG names
            BiomeSpecialEffectsBuilder b = builder.getSpecialEffects();
            e.music().ifPresent(b::m_48021_);          // backgroundMusic(Music)
            e.particle().ifPresent(b::m_48029_);       // ambientParticle(AmbientParticleSettings)
            e.skyColor().ifPresent(b::m_48040_);       // skyColor(int)
            e.fogColor().ifPresent(b::m_48019_);       // fogColor(int)
            e.waterColor().ifPresent(b::m_48034_);     // waterColor(int)
            e.waterFogColor().ifPresent(b::m_48037_);  // waterFogColor(int)
            e.ambientSound().ifPresent(b::m_48023_);   // ambientLoopSound(Holder<SoundEvent>)
            e.moodSound().ifPresent(b::m_48027_);      // ambientMoodSound(AmbientMoodSettings)
            e.additionsSound().ifPresent(b::m_48025_); // ambientAdditionsSound(AmbientAdditionsSettings)
        });
    }

    @Override
    public Codec<? extends BiomeModifier> codec() {
        return CODEC;
    }
}
