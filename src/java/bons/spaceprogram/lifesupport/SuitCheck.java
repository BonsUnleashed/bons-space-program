package bons.spaceprogram.lifesupport;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 2.6.8 (space sweep 5 C1; the owner's first flight 2026-10-27: he froze in Sol Space because the jetpack had taken the
 * suit's chest slot): a red warning on the action bar, every two seconds while it holds, for a player who is not
 * protected from vacuum, meaning:
 * <ul>
 * <li>no full space suit with oxygen in it (Ad Astra's rule; Cosmic Horizons' suits count through SuitTanks and
 * SuitOxygenMixin);</li>
 * <li>and no Space Breathing helmet (Ad Astra Giselle Addon);</li>
 * </ul>
 * when they ride a rocket or nodule (a Cosmic Horizons or Ad Astra vehicle) high in a world with air, about to leave for
 * space, or stand without air in a world that has none (just arrived, outside every bubble and cabin).
 * [life_support.arrivals] suit_warning.
 */
public final class SuitCheck {
    private static final int EVERY = 40;
    /** The vehicle a player rode at the last check, its height then, and whether that check was the boarding. */
    private record Ride(java.util.UUID vehicle, double y, boolean pending) {}
    private static final java.util.Map<ServerPlayer,Ride> RIDES=new java.util.WeakHashMap<>();
    private static final java.util.Map<ServerPlayer,Integer> WARNED=new java.util.WeakHashMap<>();
    private static final ResourceLocation SPACE_BREATHING = new ResourceLocation("ad_astra_giselle_addon", "space_breathing");
    private static Enchantment spaceBreathing;
    private static boolean looked;

    private SuitCheck() {
    }

    /** Server tick end (BonsLifeSupport). */
    public static void tick(MinecraftServer server) {
        if(!LifeConfig.suitWarning())return;
        int now=server.m_129921_();
        for(ServerPlayer p:server.m_6846_().m_11314_()){
            if(p.m_5833_()||p.m_7500_()||!p.m_6084_())continue;
            Entity v=p.m_20202_();
            boolean riding=v!=null && rocket(v);
            if(!riding){
                RIDES.remove(p);
                if(now%EVERY!=0)continue;
            }
            // 2.8.7 (bug sweep E1): boarding and climbing are judged from the vehicle's height, not its server-side
            // velocity. A standing vehicle's server-side y velocity is below 0 (Ad Astra adds gravity every tick while
            // the rider's client moves the rocket; a nodule ends every server tick with the next tick's gravity), so
            // 2.8.0's `v.y >= 0` let no boarding warning through. A boarding is judged one check later, so a vehicle
            // that arrives going down (a new entity after a dimension change) is never taken for a departure.
            boolean boarded=false, rising=false;
            if(riding){
                Ride old=RIDES.get(p);
                boolean same=old!=null && old.vehicle().equals(v.m_20148_());
                double dy=same?v.m_20186_()-old.y():0;
                boarded=same && old.pending() && dy>-0.05;
                rising=same && (dy>0.01 || v.m_20184_().f_82480_>0 && dy>=0);
                RIDES.put(p,new Ride(v.m_20148_(),v.m_20186_(),!same));
            }
            if(boarded||rising){
                double limit=departure(p,v);
                boolean close=p.m_20186_()>=limit-160 && rising;
                if((boarded && p.m_20186_()<limit-30 || close && now-WARNED.getOrDefault(p,now-EVERY)>=EVERY)
                    && Air.it().world(p.m_9236_()) && !protectedInVacuum(p)){
                    WARNED.put(p,now);
                    p.m_5661_(Component.m_237115_("bsp8.launch."+missing(p)).m_130940_(ChatFormatting.RED),true);
                }
            }
            if(now%EVERY==0 && !Air.it().world(p.m_9236_()) && !Air.it().around(p) && !protectedInVacuum(p)){
                p.m_5661_(Component.m_237115_("bons_space_program.message.suit_warning.vacuum").m_130940_(ChatFormatting.RED),true);
            }
        }
    }

    private static double departure(ServerPlayer p,Entity vehicle){
        double rocket=Air.it().rocketLeavesAt(vehicle);
        if(!Double.isNaN(rocket))return rocket;
        var world=bons.spaceprogram.ships.space.SpaceWorlds.of(p.m_9236_());
        if(world.upper()!=null && world.atmosphereY()>0)return world.atmosphereY();
        return p.m_9236_().m_46472_().equals(net.minecraft.world.level.Level.f_46428_)?1000:560;
    }
    private static String missing(ServerPlayer p){
        if(Air.it().fullSuit(p))return "tank";
        for(EquipmentSlot slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}){
            var stack=p.m_6844_(slot);
            ResourceLocation key=ForgeRegistries.ITEMS.getKey(stack.m_41720_());
            if(stack.m_41619_() || !Air.it().adAstraSuit(stack)
                && !(key!=null && key.m_135827_().equals("cosmos") && key.m_135815_().contains("_suit_")))
                return slot.name().toLowerCase(java.util.Locale.ROOT);
        }
        return "set";
    }

    /** A Cosmic Horizons rocket or nodule, or an Ad Astra rocket. Never warn a descending lander. */
    private static boolean rocket(Entity vehicle) {
        ResourceLocation id = EntityType.m_20613_(vehicle.m_6095_());
        return !Double.isNaN(Air.it().rocketLeavesAt(vehicle)) || id!=null && id.toString().equals("cosmos:rocket_seat");
    }

    /** A full space suit with oxygen in it, or a Space Breathing helmet. */
    public static boolean protectedInVacuum(ServerPlayer p) {
        if (Air.it().fullSuit(p) && Air.it().suitBreathes(p)) {
            return true;
        }
        if (!looked) {
            looked = true;
            Enchantment e = ForgeRegistries.ENCHANTMENTS.getValue(SPACE_BREATHING);
            spaceBreathing = e;
        }
        return spaceBreathing != null && EnchantmentHelper.m_44843_(spaceBreathing, p.m_6844_(EquipmentSlot.HEAD)) > 0;
    }
}
