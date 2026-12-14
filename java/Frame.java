import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;

record Frame(BlockPos base,Axis axis,int width,int height) {
    BlockPos at(int i,int j){return base.offset(axis==Axis.X?i:0,j,axis==Axis.Z?i:0);}
    static boolean edge(int i,int j,int w,int h){
        return (i==-1||i==w)^(j==0||j==h+1);
    }
    static boolean corner(int i,int j,int w,int h){
        return (i==-1||i==w)&&(j==0||j==h+1);
    }
    static boolean supplies(int needed,int chest,int sources){return Math.max(0,needed-chest)<=sources;}
    // Includes optional corners only in the bounds. No mined crying obsidian.
    int evaluate(BlockGetter l,boolean lake){
        int count=0;
        for(int i=-1;i<=width;i++)for(int j=0;j<=height+1;j++){
            if(corner(i,j,width,height))continue;
            var pos=at(i,j);var st=l.getBlockState(pos);var b=st.getBlock();
            if(b==Blocks.CRYING_OBSIDIAN||b==Blocks.BEDROCK||b==Blocks.CHEST)return -1;
            if(!st.getFluidState().isEmpty()&&!(lake&&j==0&&b==Blocks.LAVA&&st.getFluidState().isSource()))return -1;
            if(edge(i,j,width,height)){
                if(b==Blocks.OBSIDIAN)count++;
                else if(j>0&&lake&&!st.canBeReplaced())return -1;
            }else if(!st.canBeReplaced()&&!st.isAir()&&b!=Blocks.FIRE)return -1;
        }
        return count;
    }
    boolean shape(BlockGetter level){
        Map<BlockPos,BlockState> overlay=new HashMap<>();
        for(int i=-1;i<=width;i++)for(int j=0;j<=height+1;j++)
            if(!corner(i,j,width,height))overlay.put(at(i,j),(edge(i,j,width,height)?Blocks.OBSIDIAN:Blocks.AIR).defaultBlockState());
        var view=(BlockGetter)Proxy.newProxyInstance(BlockGetter.class.getClassLoader(),new Class[]{BlockGetter.class},(p,m,a)->{
            if(m.getName().equals("getBlockState")&&overlay.containsKey(a[0]))return overlay.get(a[0]);
            return m.invoke(level,a);
        });
        return PortalShape.findAnyShape(view,base.above(),axis).isValid();
    }
}
