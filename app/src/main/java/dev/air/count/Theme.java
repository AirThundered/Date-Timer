package dev.air.count;
import android.graphics.*;
import java.util.Random;
public class Theme {
 public static final String[] names={"Midnight","Aurora","Sunset","Ocean","Emerald","Galaxy","Minimal","Новый год","Космос"};
 public static final int[][] colors={{0xff101b35,0xff304d80,0xffb8d9ff},{0xff092e3b,0xff6846a5,0xffa0ffed},{0xff652344,0xffe46b45,0xffffe6b2},{0xff063758,0xff087e9e,0xffc0f7ff},{0xff123b32,0xff397b53,0xffc8ffb6},{0xff21143d,0xff713e92,0xffead3ff},{0xffe5e9f1,0xffc4cfdf,0xff24344f},{0xff06152e,0xff235c92,0xfff4f8ff},{0xff100c30,0xff553083,0xfff5eaff}};
 public static Bitmap art(int index,int bg){
  int i=Math.max(0,Math.min(index,colors.length-1));int a=colors[i][0],b=colors[i][1];
  if(index<0){a=bg;b=Color.rgb((Color.red(a)*4+255)/5,(Color.green(a)*4+255)/5,(Color.blue(a)*4+255)/5);}
  Bitmap bmp=Bitmap.createBitmap(720,480,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(bmp);Paint p=new Paint(3);
  p.setShader(new LinearGradient(0,0,0,480,a,b,Shader.TileMode.CLAMP));c.drawRect(0,0,720,480,p);p.setShader(null);
  if(index==7||index==8){
   Random rng=new Random(41);
   for(int n=0;n<160;n++){p.setColor((rng.nextInt(140)+75)<<24|0xffffff);c.drawCircle(rng.nextInt(720),rng.nextInt(480),1+rng.nextFloat()*2,p);}
   if(index==7){
    p.setColor(0xffd7e9ff);c.drawOval(-100,382,820,570,p);
    for(int x:new int[]{65,655}){
     p.setColor(0xff123f42);Path t=new Path();t.moveTo(x,135);t.lineTo(x-75,390);t.lineTo(x+75,390);t.close();c.drawPath(t,p);
     p.setColor(0xff91c9dc);for(int k=0;k<4;k++){float y=185+k*47; c.drawLine(x-15-k*12,y,x+18+k*12,y+10,p);}
     for(int k=0;k<18;k++){p.setColor(k%2==0?0xffffcb66:0xffff676e);float y=180+rng.nextInt(190);float spread=(y-135)*0.25f;c.drawCircle(x+(rng.nextFloat()*2-1)*spread,y,4,p);}
     p.setColor(0xffffd46b);c.drawCircle(x,135,8,p);
    }
   }else{
    p.setColor(0xffa48aff);c.drawCircle(630,365,76,p);p.setColor(0xff7057bf);c.drawOval(510,355,750,380,p);
   }
  }
  return bmp;
 }
}
