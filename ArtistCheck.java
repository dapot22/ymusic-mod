package com.example.ymusic;
import com.google.gson.*;
class ArtistCheck {
 public static void main(String[] args){
 String t="{id:123,title:'Song',artists:[{id:1,name:'A'},{id:2,name:'B'}]}";
 var p=YandexMusicApi.parsePage(JsonParser.parseString("{tracks:["+t+"],pager:{total:2,perPage:1}}").getAsJsonObject(),false,false,0);
 if(!p.more()||!p.tracks().getFirst().credits().get(1).id().equals("2"))throw new AssertionError();
 var a=YandexMusicApi.parsePage(JsonParser.parseString("{albums:[{id:12,title:'Name',year:2025}]}").getAsJsonObject(),false,true,0);
 if(!a.albums().getFirst().year().equals("2025"))throw new AssertionError();
 var d=YandexMusicApi.parsePage(JsonParser.parseString("{volumes:[["+t+"],["+t+"]]}").getAsJsonObject(),true,false,0);
 if(d.tracks().size()!=2)throw new AssertionError();
 System.out.println("PASS");
 }
}
