package com.example.ymusic;
import com.example.ymusic.YandexMusicApi.Track;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.*;
import java.util.*;
import java.time.*;
import com.google.gson.Gson;
import java.util.concurrent.*;

final class Features {
    static final String VERSION="0.11.0";
    static final String[] themes={"Обложка","AMOLED","Glass","Vanilla","Neon","Pastel"};
    static volatile float gain=1,pan;
    static void spatial(short[] pcm,int channels){
        float p=pan;if(channels!=2||Math.abs(p)<.01)return;
        for(int i=0;i+1<pcm.length;i+=2){pcm[i]*=Math.min(1,1-p);pcm[i+1]*=Math.min(1,1+p);}
    }
    static volatile boolean streamer;
    static volatile float[] bars=new float[28];
    static String notice="";
    static long until;
    static final Path path=FabricLoader.getInstance().getConfigDir().resolve("ymusic-stats.json");
    static final Gson gson=new Gson();
    static final class Data {
        Map<String,Long> days=new TreeMap<>();
        Map<String,Integer> songs=new HashMap<>(),artists=new HashMap<>(),skips=new HashMap<>(),moods=new HashMap<>(),years=new HashMap<>();
        Track resume;
        long ms;
        int plays;
    }
    static Data load(){
        try{return Objects.requireNonNull(gson.fromJson(Files.readString(path),Data.class));}
        catch(Exception ex){return new Data();}
    }
    static final Data data=load();
    static synchronized void save(){
        try{
            Path tmp=path.resolveSibling("ymusic-stats.tmp");Files.writeString(tmp,gson.toJson(data));
            Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);
        }catch(Exception e){YmusicMod.LOGGER.warn("Статистика",e);}
    }
    static String name(Track t){return t.artists()+" — "+t.title();}
    static void skip(){Track t=AudioPlayer.nowTrack();if(t!=null)data.skips.merge(name(t),1,Integer::sum);}
    static List<String> summary(){
        List<String> l=new ArrayList<>();LocalDate d=LocalDate.now();
        for(var e:List.of(d,d.minusDays(6),d.withDayOfMonth(1),d.withDayOfYear(1))){
            long sec=data.days.entrySet().stream().filter(v->v.getKey().compareTo(e.toString())>=0).mapToLong(Map.Entry::getValue).sum();
            l.add(new String[]{"Сегодня","7 дней","Месяц","Год"}[l.size()]+"    "+sec/3600+" ч "+sec/60%60+" мин "+sec%60+" с");
        }
        l.add("Прослушиваний   "+data.plays+"   /   разных песен   "+data.songs.size());
        top(l,"Настроение",data.moods,1);top(l,"Чаще пропускаешь",data.skips,1);
        top(l,"Исполнители",data.artists,10);top(l,"Песни",data.songs,10);
        top(l,"За "+d.getYear(),data.years.entrySet().stream().filter(e->e.getKey().startsWith(d.getYear()+" ")).collect(java.util.stream.Collectors.toMap(e->e.getKey().substring(5),Map.Entry::getValue)),10);
        return l;
    }
    static void top(List<String> l,String title,Map<String,Integer> map,int n){
        l.add("• "+title);
        map.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed()).limit(n).forEach(e->l.add(e.getValue()+"   "+e.getKey()));
    }
    static void analyze(short[] a,int channels){
        if(!YmusicMod.config.visual)return;
        float[] b=new float[28];
        for(int i=0;i<b.length;i++){
            double re=0,im=0,angle=2*Math.PI*Math.pow(1.205,i)/512;
            for(int j=0;j<512&&j*channels<a.length;j++){
                double v=a[j*channels]*(.5-.5*Math.cos(j*Math.PI/256));
                re+=v*Math.cos(angle*j);im+=v*Math.sin(angle*j);
            }
            b[i]=(float)Math.min(1,Math.sqrt(Math.hypot(re,im)/900000));
        }
        bars=b;
    }
    static KeyMapping[] keys=new KeyMapping[5];
    static void init(KeyMapping.Category cat){
        int i=0;for(String s:List.of("Пауза","Далее","Назад","Режим стримера","На весь экран"))
            keys[i++]=KeyMappingHelper.registerKeyMapping(new KeyMapping(s,InputConstants.UNKNOWN.getValue(),cat));
        Runtime.getRuntime().addShutdownHook(new Thread(Features::save));
    }
    static void msg(String s){notice=s;until=System.currentTimeMillis()+3800;}
    static int ticks,lastContext=-1,combatTime;
    static long lastWorld,lastTime;
    static Track last;
    static Track savedTrack=data.resume;
    static long savedMs=data.ms;
    static Object fading;
    static boolean shown;
    static String held="";
    static String disc(Minecraft m){
        if(m.player==null)return "";
        String id=BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()).toString();
        return id.contains("music_disc_")?id:"";
    }
    static void home(){
        var m=Minecraft.getInstance();var c=YmusicMod.config;
        if(m.player==null)return;
        c.homeX=m.player.getX();c.homeY=m.player.getY();c.homeZ=m.player.getZ();
        var hit=m.player.pick(6,0,false);
        if(hit instanceof net.minecraft.world.phys.BlockHitResult block&&hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK){
            var center=block.getLocation();c.homeX=center.x;c.homeY=center.y;c.homeZ=center.z;
        }
        c.dimension=m.level.dimension().toString();c.radio=true;c.save();msg("Колонка установлена");
    }
    static void tick(Minecraft m){
        var c=YmusicMod.config;
        if(!shown&&m.player!=null&&m.gui.screen()==null){
            shown=true;
            if(!VERSION.equals(c.seen)){c.seen=VERSION;c.save();m.gui.setScreen(new Hub(null,8));}
        }
        while(keys[0].consumeClick())AudioPlayer.togglePause();
        while(keys[1].consumeClick())PlayQueue.next();
        while(keys[2].consumeClick())PlayQueue.prev();
        while(keys[3].consumeClick())toggle();
        while(keys[4].consumeClick())m.gui.setScreen(new Full(null));
        float distance=1;pan=0;
        if(m.player!=null&&c.radio){
            double yaw=Math.toRadians(m.player.getYRot()),dx=c.homeX-m.player.getX(),dz=c.homeZ-m.player.getZ();
            pan=(float)(-(Math.cos(yaw)*dx+Math.sin(yaw)*dz)/Math.max(1,Math.hypot(dx,dz))*.85);
            distance=m.level.dimension().toString().equals(c.dimension)?(float)Math.max(0,1-Math.sqrt(m.player.distanceToSqr(c.homeX,c.homeY,c.homeZ))/Math.max(1,c.radius)):0;
        }
        gain=streamer?0:distance;
        if(m.player!=null&&m.player.hurtTime>0)combatTime=240;
        if(combatTime>0)combatTime--;
        var t=AudioPlayer.nowTrack();
        if(t!=null&&c.fade&&!AudioPlayer.isPaused()&&!PlayQueue.isLoading()&&ListenTogether.role()!=ListenTogether.Role.GUEST&&t.durationMs()>6500&&t.durationMs()-AudioPlayer.elapsedMs()<2900&&fading!=AudioPlayer.stream()&&PlayQueue.position()+1<PlayQueue.list().size()){
            fading=AudioPlayer.stream();PlayQueue.advance(true);
        }
        if(++ticks%20!=0)return;
        if(ticks%100==0)Presence.update(c.discord&&!streamer&&!AudioPlayer.isPaused()?t:null,c.discordId);
        if(t!=null&&!AudioPlayer.isPaused()){
            var d=LocalDate.now();long ms=AudioPlayer.elapsedMs();
            data.resume=t;data.ms=ms;
            if(ms!=lastTime&&gain>0&&!AudioPlayer.isMuted())data.days.merge(d.toString(),1L,Long::sum);
            if(!t.equals(last)||ms+3000<lastTime&&ms<2000){
                data.plays++;data.songs.merge(name(t),1,Integer::sum);data.years.merge(d.getYear()+" "+name(t),1,Integer::sum);
                if(t.credits()!=null&&!t.credits().isEmpty())for(var a:t.credits())data.artists.merge(a.name(),1,Integer::sum);
                else data.artists.merge(t.artists(),1,Integer::sum);
                if(PlayQueue.wave)data.moods.merge(YandexMusicApi.MOODS[PlayQueue.mood],1,Integer::sum);
            }
            last=t;lastTime=ms;
            if(ticks%600==0)save();
        }
        if(m.player==null||ListenTogether.role()==ListenTogether.Role.GUEST||streamer)return;
        String id=disc(m);
        if(!held.equals(id)&&c.discs.containsKey(id)){PlayQueue.start(List.of(c.discs.get(id)),0);held=id;return;}
        held=id;
        String biome=m.level.getBiome(m.player.blockPosition()).unwrapKey().map(Object::toString).orElse("");
        int mode=c.combat&&combatTime>0?4:c.ride&&m.player.isPassenger()?1:c.rain&&m.level.isRaining()?2:c.world?(m.level.dimension()==net.minecraft.world.level.Level.NETHER?4:biome.contains("forest")?3:biome.contains("ocean")?6:1):-1;
        if(mode<0)lastContext=-1;
        else if(lastContext!=mode&&!PlayQueue.isLoading()&&System.currentTimeMillis()-lastWorld>9000){
            lastContext=mode;lastWorld=System.currentTimeMillis();PlayQueue.context(mode);
        }
    }
    static void toggle(){streamer=!streamer;if(streamer)Presence.update(null,"");if(streamer)VoiceMusic.enabled=false;msg(streamer?"Стример • музыка выключена":"Музыка включена");}
}
