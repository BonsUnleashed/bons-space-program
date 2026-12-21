package bons.spaceprogram.thirdkind;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** 2.6.10 (client): riding a Bellback or Veilwing. Jump = up (take off, climb, rise), sneak = dismount (vanilla); our two
 *  keys default to Ice and Fire's dragon_down (X) and dragon_strike (G), so the hands stay where they were: descend and
 *  the Veilwing's bite / rake. A mount action, so it keeps its default under the 2026-10-07 declutter rule. The control
 *  byte goes to the server only when it changes (MountNet). The inventory screen is registered here too. */
@Mod.EventBusSubscriber(modid = XenoMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MountControls {
    public static final KeyMapping DESCEND = new KeyMapping("key.bons_space_program.mount_descend", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, 88, "key.categories.bons_space_program");
    public static final KeyMapping ATTACK = new KeyMapping("key.bons_space_program.mount_attack", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, 71, "key.categories.bons_space_program");

    private MountControls() {
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(DESCEND);
        event.register(ATTACK);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.m_96206_(MountContent.MENU.get(), MountScreen::new));
    }

    @Mod.EventBusSubscriber(modid = XenoMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Ticks {
        private Ticks() {
        }

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.m_91087_();
            LocalPlayer player = mc.f_91074_;
            if (player == null || !(player.m_20202_() instanceof XenoMount mount)) return;
            byte state = 0;
            if (mc.f_91066_.f_92089_.m_90857_()) state |= 1;
            if (DESCEND.m_90857_()) state |= 2;
            if (ATTACK.m_90857_()) state |= 4;
            if (mc.f_91066_.f_92090_.m_90857_()) state |= 8;
            if (state != mount.getControlState()) {
                mount.setControlState(state);
                MountNet.send(mount, state);
            }
        }
    }
}
