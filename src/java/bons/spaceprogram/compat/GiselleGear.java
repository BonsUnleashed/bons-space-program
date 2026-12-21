package bons.spaceprogram.compat;

import ad_astra_giselle_addon.common.registry.AddonProofs;
import net.minecraft.world.entity.Entity;

/**
 * T3: Ad Astra Giselle Addon's gravity normalizing gear (boots enchantment, MekaSuit / PneumaticCraft / Tinkers
 * upgrades) asked the way Giselle's own EntityGravityEvent listener asks it on Ad Astra's planets
 * (GravityProofUtils: gravity != 1 and tryProvideProof -> 1.0). In Cosmic Horizons' worlds Ad Astra's gravity is 1.0
 * (our planet records), so Giselle's listener never fires there; GravityBubbles asks here instead. tryProvideProof pays
 * the gear's cost (energy, air or durability) and caches a proof duration on the entity, as on Ad Astra's planets.
 * Loaded only when Giselle is installed.
 */
final class GiselleGear {
    private GiselleGear() {
    }

    static boolean proof(Entity entity) {
        return AddonProofs.GRAVITY.tryProvideProof(entity);
    }
}
