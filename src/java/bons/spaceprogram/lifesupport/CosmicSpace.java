package bons.spaceprogram.lifesupport;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;

/** Cosmic Horizons' own "is this a space dimension" lookup (its synced world data), read by reflection. */
public final class CosmicSpace {
    private static Method get;
    private static Field dimensionType;
    private static boolean broken;

    private CosmicSpace() {
    }

    public static boolean isSpace(LevelAccessor world, Entity entity) {
        if (broken) {
            return false;
        }
        try {
            if (get == null) {
                Class<?> vars = Class.forName("net.lointain.cosmos.network.CosmosModVariables$WorldVariables");
                get = vars.getMethod("get", LevelAccessor.class);
                dimensionType = vars.getField("dimension_type");
            }
            CompoundTag types = (CompoundTag) dimensionType.get(get.invoke(null, world));
            return types.m_128423_(entity.m_9236_().m_46472_().m_135782_().toString()) instanceof StringTag s && s.m_7916_().equals("space");
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            BonsLifeSupport.LOG.warn("Bons Space Program [life support]: Cosmic Horizons' dimension types not readable ({}); Ad Astra suits get no space thrust", e.toString());
            return false;
        }
    }
}
