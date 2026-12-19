package com.example.ymusic;

import java.nio.file.*;
import java.util.HexFormat;
import java.security.MessageDigest;
import java.util.concurrent.TimeUnit;
import static java.nio.file.StandardCopyOption.*;

public final class UpdateInstall {
    static String hash(Path p)throws Exception{
        var md=MessageDigest.getInstance("SHA-256");
        try(var in=Files.newInputStream(p)){
            byte[] buf=new byte[32768];
            for(int n;(n=in.read(buf))!=-1;)md.update(buf,0,n);
        }
        return HexFormat.of().formatHex(md.digest());
    }
    static void swap(Path target,Path next,String oldHash,String newHash)throws Exception{
        if(Files.isSymbolicLink(target)||Files.isSymbolicLink(next)||!hash(target).equals(oldHash)||!hash(next).equals(newHash))
            throw new java.io.IOException("Changed update files");
        Files.move(next,target,ATOMIC_MOVE,REPLACE_EXISTING);
    }
    public static void main(String[] args)throws Exception{
        var game=ProcessHandle.of(Long.parseLong(args[0]));
        if(game.isPresent())game.get().onExit().get(120,TimeUnit.SECONDS);
        Path target=Path.of(args[1]),next=Path.of(args[2]);
        for(int i=0;;i++){
            try{swap(target,next,args[3],args[4]);return;}
            catch(AccessDeniedException locked){if(i>=20)throw locked;Thread.sleep(500);}
        }
    }
}
