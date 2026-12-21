package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.LaunchPadTrader;
import java.util.Optional;
import java.util.Random;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * L12 (spec 4.4): Ad Astra's LunarianWanderingTraderSpawner.trySpawn(ServerLevel) picks a random player (m_8890_), rolls
 * random.nextInt(10) != 0 to give up, and anchors the trader on a bell within 48 blocks of that player (PoiManager.find,
 * m_27186_), falling back to the player. Each call is there once (tools/compat_javap_proofs.py counts them). When the chosen player stands
 * within 48 blocks of a launch pad (LaunchPadTrader.near: point of interest bons_space_program:launch_pad), the roll counts
 * as 0 and the pad is the anchor: the trader spawns within 48 blocks of the pad, wanders to it and stays near it.
 */
@Mixin(targets = "earth.terrarium.adastra.common.entities.mob.lunarians.LunarianWanderingTraderSpawner", remap = false)
public abstract class AdAstraLaunchPadTraderMixin {
    @Unique
    private BlockPos bsp_compat$pad;

    @Redirect(method = "trySpawn(Lnet/minecraft/server/level/ServerLevel;)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;m_8890_()Lnet/minecraft/server/level/ServerPlayer;"), remap = false)
    private ServerPlayer bsp_compat$player(ServerLevel level) {
        ServerPlayer player = level.m_8890_();
        this.bsp_compat$pad = player == null ? null : LaunchPadTrader.near(level, player.m_20183_());
        return player;
    }

    @Redirect(method = "trySpawn(Lnet/minecraft/server/level/ServerLevel;)Z", at = @At(value = "INVOKE",
            target = "Ljava/util/Random;nextInt(I)I"), remap = false)
    private int bsp_compat$padRoll(Random random, int bound) {
        int roll = random.nextInt(bound);
        return this.bsp_compat$pad != null ? 0 : roll;
    }

    @Redirect(method = "trySpawn(Lnet/minecraft/server/level/ServerLevel;)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/village/poi/PoiManager;m_27186_(Ljava/util/function/Predicate;Ljava/util/function/Predicate;"
                    + "Lnet/minecraft/core/BlockPos;ILnet/minecraft/world/entity/ai/village/poi/PoiManager$Occupancy;)Ljava/util/Optional;"),
            remap = false)
    private Optional<BlockPos> bsp_compat$padAnchor(PoiManager poi, Predicate<Holder<PoiType>> type, Predicate<BlockPos> where,
                                                           BlockPos center, int radius, PoiManager.Occupancy occupancy) {
        BlockPos pad = this.bsp_compat$pad;
        this.bsp_compat$pad = null;
        return pad != null ? Optional.of(pad) : poi.m_27186_(type, where, center, radius, occupancy);
    }
}
