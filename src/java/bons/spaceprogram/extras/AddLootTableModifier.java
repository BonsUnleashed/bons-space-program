package bons.spaceprogram.extras;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

/**
 * Global loot modifier {@code bons_space_program:add_loot_table}: rolls another loot table into the drops when the
 * conditions pass (the lunar survey maps in Lunarian chests; the Pygro bartering offers). With {@code "replace": true}
 * the rolled items replace the drops instead of joining them. Our own, so no other mod's modifier type is needed.
 * <p>
 * The extra table is rolled raw (m_79131_ = getRandomItemsRaw), never through m_79148_ (getRandomItems): that one runs
 * every global loot modifier again with the same context, whose queried table id stays the chest's (Forge keeps the first
 * id), so this modifier matched itself without end (2.6.4: StackOverflowError, the the server server crashed 2026-10-30 when
 * Lunarian village chests were opened). The added items still meet the modifiers that come after this one on the outer
 * table, as Forge's own add-table example does.
 *
 * <pre>
 * { "type": "bons_space_program:add_loot_table",
 *   "conditions": [{"condition": "forge:loot_table_id", "loot_table_id": "ad_astra:chests/village/moon/house"}],
 *   "loot_table": "bons_space_program:inject/lunar_survey_map_house", "replace": false }
 * </pre>
 */
public final class AddLootTableModifier extends LootModifier {
    public static final Codec<AddLootTableModifier> CODEC = RecordCodecBuilder.create(i -> codecStart(i).and(i.group(
            ResourceLocation.f_135803_.fieldOf("loot_table").forGetter(m -> m.lootTable),
            Codec.BOOL.optionalFieldOf("replace", false).forGetter(m -> m.replace)
    )).apply(i, AddLootTableModifier::new));

    private final ResourceLocation lootTable;
    private final boolean replace;

    public AddLootTableModifier(LootItemCondition[] conditions, ResourceLocation lootTable, boolean replace) {
        super(conditions);
        this.lootTable = lootTable;
        this.replace = replace;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        LootTable table = context.m_278643_().m_278676_(lootTable);
        if (table == LootTable.f_79105_) {
            return generatedLoot;
        }
        ObjectArrayList<ItemStack> out = replace ? new ObjectArrayList<>() : generatedLoot;
        table.m_79131_(context, LootTable.m_246283_(context.m_78952_(), out::add));
        return out;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
