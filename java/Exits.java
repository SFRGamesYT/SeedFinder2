import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BlockUtil.FoundRectangle;
import net.minecraft.world.level.portal.PortalForcer;

// Probe alternate exits on the same pristine terrain. The private copy of the
// installed class omits only the three writes after site selection. No game
// files or system classes are changed. Compare the first site with real placement.
final class Exits {
    static final Class<?> probe=load();
    static class Loader extends ClassLoader { Class<?> make(byte[] b){return defineClass(PortalForcer.class.getName(),b,0,b.length);} }
    static Class<?> load(){
        try(var in=PortalForcer.class.getResourceAsStream("PortalForcer.class")){
            var cf=ClassFile.of();int[] count={0};
            var code=cf.transformClass(cf.parse(in.readAllBytes()),ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString("createPortal"),(b,e)->{
                if(e instanceof InvokeInstruction i&&i.owner().asInternalName().equals("net/minecraft/server/level/ServerLevel")
                    &&(i.name().equalsString("setBlock")||i.name().equalsString("setBlockAndUpdate"))){
                    if(i.name().equalsString("setBlock"))b.pop();
                    b.pop2().pop().iconst_1();count[0]++;
                }else b.with(e);
            }));
            if(count[0]!=3)throw new AssertionError("Unexpected portal implementation");
            return new Loader().make(code);
        }catch(Exception ex){throw new ExceptionInInitializerError(ex);}
    }
    final ServerLevel level;
    final Object instance;
    final Method create;
    final Map<String,String> cache=new LinkedHashMap<>();
    BlockPos first;Direction.Axis axis;
    Exits(ServerLevel n)throws Exception{
        level=n;instance=probe.getConstructor(ServerLevel.class).newInstance(n);
        create=probe.getMethod("createPortal",BlockPos.class,Direction.Axis.class);
    }
    String exit(BlockPos p,Direction.Axis a)throws Exception{
        String key=Survey.xyz(p)+" "+a;
        if(!cache.containsKey(key)){
            var r=(Optional<?>)create.invoke(instance,p,a);
            if(first==null){first=p;axis=a;}
            cache.put(key,r.isEmpty()?"none":Survey.xyz(((FoundRectangle)r.get()).minCorner));
        }
        return cache.get(key);
    }
    String check()throws Exception{
        if(first==null)return "no entry";
        var real=level.getPortalForcer().createPortal(first,axis).map(r->Survey.xyz(r.minCorner)).orElse("none");
        return real.equals(exit(first,axis))?"match":"uncertain, real "+real+" predicted "+exit(first,axis);
    }
}
