package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sweep item F6. Ad Astra's Mogler, ZombifiedMogler, Pygro and PygroBrute override removeWhenFarAway to return false, so
 * natural Venus moglers piled up forever while still counting toward the monster cap. Here they answer like vanilla
 * hoglins and piglins (not persistent: may despawn), except mobs a structure placed: Forge 47 keeps every mob's spawn
 * reason (Mob.getSpawnType, saved as "forge:spawn_type") and structure templates spawn with MobSpawnType.STRUCTURE (the
 * pygro village and tower mobs are saved with PersistenceRequired 0, so the flag alone would not keep them). Name tags,
 * breeding and PersistenceRequired 1 keep a mob through Minecraft's own persistence check before this is asked.
 */
@Mixin(targets = {"earth.terrarium.adastra.common.entities.mob.Mogler", "earth.terrarium.adastra.common.entities.mob.ZombifiedMogler",
        "earth.terrarium.adastra.common.entities.mob.Pygro", "earth.terrarium.adastra.common.entities.mob.PygroBrute"}, remap = false)
public abstract class AdAstraMobDespawnMixin {
    @Inject(method = "m_6785_(D)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$despawn(double distanceSq, CallbackInfoReturnable<Boolean> cir) {
        if (CompatConfig.adAstraMobsDespawn()) {
            Mob mob = (Mob) (Object) this;
            cir.setReturnValue(!mob.m_21532_() && mob.getSpawnType() != MobSpawnType.STRUCTURE);
        }
    }
}
