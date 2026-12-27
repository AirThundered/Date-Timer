package dev.air.count;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.Calendar;
public class Settings extends Activity {
 int theme=0; int id,bg=0xff17233b,color=0xffb5d9ff;
 Calendar date=Calendar.getInstance();
 EditText name; CheckBox annual; Button pick; LinearLayout root;
 int[] colors={0xff17233b,0xff111111,0xff253b32,0xff41235b,0xff612333,0xffeeeeee,0xff245da8,0xffb5d9ff,0xffffffff,0xffffd36a,0xff80ffbf};
 @Override public void onCreate(Bundle savedInstanceState){super.onCreate(savedInstanceState);setResult(RESULT_CANCELED);
 id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
 if(id==AppWidgetManager.INVALID_APPWIDGET_ID){TextView info=new TextView(this);info.setText("Date Timer\n\nЗажми пустое место рабочего стола → Виджеты → Date Timer. Добавь виджет и настрой его.");info.setTextColor(0xffd7e8ff);info.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,new int[]{0xff101b35,0xff49316b}));info.setTextSize(20);info.setPadding(32,64,32,32);setContentView(info);return;}
 SharedPreferences p=Widget.prefs(this,id);bg=p.getInt("bg",bg);color=p.getInt("color",color);theme=p.getInt("theme",p.contains("bg")?-1:0);date.setTimeInMillis(p.getLong("date",System.currentTimeMillis()+86400000L));
 ScrollView scroll=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(32,32,32,32);scroll.addView(root);scroll.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,new int[]{0xff101b35,0xff293b61,0xff39264f}));setContentView(scroll);
 label("Настройка таймера",26);name=new EditText(this);name.setSingleLine();name.setHint("Название события");name.setText(p.getString("name","Новый год"));root.addView(name);
 annual=new CheckBox(this);annual.setText("Автоматически до следующего Нового года");annual.setChecked(p.getBoolean("annual",true));root.addView(annual);
 pick=new Button(this);root.addView(pick);refresh();pick.setOnClickListener(v->chooseDate());annual.setOnCheckedChangeListener((v,c)->refresh());
 label("Оформление",22);
 TextView preview=new TextView(this);preview.setTextSize(22);preview.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);preview.setGravity(17);preview.setPadding(12,28,12,28);root.addView(preview);
 Runnable render=()->{int c=theme<0?color:Theme.colors[theme][2];preview.setTextColor(c);preview.setText("●  "+name.getText().toString()+"\n12 мес · 04 дн\n08:42:16");preview.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(),Theme.art(theme,bg)));};
 render.run();
 for(int j=0;j<Theme.names.length;j++){final int k=j;Button b=new Button(this);b.setAllCaps(false);b.setText(Theme.names[j]);b.setTextColor(Theme.colors[j][2]);android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,new int[]{Theme.colors[j][0],Theme.colors[j][1]});g.setCornerRadius(20);b.setBackground(g);root.addView(b);b.setOnClickListener(v->{theme=k;render.run();});}
 label("Свои цвета (HEX)",18);
 EditText bgInput=new EditText(this);bgInput.setSingleLine();bgInput.setHint("Фон: #17233B");root.addView(bgInput);
 EditText textInput=new EditText(this);textInput.setSingleLine();textInput.setHint("Текст: #B5D9FF");root.addView(textInput);
 Button custom=new Button(this);custom.setText("Применить свои цвета");root.addView(custom);custom.setOnClickListener(v->{try{bg=android.graphics.Color.parseColor(bgInput.getText().toString());color=android.graphics.Color.parseColor(textInput.getText().toString());theme=-1;render.run();}catch(Exception e){Toast.makeText(this,"Введи два HEX-цвета",Toast.LENGTH_SHORT).show();}});
 Button save=new Button(this);save.setText("Сохранить");root.addView(save);save.setOnClickListener(v->{
 if(!annual.isChecked()&&date.getTimeInMillis()<=System.currentTimeMillis()){Toast.makeText(this,"Выбери дату в будущем",Toast.LENGTH_SHORT).show();return;}
 p.edit().putString("name",name.getText().toString().trim().isEmpty()?"Событие":name.getText().toString().trim()).putBoolean("annual",annual.isChecked()).putLong("date",date.getTimeInMillis()).putInt("theme",theme).putInt("bg",bg).putInt("color",color).commit();
 Widget.update(this,id);Intent result=new Intent();result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);setResult(RESULT_OK,result);finish();});
 }
 void label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setPadding(0,16,0,8);root.addView(t);}
 void refresh(){pick.setEnabled(!annual.isChecked());pick.setText(annual.isChecked()?"До 1 января, 00:00:00":android.text.format.DateFormat.format("dd.MM.yyyy HH:mm:ss",date));}
 void chooseDate(){new DatePickerDialog(this,(v,y,m,d)->{
 Calendar chosen=Calendar.getInstance();chosen.clear();chosen.set(y,m,d,date.get(Calendar.HOUR_OF_DAY),date.get(Calendar.MINUTE),date.get(Calendar.SECOND));
 new TimePickerDialog(this,(tv,h,min)->{
 chosen.set(Calendar.HOUR_OF_DAY,h);chosen.set(Calendar.MINUTE,min);
 EditText seconds=new EditText(this);seconds.setInputType(2);seconds.setText(""+chosen.get(Calendar.SECOND));seconds.setSelectAllOnFocus(true);
 new AlertDialog.Builder(this).setTitle("Секунды (0–59)").setView(seconds).setPositiveButton("ОК",(dialog,which)->{
 try{int s=Integer.parseInt(seconds.getText().toString());if(s<0||s>59)throw new NumberFormatException();chosen.set(Calendar.SECOND,s);date=chosen;refresh();}catch(NumberFormatException e){Toast.makeText(this,"Неверное число секунд",Toast.LENGTH_SHORT).show();}
 }).setNegativeButton("Отмена",null).show();
 },chosen.get(Calendar.HOUR_OF_DAY),chosen.get(Calendar.MINUTE),true).show();
 },date.get(Calendar.YEAR),date.get(Calendar.MONTH),date.get(Calendar.DAY_OF_MONTH)).show();}
 void palette(boolean background){LinearLayout row=new LinearLayout(this);root.addView(row);for(int c:colors){View swatch=new View(this);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,48,1);lp.setMargins(2,2,2,2);row.addView(swatch,lp);swatch.setBackgroundColor(c);swatch.setContentDescription("Цвет "+Integer.toHexString(c));swatch.setOnClickListener(v->{if(background)bg=c;else color=c;Toast.makeText(this,"Цвет выбран",Toast.LENGTH_SHORT).show();});}}
}
