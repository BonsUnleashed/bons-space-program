package bons.spaceprogram.thirdkind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

/** Vanilla nearby-block display ticks only; no server ticker or global listener. */
public final class LabResonator extends Block {
    private static final DustParticleOptions SPORE=new DustParticleOptions(new Vector3f(.25F,.72F,.65F),.6F);
    public LabResonator(BlockBehaviour.Properties properties){super(properties);}
    @Override public void m_214162_(BlockState state,Level level,BlockPos pos,RandomSource random){
        if(random.m_188503_(6)==0)level.m_7106_(SPORE,pos.m_123341_()+.5,pos.m_123342_()+1.05,pos.m_123343_()+.5,0,.015,0);
        if(random.m_188503_(160)==0)level.m_7785_(pos.m_123341_()+.5,pos.m_123342_()+.5,pos.m_123343_()+.5,ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("minecraft","block.conduit.ambient.short")),SoundSource.BLOCKS,.18F,.55F,false);
    }
}
