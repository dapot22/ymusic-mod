package com.example.ymusic;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Скачивает обложки и превращает их в текстуры Minecraft. */
public final class CoverCache {
    public static final int SIZE = 128;

    private static final Map<String, Identifier> READY = new ConcurrentHashMap<>();
    private static final Set<String> STARTED = ConcurrentHashMap.newKeySet();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private CoverCache() {}
    static final Map<String,int[]> blur=new ConcurrentHashMap<>();
    static final Map<String,Integer> colors=new ConcurrentHashMap<>();
    static int accent(){
        int theme=YmusicMod.config.theme;
        if(theme>0&&theme<6)return new int[]{0,0xffeeeeee,0xff87deff,0xffa4dc76,0xffff64d6,0xffffbca6}[theme];
        var t=AudioPlayer.nowTrack();
        if(t==null || !YmusicMod.config.dynamic || t.coverUrl()==null)return 0xffffdb4d;
        get(t.coverUrl());
        return colors.getOrDefault(t.coverUrl(),0xffffdb4d);
    }
    static int blend(int a,int b,double f){
        int result=0xff000000;
        for(int shift=0;shift<=16;shift+=8){
            int x=(a>>>shift)&255,y=(b>>>shift)&255;
            result|=((int)Math.round(x+(y-x)*f))<<shift;
        }
        return result;
    }

    /** Возвращает текстуру, если обложка уже загружена; иначе запускает загрузку и возвращает null. */
    public static Identifier get(String url) {
        if (url == null) {
            return null;
        }
        Identifier id = READY.get(url);
        if (id != null) {
            return id;
        }
        if (STARTED.add(url)) {
            CompletableFuture.runAsync(() -> load(url));
        }
        return null;
    }

    private static void load(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", "Mozilla/5.0")
                    .build();
            HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() != 200) {
                return;
            }
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(resp.body()));
            if (src == null) {
                return;
            }
            BufferedImage dst = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = dst.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, SIZE, SIZE, null);
            g.dispose();
            int[] bg=new int[640];
            for(int j=0;j<20;j++)for(int i=0;i<32;i++){
                int r=0,v=0,b=0;
                for(int dy=-20;dy<20;dy+=2)for(int dx=-20;dx<20;dx+=2){
                    int rgb=dst.getRGB(Math.clamp(i*4+dx,0,127),Math.clamp(j*6+dy,0,127));
                    r+=(rgb>>16)&255;v+=(rgb>>8)&255;b+=rgb&255;
                }
                bg[j*32+i]=0xff000000|((r/1350)<<16)|((v/1350)<<8)|(b/1350);
            }
            blur.put(url,bg);
            double red=0,green=0,blue=0,total=0;
            for(int y=0;y<SIZE;y+=2)for(int x=0;x<SIZE;x+=2){
                var pixel=new java.awt.Color(dst.getRGB(x,y));
                int r=pixel.getRed(),v=pixel.getGreen(),b=pixel.getBlue();
                double w=1+Math.pow(Math.max(r,Math.max(v,b))-Math.min(r,Math.min(v,b)),2);
                red+=r*w;green+=v*w;blue+=b*w;total+=w;
            }
            float[] hsv=java.awt.Color.RGBtoHSB((int)(red/total),(int)(green/total),(int)(blue/total),null);
            colors.put(url,java.awt.Color.HSBtoRGB(hsv[0],Math.min(.56f,hsv[1]),1f));
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(dst, "png", png);
            byte[] bytes = png.toByteArray();
            Minecraft.getInstance().execute(() -> register(url, bytes));
        } catch (Throwable e) {
            YmusicMod.LOGGER.warn("Не удалось загрузить обложку", e);
        }
    }

    private static void register(String url, byte[] png) {
        try {
            NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
            Identifier id = Identifier.fromNamespaceAndPath(
                    YmusicMod.MOD_ID, "cover/" + Integer.toHexString(url.hashCode()));
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "ymusic cover", image));
            READY.put(url, id);
        } catch (Throwable e) {
            YmusicMod.LOGGER.warn("Не удалось создать текстуру обложки", e);
        }
    }
}
