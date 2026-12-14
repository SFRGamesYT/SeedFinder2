import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

class Surface {
    final Survey s;
    final ServerLevel l;
    final Set<BlockPos> lava=new LinkedHashSet<>();
    final ArrayList<BlockPos> trunks=new ArrayList<>();
    final ArrayList<Map<String,Object>> entries=new ArrayList<>(), ruins=new ArrayList<>();
    final ArrayList<Integer> pools=new ArrayList<>();
    final Set<String> distinct=new HashSet<>();
    final Exits exits;
    static final Axis[] axes={Axis.X,Axis.Z};
    Surface(Survey survey)throws Exception{s=survey;l=s.ow;exits=new Exits(s.nether);}
    boolean source(BlockPos p){
        var st=l.getBlockState(p);return st.getBlock()==Blocks.LAVA&&st.getFluidState().isSource()&&l.getBlockState(p.above()).isAir();
    }
    String wood(BlockPos p){
        var t=trunks.stream().min(Comparator.comparingDouble(x->Survey.dist(x,p))).orElse(null);
        if(t==null||Survey.dist(t,p)>s.woodMax)return "";
        return Survey.xyz(t)+" @"+Survey.round(Survey.dist(t,p));
    }
    void scan()throws Exception{
        int r=s.entryMax+3,x0=s.spawn.getX(),z0=s.spawn.getZ();
        Below.prefetch(l,x0-r,z0-r,x0+r,z0+r);
        var chestPositions=new ArrayList<BlockPos>();
        for(int x=(x0-r)>>4;x<=(x0+r)>>4;x++)for(int z=(z0-r)>>4;z<=(z0+r)>>4;z++){
            for(var p:l.getChunk(x,z).getBlockEntitiesPos())
                if(l.getBlockEntity(p) instanceof ChestBlockEntity c&&BuiltInLootTables.RUINED_PORTAL.equals(c.getLootTable()))
                    chestPositions.add(p.immutable());
        }
        for(int x=x0-r;x<=x0+r;x++)for(int z=z0-r;z<=z0+r;z++){
            int y=l.getHeight(Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            var p=new BlockPos(x,y,z);
            if(source(p))lava.add(p);
            if(l.getBlockState(p).is(BlockTags.LOGS)&&l.getBlockState(p.below()).is(BlockTags.LOGS)){
                while(l.getBlockState(p.below()).is(BlockTags.LOGS))p=p.below();
                if(l.getBlockState(p.below()).isSolid()&&l.getBlockState(p).getFluidState().isEmpty())trunks.add(p);
            }
        }
        s.row.put("woodSpawn",wood(s.spawn));
        for(var bt:s.treasures)s.chests.get(bt).put("wood",wood(bt));
        s.row.put("pools",pools);s.row.put("ruins",ruins);s.row.put("entries",entries);
        var remaining=new LinkedHashSet<>(lava);
        while(!remaining.isEmpty()){
            var list=new ArrayList<BlockPos>();var start=remaining.iterator().next();list.add(start);remaining.remove(start);
            for(int i=0;i<list.size();i++)for(var dir:Direction.Plane.HORIZONTAL){
                var p=list.get(i).relative(dir);
                if(remaining.remove(p))list.add(p);
            }
            pools.add(list.size());
            if(list.size()<10)continue;
            for(var p:list)for(var dir:Direction.Plane.HORIZONTAL){
                var near=p.relative(dir);
                for(int dy=-1;dy<=2;dy++){
                    var bank=near.above(dy);
                    if(!l.getBlockState(bank).isSolid()||!l.getBlockState(bank.above()).isAir()||!l.getBlockState(bank.above(2)).isAir())continue;
                    for(var base:List.of(p,bank))for(var ax:axes){
                        var f=new Frame(base,ax,2,3);
                        if(s.far(base)>s.entryMax||f.evaluate(l,true)<0)continue;
                        add(f,"lake",0,0,list,bank,null);
                    }
                }
            }
        }
        chestPositions.sort(Comparator.naturalOrder());
        for(var cp:chestPositions)ruin(cp);
        if(!entries.isEmpty()){

            s.row.put("exitChecked",Survey.xyz(exits.first)+" "+exits.axis);
        }
        s.row.put("status",entries.isEmpty()?"no confirmed entry layout":"geometry pending route evaluation");
    }
    void add(Frame f,String type,int frame,int chest,List<BlockPos> sources,BlockPos bank,BlockPos ruin)throws Exception{
        var base=f.base();
        var proj=new BlockPos(base.getX()>>3,base.getY()+1,base.getZ()>>3);
        if(entries.isEmpty()){
            int x=s.spawn.getX()>>3,z=s.spawn.getZ()>>3,r=s.entryMax/8+21;
            Below.prefetch(s.nether,x-r,z-r,x+r,z+r);
        }
        String key=type+" "+f.axis()+" "+Survey.xyz(proj)+" "+(ruin==null?"":Survey.xyz(ruin))+" "+(type.equals("lake")?Survey.xyz(sources.getFirst()):Survey.xyz(base)+" "+f.width()+" "+f.height());
        if(distinct.contains(key)||!f.shape(l))return;
        String wood=wood(base);
        if(!wood.isEmpty())distinct.add(key);
        int needed=2*(f.width()+f.height())-frame;
        var result=Survey.data("kind",type,"base",Survey.xyz(base),"axis",f.axis().toString(),"width",f.width(),"height",f.height(),
            "frame",frame,"chestUsed",Math.min(needed,chest),"lavaNeeded",Math.max(0,needed-chest),
            "sources",sources.stream().map(Survey::xyz).toList(),"wood",wood,"maxDistance",Survey.round(s.far(base)),
            "projection",Survey.xyz(proj),"exit",exits.exit(proj,f.axis()));
        if(bank!=null)result.put("bank",Survey.xyz(bank));
        if(ruin!=null)result.put("chest",Survey.xyz(ruin));
        entries.add(result);
    }
    void ruin(BlockPos cp)throws Exception{
        var chest=s.chest(l,cp,(ChestBlockEntity)l.getBlockEntity(cp));
        var ob=new ArrayList<BlockPos>();var crying=new ArrayList<BlockPos>();var sources=new ArrayList<BlockPos>();
        for(var p:BlockPos.betweenClosed(cp.offset(-13,-6,-13),cp.offset(13,18,13))){
            var b=l.getBlockState(p).getBlock();
            if(b==Blocks.OBSIDIAN)ob.add(p.immutable());
            if(b==Blocks.CRYING_OBSIDIAN)crying.add(p.immutable());
            if(b==Blocks.LAVA&&source(p))sources.add(p.immutable());
        }
        var info=Survey.data("chest",chest,"obsidian",ob.stream().map(Survey::xyz).toList(),
            "crying",crying.stream().map(Survey::xyz).toList(),"lava",sources.stream().map(Survey::xyz).toList());
        ruins.add(info);
        if(ob.isEmpty()||l.getBlockState(cp.above()).isSolidRender()||!l.getBlockState(cp).getFluidState().isEmpty())return;
        int supply=(int)chest.getOrDefault("obsidian",0),min=999,valid=0;
        var tried=new HashSet<Frame>();
        for(var axis:axes)for(int w=2;w<=21;w++)for(int h=3;h<=21;h++){
            if(2*(w+h)>ob.size()+supply+sources.size())continue;
            for(var anchor:ob)for(int i=-1;i<=w;i++)for(int j=0;j<=h+1;j++){
                if(!Frame.edge(i,j,w,h))continue;
                var base=anchor.offset(axis==Axis.X?-i:0,-j,axis==Axis.Z?-i:0);
                if(Math.abs(base.getY()-cp.getY())>5||Survey.dist(base,s.spawn)>s.entryMax)continue;
                var f=new Frame(base,axis,w,h);if(!tried.add(f))continue;
                int n=f.evaluate(l,false);
                if(n<2||s.far(base)>s.entryMax)continue;
                if(l.getHeight(Types.MOTION_BLOCKING_NO_LEAVES,base.getX(),base.getZ())>base.getY()+h+3)continue;
                var nearby=sources.stream().filter(p->p.distSqr(base)<=s.lavaMax*s.lavaMax).toList();
                int missing=2*(w+h)-n;
                min=Math.min(min,Math.max(0,missing-supply-nearby.size()));
                if(!Frame.supplies(missing,supply,nearby.size()))continue;
                add(f,"ruin",n,supply,nearby,null,cp);valid++;
            }
        }
        info.put("validFits",valid);info.put("minShort",min==999?-1:min);
    }
}
