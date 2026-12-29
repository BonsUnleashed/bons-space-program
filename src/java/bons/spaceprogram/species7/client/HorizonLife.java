package bons.spaceprogram.species7.client;

import bons.spaceprogram.species7.HorizonRoster;
import bons.spaceprogram.species7.Species7;
import bons.spaceprogram.species7.Species7Config;
import bons.spaceprogram.species7.Species7Network;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/**
 * A11 f, client half: far herds drawn as cut-outs of our own models (sprites rendered from the creature kit's geometry
 * by the lane's viewer: textures/horizon/far_life.png, index horizon/far_life.json) at 200-800 blocks, in the weather
 * stage (AFTER_WEATHER; with an Oculus shader pack in the entity stage through the entity pipeline, which packs draw),
 * only on living worlds and only the species the server's roster names for that land (the
 * biomes' own spawn lists, HorizonRoster). A herd drifts along a slow path fixed by its cell and the world time, its
 * members in a string; each member faces its way of travel (eight drawn directions, two frames). They fade in from 800
 * to 720 blocks and out from 260 to 200 blocks, where real animals take over (tracking ranges 96-160, far models).
 * Drawn as silhouettes (flyers seen from below darker than ground herds), with a little aerial perspective toward the
 * fog colour when no shader pack runs (a pack fogs them itself), dimmed at night, never smaller than MIN_ANGLE; under a
 * shader pack pulled in to 85 % of the render distance at the same screen place and size (packs fog everything past the
 * render distance to the sky colour). At most
 * {@code [horizon] maxPerFrame} quads per frame, one draw call; nothing is ticked, nothing exists on the server.
 * Like vanilla's weather the quads are depth-tested against the scene (near terrain hides them; Distant Horizons' far
 * terrain does not write that depth buffer).
 */
public final class HorizonLife {
    public static final ResourceLocation ATLAS = new ResourceLocation(Species7.ID, "textures/horizon/far_life.png");
    private static final ResourceLocation INDEX = new ResourceLocation(Species7.ID, "horizon/far_life.json");
    private static final double NEAR = 200, NEAR_FULL = 260, FAR_FULL = 720, FAR = 800;
    /** 2.6.18 (photo rig 2026-11-23: at 400-800 blocks a 4-8 block animal was 4-12 pixels on a 1080p screen and did not
     *  read): past this distance a cut-out keeps the size it has here on screen (drawn larger, its herd spread with it). */
    private static final double SIZE_FLOOR_AT = 300;
    /** 2.6.18 photo session C4 (noon on Saturn and Uranus: 10-32 cut-outs drawn, none to be found on the frames): every
     *  cut-out is at least this many radians across: 18 px on an 860 px tall frame at fov 70, 31 px at fov 45 (a 3.5-block
     *  Harrier at 300 blocks was 7 / 12 px, the 7.8-block Ray 16 / 27 px). */
    private static final double MIN_ANGLE = 0.03;
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static long lastLog;

    /** One species' sprites: atlas row, frames per direction, drawn size in blocks, flyer or not. */
    private record Sprite(int row, int frames, int dirs, float size, float base) {
    }

    private static final Map<String, Sprite> SPRITES = new HashMap<>();
    private static int cell = 64, columns = 16, atlasW = 1024, atlasH = 1024;
    private static boolean loaded;
    private static long frames, quads;

    private HorizonLife() {
    }

    /** Resource reload: forget the index (read again on the next frame). */
    public static void forget() {
        loaded = false;
        SPRITES.clear();
    }

    private static void load() {
        loaded = true;
        try {
            var res = Minecraft.m_91087_().m_91098_().m_213713_(INDEX);
            if (res.isEmpty()) {
                return;
            }
            try (var reader = new InputStreamReader(res.get().m_215507_(), StandardCharsets.UTF_8)) {
                JsonObject o = JsonParser.parseReader(reader).getAsJsonObject();
                cell = o.get("cell").getAsInt();
                columns = o.get("columns").getAsInt();
                atlasW = o.get("width").getAsInt();
                atlasH = o.get("height").getAsInt();
                JsonObject sp = o.getAsJsonObject("species");
                for (String id : sp.keySet()) {
                    JsonObject s = sp.getAsJsonObject(id);
                    SPRITES.put(id, new Sprite(s.get("row").getAsInt(), s.get("frames").getAsInt(), s.get("dirs").getAsInt(),
                            s.get("size").getAsFloat(), s.get("base").getAsFloat()));
                }
            }
        } catch (Exception broken) {
            SPRITES.clear();
        }
    }

    private static double smooth(double e0, double e1, double x) {
        double t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static long hash(long a, long b) {
        long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        return h ^ (h >>> 32);
    }

    /** The frame's quads: four corners each, x y z u v r g b a per corner (camera-relative). */
    private static float[] buf = new float[96 * 4 * 9];

    /** One corner of a cut-out into {@code into} at {@code o}: position, texture, colour, alpha; returns the next offset. */
    private static int corner(float[] into, int o, float x, float y, float z, float u, float v, float r, float g, float b, float a) {
        into[o] = x;
        into[o + 1] = y;
        into[o + 2] = z;
        into[o + 3] = u;
        into[o + 4] = v;
        into[o + 5] = r;
        into[o + 6] = g;
        into[o + 7] = b;
        into[o + 8] = a;
        return o + 9;
    }

    static void render(RenderLevelStageEvent event) {
        // without a shader pack: the weather stage, a plain position-tex-colour draw; with one (Oculus): the entity
        // stage through the entity pipeline, which shader packs draw as entities (the air lane skips its plain weather-stage
        // glow under a pack; unverified which way a pack treats a plain draw)
        boolean shaders = bons.spaceprogram.compat.client.AirEffects.shaderPackInUse();
        RenderLevelStageEvent.Stage want = shaders ? RenderLevelStageEvent.Stage.AFTER_ENTITIES : RenderLevelStageEvent.Stage.AFTER_WEATHER;
        if (event.getStage() != want || !Species7Config.horizon()) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null) {
            return;
        }
        Species7Network.Roster roster = HorizonRoster.roster();
        if (roster.herds().isEmpty() || !roster.dimension().equals(level.m_46472_().m_135782_().toString())) {
            return;
        }
        if (!loaded) {
            load();
        }
        if (SPRITES.isEmpty()) {
            return;
        }
        int budget = Species7Config.horizonMax();
        if (budget <= 0) {
            return;
        }
        if (buf.length < budget * 36) {
            buf = new float[budget * 36];
        }
        Vec3 cam = event.getCamera().m_90583_();
        double t = level.m_46467_() + event.getPartialTick();
        float[] fog = RenderSystem.getShaderFogColor();
        float night = 1F - Math.min(11, level.m_7445_()) / 15F;          // getSkyDarken 0..11
        int drawn = 0, inView = 0;
        double nearest = Double.MAX_VALUE, nearestYaw = 0, nearestPitch = 0;
        String nearestSpecies = "-";
        org.joml.Vector3f look = event.getCamera().m_253058_();             // getLookVector
        // 2.6.18 C4: a shader pack fogs everything past the vanilla render distance to the sky colour (its border fog) and
        // far life lives at 200-800 blocks, so under a pack each cut-out is drawn pulled in along its own line of sight to
        // 85 % of the render distance and scaled by the same factor: the same place and size on the screen, inside the
        // pack's fog border. Without a pack (no fog on this draw) only what lies past the far clipping plane is pulled in.
        double pullTo = shaders ? 0.85 * mc.f_91063_.m_109152_() : 0.9 * mc.f_91063_.m_172790_();   // getRenderDistance / getDepthFar
        for (Species7Network.Herd h : roster.herds()) {
            Sprite s = SPRITES.get(h.species());
            if (s == null) {
                continue;
            }
            long seed = hash(h.cellX(), h.cellZ());
            double heading = (seed >>> 8 & 0xFFFF) / 65536.0 * Math.PI * 2;
            boolean air = h.kind() == 1;
            double period = air ? 2400 : 7200, reach = air ? 90 : 48;
            double phase = t / period * Math.PI * 2 + (seed & 0xFF) / 40.0;
            double along = Math.sin(phase) * reach, side = Math.sin(phase * 0.5 + 1.3) * reach * 0.35;
            double dx = Math.cos(heading), dz = Math.sin(heading);
            double gx = h.x() + dx * along - dz * side, gz = h.z() + dz * along + dx * side;
            // travelling direction (the sign of the path's derivative)
            double dir = Math.cos(phase) >= 0 ? heading : heading + Math.PI;
            double fx = Math.cos(dir), fz = Math.sin(dir);
            double centre = Math.sqrt((gx - cam.f_82479_) * (gx - cam.f_82479_) + (gz - cam.f_82481_) * (gz - cam.f_82481_));
            float scale = (float) Math.max(1.0, centre / SIZE_FLOOR_AT);  // the size floor (see SIZE_FLOOR_AT)
            float size = (float) Math.max(s.size() * scale, MIN_ANGLE * centre);   // and the angle floor (MIN_ANGLE)
            double spacing = size * (air ? 1.4 : 1.1);
            for (int i = 0; i < h.count() && drawn < budget; i++) {
                double lat = Math.sin(i * 1.7 + (seed >>> 20 & 7)) * spacing * 0.6;
                double mx = gx - fx * i * spacing - fz * lat, mz = gz - fz * i * spacing + fx * lat;
                double my = h.y() + (air ? Math.sin(t * 0.02 + i * 1.3) * 1.5 : 0);
                double rx = mx - cam.f_82479_, rz = mz - cam.f_82481_;
                double d = Math.sqrt(rx * rx + rz * rz);
                if (d < NEAR || d > FAR) {
                    continue;
                }
                float alpha = (float) (smooth(NEAR, NEAR_FULL, d) * (1 - smooth(FAR_FULL, FAR, d)));
                if (alpha < 0.02F) {
                    continue;
                }
                double ry = my - cam.f_82480_;
                if (d < nearest) {                  // for the log line: the nearest drawn one and how to face it (MC yaw / pitch)
                    nearest = d;
                    nearestSpecies = h.species();
                    nearestYaw = Math.toDegrees(Math.atan2(-rx, rz));
                    nearestPitch = -Math.toDegrees(Math.atan2(ry, d));
                }
                if ((rx * look.x() + ry * look.y() + rz * look.z()) / Math.sqrt(d * d + ry * ry) > 0.766) {   // within 40 degrees
                    inView++;
                }
                // the drawn direction: the member's heading seen from the camera
                double view = Math.atan2(-rz, -rx);
                double rel = (dir - view) / (Math.PI * 2) * s.dirs();
                int di = Math.floorMod((int) Math.round(rel), s.dirs());
                int fi = (int) ((t / 6 + i * 3) % s.frames());
                int index = di * s.frames() + fi;
                int col = index % columns;
                int row = s.row() + index / columns;
                float u0 = col * cell / (float) atlasW, u1 = (col + 1) * cell / (float) atlasW;
                float v0 = row * cell / (float) atlasH, v1 = (row + 1) * cell / (float) atlasH;
                // a silhouette: a flyer is seen from below against the sky (its shaded side), a ground herd from the side;
                // without a shader pack a little aerial perspective toward the fog colour, with one the pack's own fog
                // does that (2.6.18 C4: the old blend toward the fog colour, then the pack's fog on top, left nothing)
                float shade = (air ? 0.4F : 0.55F) * night;
                float k = shaders ? 0F : (float) Math.max(0, Math.min(0.45, (d - 150) / 1100.0));
                float r = shade * (1 - k) + k * fog[0] * night, g = shade * (1 - k) + k * fog[1] * night,
                        b = shade * (1 - k) + k * fog[2] * night;
                // a quad facing the camera around the vertical axis
                float ux = (float) (-rz / d), uz = (float) (rx / d);
                float pull = (float) Math.min(1.0, pullTo / Math.sqrt(d * d + ry * ry));     // see pullTo
                float half = size / 2 * pull;
                float y0 = (float) (my - s.base() * size - cam.f_82480_) * pull, y1 = y0 + size * pull;
                float x = (float) rx * pull, z = (float) rz * pull;
                int o = drawn * 36;
                // 2.8.7 (bug sweep A5): straight into buf (it built five small arrays per cut-out and frame to copy here)
                o = corner(buf, o, x - ux * half, y0, z - uz * half, u0, v1, r, g, b, alpha);
                o = corner(buf, o, x + ux * half, y0, z + uz * half, u1, v1, r, g, b, alpha);
                o = corner(buf, o, x + ux * half, y1, z + uz * half, u1, v0, r, g, b, alpha);
                corner(buf, o, x - ux * half, y1, z - uz * half, u0, v0, r, g, b, alpha);
                drawn++;
            }
        }
        long now = System.currentTimeMillis();
        if (now - lastLog > 30_000L) {   // what the photo rig and a player's log can check: is far life drawn at all
            lastLog = now;
            LOG.info("Bons Space Program far life [{}]: {} herds in the roster, {} cut-outs drawn this frame, {} within 40 degrees of"
                            + " the view's centre ({}), nearest {} blocks{}", roster.dimension(), roster.herds().size(), drawn, inView,
                    shaders ? "shader pack: entity stage, pulled in to " + (int) pullTo + " blocks" : "weather stage",
                    drawn == 0 ? "-" : String.valueOf((int) nearest),
                    drawn == 0 ? "" : String.format(" (%s, face it: yaw %.0f pitch %.0f)", nearestSpecies, nearestYaw, nearestPitch));
        }
        if (drawn == 0) {
            return;
        }
        if (shaders) {
            // the entity pipeline: entityTranslucent on the atlas, the stage's camera pose, full light dimmed by colour
            var buffers = mc.m_91269_().m_110104_();                         // renderBuffers().bufferSource()
            var type = net.minecraft.client.renderer.RenderType.m_110473_(ATLAS);
            var vc = buffers.m_6299_(type);
            var pose = event.getPoseStack().m_85850_();
            org.joml.Matrix4f m = pose.m_252922_();
            org.joml.Matrix3f nm = pose.m_252943_();
            for (int q = 0; q < drawn * 4; q++) {
                int o = q * 9;
                vc.m_252986_(m, buf[o], buf[o + 1], buf[o + 2]).m_85950_(buf[o + 5], buf[o + 6], buf[o + 7], buf[o + 8]).m_7421_(buf[o + 3], buf[o + 4])
                        .m_86008_(net.minecraft.client.renderer.texture.OverlayTexture.f_118083_).m_85969_(0xF000F0).m_252939_(nm, 0F, 1F, 0F).m_5752_();
            }
            buffers.m_109912_(type);                                         // endBatch(type)
        } else {
            BufferBuilder bb = Tesselator.m_85913_().m_85915_();
            bb.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85819_);
            for (int q = 0; q < drawn * 4; q++) {
                int o = q * 9;
                bb.m_5483_(buf[o], buf[o + 1], buf[o + 2]).m_7421_(buf[o + 3], buf[o + 4]).m_85950_(buf[o + 5], buf[o + 6], buf[o + 7], buf[o + 8]).m_5752_();
            }
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);   // alpha as cover: "Fabulous" lays the weather over by it
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.setShader(GameRenderer::m_172820_);       // position_tex_color
            RenderSystem.setShaderTexture(0, ATLAS);
            BufferUploader.m_231202_(bb.m_231175_());
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
        frames++;
        quads += drawn;
    }
    /** For the debug line: frames drawn and quads per frame on average. */
    public static String report() {
        return frames == 0 ? "far life: none drawn" : String.format("far life: %d frames, %.1f quads per frame", frames, quads / (double) frames);
    }

    /** Used by the rig fixture and the debug command: how many herds the roster holds on this client. */
    public static int rosterSize() {
        return HorizonRoster.roster().herds().size();
    }

    /** The species a roster entry draws (null when no sprite is known). */
    public static boolean knows(String species) {
        if (!loaded) {
            load();
        }
        return SPRITES.containsKey(species);
    }
}
