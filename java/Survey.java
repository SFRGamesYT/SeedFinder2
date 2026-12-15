import com.google.gson.Gson;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement.FrequencyReductionMethod;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

class Survey {
    static final Gson json=new Gson();
    static final Method candidate=World.method(PlayerSpawnFinder.class,"getLevelRespawnPos");
    static final Method fits=World.method(PlayerSpawnFinder.class,"noCollisionNoLiquid");
    final World world;
    final long seed;
    final ServerLevel ow,nether;
    final BlockPos spawn;
    final List<BlockPos> starts=new ArrayList<>(),treasures=new ArrayList<>();
    final Map<String,Object> row=new LinkedHashMap<>();
    final Map<BlockPos,Map<String,Object>> chests=new HashMap<>();
    final int btMax=Integer.getInteger("btMax",32),playerMax=Integer.getInteger("playerMax",40);
    final int entryMax=Integer.getInteger("entryMax",96),woodMax=Integer.getInteger("woodMax",64);
    final int lavaMax=Integer.getInteger("lavaMax",8);
    final List<Integer> obs=new ArrayList<>(),pearls=new ArrayList<>();
    static String xyz(BlockPos p){return p.getX()+" "+p.getY()+" "+p.getZ();}
    static double dist(BlockPos a,BlockPos b){return Math.hypot(a.getX()-b.getX(),a.getZ()-b.getZ());}
    static double round(double d){return Math.round(d*100)/100.;}
    static Map<String,Object> data(Object... items){
        var m=new LinkedHashMap<String,Object>();
        for(int i=0;i<items.length;i+=2)m.put((String)items[i],items[i+1]);
        return m;
    }
    Survey(World w){
        world=w;ow=w.overworld();nether=w.getLevel(Level.NETHER);seed=ow.getSeed();spawn=w.getRespawnData().pos();
        row.put("seed",Long.toString(seed));row.put("spawn",xyz(spawn));
    }
    Map<String,Object> chest(ServerLevel l,BlockPos pos,ChestBlockEntity c){
        if(chests.containsKey(pos))return chests.get(pos);
        var table=c.getLootTable();var key=table==null?"unknown":table.identifier().getPath();
        var m=data("pos",xyz(pos),"table",key,"rng",Long.toString(c.getLootTableSeed()));
        c.unpackLootTable(null);
        for(int i=0;i<c.getContainerSize();i++){
            var item=c.getItem(i); if(item.isEmpty())continue;
            String name=BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
            m.merge(name,item.getCount(),(a,b)->(int)a+(int)b);
        }
        chests.put(pos,m);return m;
    }
    double far(BlockPos p){
        double d=dist(p,spawn);
        for(var s:starts)d=Math.max(d,dist(p,s));
        return d;
    }
    void barter()throws Exception {
        var pig=new Piglin(EntityTypes.PIGLIN,nether);
        var rolls=new ArrayList<String>();
        int p=0,o=0,first=0;
        obs.add(0);pearls.add(0);
        for(int i=1;p<16||o<20;i++){
            var stack=Oracle.response(pig);
            if(stack.getItem()==Items.ENDER_PEARL){p+=stack.getCount();rolls.add(i+"x"+stack.getCount());}
            if(stack.getItem()==Items.OBSIDIAN)o+=stack.getCount();
            if(p>=16&&first==0)first=i;
            obs.add(o);pearls.add(p);
        }
        row.put("to16",first);row.put("barterOnly",obs.size()-1);row.put("pearlRolls",String.join(" ",rolls));
        var obRolls=new ArrayList<Integer>();
        for(int i=1;i<obs.size();i++)if(!obs.get(i).equals(obs.get(i-1)))obRolls.add(i);
        row.put("obsidianRolls",obRolls);
    }
    List<BlockPos> placements(){
        var attempts=new ArrayList<BlockPos>();
        for(int x=(spawn.getX()-btMax)>>4;x<=(spawn.getX()+btMax)>>4;x++)
        for(int z=(spawn.getZ()-btMax)>>4;z<=(spawn.getZ()+btMax)>>4;z++){
            var p=new BlockPos(x*16+9,0,z*16+9);
            if(dist(p,spawn)<=btMax&&FrequencyReductionMethod.LEGACY_TYPE_2.shouldGenerate(seed,0,x,z,.01f))attempts.add(p);
        }
        return attempts;
    }
    boolean treasure(List<BlockPos> attempts)throws Exception{
        int r=ow.getGameRules().get(GameRules.RESPAWN_RADIUS);
        for(int x=spawn.getX()-r;x<=spawn.getX()+r;x++)for(int z=spawn.getZ()-r;z<=spawn.getZ()+r;z++){
            var p=(BlockPos)candidate.invoke(null,ow,x,z);
            if(p!=null&&(boolean)fits.invoke(null,ow,p))starts.add(p.immutable());
        }
        row.put("validStarts",starts.size());row.put("radius",r);
        var loot=new ArrayList<Map<String,Object>>();row.put("treasure",loot);
        for(var p:attempts){
            int x=p.getX()>>4,z=p.getZ()>>4;
            for(var pos:ow.getChunk(x,z).getBlockEntitiesPos()){
                if(pos.getX()!=p.getX()||pos.getZ()!=p.getZ())continue;
                if(ow.getBlockEntity(pos) instanceof ChestBlockEntity c&&BuiltInLootTables.BURIED_TREASURE.equals(c.getLootTable())){
                    var m=chest(ow,pos,c);loot.add(m);
                    m.put("spawnDistance",round(dist(pos,spawn)));m.put("maxDistance",round(far(pos)));
                    if(far(pos)<=playerMax&&(int)m.getOrDefault("iron_ingot",0)>=7)treasures.add(pos.immutable());
                }
            }
        }
        if(treasures.isEmpty()){
            row.put("status",loot.isEmpty()?"no generated treasure in spawn radius":loot.stream().noneMatch(m->(int)m.getOrDefault("iron_ingot",0)>=7)?"under 7 iron":"player distance");
            return false;
        }
        row.put("status","treasure verified");return true;
    }
    void run()throws Exception{run(false);}
    void run(boolean range)throws Exception{
        // The same placement test now runs immediately after world spawn.
        // List surveys keep every diagnostic even when no placement is possible.
        var attempts=placements();
        row.put("placementAttempts",attempts.size());
        if(range&&attempts.isEmpty()){
            row.put("status","no generated treasure in spawn radius");
            return;
        }
        barter();
        if(!treasure(attempts))return;
        explore();
    }
    void explore()throws Exception{
        var surface=new Surface(this);
        surface.scan();
        new Below(this).scan();
        row.put("exitComparison",surface.exits.check());
    }
    static void mainRun(String[] args)throws Exception{
        World.boot();
        if(Boolean.parseBoolean(System.getProperty("sharedResources","true")))World.preload();
        try(var writer=Files.newBufferedWriter(Path.of(args[1]),StandardOpenOption.CREATE_NEW)){
            for(var line:Files.readAllLines(Path.of(args[0]))){
                if(line.isBlank())continue;
                if(args.length>2&&Files.exists(Path.of(args[2])))break;
                if(Path.of(".").toFile().getUsableSpace()<2_147_483_648L)throw new IOException("Disk space below 2 GiB");
                long t=System.nanoTime();var w=World.open(Long.parseLong(line.strip()));
                var s=new Survey(w);s.run();
                w.finish();
                s.row.put("seconds",round((System.nanoTime()-t)/1e9));
                writer.write(json.toJson(s.row));writer.newLine();writer.flush();
                System.out.println("DONE "+s.seed+" "+s.row.get("status")+" "+s.row.get("seconds")+"s");
            }
        }
    }
    public static void main(String[] args){
        try{mainRun(args);World.finishResources();System.exit(0);}catch(Throwable e){e.printStackTrace();System.exit(1);}
    }
}
