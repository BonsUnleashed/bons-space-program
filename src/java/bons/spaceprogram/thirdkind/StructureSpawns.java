package bons.spaceprogram.thirdkind;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import net.minecraftforge.common.world.ModifiableStructureInfo;
import net.minecraftforge.common.world.StructureModifier;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** B1 (2.7.0, an earlier pass): feral primordial flesh blobs inside Ad Astra More Structures' abandoned bases, "the
 *  failed colony". Forge 1.20.1 has no structure modifier that adds spawns, so this one does: type
 *  bons_space_program:add_spawns, {"structures": ..., "spawners": [...]} like forge:add_spawns for biomes. Each spawner
 *  goes into the structure's spawn override of its category, limited to the structure's pieces when the override is
 *  new. Nothing of the base itself is copied (that mod is All Rights Reserved). Where the blobs may not live (Mars: all
 *  Mars life is underground; Venus: its acid) WildLife's placement rule refuses them. */
record StructureSpawns(HolderSet<Structure> structures,List<MobSpawnSettings.SpawnerData> spawners) implements StructureModifier {
    static final DeferredRegister<Codec<? extends StructureModifier>> SERIALIZERS=DeferredRegister.create(ForgeRegistries.Keys.STRUCTURE_MODIFIER_SERIALIZERS,XenoMod.ID);
    static final RegistryObject<Codec<StructureSpawns>> CODEC=SERIALIZERS.register("add_spawns",()->RecordCodecBuilder.create(i->i.group(
        RegistryCodecs.m_206277_(Registries.f_256944_).fieldOf("structures").forGetter(StructureSpawns::structures),
        MobSpawnSettings.SpawnerData.f_48403_.listOf().fieldOf("spawners").forGetter(StructureSpawns::spawners)).apply(i,StructureSpawns::new)));

    @Override public void modify(Holder<Structure> structure,Phase phase,ModifiableStructureInfo.StructureInfo.Builder builder){
        if(phase!=Phase.ADD||!structures.m_203333_(structure))return;
        for(MobSpawnSettings.SpawnerData spawner:spawners){
            var override=builder.getStructureSettings().getOrAddSpawnOverrides(spawner.f_48404_.m_20674_());
            if(override.getSpawns().isEmpty())override.setBoundingBox(StructureSpawnOverride.BoundingBoxType.PIECE);
            override.addSpawn(spawner);
        }
    }
    @Override public Codec<? extends StructureModifier> codec(){return CODEC.get();}
}
