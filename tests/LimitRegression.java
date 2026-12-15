import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

// Replay freshly surveyed rows to exercise the real scheduler, ranking and
// journal without generating a second, potentially different set of worlds.
class LimitRegression {
    public static void main(String[] args)throws Exception{
        var rows=new HashMap<Long,JsonObject>();
        for(String line:Files.readAllLines(Path.of("generated.jsonl"))){
            var row=JsonParser.parseString(line).getAsJsonObject();
            rows.put(row.get("seed").getAsLong(),row);
        }
        var candidates=Files.readAllLines(Path.of("reports/seeds.txt"));
        if(candidates.size()<2)throw new AssertionError("need two ranked candidates to test resume");
        Path dir=Path.of("limit-test").toAbsolutePath();
        String[] config={dir.toString(),"limit-replay","reports/seeds.txt"};
        System.setProperty("verifyParallel","4");
        for(int limit:new int[]{1,0}){
            System.setProperty("limit",""+limit);
            var run=new Run(config){
                @Override JsonObject verify(long seed){return rows.get(seed);}
            };
            run.load();
            if(run.next!=(limit==1?0:1))throw new AssertionError("incorrect resume position");
            try(var pool=Executors.newFixedThreadPool(run.parallelism)){run.batches(null,pool);}
            int stop=limit==1?1:candidates.size();
            if(run.next!=stop||run.hits!=stop||!Files.readAllLines(dir.resolve("seeds.txt")).equals(candidates.subList(0,stop)))
                throw new AssertionError("match limit or resumed output differs");
        }
        System.out.println("PASS four-worker limit and ordered resume");
    }
}
