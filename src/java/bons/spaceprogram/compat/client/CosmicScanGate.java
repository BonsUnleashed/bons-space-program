package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Cosmic Horizons' projector, detonator-ray and power-line spark renderers (ProjectionRendererProcedure,
 * RayrendererProcedure, EgraphicProcedure; MCreator code) each walk every block entity of every loaded chunk within the
 * render distance, twice a frame (AFTER_SKY and AFTER_PARTICLES), in every dimension, looking for their one block:
 * six scans of 33 x 33 chunks a frame at render distance 16, with a new BlockPos, a block-state lookup or a tag lookup
 * per block entity. Bases full of chests and machines pay for that every frame although none of those blocks exists.
 *
 * <p>This gate does the same search once a second instead (one pass, all three kinds) and lets each renderer
 * run only while its block is actually loaded within range. Where one is, Cosmic Horizons renders exactly as before;
 * a newly placed one shows up within a second. Until the first pass, and whenever the gate is switched off or a
 * block cannot be resolved, every renderer runs as it would without this mod.
 */
public final class CosmicScanGate {
    public static final int PROJECTOR = 0;
    public static final int DETONATOR = 1;
    public static final int TRANSMISSION = 2;
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final String[] NAMES = {"projector tables", "detonator targets", "powered transmission blocks"};
    private static final TagKey<Block> TRANSMISSION_TAG = TagKey.m_203882_(Registries.f_256747_, new ResourceLocation("cosmos", "transmission"));
    private static final boolean[] PRESENT = {true, true, true};
    private static final long[] SKIPPED = new long[3];
    private static final long[] CALLS = new long[3];
    private static final boolean[] REPORTED = new boolean[3];
    private static Block projector;
    private static Block detonator;
    private static boolean resolved;
    private static int countdown;
    private static boolean scanned;

    private CosmicScanGate() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(CosmicScanGate::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(CosmicScanGate::onLogout);
    }

    /** Called at the head of each renderer's scan: false = no such block within range, skip the scan this frame. */
    public static boolean allows(int kind) {
        CALLS[kind]++;
        if (!scanned || !CompatConfig.gateCosmicScans()) {
            return true;
        }
        if (PRESENT[kind]) {
            return true;
        }
        SKIPPED[kind]++;
        return false;
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || --countdown > 0) {
            return;
        }
        // once a second: the client JFR recording (2026-10-11) put the half-second pass with a world lookup per block
        // entity at 1.3 % of the render thread; the block entity's own state is the same answer without the lookup
        countdown = 20;
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        Player player = mc.f_91074_;
        if (level == null || player == null || !CompatConfig.gateCosmicScans()) {
            scanned = false;
            return;
        }
        if (!resolved) {
            projector = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("cosmos", "projector_table"));
            detonator = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("cosmos", "detonator_target_on"));
            resolved = true;
            if (!"cosmos".equals(key(projector)) || !"cosmos".equals(key(detonator))) {
                LOG.warn("Bons Space Program [compat]: Cosmic Horizons' projector table or detonator target not found; its scans stay ungated");
                projector = null;
                detonator = null;
            }
        }
        if (projector == null) {
            scanned = false;
            return;
        }
        boolean[] found = new boolean[3];
        int range = mc.f_91066_.m_193772_();
        BlockPos centre = player.m_20183_();
        for (int dz = -range; dz <= range; dz++) {
            for (int dx = -range; dx <= range; dx++) {
                LevelChunk chunk = level.m_6325_(SectionPos.m_123171_(centre.m_123341_() + (dx << 4)),
                        SectionPos.m_123171_(centre.m_123343_() + (dz << 4)));
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.m_62954_().values()) {
                    BlockState state = be.m_58900_();
                    Block block = state.m_60734_();
                    if (block == projector) {
                        found(found, PROJECTOR, be, block);
                    }
                    if (block == detonator) {
                        found(found, DETONATOR, be, block);
                    }
                    if (state.m_204336_(TRANSMISSION_TAG)) {
                        found(found, TRANSMISSION, be, block);
                    }
                }
            }
        }
        System.arraycopy(found, 0, PRESENT, 0, 3);
        scanned = true;
    }

    private static void found(boolean[] found, int kind, BlockEntity be, Block block) {
        found[kind] = true;
        if (!REPORTED[kind]) {
            REPORTED[kind] = true;
            BlockPos p = be.m_58899_();
            LOG.info("Bons Space Program [compat]: {} nearby (first: {} at {} {} {}), that renderer keeps scanning", NAMES[kind],
                    ForgeRegistries.BLOCKS.getKey(block), p.m_123341_(), p.m_123342_(), p.m_123343_());
        }
    }

    private static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (CALLS[0] + CALLS[1] + CALLS[2] > 0) {
            LOG.info("Bons Space Program [compat]: Cosmic Horizons' block-entity scans this session, skipped of requested: {} {} of {}, "
                            + "{} {} of {}, {} {} of {} (still present at logout: {})", NAMES[0], SKIPPED[0], CALLS[0],
                    NAMES[1], SKIPPED[1], CALLS[1], NAMES[2], SKIPPED[2], CALLS[2], Arrays.toString(PRESENT));
        }
        Arrays.fill(SKIPPED, 0);
        Arrays.fill(CALLS, 0);
        Arrays.fill(REPORTED, false);
        Arrays.fill(PRESENT, true);
        scanned = false;
    }

    private static String key(Block block) {
        ResourceLocation id = block == null ? null : ForgeRegistries.BLOCKS.getKey(block);
        return id == null ? "" : id.m_135827_();
    }
}
