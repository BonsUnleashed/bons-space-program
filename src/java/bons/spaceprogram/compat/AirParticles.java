package bons.spaceprogram.compat;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 2.6.18 (space sweep 7, lane air; X11, JU6, X13): the particle types of the air effects. Registered on both sides (the
 * biomes name them in their ambient particle settings, and the registry is synced); drawn by client/AirParticle and
 * client/CritterParticle. Like the ship particles (ModContent, SHIPS-04) they are NOT forced: vanilla's 32-block range and
 * the player's Particles setting apply to every spawn through the level.
 *
 * <ul>
 *   <li>air_mote: the dust storm's soft grain in new colours, and flakes (the Moon's dust, the giants' ammonia flakes,
 *       Europa's marine snow, the rifts' dust, the brine sea's salt motes);</li>
 *   <li>air_glint: a twinkling sparkle (J-1900's nickel glitter, Uranus' and Neptune's ice crystals, a bloom's sparks);</li>
 *   <li>air_ember: a rising, glowing ember (Mars' lava tubes);</li>
 *   <li>small_life: the gnats, mites, midges and fleas of X13 (spawned by client/SmallLife, never by a biome).</li>
 * </ul>
 * How each one looks in which biome is client/AirStyles' table.
 */
public final class AirParticles {
    static final DeferredRegister<ParticleType<?>> TYPES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, BonsSpaceCompat.MOD_ID);
    public static final RegistryObject<SimpleParticleType> MOTE = TYPES.register("air_mote", Type::new);
    public static final RegistryObject<SimpleParticleType> GLINT = TYPES.register("air_glint", Type::new);
    public static final RegistryObject<SimpleParticleType> EMBER = TYPES.register("air_ember", Type::new);
    public static final RegistryObject<SimpleParticleType> SMALL_LIFE = TYPES.register("small_life", Type::new);

    private AirParticles() {
    }

    static void register(IEventBus mod) {
        TYPES.register(mod);
    }

    /** Not forced (SimpleParticleType's constructor is protected). */
    public static final class Type extends SimpleParticleType {
        Type() {
            super(false);
        }
    }
}
