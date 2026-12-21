package bons.spaceprogram.thirdkind;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pools.*;
import java.util.Optional;

/** Noise-only sampling keeps placement bounded and avoids canopy/water/cliff floaters. */
public final class SmallMeteorStructure extends Structure {
    public static final Codec<SmallMeteorStructure> CODEC=RecordCodecBuilder.create(instance->instance.group(
        m_226567_(instance),StructureTemplatePool.f_210555_.fieldOf("start_pool").forGetter(s->s.pool)
    ).apply(instance,SmallMeteorStructure::new));
    private final Holder<StructureTemplatePool> pool;
    public SmallMeteorStructure(StructureSettings settings,Holder<StructureTemplatePool> pool){super(settings);this.pool=pool;}
    @Override public Optional<GenerationStub> m_214086_(GenerationContext c){
        int x=c.f_226628_().m_45604_()+8,z=c.f_226628_().m_45605_()+8,min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        for(int dx:new int[]{-8,0,8})for(int dz:new int[]{-8,0,8}){
            int ground=c.f_226622_().m_214096_(x+dx,z+dz,Heightmap.Types.OCEAN_FLOOR_WG,c.f_226629_(),c.f_226624_());
            int surface=c.f_226622_().m_214096_(x+dx,z+dz,Heightmap.Types.WORLD_SURFACE_WG,c.f_226629_(),c.f_226624_());
            if(surface>ground)return Optional.empty();
            min=Math.min(min,ground);max=Math.max(max,ground);
        }
        if(max-min>2)return Optional.empty();
        return JigsawPlacement.m_227238_(c,pool,Optional.empty(),1,new BlockPos(x,min-1,z),false,Optional.empty(),24);
    }
    @Override public StructureType<?> m_213658_(){return XenoMod.SMALL_METEOR.get();}
}
