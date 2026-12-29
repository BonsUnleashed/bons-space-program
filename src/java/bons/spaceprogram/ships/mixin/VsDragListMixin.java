package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.DragList;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.valkyrienskies.mod.common.util.EntityDragger;

/**
 * 2.14.0 (bug sweep T28): Valkyrien Skies carries along whoever is aboard its ships from a copy of the world's list of
 * entities, not from the list itself, which changes under it when one of them comes into a chunk that is not loaded
 * ({@link DragList}).
 */
@Mixin(value = EntityDragger.class, remap = false)
public abstract class VsDragListMixin {
    @ModifyVariable(method = "dragEntitiesWithShips", at = @At("HEAD"), argsOnly = true, require = 0, remap = false)
    private Iterable<? extends Entity> bsp_ships$dragList(Iterable<? extends Entity> live) {
        return DragList.of(live);
    }
}
