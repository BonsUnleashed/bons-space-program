package bons.spaceprogram.ships.client;

import bons.spaceprogram.ships.BonsSpaceShips;
import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.Network;
import bons.spaceprogram.ships.item.MagnetBootItem;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/** Client registrations (mod bus) and the boots key (Forge bus). */
@Mod.EventBusSubscriber(modid = BonsSpaceShips.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    public static final KeyMapping TOGGLE_BOOTS = new KeyMapping("key.bons_space_program.toggle_magnet_boot", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, 88, "key.categories.bons_space_program");

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void setup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
        if (ModList.get().isLoaded("ponder") && ModList.get().isLoaded("create")) {
            event.enqueueWork(bons.spaceprogram.ships.compat.SpacePonder::register);
        }
    }

    @SubscribeEvent
    public static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModContent.THRUST.get(), ThrustParticles.Flame::provider);
        event.registerSpriteSet(ModContent.THRUST_BLUE.get(), ThrustParticles.Flame::provider);
        event.registerSpriteSet(ModContent.THRUST_SMOKE.get(), ThrustParticles.Smoke::provider);
        event.registerSpriteSet(ModContent.THRUST_AIR.get(), ThrustParticles.Air::provider);
        event.registerSpriteSet(ModContent.MARS_DUST.get(), bons.spaceprogram.compat.client.DustParticle::provider);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModContent.GYRO_BE.get(), GyroRenderer::new);
        // 2.8.10 (B8): the bridge's wide display and the star map
        event.registerBlockEntityRenderer(bons.spaceprogram.ships.space.Bridge.ENTITY.get(), bons.spaceprogram.ships.client.bridge.ConsoleRenderer::new);
        event.registerBlockEntityRenderer(bons.spaceprogram.ships.space.bridge.StarMapTable.ENTITY.get(),
                bons.spaceprogram.ships.client.bridge.StarMapRenderer::new);
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_BOOTS);
    }

    /** The boots key: worn boots first, else boots in a Curios slot; the server confirms in the action bar. */
    @Mod.EventBusSubscriber(modid = BonsSpaceShips.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Keys {
        private Keys() {
        }

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            LocalPlayer player = Minecraft.m_91087_().f_91074_;
            while (TOGGLE_BOOTS.m_90859_()) {
                if (player == null) {
                    continue;
                }
                ItemStack feet = player.m_6844_(EquipmentSlot.FEET);
                if (feet.m_41720_() instanceof MagnetBootItem) {
                    MagnetBootItem.toggle(player, feet);
                    Network.CHANNEL.sendToServer(new Network.ToggleBoots(false));
                } else if (ModList.get().isLoaded("curios") && bons.spaceprogram.ships.compat.CuriosBoots.wears(player)) {
                    bons.spaceprogram.ships.compat.CuriosBoots.toggleWorn(player);
                    Network.CHANNEL.sendToServer(new Network.ToggleBoots(true));
                }
            }
            if (player != null && player.f_19797_ == 100) {
                // 2.21.0: Valkyrien Skies' ray casts are first needed in the running game: only now the log can say whether our hook is in them
                bons.spaceprogram.ships.mixin.Plugin.verifyLate();
            }
        }
    }
}
