package bons.spaceprogram.ships.space;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.lifesupport.SuitCheck;
import bons.spaceprogram.ships.ShipsConfig;
import earth.terrarium.adastra.api.systems.OxygenApi;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import java.util.List;

/** A read-only instrument. Never run the teleporter, open a landing chooser, or reserve a chunk. */
public final class Bridge extends Block {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,BonsSpaceProgram.MOD_ID);
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<Bridge> BLOCK=BLOCKS.register("bridge_console",Bridge::new);
    public static final RegistryObject<Item> ITEM=ITEMS.register("bridge_console",()->new BlockItem(BLOCK.get(),new Item.Properties()));
    public static void register(IEventBus mod){
        BLOCKS.register(mod);
        ITEMS.register(mod);
        if(ModList.get().isLoaded("create"))BridgeSource.register(mod);
    }
    private Bridge(){
        super(BlockBehaviour.Properties.m_284310_().m_60913_(3.5F,6F).m_60918_(SoundType.f_56743_));
    }
    private static MutableComponent msg(String key,Object... values){
        return Component.m_237110_("bsp8.bridge."+key,values);
    }
    @Override public InteractionResult m_6227_(BlockState state,Level level,BlockPos pos,Player user,InteractionHand hand,BlockHitResult hit){
        if(level instanceof ServerLevel server && user instanceof ServerPlayer p){
            for(var line:read(server,pos))p.m_5661_(line,false);
            p.m_5661_(msg(SuitCheck.protectedInVacuum(p)?"suit":"exposed"),false);
        }
        return InteractionResult.m_19078_(level.m_5776_());
    }
    public static List<MutableComponent> read(ServerLevel from,BlockPos pos){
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
        var space=fit==null?msg("fits",hulls.size(),to.m_141937_(),to.m_151558_()-1):
            msg("blocked",fit.bottom(),fit.top(),fit.lo(),fit.hi());
        var crew=new java.util.LinkedHashSet<ServerPlayer>();
        for(var hull:hulls)crew.addAll(ShipTravel.playersAboard(hull,from));
        int air=0,suits=0,safe=0;
        for(var p:crew){
            boolean oxygen=OxygenApi.API.hasOxygen(p), protection=SuitCheck.protectedInVacuum(p);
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
