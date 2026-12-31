package bons.spaceprogram.logistics.cargo;

import bons.spaceprogram.lifesupport.Air;
import bons.spaceprogram.logistics.StarSystems;
import bons.spaceprogram.logistics.compat.VsBridge;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.valkyrienskies.core.api.ships.Ship;

/**
 * The flight card names the cargo pad an unmanned Ad Astra rocket delivers to: right-click a cargo pad to bind the card
 * to it (a pad on a Valkyrien Skies ship is bound to that ship and followed wherever it flies), sneak + right-click a
 * pad to make it the card's recovery home, sneak + right-click in the air to clear the card. Put the card in the
 * rocket's cargo slots; it travels with the cargo, so the pad can send it back. A card without a pad (an older card set
 * to a planet only) brings its cargo back like a rocket without a card (the owner 2026-10-15: no more chests at the world
 * spawn), so right-click in the air now shows what the card is bound to instead of stepping through the planets.
 */
public class FlightCardItem extends Item {
    public static final String DESTINATION = "Destination";
    public static final String PAD = "Pad";
    public static final String HOME = "BspHome";
    /** The ship a bound pad sits on (its Valkyrien Skies id) and its name, on the card and in its home tag. */
    public static final String SHIP = "BspShip";
    public static final String SHIP_NAME = "BspShipName";
    /** 2.6.0 (space sweep 4 C4): the bound pad's name when it has one (component JSON), on the card and in its home tag. */
    public static final String PAD_NAME = "BspPadName";

    public record Destination(ResourceKey<Level> dimension, BlockPos pad) {
    }

    public FlightCardItem(Properties properties) {
        super(properties);
    }

    public static Destination destination(ItemStack stack) {
        CompoundTag tag = stack.m_41783_();
        if (tag == null || !tag.m_128425_(DESTINATION, 8)) {
            return null;
        }
        ResourceLocation id = ResourceLocation.m_135820_(tag.m_128461_(DESTINATION));
        if (id == null) {
            return null;
        }
        return new Destination(ResourceKey.m_135785_(Registries.f_256858_, id), tag.m_128425_(PAD, 4) ? BlockPos.m_122022_(tag.m_128454_(PAD)) : null);
    }

    /** The id of the ship the card's pad is on, 0 for a pad in the world. */
    public static long ship(ItemStack stack) {
        CompoundTag tag = stack.m_41783_();
        return tag == null ? 0L : tag.m_128454_(SHIP);
    }

    public static String shipName(ItemStack stack) {
        CompoundTag tag = stack.m_41783_();
        return tag == null ? "" : tag.m_128461_(SHIP_NAME);
    }

    /** 2.6.0 (C4): the name of the pad a card (or its home tag) is bound to, or null. */
    public static Component padName(CompoundTag tag) {
        if (tag == null || !tag.m_128425_(PAD_NAME, 8)) {
            return null;
        }
        try {
            return Component.Serializer.m_130701_(tag.m_128461_(PAD_NAME));
        } catch (RuntimeException bad) {
            return null;
        }
    }

    private static void putPadName(CompoundTag tag, Level level, BlockPos pos) {
        CargoPadBlockEntity pad = CargoPadBlockEntity.at(level, pos);
        Component name = pad == null ? null : pad.padName();
        if (name != null) {
            tag.m_128359_(PAD_NAME, Component.Serializer.m_130703_(name));
        } else {
            tag.m_128473_(PAD_NAME);
        }
    }

    /** The first flight card with a destination or a recovery home among a rocket's slots, or null. */
    public static ItemStack findCard(Container inventory) {
        for (int i = 0; i < inventory.m_6643_(); i++) {
            ItemStack s = inventory.m_8020_(i);
            if (s.m_41720_() instanceof FlightCardItem && (destination(s) != null || (s.m_41783_() != null && s.m_41783_().m_128425_(HOME, 10)))) {
                return s;
            }
        }
        return null;
    }

    /**
     * Server: binds the card to the cargo pad at pos (on a ship: to that ship's pad), as its destination or (home) as its
     * recovery home, and records the player as the sender. Returns the confirmation line. Public for test fixtures, which
     * pass a ship pad's shipyard position.
     */
    public static Component bind(ItemStack card, Level level, BlockPos pos, Player player, boolean home) {
        CompoundTag tag = card.m_41784_();
        if (player != null) {
            tag.m_128362_(CargoLedger.OWNER, player.m_20148_());
        }
        Ship ship = VsBridge.shipAt(level, pos);
        String shipName = ship == null ? "" : VsBridge.shipName(ship);
        if (home) {
            CompoundTag h = new CompoundTag();
            h.m_128359_(DESTINATION, level.m_46472_().m_135782_().toString());
            h.m_128356_(PAD, pos.m_121878_());
            putPadName(h, level, pos);
            if (ship != null) {
                h.m_128356_(SHIP, ship.getId());
                h.m_128359_(SHIP_NAME, shipName);
            }
            tag.m_128365_(HOME, h);
            Component named = padName(h);
            return ship != null ? Component.m_237110_("text.bons_space_program.card.home_ship", shipName)
                    : named != null ? Component.m_237110_("text.bons_space_program.card.home_named", named)
                    : Component.m_237110_("text.bons_space_program.card.home", pos.m_123341_(), pos.m_123342_(), pos.m_123343_());
        }
        tag.m_128359_(DESTINATION, level.m_46472_().m_135782_().toString());
        tag.m_128356_(PAD, pos.m_121878_());
        putPadName(tag, level, pos);
        if (ship != null) {
            tag.m_128356_(SHIP, ship.getId());
            tag.m_128359_(SHIP_NAME, shipName);
            return Component.m_237110_("text.bons_space_program.card.bound_ship", shipName, StarSystems.planetName(level.m_46472_()))
                    .m_130940_(ChatFormatting.AQUA);
        }
        tag.m_128473_(SHIP);
        tag.m_128473_(SHIP_NAME);
        Component named = padName(tag);
        if (named != null) {
            return Component.m_237110_(Air.AD_ASTRA && CargoRockets.docksStraightIn(level, pos) ? "text.bons_space_program.card.bound_named_docks"
                    : "text.bons_space_program.card.bound_named", named, StarSystems.planetName(level.m_46472_())).m_130940_(ChatFormatting.AQUA);
        }
        String key = Air.AD_ASTRA && CargoRockets.docksStraightIn(level, pos) ? "text.bons_space_program.card.bound_docks" : "text.bons_space_program.card.bound";
        return Component.m_237110_(key, StarSystems.planetName(level.m_46472_()), pos.m_123341_(), pos.m_123342_(), pos.m_123343_())
                .m_130940_(ChatFormatting.AQUA);
    }

    @Override
    public InteractionResult m_6225_(UseOnContext context) {
        Level level = context.m_43725_();
        BlockPos pos = context.m_8083_();
        if (!(level.m_7702_(pos) instanceof CargoPadBlockEntity)) {
            return InteractionResult.PASS;
        }
        if (!level.m_5776_()) {
            Player player = context.m_43723_();
            Component line = bind(context.m_43722_(), level, pos, player, player != null && player.m_6144_());
            if (player != null) {
                player.m_5661_(line, true);
            }
        }
        return InteractionResult.m_19078_(level.m_5776_());
    }

    @Override
    public InteractionResultHolder<ItemStack> m_7203_(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.m_21120_(hand);
        if (!level.m_5776_()) {
            stack.m_41784_().m_128362_(CargoLedger.OWNER, player.m_20148_());
            if (player.m_6144_()) {
                stack.m_41749_(DESTINATION);
                stack.m_41749_(PAD);
                stack.m_41749_(HOME);
                stack.m_41749_(SHIP);
                stack.m_41749_(SHIP_NAME);
                stack.m_41749_(PAD_NAME);
                player.m_5661_(Component.m_237115_("text.bons_space_program.card.cleared"), true);
            } else {
                player.m_5661_(describe(stack), false);
            }
        }
        return InteractionResultHolder.m_19092_(stack, level.m_5776_());
    }

    /** What the card is bound to, in one line (air right-click). */
    private static Component homeLine(CompoundTag home) {
        BlockPos at=BlockPos.m_122022_(home.m_128454_(PAD));
        ResourceLocation hid=ResourceLocation.m_135820_(home.m_128461_(DESTINATION));
        Object world=hid==null?home.m_128461_(DESTINATION):StarSystems.planetName(ResourceKey.m_135785_(Registries.f_256858_,hid));
        if(home.m_128454_(SHIP)!=0)return Component.m_237110_("bsp8.card.ship",home.m_128461_(SHIP_NAME),world);
        if(padName(home)!=null)return Component.m_237110_("bsp8.card.named",padName(home),world);
        return Component.m_237110_("tooltip.bons_space_program.card.home",world,at.m_123341_(),at.m_123342_(),at.m_123343_());
    }

    private static Component describe(ItemStack stack) {
        var tag=stack.m_41783_();
        boolean has=tag!=null && tag.m_128425_(HOME,10);
        Destination d=destination(stack);
        if(d==null && !has)return Component.m_237115_("text.bons_space_program.card.unbound");
        return Component.m_237110_("bsp8.card.both",d==null?Component.m_237115_("bsp8.card.no_dest"):outbound(stack,d),
            has?homeLine(tag.m_128469_(HOME)):Component.m_237115_("bsp8.card.no_home"));
    }
    private static Component outbound(ItemStack stack,Destination d){
        if (d.pad() == null) {
            return Component.m_237115_("text.bons_space_program.card.padless");
        }
        if (ship(stack) != 0) {
            return Component.m_237110_("text.bons_space_program.card.bound_ship", shipName(stack), StarSystems.planetName(d.dimension()))
                    .m_130940_(ChatFormatting.AQUA);
        }
        Component named = padName(stack.m_41783_());
        if (named != null) {
            return Component.m_237110_("text.bons_space_program.card.bound_named", named, StarSystems.planetName(d.dimension()))
                    .m_130940_(ChatFormatting.AQUA);
        }
        return Component.m_237110_("text.bons_space_program.card.bound", StarSystems.planetName(d.dimension()), d.pad().m_123341_(),
                d.pad().m_123342_(), d.pad().m_123343_()).m_130940_(ChatFormatting.AQUA);
    }

    @Override
    public void m_7373_(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        Destination d = destination(stack);
        if (d == null) {
            tooltip.add(Component.m_237115_("tooltip.bons_space_program.card.empty").m_130940_(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.m_237110_("tooltip.bons_space_program.card.destination", StarSystems.planetName(d.dimension()))
                    .m_130940_(ChatFormatting.AQUA));
            MutableComponent where;
            if (d.pad() == null) {
                where = Component.m_237115_("tooltip.bons_space_program.card.comes_back");
            } else if (ship(stack) != 0) {
                where = Component.m_237110_("tooltip.bons_space_program.card.ship_pad", shipName(stack));
            } else if (padName(stack.m_41783_()) != null) {
                where = Component.m_237110_("tooltip.bons_space_program.card.named_pad", padName(stack.m_41783_()));
            } else {
                where = Component.m_237110_("tooltip.bons_space_program.card.pad", d.pad().m_123341_(), d.pad().m_123342_(), d.pad().m_123343_());
            }
            tooltip.add(where.m_130940_(ChatFormatting.GRAY));
        }
        tooltip.add(Component.m_237115_("tooltip.bons_space_program.card.how").m_130940_(ChatFormatting.DARK_GRAY));
        CompoundTag tag = stack.m_41783_();
        if (tag != null && tag.m_128425_(HOME, 10)) {
            tooltip.add(homeLine(tag.m_128469_(HOME)).m_6881_().m_130940_(ChatFormatting.AQUA));
        }
    }

    @Override
    public boolean m_5812_(ItemStack stack) {
        return destination(stack) != null || stack.m_41783_()!=null && stack.m_41783_().m_128425_(HOME,10);
    }
}
