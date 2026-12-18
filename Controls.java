import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
class Controls {
 static Graphics2D g;
 static void triangle(int x,int y,int w,int h){
   g.fillPolygon(new int[]{x,x,x+w},new int[]{y-h,y+h,y},3);
 }
 public static void main(String[] args)throws Exception{
  var img=new BufferedImage(96*7,192,2);
  for(int row=0;row<2;row++)for(int i=0;i<7;i++){
   g=img.createGraphics();
   g.translate(i*96,row*96);
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   g.setColor(new Color(row==1?0xFFDB4D:0xF5F7FC));
   if(i>=5){
    g.fillOval(3,3,90,90);
    g.setColor(new Color(0x151920));
   }
   switch(i){
    case 0,3 -> {
     if(i==0){g.translate(96,0);g.scale(-1,1);}
     triangle(16,48,46,32);
     g.fillRoundRect(66,16,13,64,6,6);
    }
    case 1 -> triangle(24,48,56,35);
    case 2,6 -> {
     int h=i==6?38:60,w=i==6?11:16;
     for(int x:new int[]{42-w,54})g.fillRoundRect(x,48-h/2,w,h,5,5);
    }
    case 4 -> g.fillRoundRect(20,20,56,56,9,9);
    case 5 -> triangle(35,48,34,21);
   }
   g.dispose();
  }
  ImageIO.write(img,"png",new File(args[0]));
 }
}
