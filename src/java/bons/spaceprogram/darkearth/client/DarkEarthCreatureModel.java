package bons.spaceprogram.darkearth.client;

import bons.spaceprogram.darkearth.DarkEarth;
import bons.spaceprogram.darkearth.DarkEarthAnimal;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * The kit species' model (geo/entity/dark_earth/<id>.geo.json, animations/entity/dark_earth/<id>.animation.json):
 * picks the creature's coat (<id>.png, <id>_v1..v4.png; GeckoLib's glow layer finds each one's _glowmask), and adds
 * on top of the clips what the kit leaves to the game: the head following the look (only in the idle, walk and run
 * clips, added to the clip's own head motion), blinks (the full lids are hidden except to blink, at rest and in
 * death), breathing and the ear / tail twitches from the builder's rig numbers.
 */
public class DarkEarthCreatureModel<T extends DarkEarthAnimal> extends DefaultedEntityGeoModel<T> {
    private static final float DEG = (float) (Math.PI / 180.0);
    private final ResourceLocation[] coats = new ResourceLocation[DarkEarthAnimal.PATTERNS];
    private final Rig rig;

    /** Per-species rig numbers (from work/creatures/<id>.result.json "rig"). */
    public static final class Rig {
        final float headShare;
        final float breathRate;
        final String[] breathBones;
        final float[][] breathRotPos;          // per bone: rotX deg, posY units
        final String[] twitchBones;
        final float[][] twitchRot;             // per bone: x, y, z deg
        final int[][] twitchEvery;             // per bone: min, max seconds
        final float[] twitchDur;               // seconds

        public Rig(float headShare, float breathRate, String[] breathBones, float[][] breathRotPos, String[] twitchBones,
                   float[][] twitchRot, int[][] twitchEvery, float[] twitchDur) {
            this.headShare = headShare;
            this.breathRate = breathRate;
            this.breathBones = breathBones;
            this.breathRotPos = breathRotPos;
            this.twitchBones = twitchBones;
            this.twitchRot = twitchRot;
            this.twitchEvery = twitchEvery;
            this.twitchDur = twitchDur;
        }
    }

    public static final Rig LUMEHORN = new Rig(1.0F, 18.0F,
            new String[]{"body", "neck", "tail"}, new float[][]{{-0.5F, 0.2F}, {0.6F, 0.0F}, {-1.0F, 0.0F}},
            new String[]{"ear_right", "ear_left", "tail"}, new float[][]{{-14, 18, 6}, {-14, -18, -6}, {10, 0, 12}},
            new int[][]{{3, 8}, {3, 8}, {4, 10}}, new float[]{0.25F, 0.25F, 0.3F});
    public static final Rig GLOAMSTALKER = new Rig(1.0F, 22.0F,
            new String[]{"chest", "neck", "tail_1"}, new float[][]{{-0.8F, 0.15F}, {0.6F, 0.0F}, {-0.8F, 0.0F}},
            new String[]{"ear_right", "ear_left", "tail_3"}, new float[][]{{-6, -14, 10}, {-6, 14, -10}, {6, 16, 0}},
            new int[][]{{3, 9}, {3, 9}, {4, 10}}, new float[]{0.25F, 0.25F, 0.35F});
    public static final Rig GROVEWALKER = new Rig(0.5F, 9.0F,
            new String[]{"body", "neck_1", "tail"}, new float[][]{{-0.4F, 0.3F}, {0.5F, 0.0F}, {-1.0F, 0.0F}},
            new String[]{"ear_right", "ear_left", "jaw"}, new float[][]{{8, -6, 14}, {8, 6, -14}, {4, 0, 0}},
            new int[][]{{4, 11}, {4, 11}, {9, 20}}, new float[]{0.35F, 0.35F, 0.3F});

    public DarkEarthCreatureModel(String id, Rig rig) {
        super(new ResourceLocation(DarkEarth.ID, "dark_earth/" + id));
        this.rig = rig;
        for (int i = 0; i < coats.length; i++) {
            coats[i] = new ResourceLocation(DarkEarth.ID, "textures/entity/dark_earth/" + id + (i == 0 ? "" : "_v" + i) + ".png");
        }
    }

    @Override
    public ResourceLocation getTextureResource(T animatable) {
        return coats[Math.floorMod(animatable.variant(), coats.length)];
    }

    @Override
    public void setCustomAnimations(T e, long instanceId, AnimationState<T> state) {
        super.setCustomAnimations(e, instanceId, state);
        float t = e.f_19797_ + state.getPartialTick();
        int id = e.m_19879_();
        boolean dead = e.m_21224_();
        int mode = e.mode();

        // eyes: closed in death and at rest, a 3-tick blink every 3.5-6 s otherwise
        int period = 70 + Math.floorMod(id * 31, 50);
        boolean closed = dead || mode == DarkEarthAnimal.REST || Math.floorMod((int) t + id * 7, period) < 3;
        for (String lid : new String[]{"lid_left", "lid_right"}) {
            CoreGeoBone bone = getAnimationProcessor().getBone(lid);
            if (bone != null) {
                bone.setHidden(!closed);
            }
        }
        if (dead) {
            return;
        }

        // the head follows the look in the plain clips (idle, walk, run, alert), on top of the clip
        if (mode == DarkEarthAnimal.NORMAL || mode == DarkEarthAnimal.ALERT) {
            CoreGeoBone head = getAnimationProcessor().getBone("head");
            EntityModelData data = state.getData(DataTickets.ENTITY_MODEL_DATA);
            if (head != null && data != null) {
                head.setRotX(head.getRotX() + data.headPitch() * DEG * rig.headShare);   // GeckoLib's own sign
                head.setRotY(head.getRotY() + data.netHeadYaw() * DEG * rig.headShare);
                head.resetStateChanges();
            }
        }

        // 2.14.0: every bone moved here is marked as untouched again: GeckoLib puts back only those next frame, and one that its clip
        // does not move (the Gloamstalker's chest, the Grovewalker's jaw) added this up frame by frame to a swinging front half
        // breathing: slow when standing or lying, none in a run
        double speed = e.groundSpeed();
        float amount = speed > 1.5 ? 0.0F : mode == DarkEarthAnimal.REST ? 1.3F : 1.0F;
        if (amount > 0.0F) {
            float s = (float) Math.sin(t / 20.0F * rig.breathRate / 60.0F * Math.PI * 2.0);
            for (int i = 0; i < rig.breathBones.length; i++) {
                CoreGeoBone bone = getAnimationProcessor().getBone(rig.breathBones[i]);
                if (bone != null) {
                    bone.setRotX(bone.getRotX() + rig.breathRotPos[i][0] * DEG * s * amount);
                    bone.setPosY(bone.getPosY() + rig.breathRotPos[i][1] * s * amount);
                    bone.resetStateChanges();
                }
            }
        }

        // twitches (ears, tail tip, jaw): each on its own clock, per individual
        if (mode != DarkEarthAnimal.REST) {
            for (int i = 0; i < rig.twitchBones.length; i++) {
                int lo = rig.twitchEvery[i][0] * 20;
                int span = Math.max(1, (rig.twitchEvery[i][1] - rig.twitchEvery[i][0]) * 20);
                int every = lo + Math.floorMod(id * (17 + i * 13), span);
                float dur = rig.twitchDur[i] * 20.0F;
                float local = (t + id * (5 + i * 11)) % every;
                if (local < dur) {
                    float k = (float) Math.sin(Math.PI * local / dur);
                    CoreGeoBone bone = getAnimationProcessor().getBone(rig.twitchBones[i]);
                    if (bone != null) {
                        bone.setRotX(bone.getRotX() + rig.twitchRot[i][0] * DEG * k);
                        bone.setRotY(bone.getRotY() + rig.twitchRot[i][1] * DEG * k);
                        bone.setRotZ(bone.getRotZ() + rig.twitchRot[i][2] * DEG * k);
                        bone.resetStateChanges();
                    }
                }
            }
        }
    }
}
