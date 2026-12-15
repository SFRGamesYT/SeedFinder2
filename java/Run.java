import com.google.gson.*;
import java.io.*;
import java.math.BigInteger;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

public class Run {
    final Path dir,stopFile,commits;
    final String fingerprint;
    final LinkedHashMap<Long,Report.Summary> results=new LinkedHashMap<>();
    final List<Long> list;
    final int limit=Integer.getInteger("limit",0),batch=Integer.getInteger("batch",1024),gear=Integer.getInteger("gear",0),cap=Integer.getInteger("cap",0);
    final int threads=Integer.getInteger("threads",8);
    final int parallelism=Integer.getInteger("verifyParallel",1);
    final String exe=System.getProperty("nativeExe","cpu.exe");
    final long first,end;
    int hits=0;
    long next;
    final List<String> history=new ArrayList<>();
    final long began=System.nanoTime();
    long sessionStart;
    Run(String[] a)throws Exception{
        dir=Path.of(a[0]);fingerprint=a[1];stopFile=dir.getParent().resolve("pause.request");
        commits=Files.createDirectories(dir.resolve("commits"));
        if(a.length==3){
            var unique=new LinkedHashSet<Long>();
            for(var line:Files.readAllLines(Path.of(a[2]))){
                var v=line.strip().replace("\ufeff","");
                if(!v.isBlank())unique.add(Long.parseLong(v));
            }
            list=new ArrayList<>(unique);first=0;end=list.size();
        }else{list=null;first=Long.parseLong(a[2]);end=Long.parseLong(a[3]);}
        if(first>end||batch<1||batch>16384||gear<0||cap<0||cap>100000||threads<1||threads>64||limit<0||parallelism<1||parallelism>8)throw new IllegalArgumentException("invalid limits");
        next=first;
    }
    boolean limited(){return limit>0&&hits>=limit;}
    long until(long from){return Math.min(end,from>Long.MAX_VALUE-batch?Long.MAX_VALUE:from+batch);}
    Gate.Prepared prepare(Gate g,long from)throws Exception{
        long stop=until(from);
        var ids=cap>0?Gate.call(exe,List.of(),"cap",""+from,""+(stop-from),""+cap).stream().map(Long::valueOf).toList()
                :LongStream.range(from,stop).boxed().toList();
        return g.prepare(ids);
    }
    void accept(JsonObject m){
        var row=Report.rank(m,gear);
        if(results.putIfAbsent(row.seed(),row)!=null)throw new IllegalStateException("duplicate committed seed "+row.seed());
        if(row.reason().equals("candidate"))hits++;
    }
    JsonObject verify(long seed)throws Exception{
        long ts=System.nanoTime();
        var w=World.open(seed);
        try{
            var s=new Survey(w);s.run(list==null);
            s.row.put("seconds",Report.r((System.nanoTime()-ts)/1e9));
            return Survey.json.toJsonTree(s.row).getAsJsonObject();
        }finally{w.finish();}
    }
    void load()throws Exception{
        var fp=dir.resolve("fingerprint.txt");
        if(!Files.exists(fp)){
            try(var paths=Files.list(commits)){if(paths.findAny().isPresent())throw new IOException("Missing fingerprint");}
            Report.atomic(fp,fingerprint+"\n");
        }
        if(!Files.readString(fp).strip().equals(fingerprint))throw new IOException("Profile, binary inputs, list or source changed. Use a new run name.");
        try(var stream=Files.list(commits)){
            var paths=stream.filter(p->p.toString().endsWith(".done")).sorted(Comparator.comparingLong(p->Long.parseLong(p.getFileName().toString().replace(".done","")))).toList();
            for(var p:paths){
                var obj=JsonParser.parseString(Files.readString(p)).getAsJsonObject();
                if(obj.get("from").getAsLong()!=next||!Report.str(obj,"fingerprint").equals(fingerprint))throw new IOException("Non-contiguous or incompatible journal");
                for(var m:Report.list(obj,"observations"))accept(m);
                next=obj.get("next").getAsLong();history.add(Report.str(obj,"timing"));
            }
        }
        if(next<first||next>end)throw new IOException("checkpoint outside range");
        sessionStart=next;
    }
    void output(String state)throws Exception{
        Report.write(dir,results.values());
        Report.atomic(dir.resolve("timing.csv"),"from,committedNext,examined,afterTradeProfile,placement,iron,biome,afterNether,worlds,originMs,nativeMs,biomeMs,netherMs,verifyMs,batchMs\n"+Report.lines(history));
        Report.atomic(dir.resolve("next.txt"),next+"\n");
        double elapsed=(System.nanoTime()-began)/1e9;
        double speed=BigInteger.valueOf(next).subtract(BigInteger.valueOf(sessionStart)).doubleValue()/elapsed;
        double left=BigInteger.valueOf(end).subtract(BigInteger.valueOf(next)).doubleValue();
        String msg=state+" | "+(list==null?"seed ":"list index ")+next+" of "+end+" exclusive | candidates "+hits+" | "+Report.r(speed)+" seeds/s | ETA "+(left==0?"0":speed>0?Math.round(left/speed)+"s":"pending");
        Report.atomic(dir.resolve("status.txt"),msg+"\n");System.out.println(msg);
    }
    void run()throws Exception{
        load();
        if(next==end||limited()){output(next==end?"complete":"match limit");return;}
        output("starting");
        World.boot();
        Gate gate=list==null?new Gate(World.open(0),threads):null;
        // Retain each worker's per-thread registries across batches. All its
        // worlds finish before the next batch touches fortress generation.
        try(var workers=Executors.newFixedThreadPool(parallelism,Thread.ofPlatform().name("verify-",1).factory())){
            batches(gate,workers);
        }finally{
            if(gate!=null)gate.finish();
            World.finishResources();
        }
        output(next==end?"complete":limited()?"match limit":Files.exists(stopFile)?"paused":"low disk");
    }
    void batches(Gate gate,ExecutorService workers)throws Exception{
        // At most one speculative native batch. No world generation, mutable
        // fortress pieces or checkpoint writes are permitted in the producer.
        FutureTask<Gate.Prepared> future=null;
        while(next<end&&!limited()&&!Files.exists(stopFile)){
            if(dir.toFile().getUsableSpace()<2147483648L){output("low disk");break;}
            long t=System.nanoTime(),from=next;
            long until=until(next);
            Gate.Batch b;
            if(list!=null){
                var seeds=list.subList((int)next,(int)until);
                b=new Gate.Batch(seeds,seeds.size(),-1,-1,-1,0,0,0,0);
            }else{
                b=gate.scan(future==null?prepare(gate,from):future.get());
                future=null;
                if(until<end&&exe.endsWith("gpu.exe")&&!Files.exists(stopFile)){
                    future=new FutureTask<>(()->prepare(gate,until));
                    Thread.ofPlatform().name("bounded GPU producer").start(future);
                }
            }
            long verify=System.nanoTime();var observations=new ArrayList<JsonObject>();
            int worlds=0;long cursor=from;
            int par=Math.max(1,Math.min(parallelism,b.seeds().size()));
            if(par==1){
                for(long seed:b.seeds()){
                    if(Files.exists(stopFile)||limited())break;
                    if(dir.toFile().getUsableSpace()<2147483648L)throw new IOException("low disk");
                    var m=verify(seed);
                    worlds++;cursor=list!=null?cursor+1:seed+1;
                    if(list!=null||m.has("entries")){
                        observations.add(m);accept(m);
                    }
                    System.out.println("world "+seed+" "+m.get("status")+" "+m.get("seconds")+"s");
                }
            }else{
                var seeds=b.seeds();
                var pending=new ArrayDeque<Future<JsonObject>>();
                int submitted=0;
                boolean halt=false;
                while(worlds<seeds.size()){
                    // Every in-flight world might qualify. Reserve its slot
                    // before submission so a hit cannot overrun the checkpoint.
                    int capacity=limit==0?par:Math.min(par,limit-hits);
                    while(!halt&&pending.size()<capacity&&submitted<seeds.size()){
                        if(Files.exists(stopFile)){halt=true;break;}
                        if(dir.toFile().getUsableSpace()<2147483648L)throw new IOException("low disk");
                        final long seed=seeds.get(submitted++);
                        pending.add(workers.submit(()->verify(seed)));
                    }
                    if(pending.isEmpty())break;
                    JsonObject m;
                    try{m=pending.remove().get();}
                    catch(ExecutionException e){var c=e.getCause();if(c instanceof Exception x)throw x;if(c instanceof Error x)throw x;throw e;}
                    long seed=Long.parseLong(m.get("seed").getAsString());
                    worlds++;cursor=list!=null?cursor+1:seed+1;
                    if(list!=null||m.has("entries")){
                        observations.add(m);accept(m);
                    }
                    System.out.println("world "+seed+" "+m.get("status")+" "+m.get("seconds")+"s");
                }
            }
            if(worlds==b.seeds().size())cursor=until;
            if(cursor==from)break;
            String timing=Report.csv(from,cursor,until-from,b.total(),b.placement(),b.iron(),b.biome(),b.seeds().size(),worlds,
                b.originMs(),b.nativeMs(),b.biomeMs(),b.netherMs(),(System.nanoTime()-verify)/1000000,(System.nanoTime()-t)/1000000);
            var event=Survey.data("from",""+from,"next",""+cursor,"fingerprint",fingerprint,"timing",timing,"observations",observations);
            var file=commits.resolve(from+".done");if(Files.exists(file))throw new IOException("Journal collision");
            Report.atomic(file,Survey.json.toJson(event));
            history.add(timing);next=cursor;output("running");
        }
        if(future!=null)future.get();
    }
    public static void main(String[] args){
        try{
            var root=Path.of(args[0]).getParent();
            try(var channel=FileChannel.open(root.resolve("worker.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);var lock=channel.tryLock()){
                if(lock==null)throw new IOException("Another worker is running");
                var job=new Run(args);
                Files.deleteIfExists(job.stopFile);
                Report.atomic(root.resolve("active.txt"),job.dir.getFileName().toString()+"\n");
                job.run();
            }
            System.exit(0);
        }catch(Throwable ex){ex.printStackTrace();System.exit(1);}
    }
}
