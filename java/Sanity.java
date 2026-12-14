import java.util.*;
import java.lang.reflect.Proxy;
import net.minecraft.core.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

class Sanity {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static void frames(){
        var changes=new HashMap<BlockPos,BlockState>();
        var view=(BlockGetter)Proxy.newProxyInstance(BlockGetter.class.getClassLoader(),new Class[]{BlockGetter.class},(p,m,a)->switch(m.getName()){
            case "getBlockState" -> changes.getOrDefault(a[0],Blocks.AIR.defaultBlockState());
            case "getMinY" -> -64;
            case "getHeight" -> 384;
            default -> throw new UnsupportedOperationException(m.getName());
        });
        int count=0;
        for(var axis:List.of(Direction.Axis.X,Direction.Axis.Z))for(int w:new int[]{2,3,21})for(int h:new int[]{3,5,21}){
            var f=new Frame(new BlockPos(-4,65,6),axis,w,h);
            changes.clear();
            for(int i=-1;i<=w;i++)for(int j=0;j<=h+1;j++){
                if(Frame.edge(i,j,w,h))changes.put(f.at(i,j),Blocks.OBSIDIAN.defaultBlockState());
                if(Frame.corner(i,j,w,h))changes.put(f.at(i,j),Blocks.CRYING_OBSIDIAN.defaultBlockState());
            }
            if(f.evaluate(view,false)!=2*(w+h)||!f.shape(view))throw new AssertionError(f.toString()+" observed "+f.evaluate(view,false));
            for(var pos:List.of(f.at(0,0),f.at(-1,1),f.at(w,h),f.at(1,h+1))){
                changes.remove(pos);check(f.evaluate(view,false)==2*(w+h)-1);
                changes.put(pos,Blocks.CRYING_OBSIDIAN.defaultBlockState());check(f.evaluate(view,false)<0);
                changes.put(pos,Blocks.OBSIDIAN.defaultBlockState());
            }
            changes.put(f.at(0,1),Blocks.CRYING_OBSIDIAN.defaultBlockState());check(f.evaluate(view,false)<0);
            changes.remove(f.at(0,1));changes.put(f.at(0,0),Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL,1));
            check(f.evaluate(view,true)<0);check(Frame.supplies(8,1,7));check(!Frame.supplies(8,1,6));
            count++;
        }
        System.out.println("PASS "+count+" portal combinations, missing sides, corners, obstruction, flow and distinct-source budget");
    }
}
