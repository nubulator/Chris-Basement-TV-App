package com.chrisbasement.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

final class AmbientPanel extends FrameLayout {
    static final String[] MODES={"Living dashboard","Family memories","Daily briefing","My teams"};
    static final int[] SECONDS={15,30,60,120,300,600};
    static final String[] TIMES={"15 seconds","30 seconds","1 minute","2 minutes","5 minutes","10 minutes"};
    static final String[] SOURCES={"Family Moments","Ison Christmas","Gehrig Christmas"};
    static final String SCENE="https://ison-family-hub.web.app/living-scenes/backyard.html";
    static final String ALBUM="https://family-christmas-tv.nubulator.chatgpt.site/";
    private static final int BG=0xff081421,CARD=0xff15283a,LINE=0xff36526a,FG=0xfff1f8fc,MUTED=0xffaac2d5,TEAL=0xff72e0cf,GOLD=0xfff6c275;
    private final Activity activity;private final WebView hub;
    private final Runnable home,calendar,controls,scenes;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private final SportsFeed sport;
    private final TimeZone eastern=TimeZone.getTimeZone("America/New_York");
    private final SimpleDateFormat clockFormat=new SimpleDateFormat("h:mm",Locale.US),ampmFormat=new SimpleDateFormat("a",Locale.US),dateFormat=new SimpleDateFormat("EEEE, MMMM d",Locale.US);
    private FrameLayout stage;
    private TextView headerTitle,power,progress,pauseButton,nextButton,clock,clockSuffix,date,weather,forecast,weatherUpdated,agendaStatus,dinner,chores,birthday,tomorrow,photoCaption,photoEmpty,dayForecast;
    private LinearLayout agenda,sportGrid;
    private ImageView photo;
    private WeatherFx weatherFx;
    private WebView scene,album;
    private int mask,seconds,photoSource,mode,rendered=-2,photoIndex=-1;
    private long nextAt,lastRead,lastPhoto,lastModeChange,generation,sceneGeneration;
    private boolean nightDim,nightClock,active,foreground,plugged,receiverRegistered,paused,settingsOpen,photoAllowed;
    private JSONObject latest=new JSONObject();
    private final BroadcastReceiver battery=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){plugged=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;applyPower();}};
    private final Runnable tick=new Runnable(){public void run(){if(!active||!foreground)return;updateClock();long now=SystemClock.elapsedRealtime();int wanted=effectiveMode();
        if(wanted!=rendered){render();nextAt=now+seconds*1000L;}
        if(rendered>=0&&!paused&&!settingsOpen&&now>=nextAt){advance();}
        if(now-lastRead>=15000)refresh();
        if(rendered==1&&photoSource==0&&now-lastPhoto>=12000&&!settingsOpen)loadPhoto();
        if(rendered==3)sport.refresh(()->{if(active&&foreground&&rendered==3)renderSports();});
        updateHeader();handler.postDelayed(this,1000);}};
    AmbientPanel(Activity a,WebView w,Runnable goHome,Runnable goCalendar,Runnable goControls,Runnable goScenes){
        super(a);activity=a;hub=w;home=goHome;calendar=goCalendar;controls=goControls;scenes=goScenes;
        prefs=a.getPreferences(Context.MODE_PRIVATE);sport=new SportsFeed(handler);
        mask=prefs.getInt("ambientMask",15)&15;if(mask==0)mask=15;
        seconds=prefs.getInt("ambientSeconds",60);if(indexOf(SECONDS,seconds)<0)seconds=60;
        photoSource=Math.max(0,Math.min(2,prefs.getInt("ambientPhotoSource",1)));
        nightDim=prefs.getBoolean("ambientNightDim",true);nightClock=prefs.getBoolean("ambientNightClock",true);
        clockFormat.setTimeZone(eastern);ampmFormat.setTimeZone(eastern);dateFormat.setTimeZone(eastern);
        mode=firstMode();build();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private boolean wide(){return getResources().getConfiguration().screenWidthDp>=780;}
    private int firstMode(){for(int i=0;i<4;i++)if((mask&(1<<i))!=0)return i;return 0;}
    private int effectiveMode(){return nightClock&&plugged&&nightHours()?-1:mode;}
    private boolean nightHours(){int h=Calendar.getInstance(eastern).get(Calendar.HOUR_OF_DAY);return h>=22||h<7;}
    private static int indexOf(int[] a,int n){for(int i=0;i<a.length;i++)if(a[i]==n)return i;return -1;}
    private TextView txt(String s,int size,int color,boolean bold){
        TextView t=new TextView(activity);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
    private void set(TextView t,String s){if(t!=null&&!s.contentEquals(t.getText()))t.setText(s);}
    private LinearLayout col(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private GradientDrawable bg(int color,int border,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));g.setStroke(dp(1),border);return g;}
    private LinearLayout card(int color){LinearLayout p=col();p.setPadding(dp(20),dp(17),dp(20),dp(17));p.setBackground(bg(color,LINE,18));return p;}
    private void space(LinearLayout p,int n){p.addView(new View(activity),new LinearLayout.LayoutParams(-1,dp(n)));}
    private TextView button(String label,Runnable r){TextView t=txt(label,13,FG,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(44));t.setPadding(dp(13),dp(8),dp(13),dp(8));t.setBackground(bg(0xff1b3449,LINE,10));t.setFocusable(true);t.setOnClickListener(v->r.run());return t;}
    private void addButton(LinearLayout r,TextView t){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.leftMargin=dp(7);r.addView(t,p);}
    private void section(LinearLayout l,String s){l.addView(txt(s,14,TEAL,true));space(l,9);}
    private void build(){
        removeAllViews();setBackgroundColor(BG);
        LinearLayout shell=col();addView(shell,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout bar=row();bar.setPadding(dp(12),dp(6),dp(12),dp(6));bar.setBackgroundColor(0xff0a1826);shell.addView(bar,new LinearLayout.LayoutParams(-1,dp(58)));
        LinearLayout info=col();bar.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        headerTitle=txt("ISON SHOW 11",18,FG,true);headerTitle.setSingleLine(true);info.addView(headerTitle);
        power=txt("",11,MUTED,false);info.addView(power);
        if(wide()){progress=txt("",12,TEAL,true);bar.addView(progress); }else progress=null;
        pauseButton=button("Pause",()->{paused=!paused;nextAt=SystemClock.elapsedRealtime()+seconds*1000L;updateHeader();});addButton(bar,pauseButton);
        nextButton=button("Next",this::advance);addButton(bar,nextButton);
        addButton(bar,button("Settings",this::openSettings));addButton(bar,button("Exit",home));
        stage=new FrameLayout(activity);shell.addView(stage,new LinearLayout.LayoutParams(-1,0,1));render();applyPower();
    }
    private void advance(){if(effectiveMode()==-1)return;for(int i=1;i<=4;i++){int n=(mode+i)%4;if((mask&(1<<n))!=0){mode=n;break;}}nextAt=SystemClock.elapsedRealtime()+seconds*1000L;if(mode!=rendered)render();updateHeader();}
    private void updateHeader(){
        set(headerTitle,rendered==-1?"ISON SHOW 11  ·  NIGHT":MODES[Math.max(0,rendered)].toUpperCase(Locale.US));
        set(power,plugged?"Plugged in · stays awake":"On battery · normal sleep");
        long left=Math.max(0,(nextAt-SystemClock.elapsedRealtime()+999)/1000);
        set(progress,rendered==-1?"Night clock":paused?"Rotation paused":Integer.bitCount(mask)==1?"Single display":left+"s to next");
        set(pauseButton,paused?"Resume":"Pause");pauseButton.setEnabled(rendered!=-1);nextButton.setEnabled(rendered!=-1&&Integer.bitCount(mask)>1);
    }
    private void detach(WebView v){if(v!=null&&v.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)v.getParent()).removeView(v);}
    private boolean sceneUrl(String url){return SCENE.equals(url);}
    private boolean albumUrl(String url){if(url==null)return false;Uri u=Uri.parse(url);return "https".equals(u.getScheme())&&"family-christmas-tv.nubulator.chatgpt.site".equals(u.getHost());}
    private WebView visual(boolean isAlbum){
        WebView w=new WebView(activity);w.setBackgroundColor(BG);w.getSettings().setJavaScriptEnabled(true);w.getSettings().setDomStorageEnabled(true);w.getSettings().setAllowFileAccess(false);w.getSettings().setAllowContentAccess(false);w.getSettings().setMediaPlaybackRequiresUserGesture(true);w.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);w.getSettings().setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(w,false);
        w.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){if(!r.isForMainFrame())return false;String u=r.getUrl().toString();return !(isAlbum?albumUrl(u):sceneUrl(u));}
            @Override public boolean shouldOverrideUrlLoading(WebView v,String u){return !(isAlbum?albumUrl(u):sceneUrl(u));}
            @Override public void onPageFinished(WebView v,String u){if(!isAlbum&&sceneUrl(u))v.evaluateJavascript("(() => {const e=document.getElementById('controls');if(e)e.style.display='none';})()",null);CookieManager.getInstance().flush();}
        });return w;
    }
    private void render(){
        rendered=effectiveMode();sceneGeneration++;lastModeChange=SystemClock.elapsedRealtime();
        if(scene!=null){scene.onPause();detach(scene);}if(album!=null){album.onPause();detach(album);}
        stage.removeAllViews();weatherFx=null;clock=clockSuffix=date=weather=forecast=weatherUpdated=agendaStatus=dinner=chores=birthday=tomorrow=photoCaption=photoEmpty=dayForecast=null;agenda=sportGrid=null;photo=null;
        if(rendered==-1)nightView();
        else if(rendered==0)living();
        else if(rendered==1)memories();
        else if(rendered==2)briefing();
        else{sportsView();sport.refresh(()->{if(active&&foreground&&rendered==3)renderSports();});}
        updateClock();bindSnapshot();updateHeader();
    }
    private void clockIn(LinearLayout v,int size){LinearLayout r=row();clock=txt("",size,FG,false);clock.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));clock.setSingleLine(true);r.addView(clock);clockSuffix=txt("",size>=72?21:15,TEAL,true);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.leftMargin=dp(9);r.addView(clockSuffix,p);v.addView(r);date=txt("",size>=72?23:17,MUTED,false);v.addView(date);}
    private void living(){
        if(scene==null){scene=visual(false);scene.loadUrl(SCENE);}
        stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));scene.onResume();weatherFx=new WeatherFx();stage.addView(weatherFx,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout overlay=card(0xe10e2132);FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(wide()?dp(420):-1,-2,Gravity.BOTTOM|Gravity.START);p.setMargins(dp(18),dp(12),dp(18),dp(18));stage.addView(overlay,p);
        clockIn(overlay,wide()?84:72);space(overlay,12);weather=txt("Loading weather…",24,FG,true);overlay.addView(weather);space(overlay,5);forecast=txt("",14,MUTED,false);overlay.addView(forecast);
        space(overlay,12);agendaStatus=txt("Connecting to Family Hub…",16,TEAL,true);overlay.addView(agendaStatus);dinner=txt("",15,FG,false);overlay.addView(dinner);space(overlay,10);
        LinearLayout buttons=row();addButton(buttons,button("Family calendar",calendar));addButton(buttons,button("Home controls",controls));overlay.addView(buttons);
    }
    private final class WeatherFx extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private int kind;
        WeatherFx(){super(AmbientPanel.this.activity);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void setCondition(String s){String v=s.toLowerCase(Locale.US);kind=v.contains("snow")||v.contains("flurr")?1:v.contains("rain")||v.contains("drizzle")||v.contains("thunder")?2:0;invalidate();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);if(kind==0||!active||!foreground||rendered!=0)return;
            float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;double t=SystemClock.elapsedRealtime()/1000.0;
            for(int i=0;i<25;i++){float x=(float)((i*137.51+t*(kind==1?8:32))%w),y=(float)((i*71.29+t*(kind==1?19:180))%h);
                if(kind==1){paint.setColor(0x85f3f8ff);c.drawCircle(x,y,dp(1.2f+(i%3)*0.45f),paint);}
                else {paint.setColor(0x5087b9e4);paint.setStrokeWidth(dp(1));c.drawLine(x,y,x-dp(3),y+dp(12),paint);}}
            postInvalidateDelayed(70);
        }
    }
    private void memories(){
        if(photoSource>0){
            if(album==null)album=visual(true);String url=ALBUM+(photoSource==1?"#ison":"#gehrig");
            stage.addView(album,new FrameLayout.LayoutParams(-1,-1));album.onResume();if(!url.equals(album.getUrl()))album.loadUrl(url);return;
        }
        photo=new ImageView(activity);photo.setScaleType(ImageView.ScaleType.FIT_CENTER);photo.setBackgroundColor(0xff050a11);stage.addView(photo,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout center=col();center.setGravity(Gravity.CENTER);center.setPadding(dp(24),dp(20),dp(24),dp(20));photoEmpty=txt("Connecting to your family photos…",22,MUTED,true);photoEmpty.setGravity(Gravity.CENTER);center.addView(photoEmpty);stage.addView(center,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout footer=card(0xdc10202e);clockIn(footer,48);space(footer,6);photoCaption=txt("Family Moments",17,FG,true);footer.addView(photoCaption);space(footer,8);footer.addView(button("Open Family Hub",calendar));FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(wide()?dp(310):-2,-2,Gravity.BOTTOM|Gravity.START);p.setMargins(dp(18),0,dp(18),dp(18));stage.addView(footer,p);
        lastPhoto=0;if(active&&foreground)loadPhoto();
    }
    private LinearLayout scrollContent(){
        ScrollView sc=new ScrollView(activity);sc.setFillViewport(true);stage.addView(sc,new FrameLayout.LayoutParams(-1,-1));LinearLayout root=col();root.setPadding(dp(20),dp(18),dp(20),dp(22));sc.addView(root,new ScrollView.LayoutParams(-1,-2));return root;
    }
    private void briefing(){
        LinearLayout root=scrollContent();LinearLayout top=row();LinearLayout left=col();clockIn(left,wide()?62:58);top.addView(left,new LinearLayout.LayoutParams(0,-2,1));top.addView(button("Open calendar",calendar));root.addView(top);space(root,16);
        LinearLayout panels=wide()?row():col();panels.setGravity(Gravity.TOP);root.addView(panels);
        LinearLayout a=card(CARD),b=col();
        if(wide()){LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,-2,5),bp=new LinearLayout.LayoutParams(0,-2,4);bp.leftMargin=dp(14);panels.addView(a,ap);panels.addView(b,bp);}else{panels.addView(a);space(panels,14);panels.addView(b);}
        section(a,"TODAY’S FAMILY CALENDAR");agendaStatus=txt("Connecting to Family Hub…",16,MUTED,false);a.addView(agendaStatus);agenda=col();a.addView(agenda);space(a,14);
        LinearLayout wc=card(CARD);b.addView(wc);section(wc,"BLACKLICK WEATHER");weather=txt("Loading weather…",27,FG,true);wc.addView(weather);space(wc,6);forecast=txt("",15,MUTED,false);wc.addView(forecast);space(wc,10);dayForecast=txt("",15,FG,false);wc.addView(dayForecast);space(wc,7);weatherUpdated=txt("",11,MUTED,false);wc.addView(weatherUpdated);
        space(b,12);LinearLayout glance=card(CARD);b.addView(glance);section(glance,"AT A GLANCE");dinner=txt("",17,FG,true);glance.addView(dinner);space(glance,10);chores=txt("",15,MUTED,false);glance.addView(chores);space(glance,10);birthday=txt("",15,MUTED,false);glance.addView(birthday);space(glance,10);tomorrow=txt("",15,MUTED,false);glance.addView(tomorrow);
    }
    private void nightView(){LinearLayout v=col();v.setGravity(Gravity.CENTER);stage.setBackgroundColor(0xff03080e);stage.addView(v,new FrameLayout.LayoutParams(-1,-1));clockIn(v,wide()?142:100);date.setGravity(Gravity.CENTER);clock.setTextColor(0xffaac5cf);clockSuffix.setTextColor(0xff789ba6);space(v,18);weather=txt("",23,0xff7c9fac,false);weather.setGravity(Gravity.CENTER);v.addView(weather);}
    private void sportsView(){LinearLayout root=scrollContent();TextView t=txt("MY TEAMS",30,FG,true);root.addView(t);space(root,5);root.addView(txt("Scores and upcoming games  ·  ESPN",14,MUTED,false));space(root,16);sportGrid=col();root.addView(sportGrid);renderSports();}
    private void renderSports(){if(sportGrid==null)return;sportGrid.removeAllViews();int n=wide()?3:2;int[] colors={0xffe38655,0xffdf525a,0xffdf525a,0xffe05d60,0xff6794c9,0xffd7ad60};
        for(int i=0;i<SportsFeed.TEAMS.length;i+=n){LinearLayout r=row();r.setGravity(Gravity.TOP);sportGrid.addView(r);for(int j=0;j<n&&i+j<SportsFeed.TEAMS.length;j++){int k=i+j;SportsFeed.Game g=sport.games[k];LinearLayout v=card(CARD);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(wide()?170:178),1);if(j>0)p.leftMargin=dp(11);r.addView(v,p);
            TextView label=txt(SportsFeed.TEAMS[k][0],14,colors[k],true);v.addView(label);space(v,12);TextView match=txt(g.matchup,17,FG,true);match.setMaxLines(2);v.addView(match);space(v,7);if(!g.score.isEmpty()){TextView score=txt(g.score,26,FG,true);v.addView(score);space(v,5);}String s=g.status;if(g.received>0&&System.currentTimeMillis()-g.received>300000)s="Last known · "+s;v.addView(txt(s,13,g.live?TEAL:MUTED,false));}space(sportGrid,12);}}
    private void openSettings(){
        settingsOpen=true;ScrollView sc=new ScrollView(activity);LinearLayout v=col();v.setPadding(dp(20),dp(12),dp(20),dp(18));sc.addView(v);
        v.addView(txt("Displays to rotate",18,FG,true));CheckBox[] choices=new CheckBox[4];for(int i=0;i<4;i++){CheckBox c=new CheckBox(activity);c.setText(MODES[i]);c.setChecked((mask&(1<<i))!=0);v.addView(c);choices[i]=c;}
        space(v,8);v.addView(txt("Time on each display",16,FG,true));Spinner interval=new Spinner(activity);interval.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,TIMES));interval.setSelection(indexOf(SECONDS,seconds));v.addView(interval);space(v,9);
        v.addView(txt("Family photo source",16,FG,true));Spinner images=new Spinner(activity);images.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,SOURCES));images.setSelection(photoSource);v.addView(images);
        CheckBox dim=new CheckBox(activity);dim.setText("Dim at night (10 PM–7 AM)");dim.setChecked(nightDim);v.addView(dim);
        CheckBox night=new CheckBox(activity);night.setText("Use quiet night clock while plugged in");night.setChecked(nightClock);v.addView(night);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Customize Ison Show 11").setView(sc).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{int bits=0;for(int i=0;i<4;i++)if(choices[i].isChecked())bits|=1<<i;if(bits==0){Toast.makeText(activity,"Choose at least one display.",Toast.LENGTH_SHORT).show();return;}
            mask=bits;seconds=SECONDS[interval.getSelectedItemPosition()];photoSource=images.getSelectedItemPosition();nightDim=dim.isChecked();nightClock=night.isChecked();
            prefs.edit().putInt("ambientMask",mask).putInt("ambientSeconds",seconds).putInt("ambientPhotoSource",photoSource).putBoolean("ambientNightDim",nightDim).putBoolean("ambientNightClock",nightClock).apply();
            if((mask&(1<<mode))==0)mode=firstMode();nextAt=SystemClock.elapsedRealtime()+seconds*1000L;render();dialog.dismiss();}));
        dialog.setOnDismissListener(d->{settingsOpen=false;nextAt=SystemClock.elapsedRealtime()+seconds*1000L;});dialog.show();
    }
    private void updateClock(){Date now=new Date();set(clock,clockFormat.format(now));set(clockSuffix,ampmFormat.format(now));set(date,dateFormat.format(now));applyPower();}
    private void applyPower(){boolean keep=active&&foreground&&plugged;if(keep)activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        float bright=keep&&nightDim&&nightHours()?0.18f:WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;WindowManager.LayoutParams lp=activity.getWindow().getAttributes();if(lp.screenBrightness!=bright){lp.screenBrightness=bright;activity.getWindow().setAttributes(lp);}}
    void start(){if(active)return;active=true;generation++;Intent sticky=activity.registerReceiver(battery,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));receiverRegistered=true;if(sticky!=null)plugged=sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;render();resumeForeground();}
    void resumeForeground(){if(!active)return;foreground=true;lastRead=0;lastPhoto=0;nextAt=SystemClock.elapsedRealtime()+seconds*1000L;handler.removeCallbacks(tick);if(rendered==0&&scene!=null)scene.onResume();if(weatherFx!=null)weatherFx.invalidate();if(rendered==1&&photoSource>0&&album!=null)album.onResume();applyPower();tick.run();}
    void pauseForeground(){foreground=false;generation++;handler.removeCallbacks(tick);if(scene!=null)scene.onPause();if(album!=null)album.onPause();latest=new JSONObject();if(photo!=null)photo.setImageDrawable(null);bindSnapshot();applyPower();}
    void stop(){if(!active)return;active=false;pauseForeground();if(receiverRegistered){activity.unregisterReceiver(battery);receiverRegistered=false;}sport.close();if(scene!=null){detach(scene);scene.stopLoading();scene.destroy();scene=null;}if(album!=null){detach(album);album.stopLoading();album.destroy();album=null;}}
    void resize(){build();lastRead=0;lastPhoto=0;}
    private boolean familyPage(String url){if(url==null)return false;Uri u=Uri.parse(url);String p=u.getPath();return "https".equals(u.getScheme())&&("isonfamilyhome.com".equals(u.getHost())||"ison-family-hub.web.app".equals(u.getHost()))&&(p==null||p.isEmpty()||p.equals("/")||p.equals("/index.html"));}
    private JSONObject result(String r)throws Exception{Object p=new JSONTokener(r).nextValue();return p instanceof String?new JSONObject((String)p):(JSONObject)p;}
    void refresh(){if(!active||!foreground)return;lastRead=SystemClock.elapsedRealtime();if(!familyPage(hub.getUrl())){latest=new JSONObject();bindSnapshot();return;}final long token=generation;
        hub.evaluateJavascript(SNAPSHOT,r->{if(!active||!foreground||token!=generation||!familyPage(hub.getUrl()))return;try{latest=result(r);}catch(Exception e){latest=new JSONObject();}bindSnapshot();});}
    private void bindSnapshot(){boolean allowed=latest.optBoolean("authorized");photoAllowed=allowed;if(weatherFx!=null)weatherFx.setCondition(latest.optString("weather",""));set(weather,latest.optString("weather","Weather connecting…"));set(forecast,latest.optString("forecast",""));set(weatherUpdated,latest.optString("weatherUpdated",""));set(dayForecast,latest.optString("threeDay",""));
        JSONArray items=allowed?latest.optJSONArray("events"):null;int count=allowed?latest.optInt("count",0):0;
        if(!allowed){set(agendaStatus,latest.optString("message","Connecting to Family Hub…"));set(dinner,"Dinner · —");set(chores,"Chores · —");set(birthday,"Birthday · —");set(tomorrow,"Tomorrow · —");if(agenda!=null)agenda.removeAllViews();if(photo!=null){photo.setImageDrawable(null);set(photoEmpty,"Open Family Hub to connect your private photos.");photoEmpty.setVisibility(VISIBLE);}}
        else{String summary=count==0?"No events scheduled today":count+" "+(count==1?"event":"events")+" today";
            if(rendered==0&&items!=null&&items.length()>0){JSONObject next=items.optJSONObject(0);if(next!=null)summary=next.optString("time")+" · "+next.optString("name");}
            set(agendaStatus,summary);set(dinner,"Dinner · "+latest.optString("dinner","Not planned"));set(chores,"Chores · "+latest.optString("chores","No chores due"));set(birthday,"Birthday · "+latest.optString("birthday","No upcoming birthday"));set(tomorrow,"Tomorrow · "+latest.optString("tomorrow","No events"));
            if(agenda!=null){agenda.removeAllViews();if(items!=null)for(int i=0;i<items.length();i++){JSONObject e=items.optJSONObject(i);if(e==null)continue;LinearLayout line=row();line.setPadding(0,dp(12),0,dp(5));TextView when=txt(e.optString("time"),13,TEAL,true);line.addView(when,new LinearLayout.LayoutParams(dp(98),-2));TextView title=txt(e.optString("name"),17,FG,true);title.setMaxLines(2);line.addView(title,new LinearLayout.LayoutParams(0,-2,1));agenda.addView(line);}if(count>6){space(agenda,7);agenda.addView(txt("+"+(count-6)+" more in the family calendar",13,MUTED,false));}}
        }}
    private void loadPhoto(){lastPhoto=SystemClock.elapsedRealtime();if(!active||!foreground||rendered!=1||photoSource!=0||photo==null)return;if(!familyPage(hub.getUrl()))return;final long token=generation,version=sceneGeneration;final int index=photoIndex;
        hub.evaluateJavascript(PHOTO.replace("__INDEX__",Integer.toString(index)),raw->{if(!active||!foreground||token!=generation||version!=sceneGeneration||rendered!=1||photo==null||!familyPage(hub.getUrl()))return;
            try{JSONObject p=result(raw);String data=p.optString("photo");if(!p.optBoolean("authorized")||data.isEmpty()||data.length()>1500000){photo.setImageDrawable(null);set(photoEmpty,p.optBoolean("authorized")?"No Family Moments yet. Add them in Family Hub or select a Christmas album in Settings.":"Pair or sign in to Family Hub to view family photos.");photoEmpty.setVisibility(VISIBLE);return;}
                int comma=data.indexOf(',');if(comma<0||!data.substring(0,comma).matches("data:image/(jpeg|png|webp);base64"))throw new IllegalArgumentException();byte[] bytes=Base64.decode(data.substring(comma+1),Base64.DEFAULT);BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>6000||bounds.outHeight>6000)throw new IllegalArgumentException();BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=(bounds.outWidth>2500||bounds.outHeight>2500)?2:1;Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);if(b==null)throw new IllegalArgumentException();photoIndex=p.optInt("index",-1);photo.setAlpha(0f);photo.setImageBitmap(b);photo.animate().alpha(1f).setDuration(850).start();photoEmpty.setVisibility(GONE);set(photoCaption,p.optString("name","Family moment"));
            }catch(Exception e){photo.setImageDrawable(null);set(photoEmpty,"Photo unavailable. Retrying…");photoEmpty.setVisibility(VISIBLE);}});
    }
    static final String PHOTO="""
        (()=>{const t=id=>(document.getElementById(id)?.textContent||'').trim(),s=window.hubSync;
        const ok=!!(s?.authReady&&s.active&&(s.canEdit||t('authStatus').endsWith(' · paired'))&&navigator.onLine&&/^(Shared plans|Calendar updated)/.test(t('syncStatus')));
        if(!ok)return JSON.stringify({authorized:false});
        try{const a=momentRecords();if(!a.length)return JSON.stringify({authorized:true});let i=Math.floor(Math.random()*a.length);if(a.length>1&&i===__INDEX__)i=(i+1)%a.length;const p=a[i];return JSON.stringify({authorized:true,index:i,name:String(p.name||'Family moment').slice(0,80),photo:p.photo});}catch(e){return JSON.stringify({authorized:true});}})()
        """;
    static final String SNAPSHOT="""
        (() => {
          const txt = id => (document.getElementById(id)?.textContent || '').trim();
          const clean = (value, max=140) => String(value || '').trim().slice(0,max);
          const result = {weather:txt('weatherNow') || 'Loading weather…',forecast:txt('weatherDetails'),weatherUpdated:txt('weatherUpdated'),authorized:false,message:'Connect this tablet from the family calendar.'};
          try{const cache=JSON.parse(localStorage.getItem('ison-weather-blacklick-v1')||'null');const d=cache?.data?.daily;if(d&&Array.isArray(d.time)){result.threeDay=d.time.slice(0,3).map((day,i)=>{const hi=d.temperature_2m_max?.[i],lo=d.temperature_2m_min?.[i];if(!Number.isFinite(hi)||!Number.isFinite(lo))return '';return new Date(day+'T12:00:00').toLocaleDateString('en-US',{weekday:'short'})+'  '+Math.round(hi)+'° / '+Math.round(lo)+'°  '+(window.Household?.weatherLabel?.(d.weather_code?.[i])||'');}).filter(Boolean).join('  ·  ');}}catch(_){}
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
