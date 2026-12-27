package com.chrisbasement.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import java.util.Locale;

public final class MainActivity extends Activity {
    static final String HUB="https://isonfamilyhome.com/";
    static final String LIVE_AMBIENT=HUB+"tablet-ambient/";
    static final String MOBILE="https://ison-home-mobile-705590637292.web.app/";
    static final String COMMAND="http://192.168.5.162:3002/";
    static final String SCENES="https://ison-family-hub.web.app/living-scenes/";
    static final String BASEMENT="https://nubulator.github.io/Chris-basement/";
    static final String GARAGE="https://nubulator.github.io/Jim-Amys-Garage/";
    static final int BG=0xff0a1420, PANEL=0xff15283b, LINE=0xff28445b, TEXT=0xfff4f7fa, SUB=0xffa9bed0, ACCENT=0xff54d4c4;
    private LinearLayout root, toolbar, page;
    private FrameLayout body;
    private ScrollView dashboard;
    private WebView web;
    private TextView heading, errorText;
    private LinearLayout errorPanel;
    private ProgressBar loading;
    private String currentTitle="Ison Home", lastUrl=HUB;
    private boolean home=true;
    private View videoView;
    private WebChromeClient.CustomViewCallback videoCallback;
    private String failedUrl;
    private boolean resetHistory;
    private AmbientPanel ambient;
    private boolean liveAmbient, plugged, foreground, nightDimmed, powerReceiverRegistered;
    private final BroadcastReceiver powerReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){plugged=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;updateAmbientPower();}};
    private boolean livePage(String url){if(url==null)return false;Uri u=Uri.parse(url);return "https".equals(u.getScheme())&&("isonfamilyhome.com".equals(u.getHost())||"ison-family-hub.web.app".equals(u.getHost()))&&("/tablet-ambient/".equals(u.getPath())||"/tablet-ambient/index.html".equals(u.getPath()));}
    private void updateAmbientPower(){
        if(!liveAmbient)return;
        boolean keep=plugged&&foreground;
        if(keep)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams a=getWindow().getAttributes();float b=keep&&nightDimmed?0.18f:WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;if(a.screenBrightness!=b){a.screenBrightness=b;getWindow().setAttributes(a);}
        if(web!=null&&livePage(web.getUrl()))web.evaluateJavascript("if(window.isonPowerChanged)window.isonPowerChanged("+plugged+")",null);
    }
    private void stopLiveAmbient(){
        if(!liveAmbient)return;liveAmbient=false;nightDimmed=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_FULLSCREEN);
        WindowManager.LayoutParams a=getWindow().getAttributes();a.screenBrightness=WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;getWindow().setAttributes(a);
        getWindow().getDecorView().setSystemUiVisibility(0);toolbar.setVisibility(View.VISIBLE);
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int sp,int color,boolean bold){
        TextView t=new TextView(this); t.setText(value);t.setTextSize(sp);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private GradientDrawable surface(int fill,int stroke,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(fill); d.setCornerRadius(dp(radius)); d.setStroke(dp(1),stroke); return d;
    }
    private LinearLayout column(){ LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l; }
    private LinearLayout line(){ LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l; }
    private void click(View v,Runnable r) {v.setOnClickListener(x->r.run());v.setFocusable(true);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        root=column();root.setBackgroundColor(BG);setContentView(root);
        toolbar=line();toolbar.setPadding(dp(12),dp(7),dp(12),dp(7));toolbar.setBackgroundColor(0xff101e2e);
        root.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(58)));
        heading=text("ISON HOME",19,TEXT,true);
        body=new FrameLayout(this);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        setupWeb();
        Intent battery=registerReceiver(powerReceiver,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));powerReceiverRegistered=true;if(battery!=null)plugged=battery.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;
        home=true;showHome();
        if(state!=null){if(state.getBoolean("ambient"))enterAmbient();else{String url=state.getString("url");if(url!=null && usable(url))open(state.getString("title","Ison Home"),url);}}
    }
    private TextView button(String label,Runnable action){
        TextView b=text(label,14,TEXT,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(10),0,dp(10),0);
        b.setMinWidth(dp(48));b.setMinHeight(dp(44));b.setBackground(surface(PANEL,LINE,10));click(b,action);return b;
    }
    private void addButton(String title,Runnable action){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-1);p.leftMargin=dp(7);
        toolbar.addView(button(title,action),p);
    }
    private void renderToolbar(){
        toolbar.removeAllViews();
        if(!home){addButton("‹ Back",this::goBack);addButton("Home",this::showHome);}
        heading.setText(home?"ISON HOME":currentTitle);heading.setSingleLine(true);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hlp=new LinearLayout.LayoutParams(0,-2,1);hlp.leftMargin=dp(9);toolbar.addView(heading,hlp);
        if(home){addButton("Ambient",this::enterAmbient);addButton("About",this::about);}
        else{addButton("Reload",this::retry);addButton("Browser",()->openExternal(currentUrl()));}
    }
    private void about(){
        new AlertDialog.Builder(this).setTitle("Ison Home · Tablet Edition").setMessage("Ambient Mode checks for live display updates automatically. Live family websites update without a new APK. Ison Command uses your home Wi-Fi and the existing PC service. Account access stays with each service. If a sign-in or a video cannot run inside the app, use Browser.").setPositiveButton("OK",null).show();
    }
    private static final String[][] HOME_TILES={
        {"Ison Command Center","Lights, cameras, thermostat and home controls","⌂",COMMAND},
        {"Family Hub","Calendar, meals, chores and family updates","▦",HUB},
        {"Ison Home on the Go","Shopping list, recipes and Christmas HQ","☰",MOBILE},
        {"Living Scenes","Backyard, aquarium and seasonal scenes","◈",SCENES},
        {"Family Christmas Albums","Private paired family albums","▧",SCENES+"family-christmas-albums.html"},
        {"Game Room","Family trivia and arcade games","✥",BASEMENT+"games.html"},
        {"Chris’s Basement","Sports and basement dashboard","▣",BASEMENT},
        {"Jim & Amy’s Garage","Garage dashboard","⌂",GARAGE},
        {"Music Lounge","Music and entertainment","♫",BASEMENT+"music.html"},
        {"Screensaver Studio","Family display and scenes","◉","https://ison-family-hub.web.app/screensaver/"}
    };
    private void showHome(){
        if(videoView!=null)hideVideo();
        leaveAmbient();
        home=true;currentTitle="Ison Home";renderToolbar();page.setVisibility(View.GONE);web.onPause();loading.setVisibility(View.GONE);errorPanel.setVisibility(View.GONE);
        if(dashboard!=null)body.removeView(dashboard);
        dashboard=new ScrollView(this);dashboard.setFillViewport(true);
        LinearLayout content=column();content.setPadding(dp(20),dp(18),dp(20),dp(28));
        dashboard.addView(content,new ScrollView.LayoutParams(-1,-2));
        TextView eyebrow=text("HOME COMMAND CENTER",14,ACCENT,true);content.addView(eyebrow);
        TextView welcome=text("Everything at home.",32,TEXT,true);welcome.setPadding(0,dp(6),0,dp(5));content.addView(welcome);
        TextView note=text("Choose a room, family tool or control.",16,SUB,false);note.setPadding(0,0,0,dp(17));content.addView(note);
        TextView ambientButton=button("◷  Ambient Mode  ·  clock, weather & today",this::enterAmbient);
        ambientButton.setBackground(surface(0xff173b40,0xff4ebeb6,15));
        LinearLayout.LayoutParams ambientLp=new LinearLayout.LayoutParams(-1,dp(64));ambientLp.bottomMargin=dp(14);content.addView(ambientButton,ambientLp);
        int columns=getResources().getConfiguration().screenWidthDp>=850?3:2;
        for(int i=0;i<HOME_TILES.length;i+=columns){
            LinearLayout row=line();row.setGravity(Gravity.TOP);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.bottomMargin=dp(12);content.addView(row,rp);
            for(int j=0;j<columns;j++){
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(148),1);if(j>0)p.leftMargin=dp(12);
                if(i+j>=HOME_TILES.length){row.addView(new View(this),p);continue;}
                String[] s=HOME_TILES[i+j];LinearLayout tile=column();tile.setPadding(dp(16),dp(13),dp(16),dp(12));
                tile.setBackground(surface(i+j==0?0xff173b40:PANEL,i+j==0?0xff4ebeb6:LINE,15));
                TextView icon=text(s[2],28,ACCENT,true);tile.addView(icon);
                TextView title=text(s[0],17,TEXT,true);title.setPadding(0,dp(4),0,dp(4));tile.addView(title);
                TextView desc=text(s[1],13,SUB,false);desc.setMaxLines(2);tile.addView(desc);
                tile.setContentDescription(s[0]+": "+s[1]);click(tile,()->open(s[0],s[3]));row.addView(tile,p);
            }
        }
        TextView foot=text("Home controls require the home Wi-Fi and a running Command Center PC.",13,SUB,false);content.addView(foot);
        body.addView(dashboard,new FrameLayout.LayoutParams(-1,-1));
    }
    private boolean local(Uri u){
        if(!"http".equalsIgnoreCase(u.getScheme()) || !"192.168.5.162".equals(u.getHost()))return false;
        return u.getPort()==3002 || u.getPort()==3001 || u.getPort()==4173;
    }
    private boolean trustedHttps(Uri u){
        String h=u.getHost();if(h==null || !"https".equalsIgnoreCase(u.getScheme()))return false;
        h=h.toLowerCase(Locale.ROOT);
        if(h.equals("isonfamilyhome.com")||h.equals("ison-family-hub.web.app")||h.equals("ison-home-mobile-705590637292.web.app"))return true;
        if(h.equals("nubulator.github.io")){String p=u.getPath();return p!=null && (p.startsWith("/Chris-basement/")||p.startsWith("/Jim-Amys-Garage/"));}
        return h.equals("bernie-bernie-family-card-night.nubulator.chatgpt.site")||h.equals("family-christmas-tv.nubulator.chatgpt.site");
    }
    private boolean usable(String url){if(url==null)return false;Uri u=Uri.parse(url);return trustedHttps(u)||local(u);}
    private String currentUrl(){String url=web.getUrl();return failedUrl!=null?failedUrl:(url!=null&&usable(url)?url:lastUrl);}
    private void open(String name,String url){
        leaveAmbient();
        if(!usable(url)){openExternal(url);return;}
        if(dashboard!=null){body.removeView(dashboard);dashboard=null;}home=false;currentTitle=name;lastUrl=url;failedUrl=null;renderToolbar();
        page.setVisibility(View.VISIBLE);web.onResume();errorPanel.setVisibility(View.GONE);resetHistory=true;web.loadUrl(url);
    }
    private void enterAmbient(){
        if(liveAmbient)return;open("Ison Show 11",LIVE_AMBIENT);liveAmbient=true;nightDimmed=false;toolbar.setVisibility(View.GONE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);updateAmbientPower();
    }
    private void enterOfflineAmbient(){
        if(ambient!=null)return;
        open("Family Hub",HUB);
        ambient=new AmbientPanel(this,web,this::showHome,this::showAmbientCalendar,()->open("Ison Command Center",COMMAND),()->open("Living Scenes",SCENES));
        toolbar.setVisibility(View.GONE);
        page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        body.addView(ambient,new FrameLayout.LayoutParams(-1,-1));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        ambient.start();
    }
    private void leaveAmbient(){
        stopLiveAmbient();
        if(ambient==null)return;
        AmbientPanel previous=ambient;ambient=null;previous.stop();body.removeView(previous);
        page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(0);
        toolbar.setVisibility(View.VISIBLE);
    }
    private void showAmbientCalendar(){
        leaveAmbient();home=false;currentTitle="Family Hub";renderToolbar();page.setVisibility(View.VISIBLE);web.onResume();
    }
    private void setupWeb(){
        page=column();body.addView(page,new FrameLayout.LayoutParams(-1,-1));
        loading=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);loading.setMax(100);page.addView(loading,new LinearLayout.LayoutParams(-1,dp(3)));
        FrameLayout webFrame=new FrameLayout(this);page.addView(webFrame,new LinearLayout.LayoutParams(-1,0,1));
        web=new WebView(this);web.setBackgroundColor(BG);webFrame.addView(web,new FrameLayout.LayoutParams(-1,-1));
        web.getSettings().setUserAgentString(web.getSettings().getUserAgentString()+" IsonShow11/1.3");
        web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setLoadWithOverviewMode(true);
        web.getSettings().setUseWideViewPort(true);web.getSettings().setBuiltInZoomControls(true);web.getSettings().setDisplayZoomControls(false);
        web.getSettings().setMediaPlaybackRequiresUserGesture(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.getSettings().setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){return req.isForMainFrame()&&route(req.getUrl());}
            @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return route(Uri.parse(url));}
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap favicon){if(home)return;loading.setVisibility(View.VISIBLE);loading.setProgress(0);if(usable(url))lastUrl=url;}
            @Override public void onPageFinished(WebView v,String url){loading.setVisibility(View.GONE);if(resetHistory&&!home&&usable(url)){web.clearHistory();resetHistory=false;}CookieManager.getInstance().flush();if(ambient!=null)ambient.refresh();if(liveAmbient)updateAmbientPower();}
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError err){if(req.isForMainFrame()&&!home)showError(req.getUrl().toString(),err.getDescription().toString());}
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest req,WebResourceResponse err){if(req.isForMainFrame()&&!home&&err.getStatusCode()>=500)showError(req.getUrl().toString(),"Server error "+err.getStatusCode());}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView view,int progress){loading.setProgress(progress);loading.setVisibility(!home&&progress<100?View.VISIBLE:View.GONE);}
            @Override public void onShowCustomView(View v,CustomViewCallback cb){if(videoView!=null){cb.onCustomViewHidden();return;}videoView=v;videoCallback=cb;body.addView(v,new FrameLayout.LayoutParams(-1,-1));toolbar.setVisibility(View.GONE);page.setVisibility(View.GONE);getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
            @Override public void onHideCustomView(){hideVideo();}
        });
        errorPanel=column();errorPanel.setGravity(Gravity.CENTER);errorPanel.setPadding(dp(25),dp(25),dp(25),dp(25));errorPanel.setBackgroundColor(BG);
        TextView errorTitle=text("Unable to connect",24,TEXT,true);errorPanel.addView(errorTitle);
        errorText=text("",16,SUB,false);errorText.setGravity(Gravity.CENTER);errorText.setPadding(0,dp(12),0,dp(20));errorPanel.addView(errorText);
        errorPanel.addView(button("Try again",this::retry));errorPanel.addView(button("Open built-in ambient fallback",this::enterOfflineAmbient));errorPanel.addView(button("Home",this::showHome));errorPanel.addView(button("Open in browser",()->openExternal(currentUrl())));
        webFrame.addView(errorPanel,new FrameLayout.LayoutParams(-1,-1));errorPanel.setVisibility(View.GONE);
        web.setDownloadListener((url,ua,disposition,mime,length)->openExternal(url));
    }
    private boolean route(Uri uri){
        if("ison-app".equals(uri.getScheme())){
            if(liveAmbient&&livePage(web.getUrl())){String action=uri.getHost();if("exit".equals(action))showHome();
                else if("controls".equals(action))open("Ison Command Center",COMMAND);
                else if("ison".equals(action)||"gehrig".equals(action))open("Family Christmas Albums","https://family-christmas-tv.nubulator.chatgpt.site/#"+action);
                else if("dim".equals(action)||"bright".equals(action)){
                    boolean dim="dim".equals(action);if(nightDimmed!=dim){nightDimmed=dim;updateAmbientPower();}
                }
            }return true;
        }
        if(usable(uri.toString()))return false;
        // The system browser handles OAuth, external media, downloads, and vendor sites.
        if(ambient!=null)return true;
        if("https".equalsIgnoreCase(uri.getScheme()))openExternal(uri.toString());
        else Toast.makeText(this,"This link is not available in Ison Home.",Toast.LENGTH_SHORT).show();
        return true;
    }
    private void openExternal(String url){
        if(url==null)return;Uri u=Uri.parse(url);
        if(!"https".equalsIgnoreCase(u.getScheme())&&!local(u)){Toast.makeText(this,"This address is not supported.",Toast.LENGTH_SHORT).show();return;}
        try{startActivity(new Intent(Intent.ACTION_VIEW,u));}
        catch(Exception e){new AlertDialog.Builder(this).setMessage("Open this address in Silk:\n"+url).setPositiveButton("OK",null).show();}
    }
    private void showError(String url,String msg){
        failedUrl=url;loading.setVisibility(View.GONE);errorPanel.setVisibility(View.VISIBLE);
        errorText.setText(local(Uri.parse(url))?"Connect the tablet to your home Wi-Fi and check that the Command Center service is running on your PC.\n\n"+msg:"Check your internet connection and try again.\n\n"+msg);
    }
    private void retry(){String url=currentUrl();failedUrl=null;errorPanel.setVisibility(View.GONE);if(usable(url))web.loadUrl(url);}
    private void hideVideo(){if(videoView==null)return;body.removeView(videoView);videoView=null;toolbar.setVisibility(View.VISIBLE);if(!home)page.setVisibility(View.VISIBLE);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(videoCallback!=null){WebChromeClient.CustomViewCallback cb=videoCallback;videoCallback=null;cb.onCustomViewHidden();}}
    private void goBack(){if(liveAmbient){showHome();return;}if(ambient!=null){showHome();return;}if(videoView!=null){hideVideo();return;}if(home){super.onBackPressed();return;}if(errorPanel.getVisibility()==View.VISIBLE){showHome();return;}if(web.canGoBack()){web.goBack();}else showHome();}
    @Override public void onBackPressed(){goBack();}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(ambient!=null)ambient.resize();else if(home)showHome();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);if(ambient!=null||liveAmbient){state.putBoolean("ambient",true);}else if(!home){state.putString("url",currentUrl());state.putString("title",currentTitle);}}
    @Override protected void onPause(){super.onPause();foreground=false;updateAmbientPower();if(ambient!=null)ambient.pauseForeground();web.onPause();CookieManager.getInstance().flush();}
    @Override protected void onResume(){super.onResume();foreground=true;updateAmbientPower();if(web!=null&&!home)web.onResume();if(ambient!=null)ambient.resumeForeground();}
    @Override protected void onDestroy(){leaveAmbient();if(powerReceiverRegistered){unregisterReceiver(powerReceiver);powerReceiverRegistered=false;}if(web!=null){web.stopLoading();web.destroy();}super.onDestroy();}
}
