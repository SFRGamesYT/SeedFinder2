import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;
import net.minecraft.core.registries.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.*;

// Immutable registry lookups come from one isolated standard world. Each seed
// gets new noise, climate samplers and generation contexts. Never reuse chunks.
class Gate {
    final World template;
    final NoiseBasedChunkGenerator generator;
    final Structure treasure;
    final ForkJoinPool pool;
    final NetherGate nether;
    final int radius=Integer.getInteger("btMax",32);
    final String executable=System.getProperty("nativeExe","cpu.exe");
    Gate(World w,int threads){
        template=w;pool=new ForkJoinPool(threads);
        nether=new NetherGate(w);
        generator=(NoiseBasedChunkGenerator)w.overworld().getChunkSource().getGenerator();
        treasure=w.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(BuiltinStructures.BURIED_TREASURE);
    }
    RandomState noise(long seed){
        return RandomState.create(template.registryAccess().lookupOrThrow(Registries.NOISE),seed,generator.generatorSettings().value());
    }
    String origin(long seed){
        var p=generator.getOrigin(noise(seed));return seed+" "+p.x()+" "+p.z();
    }
    int stage(String line){
        var values=line.split(" ");
        if(values.length==1)return 0;
        if(values.length%3!=1)throw new IllegalArgumentException(line);
        long seed=Long.parseLong(values[0]);RandomState state=null;
        for(int i=1;i<values.length;i+=3){
            if(values[i+2].equals("1"))continue;
            if(state==null)state=noise(seed);
            var climate=state.createClimateSampler(SamplerContext.builder().enableCaches().build());
            var pos=new ChunkPos(Integer.parseInt(values[i]),Integer.parseInt(values[i+1]));
            var ctx=new Structure.GenerationContext(template.registryAccess(),generator,generator.getBiomeSource(),climate,state,
                template.getStructureTemplateManager(),seed,pos,template.overworld(),treasure.biomes()::contains);
            if(treasure.findValidGenerationPoint(ctx).isPresent())return 3;
        }
        return state==null?1:2;
    }
    static List<String> call(String exe,List<String> lines,String... args)throws Exception{
        var cmd=new ArrayList<String>();cmd.add(Path.of(exe).toAbsolutePath().toString());cmd.addAll(List.of(args));
        var proc=new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        var reader=CompletableFuture.supplyAsync(()->proc.inputReader().lines().toList());
        try(var out=proc.outputWriter()){for(String s:lines){out.write(s);out.newLine();}}
        if(proc.waitFor()!=0)throw new IOException(exe+" failed");
        return reader.get();
    }
    record Batch(List<Long> seeds,int total,int placement,int iron,int biome,long originMs,long nativeMs,long biomeMs,long netherMs){}
    record Prepared(List<Long> ids,List<String> origins,List<String> lines,long originNs,long nativeNs){}
    Prepared gpuPrepare(List<Long> ids,String exe)throws Exception{
        long t=System.nanoTime();
        var rows=call(exe,ids.stream().map(String::valueOf).toList(),"seed-window",""+radius);
        if(rows.size()!=ids.size())throw new IOException("incomplete GPU window");
        var origins=new ArrayList<String>(ids.size());
        var lines=new ArrayList<String>(ids.size());
        for(int i=0;i<rows.size();i++){
            String[] fields=rows.get(i).split(" ",4);
            if(fields.length<3||!fields[0].equals(ids.get(i).toString()))throw new IOException("invalid GPU origin");
            origins.add(fields[0]+" "+Integer.parseInt(fields[1])+" "+Integer.parseInt(fields[2]));
            lines.add(fields.length==3?fields[0]:fields[0]+" "+fields[3]);
        }
        // Both kernels run in one process; charge their combined time once.
        return new Prepared(ids,origins,lines,0,System.nanoTime()-t);
    }
    Prepared prepare(List<Long> ids)throws Exception{
        long t=System.nanoTime();
        if(ids.isEmpty())return new Prepared(ids,List.of(),List.of(),0,0);
        if(Path.of(executable).getFileName().toString().equalsIgnoreCase("gpu.exe"))
            return gpuPrepare(ids,executable);
        var origins=pool.submit(()->ids.parallelStream().map(this::origin).toList()).get();
        long t1=System.nanoTime();
        var lines=call(executable,origins,"window",""+radius);
        long t2=System.nanoTime();
        if(lines.size()!=ids.size())throw new IOException("incomplete window");
        if(Boolean.getBoolean("compare")){
            var gpu=gpuPrepare(ids,System.getProperty("gpuExe","gpu.exe"));
            for(int i=0;i<ids.size();i++){
                if(!origins.get(i).equals(gpu.origins.get(i)))
                    throw new AssertionError("origin: Java "+origins.get(i)+" GPU "+gpu.origins.get(i));
                if(!lines.get(i).equals(gpu.lines.get(i)))throw new AssertionError("GPU window "+ids.get(i));
            }
        }
        return new Prepared(ids,origins,lines,t1-t,t2-t1);
    }
    Batch scan(List<Long> ids)throws Exception{return scan(prepare(ids));}
    Batch scan(Prepared ready)throws Exception{
        var ids=ready.ids;var origins=ready.origins;var lines=ready.lines;
        long t2=System.nanoTime();
        int[] stages=pool.submit(()->lines.parallelStream().mapToInt(this::stage).toArray()).get();
        long t3=System.nanoTime();
        if(Boolean.getBoolean("netherGate")){
            // Fortress generation uses mutable vanilla piece weights. Keep it
            // single threaded and do not overlap with full world generation.
            for(int i=0;i<ids.size();i++)if(stages[i]==3){
                String[] fields=origins.get(i).split(" ");
                if(nether.possible(ids.get(i),Integer.parseInt(fields[1]),Integer.parseInt(fields[2])))stages[i]=4;
            }
        }
        int placement=0,iron=0,biome=0;var keep=new ArrayList<Long>();
        for(int i=0;i<ids.size();i++){
            if(!lines.get(i).split(" ",2)[0].equals(ids.get(i).toString()))throw new IOException("out of order");
            if(stages[i]>0)placement++;
            if(stages[i]>1)iron++;
            if(stages[i]>=3)biome++;
            if(stages[i]>=(Boolean.getBoolean("netherGate")?4:3))keep.add(ids.get(i));
        }
        return new Batch(keep,ids.size(),placement,iron,biome,ready.originNs/1000000,ready.nativeNs/1000000,(t3-t2)/1000000,(System.nanoTime()-t3)/1000000);
    }
    void finish()throws Exception{pool.shutdown();template.finish();}
    public static void main(String[] args){
        try{
            World.boot();
            var gate=new Gate(World.open(0),Integer.getInteger("threads",8));
            var ids=Files.readAllLines(Path.of(args[0])).stream().map(Long::valueOf).toList();
            var b=gate.scan(ids);System.out.println("fixture "+b);
            Files.write(Path.of(args[1]),b.seeds.stream().map(String::valueOf).toList());
            System.clearProperty("compare");
            if(args.length>2){
                int size=Integer.parseInt(args[2]);
                for(long start=-600000000;start< -600000000+size;start+=4096){
                    var batch=gate.scan(LongStream.range(start,Math.min(start+4096,-600000000L+size)).boxed().toList());
                    System.out.println("fixed "+batch);
                }
            }
            gate.finish();World.finishResources();System.exit(0);
        }catch(Throwable t){t.printStackTrace();System.exit(1);}
    }
}
