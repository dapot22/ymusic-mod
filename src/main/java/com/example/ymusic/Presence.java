package com.example.ymusic;
import java.io.*;
import java.util.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import com.google.gson.Gson;
import java.util.concurrent.*;
final class Presence {
    static final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"YMusic Discord");t.setDaemon(true);return t;});
    static RandomAccessFile pipe;
    static String previous="";
    static volatile String status="Выкл";
    static void write(int opcode,Object body)throws Exception{
        byte[] bytes=new Gson().toJson(body).getBytes(StandardCharsets.UTF_8);
        pipe.write(ByteBuffer.allocate(bytes.length+8).order(ByteOrder.LITTLE_ENDIAN).putInt(opcode).putInt(bytes.length).put(bytes).array());
    }
    static void close(){
        try{if(pipe!=null)pipe.close();}catch(Exception ignored){}
        pipe=null;previous="";
    }
    static void update(YandexMusicApi.Track song,String id){
        worker.execute(()->{
            if(File.separatorChar!=92||song==null||!id.matches("[0-9]{15,22}")){close();status="Выкл";return;}
            if((song.id()+"/"+id).equals(previous))return;
            try{
                close();
                for(int i=0;i<10&&pipe==null;i++){
                    try{pipe=new RandomAccessFile("\\\\.\\pipe\\discord-ipc-"+i,"rw");}catch(IOException ignored){}
                }
                if(pipe==null)throw new IOException();
                write(0,Map.of("v",1,"client_id",id));
                int op=Integer.reverseBytes(pipe.readInt()),len=Integer.reverseBytes(pipe.readInt());
                if(op!=1||len<1||len>1048576)throw new IOException();
                byte[] ready=new byte[len];pipe.readFully(ready);
                if(!new String(ready,StandardCharsets.UTF_8).contains("READY"))throw new IOException();
                write(1,Map.of("cmd","SET_ACTIVITY","nonce",UUID.randomUUID().toString(),"args",
                    Map.of("pid",ProcessHandle.current().pid(),"activity",Map.of("details",song.title(),"state",song.artists()))));
                previous=song.id()+"/"+id;status="Отправлено";
            }catch(Exception e){close();status="Нет соединения";}
        });
    }
}
