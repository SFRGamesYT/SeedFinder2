import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.placement.*;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;

// This is a necessary bounding-box test, never a substitute for a landmark.
// The envelope contains every chunk of the spawn spiral, the entry radius,
// portal search, portal width, rounding and the landmark limit.
class NetherGate {
    final World world;
    final NoiseBasedChunkGenerator gen;
    final Holder<Structure> bastion,fortress;
    final int margin=12+(Integer.getInteger("entryMax",96)+7)/8+20;
    final RandomSpreadStructurePlacement spread=new RandomSpreadStructurePlacement(27,4,RandomSpreadType.LINEAR,30084232);
    NetherGate(World w){
        world=w;gen=(NoiseBasedChunkGenerator)w.getLevel(Level.NETHER).getChunkSource().getGenerator();
        var registry=w.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        bastion=registry.getOrThrow(BuiltinStructures.BASTION_REMNANT);
        fortress=registry.getOrThrow(BuiltinStructures.FORTRESS);
    }
    StructureStart generate(Holder<Structure> h,long seed,ChunkPos pos,RandomState state){
        var climate=state.createClimateSampler(SamplerContext.builder().enableCaches().build());
        return h.value().generate(h,Level.NETHER,world.registryAccess(),gen,gen.getBiomeSource(),climate,state,
            world.getStructureTemplateManager(),seed,pos,0,world.getLevel(Level.NETHER),h.value().biomes()::contains);
    }
    boolean possible(long seed,int cx,int cz){
        int x=cx*2,z=cz*2;
        var options=new ArrayList<ChunkPos>();
        int rx=Math.floorDiv(x,432),rz=Math.floorDiv(z,432);
        for(int a=rx-2;a<=rx+2;a++)for(int b=rz-2;b<=rz+2;b++){
            var c=spread.getPotentialStructureChunk(seed,a*27,b*27);
            if(Math.max(Math.abs(c.x()*16-x),Math.abs(c.z()*16-z))<=margin+480)options.add(c);
        }
        if(options.size()<2)return false;
        var state=RandomState.create(world.registryAccess().lookupOrThrow(Registries.NOISE),seed,gen.generatorSettings().value());
        var bounds=new ArrayList<BoundingBox>();
        var forts=new ArrayList<StructureStart>();var later=new ArrayList<ChunkPos>();
        for(var c:options){
            // 80 blocks jigsaw radius from the start piece plus a generous
            // allowance for its rotated template, on top of landmark reach.
            if(Math.max(Math.abs(c.x()*16-x),Math.abs(c.z()*16-z))>margin+256){later.add(c);continue;}
            var rand=new WorldgenRandom(new LegacyRandomSource(0));rand.setLargeFeatureSeed(seed,c.x(),c.z());
            boolean fort=rand.nextInt(5)<2;
            var start=generate(fort?fortress:bastion,seed,c,state);
            if(!start.isValid()){fort=!fort;start=generate(fort?fortress:bastion,seed,c,state);}
            if(!start.isValid())continue;
            if(fort)forts.add(start);
            else{
                var bb=start.getBoundingBox();
                if(Below.delta(x,bb.minX(),bb.maxX())<=margin+80&&Below.delta(z,bb.minZ(),bb.maxZ())<=margin+80)bounds.add(bb);
            }
        }
        if(bounds.isEmpty())return false;
        // Distant starts may not be selected as fortresses. Counting all of
        // them as possible here intentionally keeps false positives.
        for(var c:later)forts.add(generate(fortress,seed,c,state));
        for(var start:forts)if(start.isValid())for(var piece:start.getPieces()){
            if(!(piece instanceof NetherFortressPieces.MonsterThrone))continue;
            var t=piece.getBoundingBox();
            for(var b:bounds){
                int dx=Math.max(0,Math.max(b.minX()-t.maxX(),t.minX()-b.maxX()));
                int dz=Math.max(0,Math.max(b.minZ()-t.maxZ(),t.minZ()-b.maxZ()));
                if(dx*dx+dz*dz<=40000)return true;
            }
        }
        return false;
    }
}
