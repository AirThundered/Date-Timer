package dev.air.count;
import android.graphics.*;
public class Theme {
 public static final String[] names={"Midnight","Aurora","Sunset","Ocean","Emerald","Galaxy","Minimal"};
 public static final int[][] colors={{0xff101b35,0xff304d80,0xffb8d9ff},{0xff092e3b,0xff6846a5,0xffa0ffed},{0xff652344,0xffe46b45,0xffffe6b2},{0xff063758,0xff087e9e,0xffc0f7ff},{0xff123b32,0xff397b53,0xffc8ffb6},{0xff21143d,0xff713e92,0xffead3ff},{0xffe5e9f1,0xffc4cfdf,0xff24344f}};
 public static Bitmap art(int index,int bg){
  int i=Math.max(0,Math.min(index,colors.length-1));int a=colors[i][0],b=colors[i][1];
  if(index<0){a=bg;b=Color.rgb((Color.red(a)*4+255)/5,(Color.green(a)*4+255)/5,(Color.blue(a)*4+255)/5);}
  Bitmap bmp=Bitmap.createBitmap(480,240,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(bmp);Paint p=new Paint(1);
  p.setShader(new LinearGradient(0,0,480,240,a,b,Shader.TileMode.CLAMP));c.drawRoundRect(0,0,480,240,24,24,p);p.setShader(null);
  p.setColor(0x22ffffff);c.drawCircle(450,8,92,p);c.drawCircle(20,230,65,p);p.setColor(0x16ffffff);c.drawCircle(460,8,125,p);c.drawCircle(15,230,90,p);
  p.setColor(0x55ffffff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);c.drawRoundRect(2,2,478,238,23,23,p);return bmp;
 }
}