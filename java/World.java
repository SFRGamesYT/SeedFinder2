import java.lang.reflect.*;
import java.net.Proxy;
import java.nio.file.*;
import java.util.*;
import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.*;
import net.minecraft.server.dedicated.*;
import net.minecraft.server.notifications.NotificationManager;
import net.minecraft.server.packs.repository.*;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.level.storage.LevelDataAndDimensions.WorldDataAndGenSettings;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;

// No listener, tick loop, player, login, default save directory or network server.
final class World extends DedicatedServer {
    final LevelStorageAccess access;
    final WorldStem stem;
    final Path home;
    final boolean shared;
    static Services services;
    static Method method(Class<?> c,String name) {
        var m=Arrays.stream(c.getDeclaredMethods()).filter(v->v.getName().equals(name)).findFirst().orElseThrow();
        m.setAccessible(true);
        return m;
    }
    static void boot() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Bootstrap.validate();
        services=Services.create(MinecraftServicesDiscoveryService.createOffline(Proxy.NO_PROXY),Path.of(".").toFile());
    }
    // Load the datapack, registries and initial world data once per thread, so
    // every later world on that thread only pays for its own seed and levels.
    static boolean sharedResources(){return Boolean.parseBoolean(System.getProperty("sharedResources","true"));}
    // One CLI process owns one job. Workers are joined before closing their
    // cached stems, and no prior job's temporary directories are enumerated.
    static final Queue<Factory> resources=new java.util.concurrent.ConcurrentLinkedQueue<>();
    static final ThreadLocal<Factory> factory=ThreadLocal.withInitial(()->{
        try{var f=new Factory();resources.add(f);return f;}catch(Exception ex){throw new RuntimeException(ex);}
    });
    static void finishResources()throws Exception{
        factory.remove();
        for(Factory f;(f=resources.poll())!=null;){
            try(var access=f.access;var stem=f.stem){}
            removeTemporary(f.home,"sf-preload-");
        }
    }
    static void preload()throws Exception{
        if(!sharedResources())return;
        if(services==null)throw new IllegalStateException("World.boot() first");
        factory.get();
    }
    static final class Factory {
        final Path home;
        final LevelStorageAccess access;
        final WorldStem stem;
        final WorldLoader.DataLoadContext context;
        final Method createData;
        final LayeredRegistryAccess<RegistryLayer> baseRegistries;
        Factory()throws Exception{
            if(services==null)throw new IllegalStateException("World.boot() first");
            home=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"sf-preload-");
            access=LevelStorageSource.createDefault(home).validateAndCreateAccess("level");
            var repo=ServerPacksSource.createPackRepository(access);
            var file=Files.writeString(home.resolve("server.properties"),"level-seed=0\nonline-mode=false\nview-distance=2\nsimulation-distance=2\n");
            var settings=new DedicatedServerSettings(file);
            var cfg=(WorldLoader.InitConfig)method(Main.class,"loadOrCreateConfig").invoke(null,settings.getProperties(),null,false,repo);
            createData=method(Main.class,"createNewWorldData");
            WorldLoader.DataLoadContext[] captured=new WorldLoader.DataLoadContext[1];
            WorldLoader.WorldDataSupplier<WorldDataAndGenSettings> supplier=ctx->{
                captured[0]=ctx;
                try{
                    var dims=ctx.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM);
                    return (WorldLoader.DataLoadOutput<WorldDataAndGenSettings>)createData.invoke(null,settings,ctx,dims,false,false);
                }catch(Exception ex){throw new RuntimeException(ex);}
            };
            stem=WorldLoader.load(cfg,supplier,WorldStem::new,net.minecraft.util.Util.backgroundExecutor(),Runnable::run).get();
            context=captured[0];
            baseRegistries=stem.registries();
        }
        World open(long seed)throws Exception{
            var dir=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"sf-world-");
            var access=LevelStorageSource.createDefault(dir).validateAndCreateAccess("level");
            var repo=ServerPacksSource.createPackRepository(access);
            var file=Files.writeString(dir.resolve("server.properties"),"level-seed="+seed+"\nonline-mode=false\nview-distance=2\nsimulation-distance=2\n");
            var settings=new DedicatedServerSettings(file);
            var dims=context.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM);
            var out=(WorldLoader.DataLoadOutput<WorldDataAndGenSettings>)createData.invoke(null,settings,context,dims,false,false);
            var worldLayer=baseRegistries.getLayer(RegistryLayer.WORLD);
            var regs=baseRegistries.replaceFrom(RegistryLayer.WORLD,worldLayer,out.finalDimensions());
            var local=new WorldStem(stem.resourceManager(),stem.dataPackResources(),regs,out.cookie());
            var world=new World(dir,access,repo,local,settings,new NotificationManager(),true);
            if(world.overworld().getSeed()!=seed)throw new AssertionError("Wrong world seed");
            return world;
        }
    }
    static World open(long seed) throws Exception {
        if(!sharedResources())return openFresh(seed);
        return factory.get().open(seed);
    }
    static World openFresh(long seed) throws Exception {
        var dir=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"sf-world-");
        var access=LevelStorageSource.createDefault(dir).validateAndCreateAccess("level");
        var repo=ServerPacksSource.createPackRepository(access);
        var file=Files.writeString(dir.resolve("server.properties"),"level-seed="+seed+"\nonline-mode=false\nview-distance=2\nsimulation-distance=2\n");
        var settings=new DedicatedServerSettings(file);
        var cfg=(WorldLoader.InitConfig)method(Main.class,"loadOrCreateConfig").invoke(null,settings.getProperties(),null,false,repo);
        var make=method(Main.class,"createNewWorldData");
        WorldLoader.WorldDataSupplier<WorldDataAndGenSettings> factory=ctx->{
            try {
                var dims=ctx.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM);
                return (WorldLoader.DataLoadOutput<WorldDataAndGenSettings>)make.invoke(null,settings,ctx,dims,false,false);
            } catch(Exception ex){throw new RuntimeException(ex);}
        };
        var stem=WorldLoader.load(cfg,factory,WorldStem::new,net.minecraft.util.Util.backgroundExecutor(),Runnable::run).get();
        var world=new World(dir,access,repo,stem,settings,new NotificationManager(),false);
        if(world.overworld().getSeed()!=seed)throw new AssertionError("Wrong world seed");
        return world;
    }
    World(Path dir,LevelStorageAccess a,PackRepository r,WorldStem s,DedicatedServerSettings p,NotificationManager n)throws Exception{
        this(dir,a,r,s,p,n,false);
    }
    World(Path dir,LevelStorageAccess a,PackRepository r,WorldStem s,DedicatedServerSettings p,NotificationManager n,boolean shared)throws Exception{
        super(Thread.currentThread(),a,r,s,Optional.empty(),p,DataFixers.getDataFixer(),services,null,n);
        home=dir;access=a;stem=s;this.shared=shared;
        setPlayerList(new DedicatedPlayerList(this,s.registries(),a.createPlayerStorage()));
        createLevels();
        method(MinecraftServer.class,"updateEffectiveRespawnData").invoke(this);
    }
    void finish() throws Exception {
        for(var level:getAllLevels())level.close();
        if(!shared)stem.close();
        access.close();
        removeTemporary(home,"sf-world-");
    }
    private static void removeTemporary(Path home,String prefix)throws Exception{
        if(!home.getParent().equals(Path.of(".").toAbsolutePath().normalize())||!home.getFileName().toString().startsWith(prefix))throw new AssertionError();
        try(var files=Files.walk(home)){
            for(var path:files.sorted(Comparator.reverseOrder()).toList())Files.delete(path);
        }
    }
    public static void main(String[] a) {
        try{
            boot();
            for(String x:a){
                var t=System.nanoTime();
                var w=open(Long.parseLong(x));
                System.out.println("spawn "+x+" "+w.getRespawnData().pos());
                w.finish();
                System.out.println("finished "+(System.nanoTime()-t)/1e9);
            }
            finishResources();System.exit(0);
        }catch(Throwable e){e.printStackTrace();System.exit(1);}
    }
}
