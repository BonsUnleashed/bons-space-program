package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.stations.CrewFlights;
import earth.terrarium.adastra.common.config.AdAstraConfig;
import earth.terrarium.adastra.common.handlers.SpaceStationHandler;
import earth.terrarium.adastra.common.handlers.base.SpaceStation;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * What the server tells the client's planet menu when it opens: the list of hidden planets (the client filters its
 * planets and star systems by it) and the stations. No packet of our own is needed. The second hook sits in Ad Astra
 * 1.15.21's lambda; where another version numbers it otherwise the menu lists all stations and CrewDockingMixin refuses.
 */
@Mixin(targets = "earth.terrarium.adastra.common.menus.base.PlanetsMenuProvider", remap = false)
public abstract class CrewMenuListMixin {
    @Redirect(method = "writeExtraData(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/FriendlyByteBuf;)V",
            at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
                    target = "Learth/terrarium/adastra/common/config/AdAstraConfig;disabledPlanets:Ljava/lang/String;"), remap = false)
    private String bsp_logistics$crewPlanets(ServerPlayer player, FriendlyByteBuf buffer) {
        return CrewFlights.hidden(player, AdAstraConfig.disabledPlanets);
    }

    @Redirect(method = "lambda$writeExtraData$2(Lnet/minecraft/network/FriendlyByteBuf;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/resources/ResourceKey;)V",
            at = @At(value = "INVOKE",
                    target = "Learth/terrarium/adastra/common/handlers/SpaceStationHandler;getAllSpaceStations(Lnet/minecraft/server/level/ServerLevel;)Ljava/util/Map;"),
            require = 0, remap = false)
    private static Map<UUID, Set<SpaceStation>> bsp_logistics$crewStations(ServerLevel system, FriendlyByteBuf buffer, ServerPlayer player,
                                                                         ResourceKey<Level> dimension) {
        return CrewFlights.listed(player, system, SpaceStationHandler.getAllSpaceStations(system));
    }
}
