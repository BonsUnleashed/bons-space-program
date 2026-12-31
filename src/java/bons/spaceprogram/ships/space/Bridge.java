package bons.spaceprogram.ships.space;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.lifesupport.SuitCheck;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.space.bridge.ConsoleBlockEntity;
import bons.spaceprogram.ships.space.bridge.StarMapTable;
import bons.spaceprogram.lifesupport.Air;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import java.util.List;

/**
 * A read-only instrument. Never run the teleporter, open a landing chooser, or reserve a chunk.
 *
 * 2.8.10 (B8): a desk with a sloped screen. Consoles side by side that face the same way share one wide display, drawn by
 * the leftmost of them (client/bridge/ConsoleRenderer). The collision shape stays the full block it always was: hulls
 * that use a console as part of a wall stay airtight.
 */
public final class Bridge extends Block implements EntityBlock {
    /** The side the screen faces: toward the player who placed it. Consoles from before 2.8.10 load facing north. */
    public static final DirectionProperty FACING=BlockStateProperties.f_61374_;
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,BonsSpaceProgram.MOD_ID);
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<Bridge> BLOCK=BLOCKS.register("bridge_console",Bridge::new);
    public static final RegistryObject<Item> ITEM=ITEMS.register("bridge_console",()->new BlockItem(BLOCK.get(),new Item.Properties()));
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES,BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<BlockEntityType<ConsoleBlockEntity>> ENTITY=ENTITIES.register("bridge_console",
        ()->BlockEntityType.Builder.m_155273_(ConsoleBlockEntity::new,BLOCK.get()).m_58966_(null));
    private static final VoxelShape[] SHAPES=shapes();
    public static void register(IEventBus mod){
        BLOCKS.register(mod);
        ITEMS.register(mod);
        ENTITIES.register(mod);
        StarMapTable.register(mod);
        MinecraftForge.EVENT_BUS.addListener(Bridge::chunkLoaded);
        if(ModList.get().isLoaded("create"))BridgeSource.register(mod);
    }
    private Bridge(){
        super(BlockBehaviour.Properties.m_284310_().m_60913_(3.5F,6F).m_60918_(SoundType.f_56743_).m_60955_());
        m_49959_(f_49792_.m_61090_().m_61124_(FACING,Direction.NORTH));
    }
    /** The desk, the back and one step under the slope, for each facing (by 2D data value). */
    private static VoxelShape[] shapes(){
        var all=new VoxelShape[4];
        for(var d:Direction.Plane.HORIZONTAL){
            all[d.m_122416_()]=Shapes.m_83124_(boxFacing(d,0,1,8),boxFacing(d,8,5,12),boxFacing(d,12,9,16));
        }
        return all;
    }
    /** From height y0 to y1, across the whole width, from {@code front} pixels behind the front side to the back. */
    private static VoxelShape boxFacing(Direction d,double y0,double front,double y1){
        double x0=d==Direction.WEST?front:0,z0=d==Direction.NORTH?front:0,x1=d==Direction.EAST?16-front:16,z1=d==Direction.SOUTH?16-front:16;
        return Block.m_49796_(x0,y0,z0,x1,y1,z1);
    }
    @Override protected void m_7926_(StateDefinition.Builder<Block,BlockState> builder){
        builder.m_61104_(FACING);
    }
    @Override public BlockState m_5573_(BlockPlaceContext context){
        return m_49966_().m_61124_(FACING,context.m_8125_().m_122424_());
    }
    @Override public BlockState m_6843_(BlockState state,Rotation rotation){
        return state.m_61124_(FACING,rotation.m_55954_(state.m_61143_(FACING)));
    }
    @Override public BlockState m_6943_(BlockState state,Mirror mirror){
        return m_6843_(state,mirror.m_54846_(state.m_61143_(FACING)));
    }
    @Override public VoxelShape m_5940_(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){
        return SHAPES[state.m_61143_(FACING).m_122416_()];
    }
    @Override public VoxelShape m_5939_(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){
        return Shapes.m_83144_();
    }
    @Override public BlockEntity m_142194_(BlockPos pos,BlockState state){
        return new ConsoleBlockEntity(pos,state);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level,BlockState state,BlockEntityType<T> type){
        if(level.f_46443_ || type!=ENTITY.get())return null;
        return (l,p,s,e)->((ConsoleBlockEntity)e).serverTick((ServerLevel)l);
    }
    /**
     * A console placed before 2.8.10 has no block entity in its chunk, and the client only draws those the server names:
     * give it one when its chunk loads. Reads this chunk only (a palette look per section unless one holds a console).
     */
    private static void chunkLoaded(ChunkEvent.Load event){
        if(!(event.getLevel() instanceof ServerLevel) || !(event.getChunk() instanceof LevelChunk chunk))return;
        var console=BLOCK.get();
        var sections=chunk.m_7103_();
        for(int i=0;i<sections.length;i++){
            var section=sections[i];
            if(section.m_188008_() || !section.m_63002_(s->s.m_60713_(console)))continue;
            int bottom=chunk.m_151568_(i)<<4;
            for(int c=0;c<4096;c++){
                int x=c&15,z=c>>4&15,y=c>>8;
                if(!section.m_62982_(x,y,z).m_60713_(console))continue;
                var pos=new BlockPos(chunk.m_7697_().m_45604_()+x,bottom+y,chunk.m_7697_().m_45605_()+z);
                if(chunk.m_5685_(pos,LevelChunk.EntityCreationType.CHECK)==null
                    && chunk.m_5685_(pos,LevelChunk.EntityCreationType.IMMEDIATE) instanceof ConsoleBlockEntity made)made.placedBefore();
            }
        }
    }
    private static MutableComponent msg(String key,Object... values){
        return Component.m_237110_("bsp8.bridge."+key,values);
    }
    @Override public InteractionResult m_6227_(BlockState state,Level level,BlockPos pos,Player user,InteractionHand hand,BlockHitResult hit){
        // 2.8.10: sneaking with an empty hand turns the clicked side into the front (the top: a quarter turn)
        if(user.m_36341_() && user.m_21120_(hand).m_41619_()){
            var side=hit.m_82434_();
            var now=state.m_61143_(FACING);
            var front=side.m_122434_().m_122479_()?side:now.m_122427_();
            if(!level.f_46443_ && front!=now)level.m_7731_(pos,state.m_61124_(FACING,front),3);
            return InteractionResult.m_19078_(level.f_46443_);
        }
        if(level instanceof ServerLevel server && user instanceof ServerPlayer p){
            for(var line:read(server,pos))p.m_5661_(line,false);
            p.m_5661_(msg(SuitCheck.protectedInVacuum(p)?"suit":"exposed"),false);
        }
        return InteractionResult.m_19078_(level.m_5776_());
    }
    /**
     * 2.8.10 (B8): what the wide display cannot work out on the client: does the group fit through the next crossing, and
     * who aboard could breathe. Empty when the console is not on a ship or there is no crossing.
     */
    public static CompoundTag instruments(ServerLevel from,BlockPos pos){
        return withReactor(crossing(from,pos),from,pos);
    }
    /** 2.15.0 (ND2): the reactors aboard, written over what {@code out} says of them. */
    public static CompoundTag withReactor(CompoundTag out,ServerLevel from,BlockPos pos){
        var reactor=reactor(from,pos);
        if(reactor==null)out.m_128473_("reactor");
        else out.m_128365_("reactor",reactor.tag());
        return out;
    }
    private static bons.spaceprogram.ships.reactor.ReactorReading reactor(ServerLevel from,BlockPos pos){
        var forces=bons.spaceprogram.ships.ship.ShipForces.at(from,pos);
        return forces==null?null:forces.reactors.reading(from.m_46467_());
    }
    private static CompoundTag crossing(ServerLevel from,BlockPos pos){
        var out=new CompoundTag();
        LoadedServerShip ship=VSGameUtilsKt.getLoadedShipManagingPos(from,pos);
        if(ship==null || !SpaceWorlds.cosmosLoaded() || ShipsConfig.on(ShipsConfig.DISABLE_TELEPORT))return out;
        var info=SpaceWorlds.of(from);
        boolean up=info.upper()!=null;
        var centre=ship.getWorldAABB().center(new Vector3d());
        var near=up?null:info.nearest(centre.x,centre.y,centre.z,ShipsConfig.on(ShipsConfig.SPHERE_PLANETS));
        if(!up && near==null)return out;
        var target=up?info.upper():near.planet().dimension();
        var to=from.m_7654_().m_129880_(target);
        if(to==null || up && SpaceWorlds.of(to).planet(from.m_46472_())==null)return out;
        var hulls=new ShipTeleporter(from,to,!up).groupOf(ship);
        var crew=new java.util.LinkedHashSet<ServerPlayer>();
        for(var hull:hulls)crew.addAll(ShipTravel.playersAboard(hull,from));
        int safe=0;
        for(var p:crew)if(Air.it().around(p) || SuitCheck.protectedInVacuum(p))safe++;
        out.m_128379_("fits",ShipFit.misfit(hulls,to)==null);
        out.m_128405_("hulls",hulls.size());
        out.m_128405_("crew",crew.size());
        out.m_128405_("safe",safe);
        return out;
    }
    public static List<MutableComponent> read(ServerLevel from,BlockPos pos){
        var reactor=reactor(from,pos);
        var lines=flight(from,pos);
        if(reactor==null)return lines;
        var all=new java.util.ArrayList<MutableComponent>(lines);
        all.add(msg("reactor",bons.spaceprogram.ships.reactor.SteamRegulatorBlockEntity.line(reactor)));
        return all;
    }
    private static List<MutableComponent> flight(ServerLevel from,BlockPos pos){
        // 2.8.7.5: the loaded ship itself. getShipManagingPos answers from the list of all ships, whose entries are never
        // LoadedServerShip, so every console said "Fit the console to a loaded ship." (the Create display source too)
        LoadedServerShip ship=VSGameUtilsKt.getLoadedShipManagingPos(from,pos);
        if(ship==null)return List.of(msg("mount"));
        if(!SpaceWorlds.cosmosLoaded()||ShipsConfig.on(ShipsConfig.DISABLE_TELEPORT))return List.of(msg("disabled"));
        var info=SpaceWorlds.of(from);
        boolean up=info.upper()!=null;
        var centre=ship.getWorldAABB().center(new Vector3d());
        var near=up?null:info.nearest(centre.x,centre.y,centre.z,ShipsConfig.on(ShipsConfig.SPHERE_PLANETS));
        if(!up && near==null)return List.of(msg("unknown"));
        var target=up?info.upper():near.planet().dimension();
        var to=from.m_7654_().m_129880_(target);
        if(to==null || up && SpaceWorlds.of(to).planet(from.m_46472_())==null)return List.of(msg("unknown"));
        var hulls=new ShipTeleporter(from,to,!up).groupOf(ship);
        var fit=ShipFit.misfit(hulls,to);
        var space=fit==null?msg(hulls.size()==1?"fits_one":"fits",hulls.size(),to.m_141937_(),to.m_151558_()-1):
            msg("blocked",fit.bottom(),fit.top(),fit.lo(),fit.hi());
        var crew=new java.util.LinkedHashSet<ServerPlayer>();
        for(var hull:hulls)crew.addAll(ShipTravel.playersAboard(hull,from));
        int air=0,suits=0,safe=0;
        for(var p:crew){
            boolean oxygen=Air.it().around(p), protection=SuitCheck.protectedInVacuum(p);
            if(oxygen)air++;
            if(protection)suits++;
            if(oxygen||protection)safe++;
        }
        var breathing=crew.isEmpty()?msg("empty"):msg("crew",safe,crew.size(),air,suits);
        var mode=ShipsConfig.get(ShipsConfig.LANDING_MODE);
        var record=LandingRecord.peek(ship);
        var last=record==null?null:record.launchPosition(target);
        MutableComponent point;
        if(mode.openMenu && (!mode.useHistory||!crew.isEmpty()))point=msg("menu");
        else if(up)point=msg("launch",((int)Math.floor(ship.getTransform().getPositionInWorld().x()))>>4,
            ((int)Math.floor(ship.getTransform().getPositionInWorld().z()))>>4);
        else if(last==null)point=msg("first",ShipsConfig.get(ShipsConfig.FIRST_LANDING_RANGE));
        else point=msg("history",last.f_45578_,last.f_45579_,ShipsConfig.get(ShipsConfig.LANDING_ACCURACY));
        return List.of(msg(up?"up":"down",bons.spaceprogram.logistics.StarSystems.planetName(target),
            up?Math.round(info.atmosphereY()-ShipTravel.EXIT_MARGIN):Math.round(near.distance())),space,breathing,point);
    }
}
