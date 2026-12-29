package bons.spaceprogram.ships.space.bridge;

import bons.spaceprogram.BonsSpaceProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 2.8.10 (B8): a table that projects the star system: planets in their true directions, the ship a moving spark. Tables
 * side by side throw one larger projection over their middle. A click changes between the whole system and the
 * neighbourhood of the nearest planet. Works anywhere; it shows only what the client knows already.
 */
public final class StarMapTable extends Block implements EntityBlock {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, BonsSpaceProgram.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BonsSpaceProgram.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<StarMapTable> BLOCK = BLOCKS.register("star_map_table", StarMapTable::new);
    public static final RegistryObject<Item> ITEM = ITEMS.register("star_map_table", () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<StarMapBlockEntity>> ENTITY = ENTITIES.register("star_map_table",
            () -> BlockEntityType.Builder.m_155273_(StarMapBlockEntity::new, BLOCK.get()).m_58966_(null));
    private static final VoxelShape SHAPE = Block.m_49796_(0, 0, 0, 16, 10, 16);

    private StarMapTable() {
        super(BlockBehaviour.Properties.m_284310_().m_284180_(MapColor.f_283906_).m_60913_(3.5F, 6F).m_60918_(SoundType.f_56743_)
                .m_60955_().m_60953_(s -> 7));
    }

    public static void register(IEventBus mod) {
        BLOCKS.register(mod);
        ITEMS.register(mod);
        ENTITIES.register(mod);
    }

    @Override
    public VoxelShape m_5940_(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity m_142194_(BlockPos pos, BlockState state) {
        return new StarMapBlockEntity(pos, state);
    }

    @Override
    public InteractionResult m_6227_(BlockState state, Level level, BlockPos pos, Player user, InteractionHand hand, BlockHitResult hit) {
        if (!level.f_46443_) {
            BlockPos first = StarMapBlockEntity.cluster(level, pos).first();
            if (level.m_7702_(first) instanceof StarMapBlockEntity map) {
                boolean near = map.toggle();
                user.m_5661_(Component.m_237115_(near ? "bsp.star_map.near" : "bsp.star_map.system"), true);
                level.m_5594_(null, pos, SoundEvents.f_144243_, SoundSource.BLOCKS, 0.6F, near ? 1.4F : 1.0F);
            }
        }
        return InteractionResult.m_19078_(level.f_46443_);
    }
}
