package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.ShaderWarmupConfig;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.6.8 (space sweep 5 T2; the owner 2026-10-30: "Yes, build and test it", after "make the transitions between worlds
 * smoother in general"): with a shader pack on, the shaders of the space worlds (one world per shader folder of the pack,
 * [shaders] worlds) are built once at the title screen whenever the shader configuration changed, and thrown away at once.
 *
 * <p>Why: Oculus builds a pack's programs for each world the game enters, on the render thread, and keeps none of them
 * across world changes. The graphics driver keeps what it compiled on disk, keyed by the program text: a world built before
 * comes back in 5-7 s, a first visit took 23-30 s on the owner's RTX 3080 (2026-10-29/30). Building each world here once puts
 * the driver's cache in place, so a later first visit is a cached build.
 *
 * <p>The program text depends only on the pack object of the last Iris.reload, the world's shader folder and whether
 * Distant Horizons renders (Oculus' DISTANT_HORIZONS define and its DH programs; javap of Oculus 1.8.0, 2026-10-31). 2.6.5
 * set DH's state per world through DhSpaceRendering, whose API switch-off DH 3.3 saved into DistantHorizons.toml: its rig's
 * world launch then loaded the pack without DH, every text differed and nothing came in warm. This build touches neither
 * DH nor Oculus' settings; DH's state, Oculus' note of it, the DLSS patch's settings and Vivecraft's VR state are read
 * into the fingerprint instead.
 *
 * <p>When: at the title screen, no world loaded, once per game session, and only when the fingerprint (the pack, its
 * options file, the pack's files, Oculus' version, the graphics driver, those states, the target list) differs from the
 * one stored after the last complete run (config/bons_space_program-shader-warmup.txt). One world per few frames, a progress
 * line on the title screen meanwhile. A failure stops it for the session (logged); Oculus is reached by reflection.
 */
public final class ShaderWarmup {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final String STAMP = "bons_space_program-shader-warmup.txt";
    /** Changes when what a warm-up builds changes (forces one more run). */
    private static final String SCHEMA = "warmup 3 (2.6.9)";
    private static final int FRAMES_BETWEEN = 3;
    private static final int DH_WAIT_TICKS = 200;

    private static int waited;
    private static boolean decided;
    private static boolean broken;
    private static List<String> todo;
    private static int total;
    private static int frames;
    private static long started;
    private static double compileSeconds;
    private static boolean paused;
    private static long clicked;
    private static boolean busy(){return todo!=null && !todo.isEmpty() && !broken;}
    private static void toggle(){
        paused=!paused;
        frames=0;
        clicked=System.nanoTime();
    }
    private static String fingerprint;
    /** 2.6.12 (K4): the pack's part of the fingerprint when the warm-up was decided (finish compares it). */
    private static String packAtStart = "";
    /** 2.6.12 (space sweep 6 K4): the worlds whose build Oculus turned into its vanilla fallback in this run. */
    private static final List<String> FAILED = new ArrayList<>();
    private static final StringBuilder TIMES = new StringBuilder();
    /**
     * 2.6.17 (bug sweep D3): starts in a row in which the stamp's failed worlds did not build with this configuration. 2.6.12
     * stamped nothing after a failure, so one world that never built made every start build all eight again (254.7 s of
     * title-screen pauses on the owner's PC, 2026-11-20); now only the failed ones are tried again, MAX_ATTEMPTS times in all.
     */
    private static int previousAttempts;
    private static final int MAX_ATTEMPTS = 2;

    private ShaderWarmup() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(ShaderWarmup::tick);
        MinecraftForge.EVENT_BUS.addListener(ShaderWarmup::render);
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.MouseButtonPressed.Pre e)->{
            if(busy() && e.getScreen() instanceof TitleScreen s && e.getButton()==0
                && e.getMouseX()>=s.f_96543_-66 && e.getMouseX()<=s.f_96543_-3 && e.getMouseY()>=2 && e.getMouseY()<=20){
                toggle();e.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.KeyPressed.Pre e)->{
            if(busy() && e.getScreen() instanceof TitleScreen && e.getKeyCode()==80){toggle();e.setCanceled(true);}
        });
    }

    private static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || broken) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        if (!(mc.f_91080_ instanceof TitleScreen) || mc.f_91073_ != null) {
            return;
        }
        try {
            if (!decided) {
                if (dhRendering().equals("not ready") && waited++ < DH_WAIT_TICKS) {
                    return;   // Distant Horizons' state belongs in the fingerprint: wait for its API (10 s at most)
                }
                decided = true;
                decide();
                return;
            }
            if (todo == null || todo.isEmpty() || paused || frames < FRAMES_BETWEEN || (clicked!=0 && System.nanoTime()-clicked<400000000L)) {
                return;
            }
            // 2.6.17 (D3): shaders switched off meanwhile: Oculus would hand back its vanilla pipeline for every world left,
            // which 2.6.12 logged as "did not build"; the warm-up stops instead, nothing stamped
            if (!shadersOn()) {
                LOG.info("Bons Space Program [compat]: shader warm-up: shaders were switched off; it stops ({} worlds left, nothing stamped)",
                        todo.size());
                todo = null;
                destroyPipeline();
                return;
            }
            build(todo.remove(0));
            clicked=System.nanoTime();
            frames = 0;
            if (todo.isEmpty()) {
                finish();
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            broken = true;
            todo = null;
            LOG.warn("Bons Space Program [compat]: shader warm-up stopped ({}); worlds build on first entry as before", ex.toString());
            destroyPipeline();
        }
    }

    private static void render(ScreenEvent.Render.Post e) {
        if(!busy() || !(e.getScreen() instanceof TitleScreen screen))return;
        frames++;
        var font=Minecraft.m_91087_().f_91062_;
        var g=e.getGuiGraphics();
        int n=total-todo.size(),w=screen.f_96543_;
        String world=todo.get(0);
        world=world.substring(world.indexOf(':')+1).replace('_',' ');
        String eta=n==0?"estimating":("about "+Math.max(1,Math.round(compileSeconds/n*todo.size()))+" s left");
        String text=(paused?"Paused":"Shaders")+"  "+(n+1)+"/"+total+"  "+world+"  |  "+eta;
        g.m_280137_(font,font.m_92834_(text,w-77),(w-70)/2,7,0xffffff);
        g.m_280509_(w-66,2,w-3,20,paused?0xff205751:0xff324152);
        g.m_280137_(font,paused?"Resume [P]":"Pause [P]",w-35,7,0xffffff);
        g.m_280137_(font,paused?"The rest can build on first visit.":"The screen pauses during each build.",w/2,22,0xc0caca);
    }

    private static Object iris(String method) throws ReflectiveOperationException {
        return Class.forName("net.irisshaders.iris.Iris").getMethod(method).invoke(null);
    }

    /** 2.6.12 (K4): the pack in use now (the name decide() fingerprinted at the start). */
    private static String currentPackName() throws ReflectiveOperationException {
        return (String) iris("getCurrentPackName");
    }

    private static void decide() throws ReflectiveOperationException {
        if (!ShaderWarmupConfig.enabled() || !ModList.get().isLoaded("oculus")) {
            return;
        }
        Object config = iris("getIrisConfig");
        boolean on = (Boolean) config.getClass().getMethod("areShadersEnabled").invoke(config);
        java.util.Optional<?> pack = (java.util.Optional<?>) iris("getCurrentPack");
        if (!on || pack.isEmpty()) {
            return;
        }
        String name = (String) iris("getCurrentPackName");
        List<String> worlds = ShaderWarmupConfig.worlds();
        packAtStart = packText(name);
        fingerprint = fingerprint(name, worlds);
        Path stamp = FMLPaths.CONFIGDIR.get().resolve(STAMP);
        List<String> retry = null;
        previousAttempts = 0;
        try {
            if (Files.isRegularFile(stamp)) {
                String text = Files.readString(stamp);
                if (text.contains("fingerprint=" + fingerprint)) {
                    String failed = stampLine(text, "failed=");
                    if (failed == null || failed.isBlank()) {
                        LOG.info("Bons Space Program [compat]: shader warm-up: the worlds' shaders were built for this configuration already ({})", name);
                        return;
                    }
                    // 2.6.17 (D3): the worlds that did not build last time, not the whole list again
                    try {
                        previousAttempts = Integer.parseInt(String.valueOf(stampLine(text, "attempts=")).trim());
                    } catch (NumberFormatException e) {
                        previousAttempts = 1;
                    }
                    if (previousAttempts >= MAX_ATTEMPTS) {
                        LOG.warn("Bons Space Program [compat]: shader warm-up: {} did not build at the last {} starts with this configuration;"
                                + " not tried again (they build when the player goes there; delete config/{} to try at the title screen)",
                                failed, previousAttempts, STAMP);
                        return;
                    }
                    retry = new ArrayList<>(java.util.Arrays.asList(failed.split(",")));
                }
            }
        } catch (java.io.IOException ignored) {
            // unreadable stamp: build again
        }
        // 2.6.9: the list's first worlds (Sol Space, the Moon, Mars) are built last, so that their programs are still in
        // Oculus' 400-entry patch cache when the player goes there in this session (8 worlds are about 630 programs)
        if (retry != null) {
            todo = retry;
        } else {
            todo = new ArrayList<>(worlds);
            java.util.Collections.reverse(todo);
        }
        total = todo.size();
        clicked=System.nanoTime()+600000000L;
        started = System.nanoTime();
        LOG.info("Bons Space Program [compat]: shader warm-up: building {} worlds' shaders for {} at the title screen ({}; {})",
                total, name, retry != null ? "trying again the ones that did not build last time: " + retry : "the configuration changed", states());
    }

    /** 2.6.17 (D3): Oculus' shaders are still switched on (the options screen can switch them off during the warm-up). */
    private static boolean shadersOn() throws ReflectiveOperationException {
        Object config = iris("getIrisConfig");
        return (Boolean) config.getClass().getMethod("areShadersEnabled").invoke(config);
    }

    private static void build(String world) throws ReflectiveOperationException {
        Object pm = iris("getPipelineManager");
        Method destroy = pm.getClass().getMethod("destroyPipeline");
        Class<?> idClass = Class.forName("net.irisshaders.iris.shaderpack.materialmap.NamespacedId");
        Method prepare = pm.getClass().getMethod("preparePipeline", idClass);
        Constructor<?> id = idClass.getConstructor(String.class, String.class);
        int colon = world.indexOf(':');
        // 2.6.12 (space sweep 6 K4): a world id without a namespace (a hand-edited [shaders] worlds list) is a minecraft one;
        // 2.6.9 cut it at index -1, and the exception stopped the whole warm-up
        String namespace = colon < 0 ? "minecraft" : world.substring(0, colon);
        String path = colon < 0 ? world : world.substring(colon + 1);
        destroy.invoke(pm);
        long t0 = System.nanoTime();
        Object pipeline = prepare.invoke(pm, id.newInstance(namespace, path));
        double s = (System.nanoTime() - t0) / 1e9;
        destroy.invoke(pm);
        compileSeconds+=s;
        TIMES.append(world).append(' ').append(String.format(Locale.ROOT, "%.1f", s)).append('\n');
        if (pipeline != null && pipeline.getClass().getName().equals("net.irisshaders.iris.pipeline.VanillaRenderingPipeline")) {
            // 2.6.12 (K4): Oculus catches a pack that fails to build, logs it and hands back its vanilla pipeline; 2.6.9 took
            // that for "built" and stamped the configuration as done, so the warm-up never tried again
            FAILED.add(world);
            // 2.6.17 (D3): Oculus keeps an error raised with no player in the world and shows it in chat at the next world
            // join, naming a world the player is not entering: taken here (getStoredError clears it as it reads it)
            try {
                iris("getStoredError");
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // an Oculus without it: nothing to clear
            }
            LOG.warn("Bons Space Program [compat]: shader warm-up: {} did not build (Oculus fell back to its vanilla pipeline; see its"
                    + " error above)", world);
            return;
        }
        LOG.info("Bons Space Program [compat]: shader warm-up: {} built in {} s", world, String.format(Locale.ROOT, "%.1f", s));
    }

    private static void finish() {
        destroyPipeline();
        double s = (System.nanoTime() - started) / 1e9;
        // 2.6.12 (K4): the pack or its settings changed in the options screen while the warm-up ran (it pauses there): what
        // was built is not what the stamp would claim, so nothing is stamped and the next start builds for the new one.
        // Only the pack's part is compared: Oculus' own state notes may change by the builds themselves
        String now;
        try {
            now = packText(currentPackName());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            now = null;
        }
        if (!packAtStart.equals(now)) {
            LOG.info("Bons Space Program [compat]: shader warm-up: done in {} s; the shader configuration changed meanwhile, so it is not"
                    + " stamped and builds again at the next start", String.format(Locale.ROOT, "%.1f", s));
            return;
        }
        // 2.6.17 (D3): failures are stamped too, with this configuration's fingerprint: the next start tries only those again
        String failedLines = "";
        if (!FAILED.isEmpty()) {
            failedLines = "failed=" + String.join(",", FAILED) + "\nattempts=" + (previousAttempts + 1) + "\n";
        }
        try {
            Files.writeString(FMLPaths.CONFIGDIR.get().resolve(STAMP), "# Bons Space Program: the worlds' shaders were built at the title "
                    + "screen for this shader configuration; delete this file to build them again\nfingerprint=" + fingerprint + "\nbuilt="
                    + java.time.LocalDateTime.now().withNano(0) + "\nstates=" + states() + "\n" + failedLines + TIMES, StandardCharsets.UTF_8);
        } catch (java.io.IOException ex) {
            LOG.warn("Bons Space Program [compat]: shader warm-up: could not write {} ({})", STAMP, ex.toString());
        }
        if (!FAILED.isEmpty()) {
            LOG.warn("Bons Space Program [compat]: shader warm-up: done in {} s, but {} of {} worlds did not build ({}); {}",
                    String.format(Locale.ROOT, "%.1f", s), FAILED.size(), total, FAILED,
                    previousAttempts + 1 < MAX_ATTEMPTS ? "only those are tried again at the next start" : "they are not tried again with this configuration");
            return;
        }
        LOG.info("Bons Space Program [compat]: shader warm-up: done, {} worlds in {} s", total, String.format(Locale.ROOT, "%.1f", s));
    }

    /** 2.6.17 (D3): the value of a "key=" line of the stamp, or null. */
    private static String stampLine(String text, String key) {
        for (String line : text.split("\n")) {
            if (line.startsWith(key)) {
                return line.substring(key.length()).trim();
            }
        }
        return null;
    }

    /** No world pipeline left behind (Oculus builds the next world's on join). */
    private static void destroyPipeline() {
        try {
            Object pm = iris("getPipelineManager");
            pm.getClass().getMethod("destroyPipeline").invoke(pm);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // nothing more to do
        }
    }

    /** What else decides the program text, read only: Distant Horizons' setting, Oculus' note of it, VR. */
    private static String states() {
        return "dh " + dhRendering() + ", oculus dh " + staticField("net.irisshaders.iris.compat.dh.DHCompatInternal", "dhEnabled")
                + ", vr " + staticField("org.vivecraft.client_vr.VRState", "VR_INITIALIZED");
    }

    /** Distant Horizons' rendering setting through its API's getters (never set here), or why not. */
    private static String dhRendering() {
        if (!ModList.get().isLoaded("distanthorizons")) {
            return "none";
        }
        try {
            Object configs = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed").getField("configs").get(null);
            if (configs == null) {
                return "not ready";
            }
            Method graphics = Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig").getMethod("graphics");
            Object g = graphics.invoke(configs);
            Method rendering = graphics.getReturnType().getMethod("renderingEnabled");
            Object value = rendering.invoke(g);
            return String.valueOf(rendering.getReturnType().getMethod("getValue").invoke(value));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            return "? " + ex.getClass().getSimpleName();
        }
    }

    private static String staticField(String owner, String name) {
        try {
            Field f = Class.forName(owner, false, ShaderWarmup.class.getClassLoader()).getDeclaredField(name);
            f.setAccessible(true);
            return String.valueOf(f.get(null));
        } catch (ClassNotFoundException absent) {
            return "none";
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            return "? " + ex.getClass().getSimpleName();
        }
    }

    private static String fingerprint(String pack, List<String> worlds) {
        StringBuilder sb = new StringBuilder(SCHEMA).append('\n');
        sb.append(packText(pack));
        sb.append(com.mojang.blaze3d.platform.GlUtil.m_84818_()).append('|').append(com.mojang.blaze3d.platform.GlUtil.m_84820_())
                .append('|').append(com.mojang.blaze3d.platform.GlUtil.m_84821_()).append('\n');
        ModList.get().getModContainerById("oculus").ifPresent(c -> sb.append("oculus ").append(c.getModInfo().getVersion()).append('\n'));
        ModList.get().getModContainerById("bons_dlss_diet").ifPresent(c -> sb.append("dlss ").append(c.getModInfo().getVersion()).append('\n'));
        sb.append(states()).append('\n');
        sb.append(worlds).append('\n');
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException ex) {
            return Integer.toHexString(sb.toString().hashCode());
        }
    }

    /**
     * The pack's part of the fingerprint: its name, settings, files and the DLSS settings its programs take (2.6.12:
     * split out of fingerprint() unchanged, so that finish() can tell whether the pack changed during the warm-up).
     */
    private static String packText(String pack) {
        StringBuilder sb = new StringBuilder();
        Path packs = FMLPaths.GAMEDIR.get().resolve("shaderpacks");
        sb.append(pack).append('\n');
        try {
            // 2.6.9 (space sweep 6): the pack's settings, not the file's text. Oculus writes this file with Properties.store at
            // every pack load (its first line is that moment's date), so 2.6.8's fingerprint changed at every launch and the
            // warm-up ran each time; comment lines are left out and the settings sorted
            Path options = packs.resolve(pack + ".txt");
            if (Files.isRegularFile(options)) {
                try (Stream<String> lines = Files.lines(options)) {
                    lines.map(String::trim).filter(l -> !l.isEmpty() && !l.startsWith("#") && !l.startsWith("!")).sorted()
                            .forEach(l -> sb.append(l).append('\n'));
                }
            }
            Path dir = packs.resolve(pack);
            if (Files.isDirectory(dir)) {
                try (Stream<Path> files = Files.walk(dir)) {
                    files.filter(Files::isRegularFile).sorted().forEach(p -> {
                        try {
                            sb.append(dir.relativize(p)).append(' ').append(Files.size(p)).append(' ')
                                    .append(Files.getLastModifiedTime(p).toMillis()).append('\n');
                        } catch (java.io.IOException ex) {
                            sb.append(p).append(" ?\n");
                        }
                    });
                }
            } else if (Files.isRegularFile(dir)) {
                sb.append(Files.size(dir)).append(' ').append(Files.getLastModifiedTime(dir).toMillis()).append('\n');
            }
            // the DLSS patch adds its SR_* defines to every program from these settings (Bons DLSS Diet)
            Path dlss = FMLPaths.CONFIGDIR.get().resolve("bons_dlss_diet.properties");
            if (Files.isRegularFile(dlss)) {
                sb.append("dlss ").append(Files.readString(dlss)).append('\n');
            }
        } catch (java.io.IOException ex) {
            sb.append("io ").append(ex.getClass().getSimpleName()).append('\n');
        }
        return sb.toString();
    }
}
