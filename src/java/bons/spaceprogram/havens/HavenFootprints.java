package bons.spaceprogram.havens;
import com.google.gson.*;
import java.io.InputStreamReader;
public final class HavenFootprints {
    public static final JsonObject LAYOUT=JsonParser.parseReader(new InputStreamReader(HavenFootprints.class.getResourceAsStream("/haven-footprints.json"))).getAsJsonObject();
    private static final java.util.Map<String,int[][]> SPREAD=new java.util.concurrent.ConcurrentHashMap<>();
    private HavenFootprints(){}
    /**
     * 2.6.12 (space sweep 6 L3-i8): a planet's footprint cells (local x, z), spread-out cells first: the four extremes, then
     * every 8th, 4th and 2nd cell of the grid, then the rest. SteepHavenMixin rejects a site at the first cell that fails
     * and accepts only when every cell passes, so the order never changes its answer; a steep candidate (most of them) now
     * fails after a few noise columns instead of up to two per cell of the whole footprint (about 1,000 per candidate,
     * /locate included).
     */
    public static int[][] spread(String planet){
        return SPREAD.computeIfAbsent(planet,p->{
            var cells=LAYOUT.getAsJsonObject(p).getAsJsonArray("footprint");
            int[][] out=new int[cells.size()][];
            for(int i=0;i<out.length;i++){var a=cells.get(i).getAsJsonArray();out[i]=new int[]{a.get(0).getAsInt(),a.get(1).getAsInt()};}
            int[] ext=new int[4];   // indices of min x, max x, min z, max z
            for(int i=1;i<out.length;i++){
                if(out[i][0]<out[ext[0]][0])ext[0]=i;
                if(out[i][0]>out[ext[1]][0])ext[1]=i;
                if(out[i][1]<out[ext[2]][1])ext[2]=i;
                if(out[i][1]>out[ext[3]][1])ext[3]=i;
            }
            Integer[] order=new Integer[out.length];
            int[] rank=new int[out.length];
            for(int i=0;i<out.length;i++){
                order[i]=i;int x=out[i][0],z=out[i][1];
                rank[i]=(x&7)==0&&(z&7)==0?1:(x&3)==0&&(z&3)==0?2:(x&1)==0&&(z&1)==0?3:4;
            }
            for(int e:ext)rank[e]=0;
            java.util.Arrays.sort(order,java.util.Comparator.comparingInt((Integer i)->rank[i]).thenComparingInt(i->i));
            int[][] sorted=new int[out.length][];
            for(int i=0;i<out.length;i++)sorted[i]=out[order[i]];
            return sorted;
        });
    }
}
