package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.VsHeight;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.valkyrienskies.core.api.world.LevelYRange;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Valkyrien Skies registers each dimension with its height range (VSGameUtilsKt.getYRange: the level's build height).
 * For Cosmic Horizons' worlds the range is space.VsHeight's: the planets' real build height (2.6.11: -64..735 like the
 * overworld, Mars -192..735 with the Martian Hollows), and in the star systems the part of their height whose middle is
 * the overworld's (y -496..1167 in this pack: stations at y 500, ships built there sit where Earth's do). Starlance and
 * 2.0.0 reported -64..319 everywhere. VsHeight says what Valkyrien Skies does with the range and why it never exceeds the
 * real build height.
 */
@Mixin(value = VSGameUtilsKt.class, remap = false)
public abstract class VsYRangeMixin {
    @Inject(method = "getYRange", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_ships$cosmos(Level level, CallbackInfoReturnable<LevelYRange> cir) {
        if ("cosmos".equals(level.m_46472_().m_135782_().m_135827_())) {
            cir.setReturnValue(VsHeight.of(level));
        }
    }
}
