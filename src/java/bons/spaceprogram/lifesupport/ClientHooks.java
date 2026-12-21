package bons.spaceprogram.lifesupport;

import com.mojang.blaze3d.vertex.PoseStack;
import earth.terrarium.adastra.api.systems.PlanetData;
import earth.terrarium.adastra.client.utils.ClientData;
import earth.terrarium.adastra.common.items.armor.SpaceSuitItem;
import java.lang.reflect.Field;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

/**
 * Client only: the oxygen line in a Cosmic Horizons chestplate's tooltip and Ad Astra's oxygen gauge for those suits;
 * 2.1.0 (HULL): under the gauge of any full suit (ours for Cosmic Horizons suits, Ad Astra's own for its suits) the words
 * vacuum / bubble / air and the temperature where the wearer stands. 2.6.0: those two lines also without a suit where the
 * world has no air of its own or on a ship (cabinReadout).
 */
public final class ClientHooks {
    private static final ResourceLocation TANK_EMPTY = new ResourceLocation("ad_astra", "textures/gui/sprites/overlay/oxygen_tank_empty.png");
    private static final ResourceLocation TANK = new ResourceLocation("ad_astra", "textures/gui/sprites/overlay/oxygen_tank.png");
    private static Field barX;
    private static Field barY;
    private static Field barScale;
    private static boolean configRead;
    /** 2.1.0 (COMPAT-03): Ad Astra's client classes failed to link once: the gauge and the line stay off, no crash per frame. */
    private static boolean broken;
    private static final boolean VS = net.minecraftforge.fml.ModList.get().isLoaded("valkyrienskies");

    private ClientHooks() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(ClientHooks::tooltip);
        MinecraftForge.EVENT_BUS.addListener(ClientHooks::overlay);
    }

    private static void tooltip(ItemTooltipEvent event) {
        int capacity = SuitTanks.capacity(event.getItemStack());
        if (capacity > 0) {
            event.getToolTip().add(Component.m_237113_("Oxygen: " + SuitTanks.amount(event.getItemStack()) + " / " + capacity + " mB")
                    .m_130940_(ChatFormatting.AQUA));
        }
    }

    /** Where Ad Astra draws its own gauge (its client config: oxygenBarX / oxygenBarY / oxygenBarScale). */
    private static void readAdAstraConfig() {
        configRead = true;
        try {
            Class<?> c = Class.forName("earth.terrarium.adastra.client.config.AdAstraConfigClient");
            barX = c.getField("oxygenBarX");
            barY = c.getField("oxygenBarY");
            barScale = c.getField("oxygenBarScale");
        } catch (ReflectiveOperationException e) {
            barX = null;
        }
    }

    private static void overlay(RenderGuiOverlayEvent.Post event) {
        if (broken || event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) {
            return;
        }
        try {
            draw(event);
        } catch (LinkageError e) {
            broken = true;
            BonsLifeSupport.LOG.warn("Bons Space Program [life support]: Ad Astra's client classes are not usable ({}); no suit gauge or air line",
                    e.toString());
        }
    }

    private static void draw(RenderGuiOverlayEvent.Post event) {
        Minecraft mc = Minecraft.m_91087_();
        LocalPlayer player = mc.f_91074_;
        if (player == null || mc.f_91066_.f_92062_ || player.m_5833_()) {
            return;
        }
        ItemStack chest = player.m_6844_(EquipmentSlot.CHEST);
        int capacity = SuitTanks.capacity(chest);
        boolean fullSet = SpaceSuitItem.hasFullSet(player);
        boolean ours = capacity > 0 && fullSet;
        // Ad Astra draws its own gauge for its suits (OverlayScreen: full set + a SpaceSuitItem chestplate, not with F3 open)
        boolean adAstras = !ours && fullSet && chest.m_41720_() instanceof SpaceSuitItem && !mc.f_91066_.f_92063_;
        boolean suit = ours || adAstras;
        // 2.6.0 (space sweep 4 C5): no full suit, but no air of the world's own here or standing on a ship: the two lines alone
        boolean cabin = !suit && !fullSet && LifeConfig.cabinHud() && !mc.f_91066_.f_92063_ && cabinReadout(player);
        if (!suit && !cabin) {
            return;
        }
        if (!configRead) {
            readAdAstraConfig();
        }
        int x = 5;
        int y = 25;
        float scale = 1.0F;
        try {
            if (barX != null) {
                x = barX.getInt(null);
                y = barY.getInt(null);
                scale = barScale.getFloat(null);
            }
        } catch (IllegalAccessException ignored) {
            // Ad Astra's defaults above
        }
        GuiGraphics graphics = event.getGuiGraphics();
        PoseStack pose = graphics.m_280168_();
        Font font = mc.f_91062_;
        PlanetData local = ClientData.getLocalData();
        pose.m_85836_();
        try {
            pose.m_85841_(scale, scale, scale);
            if (ours) {
                double ratio = Math.min(1.0, (double) SuitTanks.amount(chest) / capacity);
                int barHeight = (int) (ratio * 52.0);
                graphics.m_280163_(TANK_EMPTY, x, y, 0.0F, 0.0F, 62, 52, 62, 52);
                graphics.m_280163_(TANK, x, y + 52 - barHeight, 0.0F, 52 - barHeight, 62, barHeight, 62, 52);
                String text = String.format("%.1f%%", ratio * 100.0);
                int color = ratio <= 0.0 ? 0xDC143C : 0xFFFFFF;
                if (local != null && local.oxygen()) {
                    color = 0x55FF55;
                }
                graphics.m_280488_(font, text, (int) (x + (62 - font.m_92895_(text)) / 2.0F), y + 52 + 3, color);
            }
            if (cabin) {
                status(graphics, font, player, local, x, y);
            } else if (LifeConfig.suitHud()) {
                status(graphics, font, player, local, x, y + 52 + 3 + 11);
            }
        } finally {
            pose.m_85849_();
        }
    }

    /**
     * HULL (2.1.0): two short lines under the gauge, from what the client already has: Ad Astra's last local planet data
     * (oxygen and temperature where the player is, which the server works out with ship bubbles included) and whether the
     * world itself has air (Ad Astra's API on the client: its synced planet records and this mod's atmosphere table).
     * Nothing before Ad Astra's first packet (compat's join seed stands in for it then).
     */
    private static void status(GuiGraphics graphics, Font font, LocalPlayer player, PlanetData local, int x, int y) {
        if (local == null || local == bons.spaceprogram.compat.AdAstraFastPaths.JOIN_SEED) {
            return;
        }
        boolean worldAir = earth.terrarium.adastra.api.systems.OxygenApi.API.hasOxygen(player.m_9236_());
        String key;
        int color;
        if (!local.oxygen()) {
            key = "hud.bons_space_program.vacuum";
            color = 0xFF5555;
        } else if (worldAir || breathableBiome(player)) {
            key = "hud.bons_space_program.air";
            color = 0xFFFFFF;
        } else {
            key = "hud.bons_space_program.bubble";
            color = 0x55FF55;
        }
        Component air = Component.m_237115_(key);
        short t = local.temperature();
        Component temperature = Component.m_237110_("hud.bons_space_program.temperature", t);
        int tColor = t < -50 || t > 70 ? 0xFF5555 : 0xFFFFFF;
        graphics.m_280430_(font, air, (int) (x + (62 - font.m_92852_(air)) / 2.0F), y, color);
        graphics.m_280430_(font, temperature, (int) (x + (62 - font.m_92852_(temperature)) / 2.0F), y + 10, tColor);
    }

    /**
     * 2.6.0 (space sweep 4 C5, an assistant's 10-23 review): 2.5.x showed vacuum / bubble / air and the temperature only under a
     * full suit's gauge, so a crew without suits in a pressurised cabin saw nothing. They show now wherever the world has no
     * breathable air of its own (a cabin, a base, a station) or the player stands on a Valkyrien Skies ship.
     */
    private static boolean cabinReadout(LocalPlayer player) {
        if (!earth.terrarium.adastra.api.systems.OxygenApi.API.hasOxygen(player.m_9236_()) && !breathableBiome(player)) {
            return true;
        }
        return VS && (ShipSpace.standsOnShip(player) || ShipSpace.seatedOnShip(player));   // 2.6.8 (J8): seated crew too
    }

    private static boolean breathableBiome(LocalPlayer player) {
        java.util.Set<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>> biomes = LifeConfig.breathableBiomes();
        return !biomes.isEmpty() && player.m_9236_().m_204166_(player.m_20183_()).m_203543_().map(biomes::contains).orElse(false);
    }
}
