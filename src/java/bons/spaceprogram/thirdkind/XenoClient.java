package bons.spaceprogram.thirdkind;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animation.*;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import software.bernie.geckolib.animatable.GeoEntity;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;
/** 2.5.0: the lab experiments' renderer and the serum colours are BiomancyClient's (Biomancy is optional); the creative
 *  tab is Bons Space Program's (XenoMod.tabItems); 2.6.10: the Bellback and Veilwing renderers always (our own mounts). */
@Mod.EventBusSubscriber(modid=XenoMod.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class XenoClient {
    @SubscribeEvent public static void reload(net.minecraftforge.client.event.RegisterClientReloadListenersEvent e){e.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)manager->{AnatomyPhysics.reload();CreatureRenderer.AnatomyModel.forget();LegacyAnimator.forget();});}
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){
        Menagerie.TYPES.values().forEach(type->e.registerEntityRenderer(type.get(),CreatureRenderer::new));
        e.registerEntityRenderer(Menagerie.DART.get(),net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        e.registerEntityRenderer(XenoMod.THORNBACK.get(),c->new LegacyRenderer<Thornback>(c,"thornback"));
        e.registerEntityRenderer(MountContent.BELLBACK.get(),c->new LegacyRenderer<>(c,"bellback"));
        e.registerEntityRenderer(MountContent.VEILWING.get(),c->new LegacyRenderer<>(c,"veilwing"));
    }

    /** 2.6.0 legacy specimens (Thornback, Bellback, Veilwing): clips from the rig's state table over the base mob's own
     *  states, plus the growth-vat display, death, speed-matched gaits and personality idles. Client presentation only. */
    public static final class LegacyAnimator {
        private static final Map<String,RawAnimation> RAW=new HashMap<>();
        private static final Map<String,Boolean> CLIPS=new HashMap<>();
        private static final Map<Class<?>,Map<String,java.lang.reflect.Method>> GETTERS=new HashMap<>();
        private static final Map<Class<?>,Map<String,java.util.function.ToDoubleFunction<Object>>> NUMBERS=new HashMap<>();
        private static final Map<Class<?>,Map<String,Optional<Object>>> ANIMATIONS=new HashMap<>();
        private static final Map<String,java.util.function.Predicate<LivingEntity>> EXPRESSIONS=new HashMap<>();
        private static final Map<LivingEntity,int[]> PHRASES=new WeakHashMap<>();
        private static final Map<LivingEntity,int[]> TRACK=new WeakHashMap<>();
        private static final Map<LivingEntity,String[]> CURRENT=new WeakHashMap<>();
        private static final Map<LivingEntity,String[]> AUX=new WeakHashMap<>();
        private static final Set<String> WARNED=new HashSet<>();
        private static final org.slf4j.Logger LOGGER=com.mojang.logging.LogUtils.getLogger();
        private static final String[] PHRASE={"idle","idle_alert","idle_groom","idle_rest","idle_quirk"};
        private static boolean moving;private static float partial;
        static void forget(){RAW.clear();CLIPS.clear();EXPRESSIONS.clear();}
        private static RawAnimation raw(String id,String clip){return RAW.computeIfAbsent(id+"/"+clip,k->RawAnimation.begin().then("animation."+id+"."+clip,Animation.LoopType.DEFAULT));}
        /** The quirk plays once, then the specimen idles until its next phrase. */
        private static RawAnimation quirk(String id){return RAW.computeIfAbsent(id+"/idle_quirk>idle",k->RawAnimation.begin().thenPlay("animation."+id+".idle_quirk").thenLoop("animation."+id+".idle"));}
        static boolean has(String id,String clip){return CLIPS.computeIfAbsent(id+"/"+clip,k->{var baked=GeckoLibCache.getBakedAnimations().get(XenoMod.id("animations/entity/"+id+".animation.json"));return baked!=null&&baked.getAnimation("animation."+id+"."+clip)!=null;});}
        static String current(LivingEntity e){var c=CURRENT.get(e);return c==null?"idle":c[0];}
        public static <T extends LivingEntity & GeoAnimatable> PlayState animate(T e,String id,software.bernie.geckolib.core.animation.AnimationState<T> event){
            var c=event.getController();c.setAnimationSpeed(1);var tags=e.m_19880_();
            if(tags.contains("bons_vat_display")&&has(id,"incubate"))return play(e,id,event,"incubate",20);
            if(tags.contains("bons_vat_awake"))return play(e,id,event,"idle",20);
            if(e.m_21224_()&&has(id,"death"))return play(e,id,event,"death",1);
            var rig=AnatomyPhysics.rig(id);moving=event.isMoving();partial=event.getPartialTick();track(e);
            if(tags.contains("bons_photo_idle"))return play(e,id,event,"idle",5);   // photo fixtures pin the plain idle
            var row=first(e,id,rig.state_clips);
            if(row!=null){c.setAnimationSpeed(rate(e,rig,row));return play(e,id,event,row.clip,row.transition>0?row.transition:5);}
            if(moving){
                double[] walk=gaitOf(rig,"walk",null),run=gaitOf(rig,"run",null);
                String clip=has(id,"run")&&natural(run)>0&&speed(e)>Math.sqrt(natural(walk)*natural(run))?"run":"walk";
                c.setAnimationSpeed(gait(e,clip.equals("run")?run:walk));return play(e,id,event,clip,5);
            }
            String idle=phrase(e,id);
            // On guard while a monster is near or soon after being hurt.
            if(has(id,"idle_alert")&&(hostile(e)<=10||e.f_19797_-TRACK.get(e)[4]<200))idle="idle_alert";
            c.setAnimationSpeed(.9+.2*personality(e)[0]);
            if(idle.equals("idle_quirk")){event.getController().setTransitionLength(6);CURRENT.put(e,new String[]{idle});return event.setAndContinue(quirk(id));}
            return play(e,id,event,idle,6);
        }
        /** An extra controller from rig.controllers (registered as aux0, aux1 by the specimen): keys only its own bones. */
        public static <T extends LivingEntity & GeoAnimatable> PlayState aux(T e,String id,int index,software.bernie.geckolib.core.animation.AnimationState<T> event){
            var rig=AnatomyPhysics.rig(id);var tags=e.m_19880_();var last=AUX.computeIfAbsent(e,k->new String[4]);
            if(rig.controllers==null||index>=rig.controllers.length||index>=last.length||tags.contains("bons_vat_display")||tags.contains("bons_vat_awake")){last[Math.min(index,last.length-1)]=null;return PlayState.STOP;}
            var ctl=rig.controllers[index];var c=event.getController();c.setTransitionLength(ctl.transition>0?ctl.transition:5);track(e);
            var row=first(e,id,ctl.rows);String clip=row!=null?row.clip:ctl.otherwise!=null&&has(id,ctl.otherwise)?ctl.otherwise:null;
            if(clip==null){last[index]=null;return PlayState.STOP;}
            c.setAnimationSpeed(row!=null?rate(e,rig,row):1);
            if(!clip.equals(last[index]))c.forceAnimationReset();   // a one-shot clip asked for again after a pause replays
            last[index]=clip;return event.setAndContinue(raw(id,clip));
        }
        private static AnatomyPhysics.StateClip first(LivingEntity e,String id,AnatomyPhysics.StateClip[] rows){
            if(rows!=null)for(var s:rows)if(s.clip!=null&&has(id,s.clip)&&state(e,s.state))return s;
            return null;
        }
        private static double rate(LivingEntity e,AnatomyPhysics.Rig rig,AnatomyPhysics.StateClip row){
            double r=gait(e,gaitOf(rig,row.clip,row));
            if(row.speed>0&&(row.speed_if==null||state(e,row.speed_if)))r*=row.speed;
            return r;
        }
        private static <T extends LivingEntity & GeoAnimatable> PlayState play(T e,String id,software.bernie.geckolib.core.animation.AnimationState<T> event,String clip,int transition){
            event.getController().setTransitionLength(transition);CURRENT.put(e,new String[]{clip});return event.setAndContinue(raw(id,clip));
        }
        private static double speed(LivingEntity e){return Math.min(20,Math.hypot(e.m_20185_()-e.f_19854_,e.m_20189_()-e.f_19856_)*20);}
        /** [stride, period, duty] of a gait: the row's own, else the rig's walk and run numbers. */
        private static double[] gaitOf(AnatomyPhysics.Rig rig,String clip,AnatomyPhysics.StateClip row){
            if(row!=null&&row.gait!=null&&row.gait.length==3)return row.gait;
            return clip.equals("walk")?new double[]{rig.stride,rig.period,rig.walk_duty}:clip.equals("run")?new double[]{rig.run_stride,rig.run_period,rig.run_duty}:null;
        }
        /** Ground speed (blocks/s) at which a gait's planted feet do not slide: stride / (period * duty). */
        private static double natural(double[] g){return g!=null&&g[0]>0&&g[1]>0&&g[2]>0?g[0]/(g[1]*g[2]):0;}
        private static double gait(LivingEntity e,double[] g){double n=natural(g);return n>0?Math.max(.1,Math.min(8,speed(e)/n)):1;}
        /** Once per client tick: airborne ticks, touch-down tick and the flight before it, last hurt tick, last moving tick,
         *  nearest monster in blocks (checked every 10 ticks, 999 when none within 16). */
        private static void track(LivingEntity e){
            int t=e.f_19797_;int[] a=TRACK.computeIfAbsent(e,k->new int[]{t,0,-1000,0,-1000,t,-1000,999});if(t==a[0])return;
            int dt=Math.max(1,Math.min(20,t-a[0]));a[0]=t;
            if(!e.m_20096_()&&!e.m_20072_())a[1]+=dt;else{if(a[1]>0){a[2]=t;a[3]=a[1];}a[1]=0;}
            if(e.f_20916_>0)a[4]=t;
            if(moving)a[5]=t;
            if(t-a[6]>=10){a[6]=t;double d=999;
                for(var m:e.m_9236_().m_6443_(net.minecraft.world.entity.monster.Monster.class,e.m_20191_().m_82400_(16),m->m.m_6084_()))d=Math.min(d,Math.sqrt(e.m_20280_(m)));
                a[7]=(int)Math.min(999,d);}
        }
        private static int hostile(LivingEntity e){int[] a=TRACK.get(e);return a==null?999:a[7];}
        private static boolean night(LivingEntity e){long t=e.m_9236_().m_46468_()%24000;return t>13000&&t<23000;}
        /** Stable per individual (from its UUID), as the menagerie: energy, curiosity, tidiness, laziness, quirkiness. */
        static double[] personality(LivingEntity e){
            UUID u=e.m_20148_();long h=u.getMostSignificantBits()*0x9E3779B97F4A7C15L^u.getLeastSignificantBits();
            double[] p=new double[5];for(int i=0;i<5;i++)p[i]=((h>>>(i*12))&4095)/4095.0;return p;
        }
        /** Idle phrases weighted by personality, longer rests at night or after a long idle; no rest or quirk under a rider. */
        private static String phrase(LivingEntity e,String id){
            int[] p=PHRASES.computeIfAbsent(e,k->new int[]{-1,0,0});boolean ridden=e.m_20160_();
            if(p[0]>=0&&e.f_19797_<p[1]&&!(ridden&&p[2]>=3))return PHRASE[p[2]];
            p[0]++;double[] q=personality(e);boolean night=night(e);int[] a=TRACK.get(e);boolean long_idle=a!=null&&e.f_19797_-a[5]>1200;
            Random r=new Random(e.m_20148_().getLeastSignificantBits()*31+p[0]*1000003L);
            double wIdle=3,wAlert=has(id,"idle_alert")?.5+1.6*q[1]:0,wGroom=has(id,"idle_groom")?.4+1.6*q[2]:0,
                wRest=has(id,"idle_rest")&&!ridden?(.3+1.4*q[3])*(night?3.5:1)*(long_idle?2:1):0,wQuirk=has(id,"idle_quirk")&&!ridden?.3+1.2*q[4]:0;
            double x=r.nextDouble()*(wIdle+wAlert+wGroom+wRest+wQuirk);int pick,ticks;
            if((x-=wIdle)<0){pick=0;ticks=160+r.nextInt(200);}
            else if((x-=wAlert)<0){pick=1;ticks=80+r.nextInt(80);}
            else if((x-=wGroom)<0){pick=2;ticks=100+r.nextInt(100);}
            else if((x-=wRest)<0){pick=3;ticks=(night?400:240)+r.nextInt(night?600:360);}
            else{pick=4;ticks=(int)Math.round(seconds(id,"idle_quirk")*20)+60+r.nextInt(80);}
            p[2]=pick;p[1]=e.f_19797_+Math.max(40,(int)(ticks*(1.2-.4*q[0])));   // energetic individuals change activity sooner
            return PHRASE[pick];
        }
        private static double seconds(String id,String clip){var baked=GeckoLibCache.getBakedAnimations().get(XenoMod.id("animations/entity/"+id+".animation.json"));var a=baked==null?null:baked.getAnimation("animation."+id+"."+clip);return a==null?3:a.length()/20;}
        /** A rig state: names joined with && || ! and parentheses, numeric comparisons ("speed > 1.3", "airBorneCounter
         *  <= 10") and Citadel animation checks ("animation == BITE"). Compiled once per string; an unreadable one warns once
         *  and stays false. */
        static boolean state(LivingEntity e,String src){
            if(src==null)return false;
            return EXPRESSIONS.computeIfAbsent(src,Expr::compile).test(e);
        }
        /** Names: a fixed vocabulary for vanilla states (SRG names at run time), anything else a public no-argument boolean
         *  getter or field found by reflection (2.6.10: XenoMount / Bellback / Veilwing keep the names the rigs were written
         *  against on Ice and Fire's mobs: isGoingUp, isGoingDown, isFlying, isHovering, sitProgress, airBorneCounter,
         *  getAnimation() == ANIMATION_*). landed(min, latch): touched down within
         *  `latch` ticks after at least `min` airborne ticks (6 and 10 by default); hostile_near(r): a monster within r
         *  blocks (10); hurt_recently(t): hurt within t ticks (200). */
        static boolean flag(LivingEntity e,String s,double[] args){
            return switch(s){
                case "dead","isDeadOrDying"->e.m_21224_();case "hurt"->e.f_20916_>0;
                case "in_water","isInWater"->e.m_20072_();case "airborne"->!e.m_20096_()&&!e.m_20072_();case "on_ground","onGround"->e.m_20096_();
                case "moving"->moving;case "idle"->!moving;case "running"->speed(e)>5;case "ridden","isVehicle"->e.m_20160_();
                case "night"->night(e);case "hostile_near"->hostile(e)<=(args.length>0?args[0]:10);
                case "hurt_recently"->{int[] a=TRACK.get(e);yield a!=null&&e.f_19797_-a[4]<(args.length>0?args[0]:200);}
                case "landed"->{int[] a=TRACK.get(e);yield a!=null&&a[3]>=(args.length>0?args[0]:6)&&e.f_19797_-a[2]<(args.length>1?args[1]:10);}
                case "baby","isBaby"->e.m_6162_();case "sprinting","isSprinting"->e.m_20142_();
                case "eating","isEating"->e instanceof AbstractHorse h&&h.m_30617_();
                case "standing","isStanding","rearing"->e instanceof AbstractHorse h&&h.m_30622_();
                case "jumping","isJumping"->e instanceof AbstractHorse h&&h.m_30616_();
                case "saddled","isSaddled"->e instanceof net.minecraft.world.entity.Saddleable h?h.m_6254_():reflect(e,"isSaddled");
                case "tame","isTamed","isTame"->e instanceof AbstractHorse h?h.m_30614_():e instanceof TamableAnimal t&&t.m_21824_();
                case "sitting","isOrderedToSit"->e instanceof TamableAnimal t&&t.m_21827_();
                case "isInSittingPose"->e instanceof TamableAnimal t&&t.m_21825_();
                default->reflect(e,s);
            };
        }
        /** Quantities for comparisons: speed (blocks/s, ground plane), vy (blocks/tick, up positive), hurt_time, air_ticks,
         *  idle_ticks, fall_distance, age; horses: stand_anim, eat_anim, mouth_anim (0..1 this frame), tail_counter; anything
         *  else a public no-argument numeric getter or numeric field found by reflection. */
        static java.util.function.ToDoubleFunction<LivingEntity> quantity(String s){
            return switch(s){
                case "speed"->LegacyAnimator::speed;case "vy"->e->e.m_20186_()-e.f_19855_;case "hurt_time"->e->e.f_20916_;
                case "air_ticks"->e->{int[] a=TRACK.get(e);return a==null?0:a[1];};case "idle_ticks"->e->{int[] a=TRACK.get(e);return a==null?0:e.f_19797_-a[5];};
                case "fall_distance"->e->e.f_19789_;case "age","tick"->e->e.f_19797_;
                case "stand_anim"->e->e instanceof AbstractHorse h?h.m_30667_(partial):0;case "eat_anim"->e->e instanceof AbstractHorse h?h.m_30663_(partial):0;
                case "mouth_anim"->e->e instanceof AbstractHorse h?h.m_30533_(partial):0;case "tail_counter"->e->e instanceof AbstractHorse h?h.f_30517_:0;
                default->e->{var f=NUMBERS.computeIfAbsent(e.getClass(),k->new HashMap<>()).computeIfAbsent(s,n->numeric(e.getClass(),n));
                    if(f!=null)return f.applyAsDouble(e);
                    if(WARNED.add(e.getClass().getSimpleName()+"#"+s))LOGGER.warn("Legacy animator: no number {} on {}",s,e.getClass().getName());return 0;};
            };
        }
        private static java.util.function.ToDoubleFunction<Object> numeric(Class<?> type,String name){
            try{var m=type.getMethod(name);var r=m.getReturnType();
                if(m.getParameterCount()==0&&(r.isPrimitive()&&r!=boolean.class&&r!=void.class||Number.class.isAssignableFrom(r)))
                    return o->{try{return ((Number)m.invoke(o)).doubleValue();}catch(ReflectiveOperationException|RuntimeException ex){return 0;}};}
            catch(NoSuchMethodException ignored){}
            try{var f=type.getField(name);var r=f.getType();
                if(r.isPrimitive()&&r!=boolean.class||Number.class.isAssignableFrom(r))
                    return o->{try{return ((Number)f.get(o)).doubleValue();}catch(ReflectiveOperationException|RuntimeException ex){return 0;}};}
            catch(NoSuchFieldException ignored){}
            return null;
        }
        /** Citadel (Ice and Fire): getAnimation() against the class's static Animation field NAME or ANIMATION_NAME. */
        static boolean animation(LivingEntity e,String name){
            var target=ANIMATIONS.computeIfAbsent(e.getClass(),k->new HashMap<>()).computeIfAbsent(name,n->{
                for(String f:new String[]{n,"ANIMATION_"+n})try{return Optional.ofNullable(e.getClass().getField(f).get(null));}catch(ReflectiveOperationException|RuntimeException ignored){}
                if(WARNED.add(e.getClass().getSimpleName()+"@"+n))LOGGER.warn("Legacy animator: no animation {} on {}",n,e.getClass().getName());return Optional.empty();});
            if(target.isEmpty())return false;
            var getter=GETTERS.computeIfAbsent(e.getClass(),k->new HashMap<>()).computeIfAbsent("getAnimation",n->{try{return e.getClass().getMethod(n);}catch(NoSuchMethodException ex){return null;}});
            try{return getter!=null&&getter.invoke(e)==target.get();}catch(ReflectiveOperationException|RuntimeException ex){return false;}
        }
        private static boolean reflect(LivingEntity e,String name){
            var method=GETTERS.computeIfAbsent(e.getClass(),k->new HashMap<>()).computeIfAbsent(name,n->{
                try{var m=e.getClass().getMethod(n);return m.getReturnType()==boolean.class||m.getReturnType()==Boolean.class?m:null;}catch(NoSuchMethodException ex){return null;}});
            if(method!=null)try{return Boolean.TRUE.equals(method.invoke(e));}catch(ReflectiveOperationException|RuntimeException ex){return false;}
            try{var f=e.getClass().getField(name);if(f.getType()==boolean.class)return f.getBoolean(e);}catch(ReflectiveOperationException|RuntimeException ignored){}
            if(WARNED.add(e.getClass().getSimpleName()+"."+name))LOGGER.warn("Legacy animator: no boolean getter {} on {}",name,e.getClass().getName());
            return false;
        }
        /** Recursive descent over the state grammar: or := and ('||' and)*; and := unary ('&&' unary)*;
         *  unary := '!' unary | '(' or ')' | name ['(' numbers ')'] [op (number | name)]. */
        static final class Expr{
            private static final java.util.regex.Pattern TOKEN=java.util.regex.Pattern.compile("\\|\\||&&|<=|>=|==|!=|[!()<>,]|-?\\d+(?:\\.\\d+)?|[A-Za-z_$][A-Za-z0-9_$.]*|\\S");
            private final List<String> tokens=new ArrayList<>();private int at;
            private Expr(String src){var m=TOKEN.matcher(src);while(m.find())tokens.add(m.group());}
            static java.util.function.Predicate<LivingEntity> compile(String src){
                try{Expr x=new Expr(src);var p=x.or();if(x.at<x.tokens.size())throw new IllegalArgumentException("unexpected '"+x.tokens.get(x.at)+"'");return p;}
                catch(RuntimeException ex){if(WARNED.add("expr:"+src))LOGGER.warn("Legacy animator: cannot read state '{}': {}",src,ex.getMessage());return e->false;}
            }
            private String peek(){return at<tokens.size()?tokens.get(at):"";}
            private String next(){if(at>=tokens.size())throw new IllegalArgumentException("ends early");return tokens.get(at++);}
            private boolean eat(String t){if(peek().equals(t)){at++;return true;}return false;}
            private java.util.function.Predicate<LivingEntity> or(){var p=and();while(eat("||")){var a=p;var b=and();p=e->a.test(e)||b.test(e);}return p;}
            private java.util.function.Predicate<LivingEntity> and(){var p=unary();while(eat("&&")){var a=p;var b=unary();p=e->a.test(e)&&b.test(e);}return p;}
            private java.util.function.Predicate<LivingEntity> unary(){
                if(eat("!")){var p=unary();return e->!p.test(e);}
                if(eat("(")){var p=or();if(!eat(")"))throw new IllegalArgumentException("missing )");return p;}
                String word=next();if(!Character.isJavaIdentifierStart(word.charAt(0)))throw new IllegalArgumentException("expected a name at '"+word+"'");
                String name=word.substring(word.lastIndexOf('.')+1);
                var list=new ArrayList<Double>();
                if(eat("("))while(!eat(")")){String t=next();if(!t.equals(","))list.add(Double.parseDouble(t));}
                double[] args=list.stream().mapToDouble(Double::doubleValue).toArray();
                String op=peek();
                if(!List.of("<","<=",">",">=","==","!=").contains(op))return e->flag(e,name,args);
                at++;String rhs=next();
                if(name.equals("animation")||name.equals("getAnimation")){
                    if(!op.equals("==")&&!op.equals("!="))throw new IllegalArgumentException("animation takes == or !=");
                    String target=rhs.substring(rhs.lastIndexOf('.')+1);boolean eq=op.equals("==");return e->eq==animation(e,target);
                }
                double v=Double.parseDouble(rhs);var q=quantity(name);
                return switch(op){case "<"->e->q.applyAsDouble(e)<v;case "<="->e->q.applyAsDouble(e)<=v;case ">"->e->q.applyAsDouble(e)>v;
                    case ">="->e->q.applyAsDouble(e)>=v;case "=="->e->q.applyAsDouble(e)==v;default->e->q.applyAsDouble(e)!=v;};
            }
        }
        public static void sound(LivingEntity e,String spec){CreatureRenderer.keyframeSound(e,spec);}
    }
    static boolean present(ResourceLocation id){return Minecraft.m_91087_().m_91098_().m_213713_(id).isPresent();}
    static int variantOf(LivingEntity e){return e instanceof XenoVariant v?v.xenoVariant():-1;}   // Thornback, Bellback, Veilwing
    static final class LegacyRenderer<T extends Mob & GeoEntity> extends GeoEntityRenderer<T>{
        private final String id;private final LegacyModel<T> model;
        LegacyRenderer(EntityRendererProvider.Context context,String id){this(context,id,new LegacyModel<>(id));}
        private LegacyRenderer(EntityRendererProvider.Context context,String id,LegacyModel<T> model){super(context,model);this.id=id;this.model=model;addRenderLayer(new LegacyGlow<>(this,model));}
        @Override protected float getDeathMaxRotation(T e){return LegacyAnimator.has(id,"death")?0:super.getDeathMaxRotation(e);}
        @Override public void m_7392_(T entity,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
            model.distance=Minecraft.m_91087_().f_91063_.m_109153_().m_90583_().m_82554_(entity.m_20182_());
            withScale((entity.m_6162_()?.5F:1F)*(float)AnatomyPhysics.rig(id).scale());
            try{super.m_7392_(entity,yaw,partial,pose,buffers,light);}finally{AnatomyPhysics.restore();}
        }
    }
    static final class LegacyModel<T extends Mob & GeoEntity> extends GeoModel<T>{
        final String id;double distance;private final ResourceLocation geo,animation;private ResourceLocation[] textures;
        private final Map<ResourceLocation,Boolean> glow=new HashMap<>();
        LegacyModel(String id){this.id=id;geo=XenoMod.id("geo/entity/"+id+".geo.json");animation=XenoMod.id("animations/entity/"+id+".animation.json");}
        private static boolean present(ResourceLocation id){return Minecraft.m_91087_().m_91098_().m_213713_(id).isPresent();}
        @Override public ResourceLocation getModelResource(T e){return geo;}
        @Override public ResourceLocation getAnimationResource(T e){return animation;}
        /** C6 variants: <id>.png, <id>_v1.png...; the 2.5.5 shared atlas only if this specimen has no texture of its own. */
        @Override public ResourceLocation getTextureResource(T e){
            if(textures==null){var base=XenoMod.id("textures/entity/"+id+".png");var list=new ArrayList<ResourceLocation>();
                if(present(base)){list.add(base);for(int i=1;i<=4;i++){var v=XenoMod.id("textures/entity/"+id+"_v"+i+".png");if(present(v))list.add(v);else break;}}
                else list.add(XenoMod.id("textures/entity/specimen_atlas.png"));
                textures=list.toArray(ResourceLocation[]::new);}
            int roll=variantOf(e);
            if(WildLife.atHome(id,e)){   // 2.7.0 (S1): the homeworld morph, variant for variant
                ResourceLocation[] m=CreatureRenderer.AnatomyModel.morphTextures("textures/entity/",id);
                if(m.length>0)return m[roll<0?0:java.lang.Math.floorMod(roll,m.length)];
            }
            return textures[roll<0?0:java.lang.Math.floorMod(roll,textures.length)];
        }
        boolean glows(ResourceLocation texture){return glow.computeIfAbsent(texture,k->present(CreatureRenderer.AnatomyModel.glowmask(k)));}
        @Override public RenderType getRenderType(T e,ResourceLocation texture){return AnatomyPhysics.rig(id).translucent()?RenderType.m_110473_(texture):super.getRenderType(e,texture);}
        @Override public void setCustomAnimations(T e,long instance,software.bernie.geckolib.core.animation.AnimationState<T> state){
            // rig.show_when: bones drawn only while their state holds (the saddle while saddled). The baked model is shared,
            // so every specimen sets them right before it is drawn.
            var show=AnatomyPhysics.rig(id).show_when;
            if(show!=null)show.forEach((bone,when)->getBone(bone).ifPresent(b->b.setHidden(!LegacyAnimator.state(e,when))));
            AnatomyPhysics.applyLegacy(this,e,id,state,distance,e.m_19880_().contains("bons_vat_display"));
        }
    }
    static final class LegacyGlow<T extends Mob & GeoEntity> extends AutoGlowingGeoLayer<T>{
        private final LegacyModel<T> model;
        LegacyGlow(GeoRenderer<T> renderer,LegacyModel<T> model){super(renderer);this.model=model;}
        @Override public void render(PoseStack pose,T e,BakedGeoModel baked,RenderType type,MultiBufferSource buffers,VertexConsumer buffer,float partial,int light,int overlay){
            ResourceLocation texture=model.getTextureResource(e);if(!model.glows(texture))return;
            var tags=e.m_19880_();if(tags.contains("bons_vat_display"))return;
            if(tags.contains("bons_vat_awake")){
                software.bernie.geckolib.cache.texture.AutoGlowingTexture.getRenderType(texture);
                RenderType glow=RenderType.m_110473_(CreatureRenderer.AnatomyModel.glowmask(texture));
                getRenderer().reRender(baked,pose,buffers,e,glow,buffers.m_6299_(glow),partial,0xF000F0,net.minecraft.client.renderer.texture.OverlayTexture.f_118083_,1,1,1,1);return;
            }
            super.render(pose,e,baked,type,buffers,buffer,partial,light,overlay);
        }
    }
}
