package bons.spaceprogram.compat;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** The Last Shift. No block ticking, global player scan, saved world registry or client protocol. */
public final class NightPost {
    private static final String NS = "bons_space_program";
    private static final ResourceKey<Structure> OFFICE = ResourceKey.m_135785_(Registries.f_256944_,
            new ResourceLocation(NS, "watch_dead_letter_office"));
    // Clockwise from the four dispatches. Physical keys on the desk are in a different order.
    private static final List<net.minecraft.world.level.block.Block> KEYS = List.of(
            Blocks.f_50540_, Blocks.f_50531_, Blocks.f_50527_, Blocks.f_50529_);
    private static final String PREFIX = "message.bons_space_program.last_shift.";
    private static final String ROW = "BspNightPost";
    private static final String TIME = "BspNightPostTime";
    private NightPost() {}

    static void use(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND || !e.getItemStack().m_150930_(Items.f_42516_)) return;
        if (e.getLevel().m_5776_()) {
            // 2.8.7.3: the client stops here too. Without this it went on to the other hand, and the server then placed a
            // torch held there on the key, emptied a bucket or started eating. The main-hand click still reaches the
            // server, which runs the full test below; this cheap test only looks at the block and the one under it.
            BlockPos at = e.getPos();
            if (KEYS.contains(e.getLevel().m_8055_(at).m_60734_()) && e.getLevel().m_8055_(at.m_7495_()).m_60713_(Blocks.f_152593_)) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
            }
            return;
        }
        if (!(e.getEntity() instanceof ServerPlayer player) || player.m_5833_()
                || !(e.getLevel() instanceof ServerLevel level)) return;
        BlockPos at = e.getPos();
        int key = KEYS.indexOf(level.m_8055_(at).m_60734_());
        if (key < 0 || !level.m_8055_(at.m_7495_()).m_60713_(Blocks.f_152593_)
                || !level.m_215010_().m_220488_(at, OFFICE).m_73603_()) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        punch(player, key, level.m_46467_(), player.m_6144_());
        level.m_8767_(ParticleTypes.f_175830_, at.m_123341_()+.5, at.m_123342_()+1.1, at.m_123343_()+.5, 8,.18,.1,.18,.01);
    }

    /** Dispatch is personal. A second reader cannot reset your sequence or take your final letter. */
    static void punch(ServerPlayer player, int key, long now, boolean seal) {
        var data = player.getPersistentData();
        long elapsed = now - data.m_128454_(TIME);
        int row = elapsed < 0 || elapsed > 1200 ? 0 : data.m_128451_(ROW);
        int next = row == key ? row + 1 : key == 0 ? 1 : 0;
        data.m_128405_(ROW, next == 4 ? 0 : next);
        data.m_128356_(TIME, now);
        if (next != 4) {
            player.m_5661_(Component.m_237115_(PREFIX+"key"+next), true);
            return;
        }
        var manager = player.m_20194_().m_129889_();
        var progress = player.m_8960_();
        var sent = manager.m_136041_(new ResourceLocation(NS,"last_shift/sent"));
        var held = manager.m_136041_(new ResourceLocation(NS,"last_shift/held"));
        if (sent == null || held == null) return;
        boolean posted = progress.m_135996_(sent).m_8193_();
        boolean stored = progress.m_135996_(held).m_8193_();
        var stamp = manager.m_136041_(new ResourceLocation(NS,"last_shift/dispatch"));
        if (stamp != null) progress.m_135988_(stamp, "dispatch");
        if (!posted && !stored) progress.m_135988_(seal ? held : sent, "dispatch");
        player.m_5661_(Component.m_237115_(PREFIX+(stored || (!posted && seal) ? "held" : "sent")), false);
    }

    /** One small state machine per loaded custodian, discarded with the existing boss bar.
     * Aim is locked before the warning. Taking cover, leaving range or changing floors cancels the hit. */
    static final class Signal {
        private int wait = 80;
        private int charge;
        private double x,y,z;
        private boolean urgent;
        private final String kind;
        Signal(Mob boss) {
            ResourceLocation drops = boss.m_5743_();      // null for a creature without a loot table (bug sweep T2)
            String path = drops == null ? "" : drops.m_135815_();
            kind = boss.m_19880_().contains("bsp_glacio_post") ? "glacio" : path.substring(path.lastIndexOf('/') + 1).replace("_boss", "");
        }
        // Locked on the floor, independent of the direction the target faces.
        static boolean hit(String kind, double dx, double dz) {
            double ax=Math.abs(dx), az=Math.abs(dz);
            return switch (kind) {
                case "mercury" -> Math.min(ax,az)<=.92 && Math.max(ax,az)<=4.8;
                case "glacio" -> ax+az<=3.9;
                default -> dx*dx + dz*dz <= 2.65*2.65;
            };
        }
        /** 2.8.7.3: the plain target, or for a boss that keeps its target in its brain (a Zoglin, so the Mercury arena's Mogler)
         * the attack-target memory. Before this the Mercury boss never cast its burning cross. */
        private static net.minecraft.world.entity.LivingEntity target(Mob boss) {
            var target = boss.m_5448_();
            var attack = net.minecraft.world.entity.ai.memory.MemoryModuleType.f_26372_;
            // hasMemoryValue is false for a memory the brain does not know; getMemory would throw
            if (target == null && boss.m_6274_().m_21874_(attack)) target = boss.m_6274_().m_21952_(attack).orElse(null);
            return target;
        }

        void tick(Mob boss) {
            if (!(boss.m_9236_() instanceof ServerLevel level) || boss.m_213877_() || boss.m_21525_()) return;
            if (!(target(boss) instanceof ServerPlayer target) || target.m_7500_() || target.m_5833_()
                    || !target.m_6084_() || target.m_9236_()!=level || target.m_20280_(boss)>22*22) {
                charge = 0;
                wait = 70;
                return;
            }
            if (wait > 0) { wait--; return; }
            if (charge == 0) {
                if (!boss.m_142582_(target)) { wait = 20; return; }
                urgent = boss.m_21223_() <= boss.m_21233_() * .5f;
                x = target.m_20185_(); y = target.m_20186_(); z = target.m_20189_();
                charge = urgent ? 32 : 46;
                target.m_5661_(Component.m_237115_(PREFIX+kind), true);
            }
            if (--charge % 5 == 0) {
                var dust = switch (kind) {
                    case "glacio" -> ParticleTypes.f_175821_;
                    case "mercury" -> ParticleTypes.f_123744_;
                    case "mars" -> ParticleTypes.f_123797_;
                    default -> ParticleTypes.f_175830_;
                };
                for (int i=0;i<16;i++) {
                    double angle = i * Math.PI / 8;
                    double dx=Math.cos(angle), dz=Math.sin(angle);
                    double radius="glacio".equals(kind) ? 3.9/(Math.abs(dx)+Math.abs(dz)) : 2.65;
                    if ("mercury".equals(kind)) {
                        double u=i*.6-4.5;
                        level.m_8767_(dust,x+u,y+.32,z,1,0,0,0,0);
                        level.m_8767_(dust,x,y+.32,z+u,1,0,0,0,0);
                    } else {
                        level.m_8767_(dust,x+dx*radius,y+.32,z+dz*radius,1,0,0,0,0);
                    }
                }
            }
            if (charge != 0) return;
            wait = urgent ? 106 : 164;
            level.m_8767_(ParticleTypes.f_175830_,x,y+1,z,24,1,.6,1,.04);
            boolean hit = false;
            for (ServerPlayer p : level.m_6907_()) {
                if (p.m_7500_() || p.m_5833_() || !p.m_6084_() || p.m_20280_(boss)>484 || Math.abs(p.m_20186_()-y)>2.25) continue;
                double dx = x-p.m_20185_(), dz = z-p.m_20189_();
                if (!hit(kind,dx,dz) || !boss.m_142582_(p)) continue;
                hit = true;
                switch (kind) {
                    case "mercury" -> p.m_20254_(urgent ? 5 : 3);
                    case "mars" -> p.m_7292_(new MobEffectInstance(MobEffects.f_19613_,90,urgent ? 1 : 0));
                    case "venus" -> p.m_7292_(new MobEffectInstance(MobEffects.f_19610_,urgent ? 55 : 38,0));
                    case "glacio" -> p.m_7292_(new MobEffectInstance(MobEffects.f_19597_,70,urgent ? 2 : 1));
                    case "moon" -> p.m_7292_(new MobEffectInstance(MobEffects.f_19599_,90,1));
                }
            }
            if (hit && "mars".equals(kind)) boss.m_7292_(new MobEffectInstance(MobEffects.f_19596_,60,0));
            if (hit && "moon".equals(kind)) boss.m_7292_(new MobEffectInstance(MobEffects.f_19606_,60,0));
        }
    }
}
