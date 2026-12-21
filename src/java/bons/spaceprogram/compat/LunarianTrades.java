package bons.spaceprogram.compat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import earth.terrarium.adastra.common.entities.mob.lunarians.LunarianMerchantOffer;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * S5 (Ad Astra sweep): a Lunarian cartographer sells a map to the nearest Moon dungeon. Ad Astra's Lunarian trades are
 * Java (LunarianMerchantOffer.PROFESSION_TO_LEVELED_TRADE, a mutable map of Int2ObjectMaps; Forge's VillagerTradesEvent
 * never reaches it). Cartographer level 2 holds one listing (glass pane) and a Lunarian adds up to two listings per
 * level, so the map appears for every Lunarian cartographer reaching level 2 from now on. The listing is vanilla's own
 * VillagerTrades.TreasureMapForEmeralds (package-private, built by reflection), as the monument map: 13 emeralds +
 * compass, 12 uses, 5 xp, red X, structure tag bons_space_program:map/moon_dungeon and its lang key (the planet sites
 * data of this mod). Using vanilla's class keeps the pack's mixins on it: Supplementaries turns it into a
 * named Cartographer's Quill (no structure search at trade time), Async Locator would make a real map search async.
 * Spec: projects/ad_astra_sweep_build_20261013/sites/NOTES.md "Code spec: Lunarian cartographer trade".
 *
 * <p>L12 (1.4.0 fauna wave, spec 4.5): the fauna builder's lunarian_trades.json (Cosmic Horizons suit parts and Ad Astra
 * oxygen gear for sale, planet stones and nickel bought; 20 profession listings + 4 for the Lunarian wandering trader,
 * whose updateTrades takes 5 of level 1 and 1 of level 2 from WANDERING_TRADER_TRADES at call time).
 *
 * <p>2.1.0 (COMPAT-04): vanilla's listing searches up to 100 rings for an unexplored dungeon on the server thread when
 * the offer is made (/locate took up to 13 s for this tag). It is used only while Supplementaries or Async Locator is
 * installed (they make that search free or asynchronous, as in this pack); without both, {@link MoonDungeonMap} makes the
 * same offer with a 16-ring search and no offer when nothing is in reach. Setup code catches LinkageError too, so a
 * changed Ad Astra switches the trades off instead of stopping the game (COMPAT-03).
 */
public final class LunarianTrades {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    static final ResourceLocation TAG = new ResourceLocation("bons_space_program", "map/moon_dungeon");
    static final String NAME = "filled_map.bons_space_program.moon_dungeon";
    private static final String TREASURE_MAP = "net.minecraft.world.entity.npc.VillagerTrades$TreasureMapForEmeralds";

    private LunarianTrades() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener(LunarianTrades::setup);
    }

    private static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(LunarianTrades::addCartographerMap);
        event.enqueueWork(LunarianTrades::addSweepTrades);   // 1.4.0 L12
    }

    // ---- L12 (spec 4.5): new Lunarian trades from lunarian_trades.json (the fauna builder's table, copied into this jar)

    static final String TRADES = "/bons_space_program/lunarian_trades.json";
    private static boolean sweepAdded;

    /**
     * One listing of the table: "sell" = the Lunarian gives item x count for emeralds; "buy" = it takes item x count for one
     * emerald. Ad Astra's own factories are package-private, so this is its own (a named class, so a rig can tell it apart).
     */
    record Offer(ItemStack cost, ItemStack result, int maxUses, int xp) implements VillagerTrades.ItemListing {
        @Override
        public MerchantOffer m_213663_(Entity trader, RandomSource random) {
            return new MerchantOffer(cost.m_41777_(), result.m_41777_(), maxUses, xp, 0.05F);
        }
    }

    /** Search rings of {@link MoonDungeonMap} (vanilla's treasure map: 100). */
    static final int SEARCH_RINGS = 16;

    /**
     * Vanilla's TreasureMapForEmeralds.getOffer step by step (javap, 1.20.1), with a 16-ring search instead of 100: used when
     * neither Supplementaries nor Async Locator takes the search off the server thread. Null (no offer in that slot) when
     * no unexplored dungeon is in reach, as vanilla does when its search finds nothing.
     */
    record MoonDungeonMap(int emeralds, TagKey<Structure> destination, String name, MapDecoration.Type decoration, int maxUses, int xp)
            implements VillagerTrades.ItemListing {
        @Override
        public MerchantOffer m_213663_(Entity trader, RandomSource random) {
            if (!(trader.m_9236_() instanceof ServerLevel level)) {
                return null;
            }
            BlockPos pos = level.m_215011_(destination, trader.m_20183_(), SEARCH_RINGS, true);
            if (pos == null) {
                return null;
            }
            ItemStack map = MapItem.m_42886_(level, pos.m_123341_(), pos.m_123343_(), (byte) 2, true, true);
            MapItem.m_42850_(level, map);
            MapItemSavedData.m_77925_(map, pos, "+", decoration);
            map.m_41714_(Component.m_237115_(name));
            return new MerchantOffer(new ItemStack(Items.f_42616_, emeralds), new ItemStack(Items.f_42522_), map, maxUses, xp, 0.2F);
        }
    }

    /** Supplementaries (a quill, no search) or Async Locator (an async search) handle vanilla's listing. */
    static boolean searchHandledElsewhere() {
        return ModList.get().isLoaded("supplementaries") || ModList.get().isLoaded("asynclocator");
    }

    static void addSweepTrades() {
        if (!CompatConfig.lunarianNewTrades()) {
            LOG.info("Bons Space Program [compat]: new Lunarian trades off (lunarian_new_trades = false)");
            return;
        }
        if (sweepAdded) {
            return;
        }
        try (InputStream in = LunarianTrades.class.getResourceAsStream(TRADES)) {
            if (in == null) {
                LOG.warn("Bons Space Program [compat]: {} missing from the jar; no new Lunarian trades", TRADES);
                return;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            int added = 0;
            List<String> skipped = new ArrayList<>();
            for (Map.Entry<String, JsonElement> prof : root.getAsJsonObject("professions").entrySet()) {
                ResourceLocation id = new ResourceLocation(prof.getKey());
                if (!ForgeRegistries.VILLAGER_PROFESSIONS.containsKey(id)) {
                    skipped.add(prof.getKey());
                    continue;
                }
                VillagerProfession profession = ForgeRegistries.VILLAGER_PROFESSIONS.getValue(id);
                Int2ObjectMap<VillagerTrades.ItemListing[]> levels = LunarianMerchantOffer.PROFESSION_TO_LEVELED_TRADE
                        .computeIfAbsent(profession, p -> new Int2ObjectOpenHashMap<>());
                for (JsonElement e : prof.getValue().getAsJsonArray()) {
                    JsonObject t = e.getAsJsonObject();
                    Offer offer = offer(t, skipped);
                    if (offer != null) {
                        append(levels, t.get("level").getAsInt(), offer);
                        added++;
                    }
                }
            }
            int wandering = 0;
            for (Map.Entry<String, JsonElement> level : root.getAsJsonObject("wandering_trader").entrySet()) {
                if (!level.getValue().isJsonArray()) {
                    continue;   // "_what"
                }
                for (JsonElement e : level.getValue().getAsJsonArray()) {
                    Offer offer = offer(e.getAsJsonObject(), skipped);
                    if (offer != null) {
                        append(LunarianMerchantOffer.WANDERING_TRADER_TRADES, Integer.parseInt(level.getKey()), offer);
                        wandering++;
                    }
                }
            }
            sweepAdded = true;
            LOG.info("Bons Space Program [compat]: {} new Lunarian trades and {} for the Lunarian wandering trader{}", added, wandering,
                    skipped.isEmpty() ? "" : " (skipped, not installed: " + skipped + ")");
        } catch (IOException | RuntimeException | LinkageError e) {
            LOG.warn("Bons Space Program [compat]: could not add the new Lunarian trades ({})", e.toString());
        }
    }

    private static Offer offer(JsonObject t, List<String> skipped) {
        String itemId = t.get("item").getAsString();
        ResourceLocation id = ResourceLocation.m_135820_(itemId);
        if (id == null || !ForgeRegistries.ITEMS.containsKey(id)) {
            skipped.add(itemId);
            return null;
        }
        Item item = ForgeRegistries.ITEMS.getValue(id);
        ItemStack goods = new ItemStack(item, t.get("count").getAsInt());
        int uses = t.get("max_uses").getAsInt();
        int xp = t.get("xp").getAsInt();
        return switch (t.get("kind").getAsString()) {
            case "sell" -> new Offer(new ItemStack(Items.f_42616_, t.get("emeralds").getAsInt()), goods, uses, xp);
            case "buy" -> new Offer(goods, new ItemStack(Items.f_42616_), uses, xp);
            default -> null;
        };
    }

    private static void append(Int2ObjectMap<VillagerTrades.ItemListing[]> levels, int level, VillagerTrades.ItemListing listing) {
        VillagerTrades.ItemListing[] old = levels.get(level);
        if (old == null) {
            old = new VillagerTrades.ItemListing[0];
        }
        VillagerTrades.ItemListing[] grown = Arrays.copyOf(old, old.length + 1);
        grown[old.length] = listing;
        levels.put(level, grown);
    }

    static void addCartographerMap() {
        if (!CompatConfig.lunarianCartographerMap()) {
            LOG.info("Bons Space Program [compat]: Lunarian cartographer map off (lunarian_cartographer_map = false)");
            return;
        }
        try {
            Int2ObjectMap<VillagerTrades.ItemListing[]> carto = LunarianMerchantOffer.PROFESSION_TO_LEVELED_TRADE.get(VillagerProfession.f_35588_);
            if (carto == null) {
                LOG.warn("Bons Space Program [compat]: Ad Astra has no Lunarian cartographer trades; the Moon dungeon map is not added");
                return;
            }
            Class<?> c = Class.forName(TREASURE_MAP);
            VillagerTrades.ItemListing[] old = carto.get(2);
            if (old == null) {
                old = new VillagerTrades.ItemListing[0];
            }
            for (VillagerTrades.ItemListing listing : old) {
                if (c.isInstance(listing) || listing instanceof MoonDungeonMap) {
                    LOG.info("Bons Space Program [compat]: Lunarian cartographers already sell a treasure map at level 2; nothing added");
                    return;
                }
            }
            TagKey<Structure> destination = TagKey.m_203882_(Registries.f_256944_, TAG);
            VillagerTrades.ItemListing map;
            String how;
            if (searchHandledElsewhere()) {
                Constructor<?> k = c.getDeclaredConstructor(int.class, TagKey.class, String.class, MapDecoration.Type.class, int.class, int.class);
                k.setAccessible(true);
                map = (VillagerTrades.ItemListing) k.newInstance(13, destination, NAME, MapDecoration.Type.RED_X, 12, 5);
                how = "vanilla's listing; Supplementaries or Async Locator handles its search";
            } else {
                map = new MoonDungeonMap(13, destination, NAME, MapDecoration.Type.RED_X, 12, 5);
                how = SEARCH_RINGS + "-ring search when the offer is made (no Supplementaries or Async Locator)";
            }
            VillagerTrades.ItemListing[] added = Arrays.copyOf(old, old.length + 1);
            added[old.length] = map;
            carto.put(2, added);
            LOG.info("Bons Space Program [compat]: Lunarian cartographers sell a Moon dungeon map at level 2 (#{}, {} listings now; {})", TAG,
                    added.length, how);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Bons Space Program [compat]: could not add the Lunarian cartographer's Moon dungeon map ({})", e.toString());
        }
    }
}
