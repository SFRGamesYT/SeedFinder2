import com.google.gson.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import static java.lang.Math.*;

class Report {
    static int num(JsonObject m,String k){return m.has(k)?m.get(k).getAsInt():0;}
    static String str(JsonObject m,String k){return m.has(k)?m.get(k).getAsString():"";}
    static List<JsonObject> list(JsonObject m,String k){
        if(!m.has(k))return List.of();
        return m.getAsJsonArray(k).asList().stream().map(JsonElement::getAsJsonObject).toList();
    }
    record Pos(int x,int y,int z){
        static Pos parse(String s){
            var f=s.split(" ");return new Pos(Integer.parseInt(f[0]),Integer.parseInt(f[1]),Integer.parseInt(f[2]));
        }
        double d(Pos p){return hypot(x-p.x,z-p.z);}
        int dy(Pos p){return abs(y-p.y);}
        public String toString(){return x+" "+y+" "+z;}
    }
    record Resource(Pos pos,int piece,String label,int blocks,int ingots,int nuggets,int obs,boolean loot){}
    record Scope(String name,Predicate<Resource> include,boolean diagnostic){}
    static String label(JsonObject b,int i){
        return i<0?"outside":b.getAsJsonArray("pieces").get(i).getAsJsonArray().get(0).getAsString();
    }
    static List<Resource> resources(JsonObject b){
        var items=new ArrayList<Resource>();
        b.getAsJsonObject("gold").entrySet().forEach(e->{
            int i=e.getValue().getAsInt();
            if(i>=0)items.add(new Resource(Pos.parse(e.getKey()),i,label(b,i),1,0,0,0,false));
        });
        for(var c:list(b,"chests")){
            int i=num(c,"piece");
            if(i<0||!str(c,"table").startsWith("chests/bastion_")||str(c,"blockedAbove").equals("true"))continue;
            items.add(new Resource(Pos.parse(str(c,"pos")),i,label(b,i),num(c,"gold_block"),num(c,"gold_ingot"),
                num(c,"gold_nugget"),num(c,"obsidian"),true));
        }
        return items;
    }
    static boolean ramp(Resource i){return i.label.contains("/ramparts/");}
    static boolean chalice(Resource i){return i.label.startsWith("bridge/bridge_pieces/")&&!i.loot;}
    // Ignore a perpendicular fit that merely shares one of the old uprights.
    // Infer the dominant plane from the surviving normal and crying obsidian.
    static boolean inPlane(JsonObject m, JsonObject entry){
        if(!str(entry,"kind").equals("ruin"))return true;
        for(var ruin:list(m,"ruins")){
            if(!str(ruin.getAsJsonObject("chest"),"pos").equals(str(entry,"chest")))continue;
            Map<String,Integer> votes=new HashMap<>();
            for(String key:List.of("obsidian","crying"))for(var block:ruin.getAsJsonArray(key)){
                var p=Pos.parse(block.getAsString());
                votes.merge("x"+p.z,1,Integer::sum);votes.merge("z"+p.x,1,Integer::sum);
            }
            var base=Pos.parse(str(entry,"base"));
            String plane=str(entry,"axis").equals("x")?"x"+base.z:"z"+base.x;
            return !votes.isEmpty()&&votes.getOrDefault(plane,0).intValue()==Collections.max(votes.values()).intValue();
        }
        return false;
    }
    static List<Scope> scopes(String type,List<Resource> items){
        var out=new ArrayList<Scope>();
        switch(type){
            case "treasure" -> {
                out.add(new Scope("ramparts",Report::ramp,false));
                out.add(new Scope("A",i->ramp(i)||i.label.contains("/entrances/"),false));
                out.add(new Scope("B-pending",i->true,true));
            }
            case "bridge" -> {
                out.add(new Scope("chalice",Report::chalice,false));
                out.add(new Scope("chalice+ramparts",i->chalice(i)||ramp(i),false));
                out.add(new Scope("bridge+entrance",i->chalice(i)||ramp(i)||i.label.startsWith("bridge/starting_pieces/"),false));
            }
            case "stables" -> {
                var triples=items.stream().filter(i->ramp(i)&&i.loot).collect(Collectors.groupingBy(Resource::piece,TreeMap::new,Collectors.toList()));
                for(var group:triples.entrySet())if(group.getValue().size()==3){
                    int a=group.getKey();out.add(new Scope("triple "+a,i->i.piece==a,false));
                    for(var other:triples.entrySet())if(other.getKey()>a){
                        int b=other.getKey();
                        if(group.getValue().getFirst().pos.d(other.getValue().getFirst().pos)>23)continue;
                        String name=other.getValue().size()==3?"double triple ":"triple+adjacent ";
                        out.add(new Scope(name+a+"+"+b,i->i.piece==a||i.piece==b,false));
                    }
                }
                out.add(new Scope("all ramparts",Report::ramp,false));
            }
            case "housing" -> {
                out.add(new Scope("housing ramparts",Report::ramp,false));
                out.add(new Scope("ramparts+walls",i->ramp(i)||i.label.contains("/walls/"),false));
            }
        }
        out.add(new Scope("full",i->true,true));return out;
    }
    static int toBoth(JsonObject m,int chest){
        var ob=m.getAsJsonArray("obsidianRolls");
        return max(num(m,"to16"),chest>=20?0:ob.get(19-chest).getAsInt());
    }
    static String csv(Object... vs){
        return Arrays.stream(vs).map(v->String.valueOf(v)).map(v->v.contains(",")||v.contains("\"")?"\""+v.replace("\"","\"\"")+"\"":v).collect(Collectors.joining(","));
    }
    static double r(double x){return round(x*100)/100.;}
    record Choice(double score,boolean pass,String why,String csv,String scope,String type,int budget,int both,int ob,int deficit){}
    record Summary(long seed,Choice best,String row,String reason,List<String> routes){}
    static final String ROUTE="seed,variant,scope,classification,treasure,kind,base,axis,size,frame,repairChest,lavaNeeded,projection,exit,landmark,targetDistance,blaze,blazeDistance,verticalToBlaze,blocksMined,blocksInChests,ingots,nuggets,spareTreasureGold,gearReserve,budget,to16,toBoth,obsidianFromChests,obsidianFromTrades,deficit,pearlRollsThroughBoth,woodSpawn,woodTreasure,woodEntry,heuristicSeconds,ignition";
    static final String HEADER="seed,status,spawn,validStarts,treasure,iron,gold,tnt,maxDistance,to16,barterOnly,variant,scope,budget,toBoth,obsidianFromChests,deficit,heuristicSeconds,seconds";
    static Summary rank(JsonObject m,int reserve){
        long seed=Long.parseLong(str(m,"seed"));
        Pos spawn=Pos.parse(str(m,"spawn"));
        List<String> routes=new ArrayList<>();
        var chests=list(m,"treasure");
        JsonObject chosen=chests.stream().max(Comparator.comparingInt(c->num(c,"iron_ingot"))).orElse(new JsonObject());
        Choice best=null;
        String reason=str(m,"status");
        if(!list(m,"entries").isEmpty())reason=list(m,"bastions").isEmpty()?"no nearby generated bastion":list(m,"spawners").stream().noneMatch(x->str(x,"blaze").equals("true"))?"no confirmed nearby blaze spawner":"no qualifying landmark";
        if(!list(m,"entries").isEmpty()&&list(m,"entries").stream().noneMatch(e->inPlane(m,e)))reason="no in-plane repair confirmed";
        for(var b:list(m,"bastions")){
            String type=switch(label(b,0).split("/")[0]){case "units"->"housing";case "hoglin_stable"->"stables";default->label(b,0).split("/")[0];};
            var items=resources(b);boolean bridge=type.equals("bridge");
            for(var sc:scopes(type,items)){
                var used=items.stream().filter(sc.include).toList();
                if(used.isEmpty())continue;
                int blocks=0,box=0,g=0,n=0,o=0;
                for(var i:used){if(i.loot)box+=i.blocks;else blocks+=i.blocks;g+=i.ingots;n+=i.nuggets;o+=i.obs;}
                int both=toBoth(m,o),barter=0;
                for(var roll:m.getAsJsonArray("obsidianRolls"))if(roll.getAsInt()<=both)barter++;
                String pearls=Arrays.stream(str(m,"pearlRolls").split(" ")).filter(k->Integer.parseInt(k.split("x")[0])<=both).collect(Collectors.joining(" "));
                var marks=used.stream().filter(i->!bridge||chalice(i)).map(Resource::pos).toList();
                if(marks.isEmpty())continue;
                for(var bt:chests){
                    if(num(bt,"iron_ingot")<7||!bt.has("wood"))continue;
                    Pos chest=Pos.parse(str(bt,"pos"));int btGold=num(bt,"gold_ingot"),spare=max(0,btGold-reserve);
                    int budget=9*(blocks+box)+g+n/9+btGold-reserve,deficit=max(0,both-budget);
                    Choice scopeBest=null;
                    for(var e:list(m,"entries")){
                        if(str(e,"exit").equals("none")||!inPlane(m,e))continue;
                        Pos entry=Pos.parse(str(e,"base")),exit=Pos.parse(str(e,"exit"));
                        boolean wood=!str(e,"wood").isBlank()&&!str(m,"woodSpawn").isBlank()&&!str(bt,"wood").isBlank();
                        String ignition="needs flint or other ignition";
                        for(var ruin:list(m,"ruins")){
                            var c=ruin.getAsJsonObject("chest");
                            if(str(c,"pos").equals(str(e,"chest"))&&(num(c,"fire_charge")+num(c,"flint_and_steel")+num(c,"flint")>0))ignition="chest ignition available";
                        }
                        for(var mark:marks){
                            Pos spawner=null;double bd=Double.POSITIVE_INFINITY;
                            for(var sp:list(m,"spawners"))if(str(sp,"blaze").equals("true")){
                                var p=Pos.parse(str(sp,"pos"));
                                if(mark.d(p)<bd){bd=mark.d(p);spawner=p;}
                            }
                            if(spawner==null)continue;
                            double target=mark.d(exit);
                            String why=!str(m,"exitComparison").equals("match")?"exit uncertain":!wood?"wood unconfirmed":
                                target>(bridge?64:80)?"exit distance":bd>200?"blaze distance":deficit>0?"gold short":sc.diagnostic?"diagnostic only":"candidate";
                            boolean pass=why.equals("candidate");
                            // An explicitly optimistic travel proxy, not a piglin arrival simulation.
                            double score=6*ceil(both/10.)+(spawn.d(chest)+chest.d(entry))/5.6+(target+bd)/4
                                +.45*(mark.dy(exit)+mark.dy(spawner))+.2*chest.dy(entry)+.75*num(e,"lavaNeeded")
                                +(num(bt,"tnt")<1?2:0)+(btGold<7?1:0);
                            double cost=score+(pass?0:why.equals("diagnostic only")?5000:why.equals("gold short")?1000+deficit:10000+target+bd);
                            if(scopeBest!=null&&cost>=scopeBest.score)continue;
                            String row=csv(seed,type,sc.name,why,chest,str(e,"kind"),entry,str(e,"axis"),str(e,"width")+"x"+str(e,"height"),num(e,"frame"),
                                num(e,"chestUsed"),num(e,"lavaNeeded"),str(e,"projection"),exit,mark,r(target),spawner,r(bd),mark.dy(spawner),
                                blocks,box,g,n,spare,reserve,budget,num(m,"to16"),both,o,barter,deficit,pearls,str(m,"woodSpawn"),str(bt,"wood"),str(e,"wood"),r(score),ignition);
                            scopeBest=new Choice(cost,pass,why,row,sc.name,type,budget,both,o,deficit);
                        }
                    }
                    if(scopeBest!=null){
                        routes.add(scopeBest.csv);
                        if(best==null||scopeBest.score<best.score){best=scopeBest;chosen=bt;reason=best.why;}
                    }
                }
            }
        }
        var line=csv(seed,reason,spawn,num(m,"validStarts"),str(chosen,"pos"),num(chosen,"iron_ingot"),num(chosen,"gold_ingot"),num(chosen,"tnt"),
            str(chosen,"maxDistance"),num(m,"to16"),num(m,"barterOnly"),best==null?"":best.type,best==null?"":best.scope,best==null?"":best.budget,
            best==null?"":best.both,best==null?"":best.ob,best==null?"":best.deficit,best==null||!best.pass?"":r(best.score),str(m,"seconds"));
        return new Summary(seed,best,line,reason,routes);
    }
    static void atomic(Path f,String text)throws IOException{
        var tmp=Files.createTempFile(f.getParent(),"sf-",".part");
        Files.writeString(tmp,text,StandardCharsets.UTF_8);
        Files.move(tmp,f,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    static String lines(List<String> rows){return rows.isEmpty()?"":String.join("\n",rows)+"\n";}
    static int write(Path d,Collection<Summary> rows)throws IOException{
        var ranked=rows.stream().filter(v->v.best!=null&&v.best.pass).sorted(Comparator.comparingDouble((Summary v)->v.best.score).thenComparingLong(Summary::seed)).toList();
        atomic(d.resolve("verified.csv"),HEADER+"\n"+lines(rows.stream().map(Summary::row).toList()));
        atomic(d.resolve("routes.csv"),ROUTE+"\n"+lines(rows.stream().flatMap(v->v.routes.stream()).toList()));
        atomic(d.resolve("near-misses.csv"),HEADER+"\n"+lines(rows.stream().filter(v->!v.reason.equals("candidate")).map(Summary::row).toList()));
        atomic(d.resolve("seeds.txt"),lines(ranked.stream().map(v->""+v.seed).toList()));
        atomic(d.resolve("top-five.csv"),ROUTE+"\n"+lines(ranked.stream().limit(5).map(v->v.best.csv).toList()));
        return ranked.size();
    }
    public static void main(String[] args)throws Exception{
        var folder=Files.createDirectories(Path.of(args[1]));var rows=new TreeMap<Long,Summary>();
        for(var line:Files.readAllLines(Path.of(args[0]))){
            var m=JsonParser.parseString(line).getAsJsonObject();var s=rank(m,Integer.parseInt(args[2]));rows.put(s.seed,s);
        }
        System.out.println("worlds "+rows.size()+" candidates "+write(folder,rows.values()));
    }
}
