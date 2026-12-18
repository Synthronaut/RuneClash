import com.displee.cache.CacheLibrary;
import net.runelite.cache.definitions.loaders.ModelLoader;
import net.runelite.cache.definitions.loaders.ObjectLoader;
import java.util.*;

public class CheckCitadel {
    // The bundled cache tool is newer than client 228. Its type 2/3 reader
    // expects a face-offset presence byte immediately before the footer.
    // Adapt only the temporary input to the verifier. The game uses raw 228.
    private static byte[] forReader(byte[] data) {
        int last=data[data.length-1];
        if(data[data.length-2]!=-1 || (last!=-2 && last!=-3))return data;
        int pos=data.length-(last==-2?23:26);
        byte[] padded=Arrays.copyOf(data,data.length+1);
        System.arraycopy(data,pos,padded,pos+1,data.length-pos);
        padded[pos]=0;
        return padded;
    }
    public static void main(String[] args) throws Exception {
        var cache = new CacheLibrary("../alter/data/castle-cache-v8",false,null);
        var objects = new ObjectLoader().configureForRevision(228);
        var models = new ModelLoader();
        var ids = new ArrayList<>(List.of(4409,585,587,1116,9189,9192,7138,2440,10658,1104));
        for(int i=15460;i<=15481;i++)if(i!=15468 && i!=15469)ids.add(i);
        for(int i=56080;i<=56095;i++)ids.add(i);
        int count=0;
        try {
            for(int id:ids) {
                var o=objects.load(id,cache.data(2,6,id));
                int n=0,h=0,w=0;
                for(int m:o.getObjectModels()){
                    var model=models.load(m,forReader(cache.data(7,m,0)));
                    if(model.faceCount<=0||model.vertexCount<=0)throw new AssertionError("Empty mesh "+m);
                    n+=model.faceCount;
                    h=Math.max(h,-Arrays.stream(model.vertexY).min().orElseThrow());
                    w=Math.max(w,Arrays.stream(model.vertexX).max().orElseThrow()-Arrays.stream(model.vertexX).min().orElseThrow());
                    count++;
                }
                if(id>=15460 && (w<50 || h<15 || n>6000))throw new AssertionError("Check dimensions of "+id+" w="+w+" h="+h);
                if(args.length>0)System.out.println(id+" "+o.getName()+" "+o.getSizeX()+"x"+o.getSizeY()+" width "+w+" height "+h+" faces "+n);
            }
        } finally {cache.close();}
        System.out.println("RuneLite decoded "+ids.size()+" citadel objects and "+count+" model references.");
    }
}
