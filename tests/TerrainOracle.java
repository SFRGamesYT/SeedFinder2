import java.nio.file.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.PlayerSpawnFinder;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.densityfunction.*;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement.FrequencyReductionMethod;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.phys.Vec3;

// Development-only reference. This class is never loaded by Search.ps1.
class TerrainOracle {
    static final String[] fields={"offset","factor","jaggedness","preliminary_surface_level"};
    record Tile(long seed,int x,int z){
        String input(){return seed+" "+x+" "+z;}
    }
    static void checkTerrain(Gate gate,List<Long> seeds,String gpu)throws Exception{
        var registry=gate.template.registryAccess().lookupOrThrow(Registries.DENSITY_FUNCTION);
        var functions=Arrays.stream(fields).map(name->Objects.requireNonNull(
            registry.getValue(Identifier.parse("minecraft:overworld/"+name)))).toList();
        List<Tile> tiles=new ArrayList<>();
        for(long seed:seeds){
            var origin=gate.generator.getOrigin(gate.noise(seed));
            tiles.add(new Tile(seed,origin.getMinBlockX(),origin.getMinBlockZ()));
        }
        var random=new Random(263);
        for(int i=0;i<64;i++)tiles.add(new Tile(random.nextLong(),random.nextInt(-30000,30000),random.nextInt(-30000,30000)));
        tiles.add(new Tile(0,-8,-8));
        tiles.add(new Tile(Long.MAX_VALUE,-30000000,29999984));
        tiles.add(new Tile(Long.MIN_VALUE,29999984,-30000000));
        var actual=Gate.call(gpu,tiles.stream().map(Tile::input).toList(),"surface");
        if(actual.size()!=tiles.size()*256)throw new AssertionError("incomplete terrain batch");
        int index=0;
        for(var tile:tiles){
            var noise=gate.noise(tile.seed);
            var samplers=functions.stream().map(noise::getSampler).toList();
            for(int x=tile.x;x<tile.x+16;x++)for(int z=tile.z;z<tile.z+16;z++){
                String[] row=actual.get(index++).split(" ");
                if(row.length!=fields.length)throw new AssertionError("bad surface row");
                for(int i=0;i<fields.length;i++){
                    float expected=samplers.get(i).sampleValue(SamplerContext.EMPTY_UNCACHED,x,0,z);
                    int bits=Integer.parseInt(row[i]);
                    float got=i==3?(float)bits:Float.intBitsToFloat(bits);
                    if(Float.floatToRawIntBits(got)!=Float.floatToRawIntBits(expected))
                        throw new AssertionError(tile.seed+" at "+x+","+z+" "+fields[i]+" vanilla="+expected+" CUDA="+got);
                }
            }
        }
        System.out.println("PASS CUDA terrain "+tiles.size()+" tiles, "+index+" columns, "+fields.length+" functions");
    }

    static String loot(World w,long worldSeed,int cx,int cz){
        var rng=new WorldgenRandom(new XoroshiroRandomSource(0));
        rng.setFeatureSeed(rng.setDecorationSeed(worldSeed,cx*16,cz*16),0,3);
        long seed=rng.nextLong();
        if(seed==0)throw new AssertionError("unseeded chest needs separate handling");
        var params=new LootParams.Builder(w.overworld()).withParameter(LootContextParams.ORIGIN,new Vec3(cx*16+9,64,cz*16+9))
            .create(LootContextParamSets.CHEST);
        var table=w.reloadableRegistries().getLootTable(BuiltInLootTables.BURIED_TREASURE);
        int iron=0,gold=0,tnt=0;
        for(var item:table.getRandomItems(params,seed)){
            if(item.getItem()==Items.IRON_INGOT)iron+=item.getCount();
            if(item.getItem()==Items.GOLD_INGOT)gold+=item.getCount();
            if(item.getItem()==Items.TNT)tnt+=item.getCount();
        }
        return seed+" "+iron+" "+gold+" "+tnt;
    }
    static void appendChunk(StringBuilder input,World w,ChunkPos chunk){
        var level=w.overworld();
        var pos=new BlockPos.MutableBlockPos();
        var blocksMotion=Heightmap.Types.OCEAN_FLOOR.isOpaque();
        for(int x=chunk.getMinBlockX();x<=chunk.getMaxBlockX();x++)
        for(int z=chunk.getMinBlockZ();z<=chunk.getMaxBlockZ();z++){
            input.append(' ');
            int start=input.length();
            for(int y=level.getMinY();y<=level.getMaxY();y++){
                var state=level.getBlockState(pos.set(x,y,z));
                int bits=(state.isAir()?0:1)|(blocksMotion.test(state)?2:0)|
                    (state.getFluidState().isEmpty()?0:4)|
                    (Block.isFaceFull(state.getCollisionShape(level,pos),Direction.UP)?8:0);
                input.append(Character.forDigit(bits,16));
            }
            while(input.length()>start+1&&input.charAt(input.length()-1)=='0')input.setLength(input.length()-1);
        }
    }
    static void addWorld(World w,List<String> inputs,List<String> expected){
        var level=w.overworld();
        var source=level.getChunkSource();
        var origin=source.getGenerator().getOrigin(source.randomState());
        var spawn=w.getRespawnData().pos();
        int fallback=source.getGenerator().getSpawnHeight(level);
        if(fallback<level.getMinY())fallback=level.getHeight(Heightmap.Types.WORLD_SURFACE,origin.getMinBlockX()+8,origin.getMinBlockZ()+8);
        var flags=new StringBuilder();
        int step=0,x=0,z=0,dx=0,dz=-1;
        for(;step<121;step++){
            var chunk=new ChunkPos(origin.x()+x,origin.z()+z);
            var landing=PlayerSpawnFinder.getSpawnPosInChunk(level,chunk);
            appendChunk(flags,w,chunk);
            if(landing!=null){
                if(!spawn.equals(landing))throw new AssertionError("in-world spawn changed "+level.getSeed()+" "+spawn+" vs "+landing);
                break;
            }
            if(x==z||(x<0&&x==-z)||(x>0&&x==1-z)){int prev=dx;dx=-dz;dz=prev;}
            x+=dx;z+=dz;
        }
        long seed=level.getSeed();
        inputs.add(seed+" "+origin.x()+" "+origin.z()+" "+fallback+" "+Math.min(step+1,121)+flags);
        var row=new StringBuilder(seed+" "+Survey.xyz(spawn)+" "+step);
        for(int cz=(spawn.getZ()-32)>>4;cz<=(spawn.getZ()+32)>>4;cz++)
        for(int cx=(spawn.getX()-32)>>4;cx<=(spawn.getX()+32)>>4;cx++){
            int bx=cx*16+9,bz=cz*16+9;
            if(Math.hypot(bx-spawn.getX(),bz-spawn.getZ())>32)continue;
            if(FrequencyReductionMethod.LEGACY_TYPE_2.shouldGenerate(seed,0,cx,cz,.01f))
                row.append(" "+bx+" "+bz+" "+loot(w,seed,cx,cz));
        }
        expected.add(row.toString());
    }
    static void checkWorlds(List<Long> seeds,String cpu,String gpu)throws Exception{
        var inputs=new ArrayList<String>();
        var expected=new ArrayList<String>();
        for(long seed:seeds){
            var w=World.open(seed);
            try{addWorld(w,inputs,expected);}finally{w.finish();}
        }
        for(String exe:List.of(cpu,gpu)){
            if(exe.equals("-"))continue;
            var actual=Gate.call(exe,inputs,"spawn","32");
            if(actual.size()!=expected.size())throw new AssertionError("incomplete spawn batch");
            for(int i=0;i<expected.size();i++)if(!expected.get(i).equals(actual.get(i)))
                throw new AssertionError("vanilla "+expected.get(i)+" vs "+exe+" "+actual.get(i));
            System.out.println("PASS "+Path.of(exe).getFileName()+" "+inputs.size()+" real-world spawn and potential loot rows");
        }
    }
    static List<Long> cases(String path)throws Exception{
        var seeds=new LinkedHashSet<Long>();
        for(String s:Files.readAllLines(Path.of(path)))seeds.add(Long.parseLong(s.strip()));
        seeds.addAll(List.of(0L,1L,-1L,Long.MAX_VALUE,Long.MIN_VALUE,1L<<48,(1L<<48)+1,1-(1L<<48)));
        return List.copyOf(seeds);
    }
    public static void main(String[] args){
        try{
            World.boot();
            var seeds=cases(args[0]);
            var gate=new Gate(World.open(0),2);
            if(!loot(gate.template,7376,0,0).equals("-235546276943709009 12 0 2"))throw new AssertionError("7376 vanilla loot");
            System.out.println("PASS vanilla chunk-zero loot fixture");
            if(!args[2].equals("-"))checkTerrain(gate,seeds,args[2]);
            gate.finish();
            if(args.length==4&&args[3].equals("worlds"))checkWorlds(seeds,args[1],args[2]);
            World.finishResources();System.exit(0);
        }catch(Throwable e){e.printStackTrace();System.exit(1);}
    }
}
