package bons.spaceprogram.havens;

import bons.spaceprogram.worlds.SiteParts;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

/**
 * Pending whole-template placements, persisted per dimension and drained on its server thread.
 *
 * <p>2.6.7 (space sweep 5 review): its lines go to the mod's log (System.out reached the logs only during mod loading, so
 * no queued, rejected or placed station was ever logged, W8), and a station is not built while a player stands in its
 * box (it was written around and through them, W4): the entry waits until they have left it.
 *
 * <p>2.6.8 (space sweep 5 review W2, W5, W6): a station is built only where its haven start is (a queued entry whose
 * haven is gone, e.g. switched off in Structurify since, becomes "orphan"); a site queued again (only a regenerated area
 * generates the haven's chunks a second time) replaces its finished entry; the queue is written to disk at every change,
 * so a crash can neither lose a queued station nor build a placed one again; nothing is queued from a world-generation
 * thread once the server is stopping (MinecraftServer.execute then runs the task on that thread, beside the final save).
 *
 * <p>2.6.12 (space sweep 6, SiteParts):
 * <ul>
 * <li>L3-02: a placed station queued again (one chunk of its box generated again: a trimmed or deleted chunk) gets only
 * that chunk's part placed again ("repair", the chunks in "repair"), and only where that part is missing. 2.6.8 placed
 * the whole station again: every container in the surviving chunks was reset to the template (what was stored in it
 * gone), the distributor reset, the rover and the armour stand spawned a second time.</li>
 * <li>L3-03: stations are placed with the template's own block shapes (knownShape, as world generation places jigsaw
 * pieces): the shape pass read one block outside the checked chunks, at a chunk edge loading or generating the next
 * chunk on the server thread.</li>
 * <li>L3-05: "placed" was on disk at once while the station's chunks reach the disk minutes later (smoothchunk): a hard
 * crash in between left the record and no station. A placement is "unconfirmed" until a clean stop (every chunk written);
 * an unconfirmed station read at the next start is "verify": once its chunks are loaded, the parts that are missing are
 * placed again, the rest is left alone. The queue file alone is written at a change (2.6.8 wrote every dirty file of the
 * dimension, Ad Astra's planet data included, on the server thread).</li>
 * </ul>
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid="bons_space_program",bus=net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.FORGE)
public final class DeferredHavens extends SavedData {
    private static final org.apache.logging.log4j.Logger LOG=bons.spaceprogram.BonsSpaceProgram.LOG;
    static final String FILE="bons_haven_pending";
    /** 2.6.12 (L3-05): the queues of levels where stations were placed in this run (their marks end at a clean stop). */
    private static final Map<ResourceKey<Level>,DeferredHavens> PLACED=new HashMap<>();
    private final LinkedHashMap<String,CompoundTag> entries=new LinkedHashMap<>();
    private int cursor;
    public static DeferredHavens get(ServerLevel level){
        return level.m_8895_().m_164861_(DeferredHavens::load,DeferredHavens::new,FILE);
    }
    private static DeferredHavens load(CompoundTag tag){
        var data=new DeferredHavens();
        for(String key:tag.m_128431_()){
            var entry=tag.m_128469_(key);
            // 2.6.12 (L3-05): placed in a run that ended without a clean stop: its chunks may never have reached the disk
            if(entry.m_128471_("unconfirmed")&&entry.m_128461_("status").equals("placed"))entry.m_128359_("status","verify");
            // a placement cut off half way never reached the disk (no chunk is written during it): placed again (drain's
            // presence guard keeps a station that is there after all)
            if(entry.m_128461_("status").equals("placing"))entry.m_128359_("status","pending");
            data.entries.put(key,entry);
        }
        return data;
    }
    @Override public CompoundTag m_7176_(CompoundTag tag){
        entries.forEach(tag::m_128365_);return tag;
    }
    public static String key(ResourceLocation id,BlockPos origin,Rotation rotation){
        return id+"@"+origin.m_123341_()+","+origin.m_123342_()+","+origin.m_123343_()+"/"+rotation.name();
    }
    private static volatile boolean stopping;
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void stopping(net.minecraftforge.event.server.ServerStoppingEvent event){stopping=true;}
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void starting(net.minecraftforge.event.server.ServerAboutToStartEvent event){stopping=false;PLACED.clear();}
    /** 2.6.12 (L3-07): hooks MixinExtras wove after postApply are counted (and a missing one warned about) now. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void started(net.minecraftforge.event.server.ServerStartedEvent event){bons.spaceprogram.havens.mixin.Plugin.verifyLate();}
    /**
     * 2.6.12 (L3-05): a clean stop has written every chunk, so what was placed in this run is on disk: its mark ends. An
     * entry still "verify" (not looked at in this run) keeps its mark.
     */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent event){
        for(var e:PLACED.entrySet()){
            boolean changed=false;
            for(var tag:e.getValue().entries.values()){
                if(tag.m_128471_("unconfirmed")&&tag.m_128461_("status").equals("placed")){tag.m_128473_("unconfirmed");changed=true;}
            }
            ServerLevel level=event.getServer().m_129880_(e.getKey());
            if(changed&&level!=null)saveNow(level,e.getValue());
        }
        PLACED.clear();
    }
    public static void enqueue(ServerLevel level,ResourceLocation id,BlockPos origin,Rotation rotation,BoundingBox clip){
        // Natural worldgen may call from a generation worker: all SavedData mutation
        // is marshalled to the server thread. Never capture WorldGenRegion here.
        // 2.6.8 (W6): once the server stops, execute() runs the task right here on the worker, beside the final save
        if(stopping&&!level.m_7654_().m_18695_())return;
        // 2.6.12 (L3-02): the chunk whose generation queued the station (the clip of a jigsaw piece's pass is one chunk)
        final long chunk=clip==null?Long.MIN_VALUE:ChunkPos.m_45589_(clip.m_162395_()>>4,clip.m_162398_()>>4);
        level.m_7654_().execute(()->{
            var data=get(level);String key=key(id,origin,rotation);
            var old=data.entries.get(key);
            if(old!=null&&(old.m_128461_("status").equals("pending")||old.m_128461_("status").equals("placing")))return;
            if(old!=null&&old.m_128461_("status").equals("verify"))return; // its missing parts are placed when it is verified
            // 2.6.12 (L3-02): a placed station queued again = one chunk of its box was generated again: only that chunk's part
            // is placed again, in drain(); the rest of the station and what is stored in it stay as they are
            if(old!=null&&(old.m_128461_("status").equals("placed")||old.m_128461_("status").equals("repair"))){
                if(chunk==Long.MIN_VALUE)return;
                long[] have=old.m_128467_("repair");
                for(long c:have)if(c==chunk)return;
                long[] next=Arrays.copyOf(have,have.length+1);next[have.length]=chunk;
                old.m_128388_("repair",next);old.m_128359_("status","repair");
                data.m_77762_();saveNow(level,data);
                LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED repair queued {} (chunk {} {} generated again)",key,ChunkPos.m_45592_(chunk),ChunkPos.m_45602_(chunk));
                return;
            }
            // 2.6.8 (W2): a finished entry queued again = the area was regenerated (a station is placed only once every chunk
            // of its box is complete, so the first generation never queues it again); 2.6.12: only a station that was never
            // placed (rejected, orphan, failed) is queued whole again
            // 2.6.17 (bug sweep C2): ... and only once EVERY chunk of its box has been generated again. 2.6.12 queued it whole
            // when ONE chunk of the box came back (a trimmed or deleted corner chunk): the whole station, air cells included,
            // was then placed over whatever players had built on the site in the other chunks.
            if(old!=null){
                if(chunk==Long.MIN_VALUE)return;
                long[] regen=old.m_128467_("regen");
                boolean seen=false;for(long c:regen)if(c==chunk){seen=true;break;}
                if(!seen){regen=Arrays.copyOf(regen,regen.length+1);regen[regen.length-1]=chunk;old.m_128388_("regen",regen);}
                Set<Long> box=boxChunks(level,id,origin,rotation);
                Set<Long> have=new HashSet<>();for(long c:regen)have.add(c);
                if(box==null||!have.containsAll(box)){
                    data.m_77762_();saveNow(level,data);
                    if(!seen)LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED kept {} {} (chunk {} {} generated again: {} of {} box chunks; queued whole again only when all are)",
                            old.m_128461_("status"),key,ChunkPos.m_45592_(chunk),ChunkPos.m_45602_(chunk),have.size(),box==null?"?":box.size());
                    return;
                }
            }
            var tag=new CompoundTag();tag.m_128359_("template",id.toString());
            tag.m_128405_("x",origin.m_123341_());tag.m_128405_("y",origin.m_123342_());tag.m_128405_("z",origin.m_123343_());
            tag.m_128359_("rotation",rotation.name());tag.m_128359_("status","pending");
            data.entries.put(key,tag);data.m_77762_();saveNow(level,data);
            LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED {} {}",old==null?"queued":"queued again (regenerated, was "+old.m_128461_("status")+")",key);
        });
    }
    /** 2.6.8 (W5): the queue on disk at once; 2.6.12 (L3-05): this file only, not every dirty file of the dimension. */
    private static void saveNow(ServerLevel level,DeferredHavens data){SiteParts.saveNow(level,data,FILE);}
    /** 2.6.17 (C2): the box a station's template takes at that origin and rotation, or null when the template is unknown. */
    private static BoundingBox box(ServerLevel level,ResourceLocation id,BlockPos origin,Rotation rotation){
        try{
            var template=level.m_215082_().m_230359_(id);
            return template.m_74598_(origin,rotation,BlockPos.f_121853_,Mirror.NONE);
        }catch(RuntimeException e){return null;}
    }
    /** 2.6.17 (C2): the chunks of that box (ChunkPos longs), or null. */
    private static Set<Long> boxChunks(ServerLevel level,ResourceLocation id,BlockPos origin,Rotation rotation){
        BoundingBox b=box(level,id,origin,rotation);
        if(b==null)return null;
        Set<Long> out=new HashSet<>();
        for(int cx=b.m_162395_()>>4;cx<=b.m_162399_()>>4;cx++)for(int cz=b.m_162398_()>>4;cz<=b.m_162401_()>>4;cz++)out.add(ChunkPos.m_45589_(cx,cz));
        return out;
    }
    /** 2.6.17 (C2): the box of a queued entry, worked out once per entry. */
    private final transient Map<String,BoundingBox> boxes=new HashMap<>();
    private BoundingBox entryBox(ServerLevel level,String key,CompoundTag tag){
        return boxes.computeIfAbsent(key,k->box(level,new ResourceLocation(tag.m_128461_("template")),
                new BlockPos(tag.m_128451_("x"),tag.m_128451_("y"),tag.m_128451_("z")),Rotation.valueOf(tag.m_128461_("rotation"))));
    }
    /**
     * 2.6.17 (bug sweep C2): a player placing or breaking a block inside the box of a station that is not placed yet. A
     * pending station there is marked "built" (drain then blocks it instead of placing the whole template, air included,
     * over the player's work: 2.6.7-2.6.16 only waited until the player had stepped out of the box); a never-placed one
     * forgets the chunks it had seen generated again (the site now holds player work, so it is not queued whole later).
     */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void placed(net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent event){
        if(event.getEntity() instanceof net.minecraft.world.entity.player.Player&&event.getLevel() instanceof ServerLevel level)playerEdit(level,event.getPos());
    }
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void broken(net.minecraftforge.event.level.BlockEvent.BreakEvent event){
        if(event.getPlayer()!=null&&event.getLevel() instanceof ServerLevel level)playerEdit(level,event.getPos());
    }
    private static void playerEdit(ServerLevel level,BlockPos pos){
        var data=get(level);
        if(data.entries.isEmpty())return;
        for(var e:data.entries.entrySet()){
            var tag=e.getValue();String status=tag.m_128461_("status");
            boolean pending=status.equals("pending");
            boolean neverPlaced=status.equals("rejected")||status.equals("orphan")||status.equals("failed")||status.equals("blocked");
            if(!pending&&!neverPlaced)continue;
            if(pending&&tag.m_128471_("built"))continue;
            if(neverPlaced&&!tag.m_128441_("regen"))continue;
            BoundingBox b=data.entryBox(level,e.getKey(),tag);
            if(b==null||!b.m_71051_(pos))continue;
            if(pending){
                tag.m_128379_("built",true);
                LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED {} has a player's work in its box at {}: it will not be placed over it",e.getKey(),pos);
            }else{
                tag.m_128473_("regen");
            }
            data.m_77762_();saveNow(level,data);
        }
    }
    /** 2.6.17 (C2): game ticks players have spent near a chunk beyond which a not-yet-placed station never goes there (20 min). */
    private static final long SETTLED_TICKS=24000L;
    /** 2.6.17 (C2): a chunk of the box has seen players for SETTLED_TICKS (a base, a long stay): the station stays off it. */
    private static boolean settled(ServerLevel level,BoundingBox b){
        for(int cx=b.m_162395_()>>4;cx<=b.m_162399_()>>4;cx++)for(int cz=b.m_162398_()>>4;cz<=b.m_162401_()>>4;cz++){
            var c=level.m_7726_().m_7131_(cx,cz);
            if(c!=null&&c.m_6319_()>SETTLED_TICKS)return true;
        }
        return false;
    }
    /** 2.6.17 (C3): every chunk of the box has its entities loaded (their files can be written whole). */
    private static boolean entitiesLoaded(ServerLevel level,BoundingBox b){
        for(int cx=b.m_162395_()>>4;cx<=b.m_162399_()>>4;cx++)for(int cz=b.m_162398_()>>4;cz<=b.m_162401_()>>4;cz++)
            if(!level.m_143319_(ChunkPos.m_45589_(cx,cz)))return false;
        return true;
    }
    /**
     * 2.6.17 (bug sweep C3): the placed blocks and entities written to disk at once, through the calls CargoCommit uses
     * (2.6.12 LG1). 2.6.12 marked a placement "unconfirmed" and guessed after a hard crash ("verify"): smoothchunk writes a
     * changed chunk's blocks about 300 s late while the autosave writes its entities on time, so verify put back the parts
     * whose blocks were missing together with the rover and the armour stand that HAD been saved (two of each), and put back
     * a part a player had taken apart while the player kept what they took. True = on disk now (no verify needed).
     */
    private static boolean writeNow(ServerLevel level,List<BoundingBox> parts){
        if(!(level.m_7726_().f_8325_ instanceof bons.spaceprogram.logistics.mixin.ChunkSaveInvoker saver))return false;
        var manager=level instanceof bons.spaceprogram.logistics.mixin.ServerLevelEntitiesAccessor a?a.bsp_logistics$entityManager():null;
        if(!(manager instanceof bons.spaceprogram.logistics.mixin.EntitySectionsInvoker store))return false;
        Set<Long> done=new HashSet<>();
        for(var b:parts)for(int cx=b.m_162395_()>>4;cx<=b.m_162399_()>>4;cx++)for(int cz=b.m_162398_()>>4;cz<=b.m_162401_()>>4;cz++){
            long c=ChunkPos.m_45589_(cx,cz);
            if(!done.add(c))continue;
            var chunk=level.m_7726_().m_7131_(cx,cz);
            if(chunk==null||!level.m_143319_(c))return false;
            saver.bsp_logistics$save(chunk);
            store.bsp_logistics$store(c,e->{});
        }
        return true;
    }
    /** 2.6.8 (W2): the haven start this entry belongs to is in the world (a piece with exactly this box). */
    private static boolean haveStart(ServerLevel level,String planet,BlockPos origin,net.minecraft.world.level.levelgen.structure.BoundingBox box){
        var key=net.minecraft.resources.ResourceKey.m_135785_(net.minecraft.core.registries.Registries.f_256944_,new ResourceLocation("bons_space_program",planet+"_outpost"));
        var holder=level.m_9598_().m_175515_(net.minecraft.core.registries.Registries.f_256944_).m_203636_(key);
        if(holder.isEmpty())return false;
        var start=level.m_215010_().m_220524_(origin,holder.get().m_203334_());
        if(start==null||!start.m_73603_())return false;
        for(var piece:start.m_73602_())if(piece.m_73547_().equals(box))return true;
        return false;
    }
    public String status(String key){var tag=entries.get(key);return tag==null?"absent":tag.m_128461_("status");}
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event){
        if(event.phase==TickEvent.Phase.END&&event.level instanceof ServerLevel level&&level.m_46467_()%20==0)get(level).drain(level);
    }
    /** 2.6.12 (L3-02 / L3-05): a player inside one of these parts (or next to it): the placement waits (W4). */
    private static boolean occupied(ServerLevel level,List<BoundingBox> parts){
        for(var part:parts)
            if(!level.m_45976_(net.minecraft.world.entity.player.Player.class,net.minecraft.world.phys.AABB.m_82321_(part).m_82400_(1.0)).isEmpty())return true;
        return false;
    }
    public void drain(ServerLevel level){
        if(entries.isEmpty())return;
        var keys=new ArrayList<>(entries.keySet());
        // Bounded round-robin avoids an unloaded first entry starving later sites.
        for(int count=0;count<Math.min(16,keys.size());count++){
            String key=keys.get(Math.floorMod(cursor++,keys.size()));var tag=entries.get(key);
            String status=tag.m_128461_("status");
            boolean repair=status.equals("repair"),verify=status.equals("verify");
            if(!status.equals("pending")&&!repair&&!verify)continue;
            var origin=new BlockPos(tag.m_128451_("x"),tag.m_128451_("y"),tag.m_128451_("z"));
            var rotation=Rotation.valueOf(tag.m_128461_("rotation"));
            var id=new ResourceLocation(tag.m_128461_("template"));
            var template=level.m_215082_().m_230359_(id);
            var box=template.m_74598_(origin,rotation,BlockPos.f_121853_,Mirror.NONE);
            if(!SiteParts.loaded(level,box))continue; // getChunkNow never requests a load or a ticket.
            // 2.6.17 (C3): and their entities (a placement is written to disk with them at once, see writeNow)
            if(!entitiesLoaded(level,box))continue;
            if(repair||verify){mend(level,key,tag,template,origin,rotation,box,verify);continue;}
            String planet=id.m_135815_().split("/")[0];boolean supported=true;
            if(!haveStart(level,planet,origin,box)){tag.m_128359_("status","orphan");m_77762_();saveNow(level,this);LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED orphan {} (no haven start there)",key);continue;}
            for(var cell:HavenFootprints.LAYOUT.getAsJsonObject(planet).getAsJsonArray("footprint")){
                var a=cell.getAsJsonArray();var under=StructureTemplate.m_74593_(new BlockPos(a.get(0).getAsInt(),-1,a.get(1).getAsInt()),Mirror.NONE,rotation,BlockPos.f_121853_).m_121955_(origin);
                if(!level.m_8055_(under).m_60783_(level,under,Direction.UP)){supported=false;break;}
            }
            if(!supported){tag.m_128359_("status","rejected");m_77762_();saveNow(level,this);LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED rejected {}",key);continue;}
            if(!level.m_45976_(net.minecraft.world.entity.player.Player.class,net.minecraft.world.phys.AABB.m_82321_(box).m_82400_(1.0)).isEmpty())continue; // 2.6.7 (W4)
            // 2.6.12 (L3-02 guard): a station that is in the world already is never placed over (what is stored in it stays)
            if(SiteParts.share(level,template,origin,rotation,null)>=0.5){
                tag.m_128359_("status","placed");tag.m_128379_("unconfirmed",true);PLACED.put(level.m_46472_(),this);m_77762_();saveNow(level,this);
                LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED placed {} (it is in the world already: nothing placed over it)",key);
                continue;
            }
            // 2.6.17 (bug sweep C2): never over players' work: a player built in the box while the station waited (marked by
            // playerEdit), or players have spent SETTLED_TICKS in one of its chunks (a base there before this check existed)
            boolean built=tag.m_128471_("built");
            if(built||settled(level,box)){
                tag.m_128359_("status","blocked");tag.m_128473_("built");m_77762_();saveNow(level,this);
                LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED blocked {} ({}): not placed over it",key,
                        built?"a player built inside its box":"players have spent over 20 minutes in its chunks");
                continue;
            }
            // One synchronous full-template call after all chunks/supports are ready.
            // Keep completed/rejected tombstones so later chunk passes cannot repeat.
            tag.m_128359_("status","placing");m_77762_();
            boolean placed=SiteParts.place(level,template,origin,rotation,null); // 2.6.12 (L3-03): the template's own shapes
            tag.m_128359_("status",placed?"placed":"failed");
            // 2.6.17 (C3): its chunks and entities written at once; only when that cannot be done, "unconfirmed" as in 2.6.12
            boolean durable=placed&&writeNow(level,List.of(box));
            if(placed&&!durable){tag.m_128379_("unconfirmed",true);PLACED.put(level.m_46472_(),this);}
            m_77762_();saveNow(level,this);
            LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED {} {}{}",tag.m_128461_("status"),key,durable?" (written to disk at once)":"");
        }
    }
    /**
     * 2.6.12 (L3-02, L3-05): a placed station whose chunks were generated again ("repair") or that a hard crash may have
     * kept off the disk ("verify"): the parts that are missing (SiteParts: a chunk column of its box holding under a tenth
     * of the template's blocks there) are placed again, each inside its own chunk only; every other part, and what is
     * stored in it, is left as it is. No footing or start test: the station stands there already.
     */
    private void mend(ServerLevel level,String key,CompoundTag tag,StructureTemplate template,BlockPos origin,Rotation rotation,BoundingBox box,boolean verify){
        List<BoundingBox> parts=new ArrayList<>();
        if(verify)parts.addAll(SiteParts.missing(level,template,origin,rotation));
        else for(long c:tag.m_128467_("repair")){
            int cx=ChunkPos.m_45592_(c),cz=ChunkPos.m_45602_(c);
            if(cx<box.m_162395_()>>4||cx>box.m_162399_()>>4||cz<box.m_162398_()>>4||cz>box.m_162401_()>>4)continue;
            var part=SiteParts.part(box,cx,cz);
            if(SiteParts.share(level,template,origin,rotation,part)<SiteParts.MISSING_SHARE)parts.add(part);
        }
        if(occupied(level,parts))return; // 2.6.7 (W4): waits until the player has left those parts
        int placed=0;
        // 2.6.17 (C3): a verify puts back blocks only (the entities of a part whose blocks missed the disk usually had not)
        for(var part:parts)if(SiteParts.place(level,template,origin,rotation,part,!verify))placed++;
        tag.m_128473_("repair");tag.m_128359_("status","placed");
        if(placed>0){
            if(writeNow(level,parts))tag.m_128473_("unconfirmed"); // 2.6.17 (C3): on disk now
            else{tag.m_128379_("unconfirmed",true);PLACED.put(level.m_46472_(),this);}
        }
        else if(verify)tag.m_128473_("unconfirmed"); // read from disk whole: it is on disk
        m_77762_();saveNow(level,this);
        LOG.info("Bons Space Program [havens]: BSP_HAVEN_DEFERRED {} {} ({} of {} chunk parts placed again{})",verify?"verified":"repaired",key,placed,
                SiteParts.parts(box).size(),verify?", the rest was on disk":", the rest left as it was");
    }
}
