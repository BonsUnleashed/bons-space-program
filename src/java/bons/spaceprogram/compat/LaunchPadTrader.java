package bons.spaceprogram.compat;

import com.google.common.collect.ImmutableSet;
import earth.terrarium.adastra.common.blocks.LaunchPadBlock;
import earth.terrarium.adastra.common.blocks.properties.LaunchPadPartProperty;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L12 (spec 4.4): Ad Astra's Lunarian wandering trader comes to launch pads. Its spawner (one try per 24,000 ticks at a
 * 25-75 % chance, then a random player of the level and another 1 in 10, anchored on a bell within 48 blocks) cannot see
 * pads: they have no block entity and no point of interest. This registers the pad's controller states (part=center, 4
 * states) as the point of interest bons_space_program:launch_pad (no tickets, so no villager ever claims it) and
 * AdAstraLaunchPadTraderMixin skips the 1-in-10 roll and anchors the trader on the pad when the chosen player stands
 * within 48 blocks of one. Pads placed before this point of interest existed count once re-placed, or at once in chunk
 * sections that had no point of interest record (Minecraft only rescans invalid records).
 */
public final class LaunchPadTrader {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    public static final ResourceKey<PoiType> KEY = ResourceKey.m_135785_(Registries.f_256805_,
            new ResourceLocation(BonsSpaceCompat.MOD_ID, "launch_pad"));
    private static final DeferredRegister<PoiType> POI = DeferredRegister.create(ForgeRegistries.POI_TYPES, BonsSpaceCompat.MOD_ID);
    static final int RANGE = 48;

    static {
        POI.register("launch_pad", () -> new PoiType(controllerStates(), 0, 1));
    }

    private LaunchPadTrader() {
    }

    static void register(IEventBus modBus) {
        POI.register(modBus);
    }

    private static Set<BlockState> controllerStates() {
        try {
            Block pad = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("ad_astra", "launch_pad"));
            if (!(pad instanceof LaunchPadBlock)) {
                LOG.warn("Bons Space Program [compat]: ad_astra:launch_pad is not Ad Astra's launch pad block; launch pads are no point of interest");
                return Set.of();
            }
            ImmutableSet.Builder<BlockState> states = ImmutableSet.builder();
            for (BlockState state : pad.m_49965_().m_61056_()) {
                if (state.m_61143_(LaunchPadBlock.PART) == LaunchPadPartProperty.CENTER) {
                    states.add(state);
                }
            }
            return states.build();
        } catch (LinkageError | RuntimeException e) {
            // 2.1.0 (COMPAT-03): runs inside Forge's registry event; a changed Ad Astra must not stop the game
            LOG.warn("Bons Space Program [compat]: Ad Astra's launch pad states not readable ({}); launch pads are no point of interest", e.toString());
            return Set.of();
        }
    }

    /** The nearest launch pad within 48 blocks of pos, for the trader spawner's chosen player. */
    public static BlockPos near(ServerLevel level, BlockPos pos) {
        if (!CompatConfig.lunarianTraderAtLaunchPads()) {
            return null;
        }
        Optional<BlockPos> pad = level.m_8904_().m_27192_(holder -> holder.m_203565_(KEY), pos, RANGE, PoiManager.Occupancy.ANY);
        return pad.orElse(null);
    }
}
