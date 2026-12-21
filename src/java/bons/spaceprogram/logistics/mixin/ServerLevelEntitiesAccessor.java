package bons.spaceprogram.logistics.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 2.6.12 (space sweep 6 LG1): read access to ServerLevel.entityManager (f_143244_) for CargoCommit. */
@Mixin(value = ServerLevel.class, remap = false)
public interface ServerLevelEntitiesAccessor {
    @Accessor(value = "f_143244_", remap = false)
    PersistentEntitySectionManager<Entity> bsp_logistics$entityManager();
}
