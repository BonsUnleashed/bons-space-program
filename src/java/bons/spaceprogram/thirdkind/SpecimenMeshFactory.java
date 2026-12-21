package bons.spaceprogram.thirdkind;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.*;
import software.bernie.geckolib.loading.json.raw.*;
import software.bernie.geckolib.loading.object.*;

/** Reload-time native mesh baking, retaining smooth vertex normals. Legacy geometry remains valid. */
public final class SpecimenMeshFactory implements BakedModelFactory {
    public static final SpecimenMeshFactory INSTANCE=new SpecimenMeshFactory();
    private static final Map<GeoCube,float[]> NORMALS=Collections.synchronizedMap(new WeakHashMap<>());
    /** L6-12 (2.6.12): set once any geo file brought a poly mesh. None does today, so the renderer's lookup (a synchronized
     *  map, for every cube of every creature in every pass) is skipped until one does. */
    private static volatile boolean any;
    public static float[] normals(GeoCube cube){return any?NORMALS.get(cube):null;}
    public static void register(){BakedModelFactory.register(XenoMod.ID,INSTANCE);}
    @Override public BakedGeoModel constructGeoModel(GeometryTree tree){
        BakedGeoModel model=DEFAULT_FACTORY.constructGeoModel(tree);
        for(BoneStructure bone:tree.topLevelBones().values())append(bone,model,tree.properties());return model;
    }
    private void append(BoneStructure structure,BakedGeoModel model,ModelProperties properties){
        PolyMesh mesh=structure.self().polyMesh();
        if(mesh!=null){
            ArrayList<GeoQuad> quads=new ArrayList<>();double[] positions=mesh.positions(),normals=mesh.normals(),uvs=mesh.uvs();
            if(mesh.polysUnion()==null)throw new IllegalArgumentException("Missing specimen polygons");
            float[] smooth=new float[mesh.polysUnion().union().length*12];int offset=0;
            for(double[][] polygon:mesh.polysUnion().union()){
                if(polygon.length!=3&&polygon.length!=4)throw new IllegalArgumentException("Specimen faces must be triangles or quads");
                GeoVertex[] vertices=new GeoVertex[4];Vector3f first=null;
                for(int i=0;i<4;i++){
                    double[] indices=polygon[polygon.length==3?(i<3?2-i:0):3-i];
                    int p=(int)indices[0]*3,n=(int)indices[1]*3,u=(int)indices[2]*2;
                    float tu=(float)uvs[u],tv=(float)uvs[u+1];if(!Boolean.TRUE.equals(mesh.normalizedUVs())){tu/=properties.textureWidth();tv/=properties.textureHeight();}
                    vertices[i]=new GeoVertex(new Vector3f((float)-positions[p]/16,(float)positions[p+1]/16,(float)positions[p+2]/16),tu,tv);
                    smooth[offset++]=(float)-normals[n];smooth[offset++]=(float)normals[n+1];smooth[offset++]=(float)normals[n+2];
                    if(first==null)first=new Vector3f((float)-normals[n],(float)normals[n+1],(float)normals[n+2]);
                }
                quads.add(new GeoQuad(vertices,first,Direction.UP));
            }
            GeoCube cube=new GeoCube(quads.toArray(GeoQuad[]::new),Vec3.f_82478_,Vec3.f_82478_,new Vec3(1,1,1),0,false);
            NORMALS.put(cube,smooth);any=true;model.getBone(structure.self().name()).orElseThrow().getCubes().add(cube);
        }
        for(BoneStructure child:structure.children().values())append(child,model,properties);
    }
    @Override public GeoBone constructBone(BoneStructure structure,ModelProperties properties,GeoBone parent){return DEFAULT_FACTORY.constructBone(structure,properties,parent);}
    @Override public GeoCube constructCube(Cube cube,ModelProperties properties,GeoBone bone){return DEFAULT_FACTORY.constructCube(cube,properties,bone);}
}
