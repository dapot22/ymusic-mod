package com.example.ymusic;
import java.util.*;
import com.example.ymusic.YandexMusicApi.Track;
public class FeatureCheck {
    public static void main(String[] args){
        var a=new Track("1","One","A",1000,null,List.of());
        var b=new Track("2","Two","B",2000,null,List.of());
        PlayQueue.add(a);PlayQueue.add(b);PlayQueue.edit(1,-1);
        if(!PlayQueue.list().equals(List.of(b,a)))throw new AssertionError("move");
        PlayQueue.edit(1,0);PlayQueue.edit(0,-1);
        if(!PlayQueue.list().equals(List.of(b)))throw new AssertionError("remove");
        var line=Studio.parse("[00:01.00]<00:01.00>One <00:02.30>two").getFirst();
        if(line.time()!=1000||!line.text().equals("One two")||line.reached(1500)!=4||line.reached(2400)!=7)throw new AssertionError("LRC");
        if(!Updates.newer("0.11.0","0.10.0")||Updates.newer("0.9.0","0.11.0"))throw new AssertionError("version");
        System.out.println("PASS: queue, words, version");
    }
}
