package bons.spaceprogram.species7.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * 2.6.18 (space sweep 7, lane models, A11 e and A13 e): GeckoLib's defaulted entity model plus
 * <ul>
 *   <li>the distance switch the menagerie's CreatureRenderer already has: {@code geo/entity/<id>.geo.json} close by,
 *       {@code <id>_lod1} beyond {@code near} blocks, {@code <id>_lod2} beyond {@code far} (each LOD file only when it is
 *       loaded, else the full model), measured from the camera like CreatureRenderer does;</li>
 *   <li>five patterns: {@code textures/entity/<id>.png}, {@code _v1} .. {@code _v4} (whichever exist), one per
 *       individual, picked from its UUID (synced with the entity, so every client and every reload agrees; nothing
 *       new is saved or sent).</li>
 * </ul>
 * Used for Europa's five (their renderers are built in EuropaClient; the lane's patch swaps DefaultedEntityGeoModel for
 * this class) and the lane's own species. Client only.
 */
public class FarGeoModel<T extends Entity & GeoAnimatable> extends DefaultedEntityGeoModel<T> {
    private final ResourceLocation[] geo;
    private final String texturePath;
    private final String namespace;
    private final double near, far;
    private ResourceLocation[] patterns;
    private static final Map<ResourceLocation, Boolean> PRESENT = new HashMap<>();

    public FarGeoModel(ResourceLocation id, double near, double far) {
        super(id);
        this.namespace = id.m_135827_();
        String p = id.m_135815_();
        this.geo = new ResourceLocation[]{new ResourceLocation(namespace, "geo/entity/" + p + ".geo.json"),
                new ResourceLocation(namespace, "geo/entity/" + p + "_lod1.geo.json"),
                new ResourceLocation(namespace, "geo/entity/" + p + "_lod2.geo.json")};
        this.texturePath = "textures/entity/" + p;
        this.near = near;
        this.far = far;
    }

    /** Camera distance in blocks (Vec3.distanceTo, as CreatureRenderer measures it). */
    public static double cameraDistance(Entity e) {
        return Minecraft.m_91087_().f_91063_.m_109153_().m_90583_().m_82554_(e.m_20182_());
    }

    public int lod(T e) {
        double d = cameraDistance(e);
        return d > far ? 2 : d > near ? 1 : 0;
    }

    @Override
    public ResourceLocation getModelResource(T e) {
        int lod = lod(e);
        while (lod > 0 && !GeckoLibCache.getBakedModels().containsKey(geo[lod])) {
            lod--;
        }
        return geo[lod];
    }

    private static boolean present(ResourceLocation id) {
        return PRESENT.computeIfAbsent(id, k -> Minecraft.m_91087_().m_91098_().m_213713_(k).isPresent());
    }

    private static int generation;
    private int seen = -1;

    /** Resource reloads may add or remove patterns (the species7 client setup calls this on every reload). */
    public static void forget() {
        PRESENT.clear();
        generation++;
    }

    @Override
    public ResourceLocation getTextureResource(T e) {
        if (patterns == null || seen != generation) {
            seen = generation;
            var list = new java.util.ArrayList<ResourceLocation>();
            list.add(new ResourceLocation(namespace, texturePath + ".png"));
            for (int i = 1; i <= 4; i++) {
                ResourceLocation v = new ResourceLocation(namespace, texturePath + "_v" + i + ".png");
                if (!present(v)) {
                    break;
                }
                list.add(v);
            }
            patterns = list.toArray(ResourceLocation[]::new);
        }
        return patterns[pattern(e.m_20148_(), patterns.length)];
    }

    /** The pattern index of an individual: a stable hash of its UUID. */
    public static int pattern(UUID id, int count) {
        long h = id.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ id.getLeastSignificantBits();
        h ^= h >>> 29;
        return (int) Math.floorMod(h, (long) Math.max(1, count));
    }
}
