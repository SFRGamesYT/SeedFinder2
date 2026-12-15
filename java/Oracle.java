import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomSequence;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.piglin.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.structure.placement.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

class Oracle {
    static final String[] IDs="enchanted_book iron_boots potion splash_potion water iron_nugget ender_pearl dried_ghast string quartz obsidian crying_obsidian fire_charge leather soul_sand nether_brick spectral_arrow gravel blackstone".split(" ");
    static final Identifier KEY=Identifier.parse("minecraft:gameplay/piglin_bartering");
    static Field field(Class<?> c,String n){
        try{var f=c.getDeclaredField(n);f.setAccessible(true);return f;}catch(Exception e){throw new RuntimeException(e);}
    }
    static final Field RNG=field(XoroshiroRandomSource.class,"randomNumberGenerator");
    static final Field LO=field(Xoroshiro128PlusPlus.class,"seedLo"),HI=field(Xoroshiro128PlusPlus.class,"seedHi");
    static int id(ItemStack item){
        String key=BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
        if(key.equals("potion")||key.equals("splash_potion")){
            var potion=item.get(DataComponents.POTION_CONTENTS);
            if(potion.is(Potions.WATER)&&key.equals("potion"))return 4;
            if(!potion.is(Potions.FIRE_RESISTANCE))throw new AssertionError(key);
        }
        int i=Arrays.asList(IDs).indexOf(key);
        if(i<0)throw new AssertionError(key);
        return i;
    }
    static final Method RESPONSE=World.method(PiglinAi.class,"getBarterResponseItems");
    static ItemStack response(Piglin pig)throws Exception{
        var drops=(List<?>)RESPONSE.invoke(null,pig);
        if(drops.size()!=1)throw new AssertionError("unexpected barter");
        return (ItemStack)drops.getFirst();
    }
    static String placement(long seed){
        int x=(int)Long.remainderUnsigned(seed,257)-128,z=(int)((seed>>>32)%257)-128;
        var placement=new RandomSpreadStructurePlacement(27,4,RandomSpreadType.LINEAR,30084232);
        long mask=0;
        for(int k=0;k<64;k++){
            if(AbstractSpreadingStructurePlacement.FrequencyReductionMethod.LEGACY_TYPE_2.shouldGenerate(seed,0,x+k%8-4,z+k/8-4,.01f))mask|=1L<<k;
        }
        var line=new StringBuilder(seed+" "+new LegacyRandomSource(seed).nextLong()+" "+mask);
        for(int k=0;k<9;k++){
            var c=placement.getPotentialStructureChunk(seed,(x+k%3-1)*27,(z+k/3-1)*27);
            var random=new WorldgenRandom(new LegacyRandomSource(0));
            random.setLargeFeatureSeed(seed,c.x(),c.z());
            line.append(" "+c.x()+" "+c.z()+" "+random.nextInt(5));
        }
        return line.toString();
    }
    static void compare(BufferedReader in,String expected,long seed)throws IOException{
        String got=in.readLine();
        if(!expected.equals(got))throw new AssertionError("seed "+seed+" expected "+expected+" got "+got);
    }
    static void test(World w,String[] args)throws Exception{
        ServerLevel l=w.overworld();
        var pig=new Piglin(EntityTypes.PIGLIN,l);
        var params=new LootParams.Builder(l).withParameter(LootContextParams.THIS_ENTITY,pig).create(LootContextParamSets.PIGLIN_BARTER);
        var table=w.reloadableRegistries().getLootTable(BuiltInLootTables.PIGLIN_BARTERING);
        int n=Integer.parseInt(args[2]),seeds=0,actual=0;
        int[] counts=new int[19];
        try(var in=Files.newBufferedReader(Path.of(args[1]))){
            for(String line:Files.readAllLines(Path.of(args[0]))){
                long seed=Long.parseLong(line);
                compare(in,placement(seed),seed);
                RandomSource rng=new RandomSequence(seed,KEY).random(),mirror=new RandomSequence(seed,KEY).random();
                Object state=RNG.get(rng),other=RNG.get(mirror);
                int calls=0;
                for(int j=1;j<=n;j++){
                    var item=table.getRandomItems(params,rng).getFirst();
                    int idx=id(item);counts[idx]++;
                    int prev=calls;
                    while(LO.getLong(state)!=LO.getLong(other)||HI.getLong(state)!=HI.getLong(other)){
                        if(++calls-prev>64)throw new AssertionError("unmatched RNG state");
                        mirror.nextLong();
                    }
                    compare(in,j+" "+idx+" "+item.getCount()+" "+calls+" "+LO.getLong(state)+" "+HI.getLong(state),seed);
                    if(seeds==0){
                        var live=response(pig);actual++;
                        if(id(live)!=idx||live.getCount()!=item.getCount())throw new AssertionError("actual drop "+j);
                    }
                }
                seeds++;
            }
            if(in.readLine()!=null)throw new AssertionError("unexpected trace data");
        }
        System.out.println("PASS seeds="+seeds+" trades="+(seeds*n)+" PiglinAi="+actual+" entry counts="+Arrays.toString(counts));
    }
    public static void main(String[] args){
        try{
            World.boot();

            var w=World.open(Long.parseLong(Files.readAllLines(Path.of(args[0])).getFirst()));
            Sanity.frames();test(w,args);w.finish();World.finishResources();System.exit(0);
        }catch(Throwable t){t.printStackTrace();System.exit(1);}
    }
}
