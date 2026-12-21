package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A giant fungus' glowing pod that ripens (2.6.18, space sweep 7 A15 c): a ripe pod (as every pod grows) beads with sap
 * and glows; use it to take the sap (ember resin on Venus, aurora sap on Glacio) and it dims, then ripens again with ONE
 * scheduled tick 24,000 to 48,000 ticks later, or at the next bloom day's dawn if that comes first. Nothing ticks until a
 * pod is picked; no random ticks (in airless worlds Ad Astra's block pass would visit the section).
 */
public class LivingPodBlock extends Block {
    public static final BooleanProperty RIPE = BooleanProperty.m_61465_("ripe");
    private final String sap;

    /** @param sap the id (bons_space_program namespace) of the item a ripe pod gives */
    public LivingPodBlock(Properties properties, String sap) {
        super(properties);
        this.sap = sap;
        this.m_49959_(this.m_49965_().m_61090_().m_61124_(RIPE, Boolean.TRUE));
    }

    @Override
    protected void m_7926_(StateDefinition.Builder<Block, BlockState> builder) {   // createBlockStateDefinition
        builder.m_61104_(RIPE);
    }

    @Override
    public InteractionResult m_6227_(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                     BlockHitResult hit) {                         // use: take the sap
        if (!state.m_61143_(RIPE)) {
            return InteractionResult.PASS;
        }
        if (!level.f_46443_) {
            Item item = LivingBlocks.ITEMS.get(sap);
            if (item != null) {
                Block.m_152435_(level, pos, hit.m_82434_(), new ItemStack(item));
            }
            level.m_7731_(pos, state.m_61124_(RIPE, Boolean.FALSE), 2);
            level.m_186460_(pos, this, LivingBloom.regrowDelay(level, 24000, 48000));
            level.m_5594_(null, pos, SoundEvents.f_144088_, SoundSource.BLOCKS, 1.0F, 0.8F + level.m_213780_().m_188501_() * 0.4F);
        }
        return InteractionResult.m_19078_(level.f_46443_);
    }

    @Override
    public void m_213897_(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {   // tick: ripe again
        if (!state.m_61143_(RIPE)) {
            level.m_7731_(pos, state.m_61124_(RIPE, Boolean.TRUE), 2);
        }
    }

    @Override
    public void m_214162_(BlockState state, Level level, BlockPos pos, RandomSource random) {        // animateTick
        LivingBloom.spores(level, pos, random);
    }
}
