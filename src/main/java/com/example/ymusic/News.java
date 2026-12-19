package com.example.ymusic;
import java.util.*;
class News {
    static volatile List<String> lines=List.of("Очередь, повтор и горячие клавиши","Полноэкранный плеер и редактор HUD","Комнаты, голосование и статистика","Открой «Ещё» внизу плеера");
    static void read(com.google.gson.JsonObject release){
        if(!release.has("body")||release.get("body").isJsonNull())return;
        var list=new ArrayList<String>();
        for(String row:release.get("body").getAsString().split("[\\n.!]+")){
            String s=row.trim();
            while(s.length()>52){int i=s.lastIndexOf(' ',52);if(i<1)i=52;list.add(s.substring(0,i));s=s.substring(i).trim();}
            if(!s.isEmpty())list.add(s);
        }
        if(!list.isEmpty())lines=List.copyOf(list);
    }
}
