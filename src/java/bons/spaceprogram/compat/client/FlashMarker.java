package bons.spaceprogram.compat.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;

/**
 * 2.6.18 round 8 (lane air_big; the lead's lightning frames: under the owner's shader pack Mars' sheet lightning did not
 * show at night, best cell +6 in 60 frames): a client-only stand-in for a lightning bolt at a sheet flash's point, so a
 * shader pack lights the land around the flash the way it lights it around a real bolt.
 *
 * <p>Oculus publishes the position of any lightning bolt among the client level's entities as the uniform
 * lightningBoltPosition (IrisExclusiveUniforms: entitiesForRendering(), the first instanceof LightningBolt, w = 1), and the
 * owner's pack (Complementary Unbound + Euphoria, RAIN_ATMOSPHERE on) adds a light that falls off over 550 blocks to every
 * surface it shades while one exists (lib/lighting/mainLighting.glsl, the ambient term; ambient occlusion and TAA follow
 * it). That is the light that lit Venus' sea in the fork frame s7lt_ve5_storm_035. The vanilla sky flash
 * (ClientLevel.setSkyFlashTime) that SheetLightning makes reaches only Minecraft's own lightmap, which the pack does not
 * use.
 *
 * <p>This bolt is never drawn (shouldRender false, so LightningBoltRenderer never sees it), makes no sound and no fire
 * (its tick does nothing of LightningBolt's), and goes by itself two ticks after SheetLightning stops keeping it. It has a
 * negative id (never a server entity's) and exists only in the client level, only while a shader pack is in use and a
 * pulse of a flash is bright: without a pack nothing of this happens.
 */
final class FlashMarker extends LightningBolt {
    /** Client ticks since SheetLightning last kept this marker. */
    private int idle;

    FlashMarker(ClientLevel level, int id, double x, double y, double z) {
        super(EntityType.f_20465_, level);   // LIGHTNING_BOLT
        this.m_20874_(true);                 // setVisualOnly
        this.m_20234_(id);                   // setId
        this.m_7678_(x, y, z, 0F, 0F);       // moveTo: the old position too, so the interpolated position is the point
    }

    /** SheetLightning keeps it while the pulse is bright. */
    void keep(double x, double y, double z) {
        idle = 0;
        if (this.m_20185_() != x || this.m_20186_() != y || this.m_20189_() != z) {   // getX / getY / getZ: a new flash's point
            this.m_7678_(x, y, z, 0F, 0F);
        }
    }

    /** tick: nothing of LightningBolt's (no thunder, no fire, no sky flash); gone when no longer kept. */
    @Override
    public void m_8119_() {
        if (++idle > 2) {
            this.m_146870_();   // discard
        }
    }

    /** shouldRender: never drawn. */
    @Override
    public boolean m_6000_(double camX, double camY, double camZ) {
        return false;
    }

    /** shouldRenderAtSqrDistance: never drawn. */
    @Override
    public boolean m_6783_(double distanceSqr) {
        return false;
    }
}
