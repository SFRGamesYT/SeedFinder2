import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;

// Optional diagnostic. Run in an isolated build directory so the worlds and
// Minecraft logging are separate from any real search or other replay.
class SpawnReplay {
    static void inspect(long seed,int iteration)throws Exception{
        var w=World.open(seed);
        try{
            var level=w.overworld();
            var p=w.getRespawnData().pos();
            var row=new StringBuilder("spawn "+iteration+" "+seed+" "+Survey.xyz(p));
            int bottom=Math.max(level.getMinY(),p.getY()-14);
            for(int y=bottom;y<=Math.min(level.getMaxY(),p.getY()+1);y++){
                var state=level.getBlockState(new BlockPos(p.getX(),y,p.getZ()));
                if(!state.isAir())row.append(" "+y+"="+BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
            }
            System.out.println(row);
        }finally{w.finish();}
    }
    public static void main(String[] args){
        try{
            if(args.length!=1)throw new IllegalArgumentException("expected replay count");
            int count=Integer.parseInt(args[0]);
            if(count<1||count>16)throw new IllegalArgumentException("use 1 to 16 repeats");
            World.boot();
            for(int i=1;i<=count;i++)for(long seed:new long[]{1053620,518233,-568888923,437560245})inspect(seed,i);
            World.finishResources();System.exit(0);
        }catch(Throwable t){t.printStackTrace();System.exit(1);}
    }
}
