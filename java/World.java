import java.lang.reflect.*;
import java.net.Proxy;
import java.nio.file.*;
import java.util.*;
import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
import net.minecraft.SharedConstants;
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
    static World open(long seed) throws Exception {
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
        var world=new World(dir,access,repo,stem,settings,new NotificationManager());
        if(world.overworld().getSeed()!=seed)throw new AssertionError("Wrong world seed");
        return world;
    }
    World(Path dir,LevelStorageAccess a,PackRepository r,WorldStem s,DedicatedServerSettings p,NotificationManager n)throws Exception{
        super(Thread.currentThread(),a,r,s,Optional.empty(),p,DataFixers.getDataFixer(),services,null,n);
        home=dir;access=a;stem=s;
        setPlayerList(new DedicatedPlayerList(this,s.registries(),a.createPlayerStorage()));
        createLevels();
        method(MinecraftServer.class,"updateEffectiveRespawnData").invoke(this);
    }
    void finish() throws Exception {
        for(var level:getAllLevels())level.close();
        stem.close();
        access.close();
        if(!home.getParent().equals(Path.of(".").toAbsolutePath().normalize())||!home.getFileName().toString().startsWith("sf-world-"))throw new AssertionError();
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
            System.exit(0);
        }catch(Throwable e){e.printStackTrace();System.exit(1);}
    }
}
