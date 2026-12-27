package dev.air.count;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.*;
import android.widget.RemoteViews;
import android.view.View;
import java.util.Calendar;
public class Widget extends AppWidgetProvider {
 static final String ACTION="dev.air.count.ROLLOVER";
 static SharedPreferences prefs(Context c,int id){return c.getSharedPreferences("widget_"+id,0);}
 static long target(SharedPreferences p){
  if(p.getBoolean("annual",true)){Calendar d=Calendar.getInstance();d.add(Calendar.YEAR,1);d.set(Calendar.MONTH,0);d.set(Calendar.DAY_OF_MONTH,1);d.set(Calendar.HOUR_OF_DAY,0);d.set(Calendar.MINUTE,0);d.set(Calendar.SECOND,0);d.set(Calendar.MILLISECOND,0);return d.getTimeInMillis();}
  return p.getLong("date",System.currentTimeMillis()+86400000L);
 }
 static PendingIntent alarm(Context c,int id,int flags){return PendingIntent.getBroadcast(c,id,new Intent(c,Widget.class).setAction(ACTION).setData(android.net.Uri.parse("timer://alarm/"+id)),flags|PendingIntent.FLAG_IMMUTABLE);}
 static void update(Context c,int id){
  SharedPreferences p=prefs(c,id);long end=target(p),now=System.currentTimeMillis();
  RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);
  int theme=p.getInt("theme",p.contains("bg")?-1:0),bg=p.getInt("bg",0xff17233b),color=p.getInt("color",0xffb5d9ff);
  if(theme>=0&&theme<Theme.colors.length)color=Theme.colors[theme][2];
  v.setImageViewBitmap(R.id.art,Theme.art(theme,bg));v.setTextViewText(R.id.name,p.getString("name","Новый год"));
  for(int view:new int[]{R.id.name,R.id.clock,R.id.unit,R.id.dateparts})v.setTextColor(view,color);
  Bundle options=AppWidgetManager.getInstance(c).getAppWidgetOptions(id);
  int width=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,250);
  int height=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,100);
  boolean compact=height<85, narrow=width<190;
  v.setTextViewTextSize(R.id.name,android.util.TypedValue.COMPLEX_UNIT_SP,compact?12:18);
  v.setTextViewTextSize(R.id.clock,android.util.TypedValue.COMPLEX_UNIT_SP,narrow?22:compact?26:34);
  v.setTextViewTextSize(R.id.dateparts,android.util.TypedValue.COMPLEX_UNIT_SP,compact?12:16);
  v.setViewVisibility(R.id.unit,View.GONE);
  long next=0;
  if(end>now){
   Calendar cursor=Calendar.getInstance();cursor.setTimeInMillis(end);int months=0,days=0;
   while(months<12000){Calendar candidate=(Calendar)cursor.clone();candidate.add(Calendar.MONTH,-1);if(candidate.getTimeInMillis()<now)break;cursor=candidate;months++;}
   while(days<32){Calendar candidate=(Calendar)cursor.clone();candidate.add(Calendar.DAY_OF_MONTH,-1);if(candidate.getTimeInMillis()<now)break;cursor=candidate;days++;}
   long boundary=cursor.getTimeInMillis();
   String parts=(months>0?months+" мес":"")+(months>0&&days>0?"  ·  ":"")+(days>0?days+" дн":"");
   v.setTextViewText(R.id.dateparts,parts);
   v.setViewVisibility(R.id.dateparts,parts.isEmpty()?View.GONE:View.VISIBLE);
   if(compact && !parts.isEmpty())v.setViewVisibility(R.id.name,View.GONE);
   v.setChronometerCountDown(R.id.clock,true);v.setChronometer(R.id.clock,SystemClock.elapsedRealtime()+boundary-now,null,true);next=boundary+1000;
  }else{v.setViewVisibility(R.id.dateparts,View.VISIBLE);v.setTextViewText(R.id.dateparts,"Событие наступило");v.setChronometer(R.id.clock,SystemClock.elapsedRealtime(),null,false);v.setTextViewText(R.id.clock,"00:00");}
  Intent edit=new Intent(c,Settings.class);edit.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);edit.setData(android.net.Uri.parse("timer://widget/"+id));
  v.setOnClickPendingIntent(R.id.root,PendingIntent.getActivity(c,id,edit,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
  AppWidgetManager.getInstance(c).updateAppWidget(id,v);
  AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);PendingIntent pi=alarm(c,id,PendingIntent.FLAG_UPDATE_CURRENT);a.cancel(pi);if(next>now)a.set(AlarmManager.RTC_WAKEUP,next,pi);
 }
 @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){update(c,id);}
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)update(c,id);}
 @Override public void onReceive(Context c,Intent i){super.onReceive(c,i);String a=i.getAction();if(ACTION.equals(a)||Intent.ACTION_BOOT_COMPLETED.equals(a)||Intent.ACTION_TIME_CHANGED.equals(a)||Intent.ACTION_TIMEZONE_CHANGED.equals(a)){AppWidgetManager m=AppWidgetManager.getInstance(c);for(int id:m.getAppWidgetIds(new ComponentName(c,Widget.class)))update(c,id);}}
 @Override public void onDeleted(Context c,int[] ids){for(int id:ids){prefs(c,id).edit().clear().apply();PendingIntent pi=alarm(c,id,PendingIntent.FLAG_NO_CREATE);if(pi!=null){((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).cancel(pi);pi.cancel();}}}
}