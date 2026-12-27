package dev.air.count;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.*;
import android.widget.RemoteViews;
import java.util.Calendar;
public class Widget extends AppWidgetProvider {
 static final String ACTION="dev.air.count.ROLLOVER";
 static SharedPreferences prefs(Context c,int id){return c.getSharedPreferences("widget_"+id,0);}
 static long target(SharedPreferences p){
  if(p.getBoolean("annual",true)){
   Calendar d=Calendar.getInstance(); d.add(Calendar.YEAR,1); d.set(Calendar.MONTH,0); d.set(Calendar.DAY_OF_MONTH,1); d.set(Calendar.HOUR_OF_DAY,0); d.set(Calendar.MINUTE,0); d.set(Calendar.SECOND,0); d.set(Calendar.MILLISECOND,0); return d.getTimeInMillis();
  } return p.getLong("date",System.currentTimeMillis()+86400000L);
 }
 static void update(Context c,int id){
  SharedPreferences p=prefs(c,id); long end=target(p), now=System.currentTimeMillis();
  RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);
  v.setTextViewText(R.id.name,p.getString("name","Новый год"));
  v.setInt(R.id.root,"setBackgroundColor",p.getInt("bg",0xff17233b));
  int color=p.getInt("color",0xffb5d9ff); v.setTextColor(R.id.name,color); v.setTextColor(R.id.clock,color); v.setTextColor(R.id.unit,color);
  if(end>now){v.setChronometerCountDown(R.id.clock,true); v.setChronometer(R.id.clock,SystemClock.elapsedRealtime()+end-now,null,true);}
  else {v.setChronometer(R.id.clock,SystemClock.elapsedRealtime(),null,false); v.setTextViewText(R.id.clock,"00:00");}
  Intent edit=new Intent(c,Settings.class); edit.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id); edit.setData(android.net.Uri.parse("timer://widget/"+id));
  v.setOnClickPendingIntent(R.id.root,PendingIntent.getActivity(c,id,edit,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
  AppWidgetManager.getInstance(c).updateAppWidget(id,v);
  AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
  Intent i=new Intent(c,Widget.class).setAction(ACTION).setData(android.net.Uri.parse("timer://alarm/"+id));
  PendingIntent pi=PendingIntent.getBroadcast(c,id,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  a.cancel(pi); if(end>now) a.set(AlarmManager.RTC_WAKEUP,end,pi);
 }
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)update(c,id);}
 @Override public void onReceive(Context c,Intent i){super.onReceive(c,i); String a=i.getAction(); if(ACTION.equals(a)||Intent.ACTION_BOOT_COMPLETED.equals(a)||Intent.ACTION_TIME_CHANGED.equals(a)||Intent.ACTION_TIMEZONE_CHANGED.equals(a)){AppWidgetManager m=AppWidgetManager.getInstance(c); for(int id:m.getAppWidgetIds(new ComponentName(c,Widget.class)))update(c,id);}}
 @Override public void onDeleted(Context c,int[] ids){for(int id:ids){prefs(c,id).edit().clear().apply(); Intent i=new Intent(c,Widget.class).setAction(ACTION).setData(android.net.Uri.parse("timer://alarm/"+id)); PendingIntent pi=PendingIntent.getBroadcast(c,id,i,PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE); if(pi!=null){((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).cancel(pi);pi.cancel();}}}
}
