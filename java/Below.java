import java.util.*;
import java.util.concurrent.*;
import java.lang.reflect.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pools.*;
import net.minecraft.world.level.levelgen.structure.placement.*;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.piglin.*;

class Below {
    static final Method local=World.method(StructurePiece.class,"getWorldPos");
    static final Method future=World.method(ServerChunkCache.class,"getChunkFutureMainThread");
    static void prefetch(ServerLevel l,int x0,int z0,int x1,int z1)throws Exception{
        var cache=l.getChunkSource();
        List<CompletableFuture<?>> requests=new ArrayList<>();
        for(int x=x0>>4;x<=x1>>4;x++)for(int z=z0>>4;z<=z1>>4;z++)
            requests.add((CompletableFuture<?>)future.invoke(cache,x,z,ChunkStatus.FULL,true));
        var all=CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new));
        while(!all.isDone())if(!cache.pollTask())java.util.concurrent.locks.LockSupport.parkNanos(50000);
        all.join();
    }
    static String label(StructurePiece pc){
        if(pc instanceof PoolElementStructurePiece p&&p.getElement() instanceof SinglePoolElement e)
            return e.getTemplateLocation().getPath().replace("bastion/","");
        return pc.getClass().getSimpleName();
    }
    static String box(BoundingBox b){
        return b.minX()+" "+b.minY()+" "+b.minZ()+" "+b.maxX()+" "+b.maxY()+" "+b.maxZ();
    }
    final Survey s;
    final ServerLevel n;
    final ArrayList<Object> bastions=new ArrayList<>(),spawners=new ArrayList<>();
    final List<BlockPos> confirmed=new ArrayList<>();
    Below(Survey s){this.s=s;n=s.nether;}
    static int delta(int x,int lo,int hi){return Math.max(0,Math.max(x-hi,lo-x));}
    static double distance(BlockPos p,BoundingBox b){return Math.hypot(delta(p.getX(),b.minX(),b.maxX()),delta(p.getZ(),b.minZ(),b.maxZ()));}
    void scan()throws Exception{
        var projection=new BlockPos(s.spawn.getX()>>3,64,s.spawn.getZ()>>3);
        var spread=new RandomSpreadStructurePlacement(27,4,RandomSpreadType.LINEAR,30084232);
        var starts=new ArrayList<StructureStart>();
        int rx=Math.floorDiv(projection.getX(),432),rz=Math.floorDiv(projection.getZ(),432);
        for(int a=rx-2;a<=rx+2;a++)for(int b=rz-2;b<=rz+2;b++){
            var c=spread.getPotentialStructureChunk(s.seed,a*27,b*27);
            if(Survey.dist(c.getWorldPosition(),projection)>720+s.entryMax/8.)continue;
            var chunk=n.getChunk(c.x(),c.z(),ChunkStatus.STRUCTURE_STARTS,true);
            for(var st:chunk.getAllStarts().values())if(st.isValid())starts.add(st);
        }
        var registry=n.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var fort=new ArrayList<BlockPos>();
        var bounds=new ArrayList<BoundingBox>();
        for(var st:starts){
            String type=registry.getKey(st.getStructure()).getPath();
            var bb=st.getBoundingBox();
            if(type.equals("bastion_remnant")&&distance(projection,bb)<=120+s.entryMax/8.){
                bounds.add(bb);bastion(st,bb);
            }
            if(type.equals("fortress"))for(var pc:st.getPieces())if(pc instanceof NetherFortressPieces.MonsterThrone)
                fort.add(((BlockPos)local.invoke(pc,3,5,5)).immutable());
        }
        for(var pos:fort){
            if(bounds.stream().noneMatch(b->distance(pos,b)<=200))continue;
            boolean blaze=false;
            if(n.getBlockEntity(pos) instanceof SpawnerBlockEntity sp){
                var mob=sp.getSpawner().getOrCreateDisplayEntity(n,pos);
                blaze=mob!=null&&mob.getType()==EntityTypes.BLAZE;
            }
            if(blaze)confirmed.add(pos);
            spawners.add(Survey.data("pos",Survey.xyz(pos),"blaze",blaze));
        }
        s.row.put("bastions",bastions);s.row.put("spawners",spawners);
        s.row.put("thronePieces",fort.size());
    }
    void bastion(StructureStart st,BoundingBox bb)throws Exception {
        var pieces=new ArrayList<Object>();
        var gold=new TreeMap<String,Integer>();
        var loot=new ArrayList<Map<String,Object>>();
        var mobs=new ArrayList<String>();
        prefetch(n,bb.minX(),bb.minZ(),bb.maxX(),bb.maxZ());
        var pcList=st.getPieces();
        for(var pc:pcList)pieces.add(List.of(label(pc),box(pc.getBoundingBox())));
        for(var p:BlockPos.betweenClosed(bb.minX(),bb.minY(),bb.minZ(),bb.maxX(),bb.maxY(),bb.maxZ())){
            var state=n.getBlockState(p);
            if(state.getBlock()!=Blocks.GOLD_BLOCK&&state.getBlock()!=Blocks.CHEST)continue;
            int part=-1;
            for(int j=0;j<pcList.size();j++)if(pcList.get(j).getBoundingBox().isInside(p)){part=j;break;}
            if(state.getBlock()==Blocks.GOLD_BLOCK)gold.put(Survey.xyz(p),part);
            else if(n.getBlockEntity(p) instanceof ChestBlockEntity c){
                var m=s.chest(n,p.immutable(),c);m.put("piece",part);
                m.put("blockedAbove",n.getBlockState(p.above()).isSolidRender());
                loot.add(m);
            }
        }
        for(var e:n.getAllEntities())if(bb.isInside(e.blockPosition())){
            if(e instanceof Piglin p)mobs.add((p.isBaby()?"baby ":"adult ")+Survey.xyz(p.blockPosition()));
            if(e instanceof PiglinBrute)mobs.add("brute "+Survey.xyz(e.blockPosition()));
        }
        mobs.sort(String::compareTo);
        bastions.add(Survey.data("bounds",box(bb),"pieces",pieces,"gold",gold,"chests",loot,"mobs",mobs));
    }
}
