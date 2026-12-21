package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.CosmicHooks;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Cosmic Horizons' ShipspawnspaceProcedure (right-click handler that deploys its own rocket from the steel space nodule).
 *
 * <p>Its first loop reads every cosmic_data entry's {@code dimensional_data} without a {@code has} check (every other
 * reader in Cosmic Horizons 0.0.7.3 checks). An entry that only decorates a sky, such as our three moon entries
 * (attached_dimention_id + sky_data, no dimensional_data), makes the loop throw before it reaches the entry of the system
 * the player is in, so the rocket never deployed there (an earlier pass, 2026-10-15; the live log showed the swallowed
 * throw). A missing dimensional_data now reads as {@code dimension_type: "none"}, which is never "space", so the loop
 * moves on to the next entry.
 *
 * <p>The handler can also throw on Valkyrien Skies ships and in shipyard coordinates; a throw there would take the whole
 * right-click with it. Swallowed and logged once, as Starlance did (silently). 2.1.0 (UPSTREAM): only there. Anywhere
 * else a throw is no longer hidden behind that single line: each distinct failure is logged as an ERROR with its stack
 * trace (the 2.0.0 catch-all hid the moon-data NPE for weeks). It is still not passed on, because Cosmic Horizons runs
 * this procedure for every item right-click on both sides: on the client a throw would crash the game, on the server it
 * would cancel every item use in that world.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.ShipspawnspaceProcedure", remap = false)
public abstract class CosmicShipSpawnMixin {
    @Unique
    private static final Logger bsp_ships$LOG = LogManager.getLogger("Bons Space Program");
    @Unique
    private static boolean bsp_ships$told;
    @Unique
    private static final java.util.Set<String> bsp_ships$reported = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @WrapOperation(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Lcom/google/gson/JsonElement;getAsJsonObject()Lcom/google/gson/JsonObject;", ordinal = 0),
            remap = false, require = 0)   // 2.6.12 (space sweep 6 F6): was 1, the one hook of the ships config that stopped the
                                          // game at class load if Cosmic Horizons changed that loop; Plugin warns instead
    private static JsonObject bsp_ships$dimensionalData(JsonElement element, Operation<JsonObject> original) {
        if (element == null || !element.isJsonObject()) {
            JsonObject none = new JsonObject();
            none.addProperty("dimension_type", "none");
            return none;
        }
        return original.call(element);
    }

    @WrapMethod(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            remap = false)
    private static void bsp_ships$guard(Event event, LevelAccessor world, double x, double y, double z, Entity entity, Operation<Void> original) {
        try {
            original.call(event, world, x, y, z, entity);
        } catch (RuntimeException e) {
            if (CosmicHooks.shipContext(world, x, y, z, entity)) {
                // what this guard was written for: Cosmic Horizons' ship code meeting a Valkyrien Skies ship
                if (!bsp_ships$told) {
                    bsp_ships$told = true;
                    bsp_ships$LOG.warn("Bons Space Program [ships]: Cosmic Horizons' rocket spawn failed on a ship and was skipped (logged once)", e);
                }
                return;
            }
            StackTraceElement[] at = e.getStackTrace();
            String where = e.getClass().getName() + "@" + (at.length > 0 ? at[0] : "?");
            if (bsp_ships$reported.size() < 64 && bsp_ships$reported.add(where)) {
                bsp_ships$LOG.error("Bons Space Program [ships]: Cosmic Horizons' right-click handler (ShipspawnspaceProcedure) failed off any ship;"
                        + " the right-click goes on, the failure is not hidden: report it with this trace (logged once per failure)", e);
            }
        }
    }
}
