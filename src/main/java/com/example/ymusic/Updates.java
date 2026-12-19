package com.example.ymusic;

import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.io.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.jar.JarFile;
import net.fabricmc.loader.api.*;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

final class Updates {
    static volatile String status="Проверка GitHub...";
    static final String REPO="dapot22/ymusic-mod";
    static final int LIMIT=16*1024*1024;
    static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL).build();
    static final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{
        Thread t=new Thread(r,"YMusic GitHub");t.setDaemon(true);return t;
    });
    private static volatile boolean pending;
    static void start(){
        worker.scheduleWithFixedDelay(Updates::run,0,6,TimeUnit.HOURS);
    }
    static void check(){worker.execute(Updates::run);}
    static boolean newer(String candidate,String current){
        if(!candidate.matches("[0-9]{1,6}(\\.[0-9]{1,6}){2}")||!current.matches("[0-9]{1,6}(\\.[0-9]{1,6}){2}"))return false;
        String[] a=candidate.split("\\."),b=current.split("\\.");
        for(int i=0;i<3;i++){
            int d=Integer.parseInt(a[i])-Integer.parseInt(b[i]);
            if(d!=0)return d>0;
        }
        return false;
    }
    static byte[] read(String url,int limit)throws Exception{
        var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(45))
            .header("User-Agent","YMusic-Fabric").build();
        var response=HTTP.send(request,HttpResponse.BodyHandlers.ofInputStream());
        try(var body=response.body()){
            if(response.statusCode()!=200)throw new IOException("GitHub HTTP "+response.statusCode());
            byte[] result=body.readNBytes(limit+1);
            if(result.length>limit)throw new IOException("Too large");
            return result;
        }
    }
    static void validate(Path file,String version,String digest)throws Exception{
        if(!UpdateInstall.hash(file).equals(digest))throw new IOException("SHA-256");
        try(var jar=new JarFile(file.toFile())){
            var meta=jar.getJarEntry("fabric.mod.json");
            if(meta==null||meta.getSize()>65536||jar.getEntry("com/example/ymusic/YmusicMod.class")==null)
                throw new IOException("Not YMusic");
            var obj=JsonParser.parseString(new String(jar.getInputStream(meta).readNBytes(65536),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            if(!"ymusic".equals(obj.get("id").getAsString())||!version.equals(obj.get("version").getAsString()))
                throw new IOException("Wrong mod or version");
            var deps=obj.getAsJsonObject("depends");
            if(!deps.has("minecraft"))throw new IOException("Missing game version");
            for(var dep:deps.entrySet()){
                var installed=FabricLoader.getInstance().getModContainer(dep.getKey()).orElseThrow().getMetadata().getVersion();
                if(!VersionPredicate.parse(dep.getValue().getAsString()).test(installed))
                    throw new IOException("Incompatible "+dep.getKey());
            }
        }
    }
    static void run(){
        if(!YmusicMod.config.autoUpdate||pending)return;
        Path next=null;
        try{
            var loader=FabricLoader.getInstance();
            var mod=loader.getModContainer("ymusic").orElseThrow();
            var paths=mod.getOrigin().getPaths();
            if(loader.isDevelopmentEnvironment()||paths.size()!=1){status="Режим разработки";return;}
            Path target=paths.getFirst().toAbsolutePath().normalize();
            if(!target.getParent().equals(loader.getGameDir().resolve("mods").toAbsolutePath().normalize())
                ||!target.toString().endsWith(".jar")||Files.isSymbolicLink(target)||!Files.isRegularFile(target)){
                status="Нужна обычная установка в mods";return;
            }
            String current=mod.getMetadata().getVersion().getFriendlyString();
            status="Проверка GitHub...";
            var json=JsonParser.parseString(new String(read("https://api.github.com/repos/"+REPO+"/releases/latest",1048576),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            if(json.get("draft").getAsBoolean()||json.get("prerelease").getAsBoolean())return;
            String tag=json.get("tag_name").getAsString(),v=tag.replaceFirst("^v","");
            if(v.equals(current))News.read(json);
            if(!newer(v,current)){status="Установлена версия "+current;return;}
            String name="ymusic-"+v+".jar";
            for(var el:json.getAsJsonArray("assets")){
                var asset=el.getAsJsonObject();
                if(!name.equals(asset.get("name").getAsString()))continue;
                String sha=asset.get("digest").getAsString();
                if(!sha.matches("sha256:[0-9a-f]{64}"))throw new IOException("Missing SHA-256");
                String expected=sha.substring(7);
                status="Скачиваю "+v;
                Path dir=Files.createDirectories(loader.getConfigDir().resolve("ymusic-updates")).toAbsolutePath();
                next=Files.createTempFile(dir,"ymusic-"+v+"-",".pending");
                Files.write(next,read("https://github.com/"+REPO+"/releases/download/"+tag+"/"+name,LIMIT));
                validate(next,v,expected);
                if(!YmusicMod.config.autoUpdate)return;
                String old=UpdateInstall.hash(target);
                Path backup=dir.resolve("ymusic-"+current+"-"+old.substring(0,12)+".jar.bak");
                if(!Files.exists(backup))Files.copy(target,backup);
                if(Files.isSymbolicLink(backup)||!UpdateInstall.hash(backup).equals(old))throw new IOException("Backup mismatch");
                Path staged=next;
                Runtime.getRuntime().addShutdownHook(new Thread(()->{
                    try{
                        if(!YmusicMod.config.autoUpdate){Files.deleteIfExists(staged);return;}
                        boolean win=File.separatorChar=='\\';
                        String java=Path.of(System.getProperty("java.home"),"bin",win?"javaw.exe":"java").toString();
                        new ProcessBuilder(java,"-cp",backup.toString(),UpdateInstall.class.getName(),
                            Long.toString(ProcessHandle.current().pid()),target.toString(),staged.toString(),old,expected)
                            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(dir.resolve("install.log").toFile())).start();
                    }catch(Exception e){e.printStackTrace();}
                },"YMusic install"));
                pending=true;next=null;status=v+" • установка после выхода";return;
            }
            status="Нет подходящего JAR";
        }catch(Exception e){
            status="Обновление недоступно • см. лог";
            YmusicMod.LOGGER.warn("Не удалось обновить YMusic",e);
        }finally{
            if(next!=null)try{Files.deleteIfExists(next);}catch(IOException ignored){}
        }
    }
}
