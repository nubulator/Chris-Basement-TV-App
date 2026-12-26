package com.chrisbasement.tv;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** A read-only, in-app display. The Hub remains the owner of authorization and data. */
final class AmbientPanel extends ScrollView {
    private static final int BG=0xff07131e, CARD=0xff142638, LINE=0xff294358, FG=0xffedf6fd, MUTED=0xffa9c1d5, TEAL=0xff64ddcc;
    private final Activity activity;
    private final WebView hub;
    private final Runnable home, calendar, controls, scenes;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final TimeZone eastern=TimeZone.getTimeZone("America/New_York");
    private final SimpleDateFormat clockFormat=new SimpleDateFormat("h:mm",Locale.US), ampmFormat=new SimpleDateFormat("a",Locale.US), dateFormat=new SimpleDateFormat("EEEE, MMMM d",Locale.US);
    private TextView time, ampm, date, weather, forecast, weatherUpdated, power, dim, agendaStatus, dinner, chores, birthday, tomorrow;
    private LinearLayout agenda;
    private boolean active, foreground, plugged, dimAtNight, receiverRegistered;
    private long generation, lastRead;
    private final BroadcastReceiver battery=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){plugged=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;applyPower();}
    };
    private final Runnable tick=new Runnable(){@Override public void run(){if(!active||!foreground)return;updateClock();if(System.currentTimeMillis()-lastRead>=15000)refresh();handler.postDelayed(this,1000);}};
    AmbientPanel(Activity a,WebView w,Runnable goHome,Runnable goCalendar,Runnable goControls,Runnable goScenes){
        super(a);activity=a;hub=w;home=goHome;calendar=goCalendar;controls=goControls;scenes=goScenes;
        dimAtNight=a.getPreferences(Context.MODE_PRIVATE).getBoolean("ambientNightDim",true);
        clockFormat.setTimeZone(eastern);ampmFormat.setTimeZone(eastern);dateFormat.setTimeZone(eastern);
        setFillViewport(true);setBackgroundColor(BG);setClipToPadding(false);
        build();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(activity);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
    private LinearLayout col(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private GradientDrawable bg(int color,int border,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));g.setStroke(dp(1),border);return g;}
    private LinearLayout card(){LinearLayout p=col();p.setPadding(dp(20),dp(18),dp(20),dp(18));p.setBackground(bg(CARD,LINE,18));return p;}
    private void space(LinearLayout p,int n){View s=new View(activity);p.addView(s,new LinearLayout.LayoutParams(-1,dp(n)));}
    private TextView action(String title,Runnable r){TextView t=text(title,14,FG,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(13),dp(8),dp(13),dp(8));t.setMinHeight(dp(45));t.setBackground(bg(0xff20364a,LINE,10));t.setFocusable(true);t.setOnClickListener(v->r.run());return t;}
    private void addButton(LinearLayout r,TextView b,boolean distribute){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(distribute?0:-2,-2,distribute?1:0);if(r.getChildCount()>0)p.leftMargin=dp(8);r.addView(b,p);}
    private void sectionText(LinearLayout parent,String label){TextView t=text(label,14,TEAL,true);parent.addView(t);space(parent,8);}
    private void build(){
        removeAllViews();
        final boolean wide=getResources().getConfiguration().screenWidthDp>=850;
        LinearLayout root=col();root.setPadding(dp(wide?28:18),dp(20),dp(wide?28:18),dp(22));addView(root,new ScrollView.LayoutParams(-1,-2));
        LinearLayout header=row();TextView brand=text("ISON HOME",20,FG,true);header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));addButton(header,action("Exit ambient",home),false);root.addView(header);space(root,12);
        power=text("Checking charger…",14,TEAL,true);root.addView(power);space(root,14);
        LinearLayout panels=wide?row():col();panels.setGravity(Gravity.TOP);root.addView(panels,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout left=col(),right=col();
        if(wide){LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,-2,4),b=new LinearLayout.LayoutParams(0,-2,5);b.leftMargin=dp(14);panels.addView(left,a);panels.addView(right,b);}
        else{panels.addView(left,new LinearLayout.LayoutParams(-1,-2));space(panels,12);panels.addView(right,new LinearLayout.LayoutParams(-1,-2));}
        LinearLayout clock=card();left.addView(clock);LinearLayout cr=row();cr.setGravity(Gravity.CENTER_VERTICAL);
        time=text("--:--",wide?76:84,FG,true);time.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));time.setSingleLine(true);
        cr.addView(time,new LinearLayout.LayoutParams(0,-2,1));ampm=text("",18,TEAL,true);cr.addView(ampm);clock.addView(cr);space(clock,5);
        date=text("",wide?21:24,MUTED,false);clock.addView(date);space(left,12);
        LinearLayout wc=card();left.addView(wc);sectionText(wc,"BLACKLICK WEATHER");
        weather=text("Loading weather…",31,FG,true);wc.addView(weather);space(wc,8);forecast=text("",16,MUTED,false);wc.addView(forecast);space(wc,8);weatherUpdated=text("",12,MUTED,false);wc.addView(weatherUpdated);
        LinearLayout family=card();right.addView(family);sectionText(family,"TODAY’S FAMILY CALENDAR");agendaStatus=text("Connecting to Family Hub…",16,MUTED,false);family.addView(agendaStatus);agenda=col();family.addView(agenda);
        space(family,12);family.addView(action("Open family calendar",calendar));space(right,12);
        LinearLayout extra=card();right.addView(extra);sectionText(extra,"AT A GLANCE");dinner=text("Dinner  ·  —",16,FG,false);extra.addView(dinner);space(extra,10);chores=text("Chores  ·  —",16,FG,false);extra.addView(chores);space(extra,10);birthday=text("Birthday  ·  —",16,FG,false);extra.addView(birthday);space(extra,10);tomorrow=text("Tomorrow  ·  —",16,FG,false);extra.addView(tomorrow);
        space(root,16);
        LinearLayout shortcuts=row();addButton(shortcuts,action("Home controls",controls),true);addButton(shortcuts,action("Living Scenes",scenes),true);
        dim=action(dimAtNight?"Night dim: on":"Night dim: off",()->{dimAtNight=!dimAtNight;activity.getPreferences(Context.MODE_PRIVATE).edit().putBoolean("ambientNightDim",dimAtNight).apply();dim.setText(dimAtNight?"Night dim: on":"Night dim: off");applyPower();});
        addButton(shortcuts,dim,true);root.addView(shortcuts);
        updateClock();applyPower();
    }
    void start(){
        if(active)return;active=true;generation++;
        Intent sticky=activity.registerReceiver(battery,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));receiverRegistered=true;
        if(sticky!=null)plugged=sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;
        resumeForeground();
    }
    void resumeForeground(){
        if(!active)return;foreground=true;lastRead=0;handler.removeCallbacks(tick);applyPower();tick.run();
    }
    void pauseForeground(){
        foreground=false;generation++;handler.removeCallbacks(tick);applyPower();clearCalendar("Calendar will reconnect when you return.");
    }
    void stop(){
        if(!active)return;active=false;pauseForeground();if(receiverRegistered){activity.unregisterReceiver(battery);receiverRegistered=false;}
    }
    void resize(){build();lastRead=0;}
    private void updateClock(){
        Date now=new Date();time.setText(clockFormat.format(now));ampm.setText(ampmFormat.format(now));date.setText(dateFormat.format(now));applyPower();
    }
    private void applyPower(){
        if(power==null)return;
        boolean keep=active&&foreground&&plugged;
        if(keep)activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        power.setText(plugged?"●  Plugged in  ·  display stays awake":"○  Battery power  ·  normal screen timeout");
        Calendar t=Calendar.getInstance(eastern);int hour=t.get(Calendar.HOUR_OF_DAY);
        float brightness=keep&&dimAtNight&&(hour>=22||hour<7)?0.18f:WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        WindowManager.LayoutParams lp=activity.getWindow().getAttributes();if(lp.screenBrightness!=brightness){lp.screenBrightness=brightness;activity.getWindow().setAttributes(lp);}
    }
    private boolean familyPage(String url){
        if(url==null)return false;Uri u=Uri.parse(url);String p=u.getPath();
        return "https".equals(u.getScheme())&&("isonfamilyhome.com".equals(u.getHost())||"ison-family-hub.web.app".equals(u.getHost()))&&(p==null||p.isEmpty()||p.equals("/")||p.equals("/index.html"));
    }
    private void clearCalendar(String msg){
        agenda.removeAllViews();agendaStatus.setText(msg);
        dinner.setText("Dinner  ·  —");chores.setText("Chores  ·  —");birthday.setText("Birthday  ·  —");tomorrow.setText("Tomorrow  ·  —");
    }
    void refresh(){
        if(!active||!foreground)return;lastRead=System.currentTimeMillis();
        if(!familyPage(hub.getUrl())){clearCalendar("Open the family calendar to connect this tablet.");return;}
        final long token=generation;
        hub.evaluateJavascript(SNAPSHOT,result->{
            if(!active||!foreground||token!=generation||!familyPage(hub.getUrl()))return;
            try{
                Object parsed=new JSONTokener(result).nextValue();
                JSONObject data=parsed instanceof String?new JSONObject((String)parsed):(JSONObject)parsed;
                weather.setText(data.optString("weather","Weather unavailable"));forecast.setText(data.optString("forecast",""));weatherUpdated.setText(data.optString("weatherUpdated",""));
                if(!data.optBoolean("authorized")){clearCalendar(data.optString("message","Open the calendar to connect."));return;}
                JSONArray items=data.optJSONArray("events");agenda.removeAllViews();int total=data.optInt("count",items==null?0:items.length());
                agendaStatus.setText(total==0?"No events scheduled today.":total+" "+(total==1?"event":"events")+" today");
                if(items!=null)for(int i=0;i<items.length();i++){
                    JSONObject e=items.getJSONObject(i);LinearLayout item=row();item.setPadding(0,dp(10),0,dp(2));
                    TextView when=text(e.optString("time"),13,TEAL,true);when.setMinWidth(dp(91));item.addView(when,new LinearLayout.LayoutParams(dp(98),-2));
                    TextView title=text(e.optString("name"),17,FG,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);item.addView(title,new LinearLayout.LayoutParams(0,-2,1));agenda.addView(item);
                }
                if(total>6){TextView more=text("+"+(total-6)+" more in the family calendar",13,MUTED,false);more.setPadding(0,dp(10),0,0);agenda.addView(more);}
                dinner.setText("Dinner  ·  "+data.optString("dinner","Not planned"));chores.setText("Chores  ·  "+data.optString("chores","No chores due"));birthday.setText("Birthday  ·  "+data.optString("birthday","No upcoming birthday"));tomorrow.setText("Tomorrow  ·  "+data.optString("tomorrow","No events"));
            }catch(Exception e){clearCalendar("Calendar is connecting. Open it to check setup.");}
        });
    }
    // Executes only on the already-authorized HTTPS Hub. No credentials, writes, bridge,
    // alternate API, or private-content cache; a disconnected/pairing-pending Hub shows placeholders.
    static final String SNAPSHOT="""
        (() => {
          const txt = id => (document.getElementById(id)?.textContent || '').trim();
          const clean = (value, max=140) => String(value || '').trim().slice(0,max);
          const result = {weather:txt('weatherNow') || 'Loading weather…',forecast:txt('weatherDetails'),weatherUpdated:txt('weatherUpdated'),authorized:false,message:'Connect this tablet from the family calendar.'};
          const sync=window.hubSync, auth=txt('authStatus'), status=txt('syncStatus');
          if(!sync?.authReady){ result.message='Connecting to Family Hub…'; return JSON.stringify(result); }
          if(!sync.active || (!sync.canEdit && !auth.endsWith(' · paired'))) return JSON.stringify(result);
          if(!navigator.onLine || !/^(Shared plans|Calendar updated)/.test(status)){
            result.message='Waiting for the family connection…'; return JSON.stringify(result);
          }
          try {
            const p=new Intl.DateTimeFormat('en-US',{timeZone:'America/New_York',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date());
            const day=['year','month','day'].map(k=>p.find(x=>x.type===k).value).join('-');
            const next=window.FamilyPlanner.addDays(day,1);
            const state=window.PlannerBridge.getState();
            const events=eventsOn(day,{everyone:true});
            const future=eventsOn(next,{everyone:true});
            result.count=events.length;
            result.events=events.slice(0,6).map(e=>({time:clean(e.date<day&&e.source==='google'&&e.time?'Continues':timeLabel(e),24),name:clean(e.name)}));
            result.dinner=clean(state.meals?.[day])||'Not planned';
            result.chores=clean(txt('plannerChoreSummary'))||'No chores due';
            result.birthday=clean(txt('birthdayCount')+' '+txt('birthdayTiming').split(' · ')[0]);
            result.tomorrow=future.length ? future.length+' '+(future.length===1?'event':'events') : 'No events';
            result.authorized=true;
          } catch (_) { result.message='Waiting for the family calendar…'; }
          return JSON.stringify(result);
        })()
        """;
}
