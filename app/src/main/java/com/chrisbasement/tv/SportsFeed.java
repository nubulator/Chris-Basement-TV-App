package com.chrisbasement.tv;
import android.os.Handler;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Uses the same ESPN team-schedule endpoints as Chris's Basement. Read-only. */
final class SportsFeed {
    static final String[][] TEAMS={
        {"Cleveland Browns","football/nfl","5"},
        {"Ohio State Football","football/college-football","194"},
        {"Ohio State Basketball","basketball/mens-college-basketball","194"},
        {"Cincinnati Reds","baseball/mlb","17"},
        {"Columbus Blue Jackets","hockey/nhl","29"},
        {"Cleveland Cavaliers","basketball/nba","5"}
    };
    static final class Game {
        String matchup="Checking schedule…", score="", status="";
        boolean live; long received;
    }
    final Game[] games=new Game[TEAMS.length];
    private final ExecutorService workers=Executors.newFixedThreadPool(3);
    private final Handler handler;
    private boolean closed, loading;
    private int pending;
    private long requested;
    SportsFeed(Handler h){handler=h;for(int i=0;i<games.length;i++)games[i]=new Game();}
    void refresh(Runnable changed) {
        if(closed||loading||System.currentTimeMillis()-requested<90000)return;
        requested=System.currentTimeMillis();loading=true;pending=TEAMS.length;
        for(int i=0;i<TEAMS.length;i++){final int index=i;workers.execute(()->{
            Game result=load(TEAMS[index]);handler.post(()->{if(closed)return;games[index]=result;if(--pending==0)loading=false;changed.run();});
        });}
    }
    void close(){closed=true;workers.shutdownNow();}
    private static Game load(String[] team){
        HttpURLConnection con=null;Game g=new Game();
        try{
            URL u=new URL("https://site.api.espn.com/apis/site/v2/sports/"+team[1]+"/teams/"+team[2]+"/schedule?limit=300");
            con=(HttpURLConnection)u.openConnection();con.setConnectTimeout(7000);con.setReadTimeout(9000);
            if(con.getResponseCode()!=200)throw new IllegalStateException("Feed unavailable");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=con.getInputStream()){byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>6_000_000)throw new IllegalStateException("Response too large");}}
            JSONObject json=new JSONObject(out.toString("UTF-8"));JSONArray events=json.optJSONArray("events");long now=System.currentTimeMillis();
            JSONObject selected=null;long best=Long.MAX_VALUE;long selectedDate=0;
            if(events!=null)for(int i=0;i<events.length();i++){
                JSONObject e=events.optJSONObject(i);if(e==null)continue;
                long date=parse(e.optString("date"));if(date==0)continue;
                JSONObject c=competition(e);JSONObject st=status(e,c);String state=st.optString("state");
                if(!"in".equals(state)&& date<now-24*3600000L)continue;
                long rank="in".equals(state)?0:sameDay(now,date)?100000000L+Math.abs(date-now):date>=now?200000000L+date-now:Long.MAX_VALUE;
                if(rank<best){best=rank;selected=e;selectedDate=date;}
            }
            if(selected==null){g.matchup="No upcoming game listed";g.status="Schedule feed";g.received=now;return g;}
            JSONObject c=competition(selected),st=status(selected,c);JSONArray competitors=c.optJSONArray("competitors");
            JSONObject away=null,home=null;
            if(competitors!=null)for(int i=0;i<competitors.length();i++){JSONObject v=competitors.optJSONObject(i);if(v!=null){if("away".equals(v.optString("homeAway")))away=v;else if("home".equals(v.optString("homeAway")))home=v;}}
            if(away==null||home==null)throw new IllegalStateException("Matchup incomplete");
            g.matchup=name(away)+"  @  "+name(home);String state=st.optString("state");g.live="in".equals(state);
            if(g.live||"post".equals(state)){String a=score(away),h=score(home);g.score=a.isEmpty()||h.isEmpty()?"":a+"  –  "+h;g.status=(g.live?"LIVE  ·  ":"FINAL  ·  ")+(g.live?st.optString("shortDetail","In progress"):format(selectedDate,"EEE, MMM d"));}
            else g.status=format(selectedDate,"EEE, MMM d  ·  h:mm a");
            g.received=now;return g;
        }catch(Exception e){g.matchup="Schedule temporarily unavailable";g.status="Retrying automatically";return g;}
        finally{if(con!=null)con.disconnect();}
    }
    private static JSONObject competition(JSONObject e){JSONArray a=e.optJSONArray("competitions");JSONObject c=a==null?null:a.optJSONObject(0);return c==null?new JSONObject():c;}
    private static JSONObject status(JSONObject e,JSONObject c){JSONObject a=e.optJSONObject("status");if(a==null)a=c.optJSONObject("status");JSONObject t=a==null?null:a.optJSONObject("type");return t==null?new JSONObject():t;}
    private static String name(JSONObject a){JSONObject t=a.optJSONObject("team");return t==null?"TBD":t.optString("shortDisplayName",t.optString("displayName","TBD"));}
    private static String score(JSONObject a){Object s=a.opt("score");if(s instanceof JSONObject)return ((JSONObject)s).optString("displayValue",((JSONObject)s).optString("value",""));return s==null||s==JSONObject.NULL?"":String.valueOf(s);}
    private static long parse(String s){for(String pattern:new String[]{"yyyy-MM-dd'T'HH:mm:ss.SSSXXX","yyyy-MM-dd'T'HH:mm:ssXXX","yyyy-MM-dd'T'HH:mmXXX"})try{return new SimpleDateFormat(pattern,Locale.US).parse(s).getTime();}catch(Exception ignored){}return 0;}
    private static String format(long time,String pattern){SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.US);f.setTimeZone(TimeZone.getTimeZone("America/New_York"));return f.format(new Date(time));}
    private static boolean sameDay(long a,long b){return format(a,"yyyy-MM-dd").equals(format(b,"yyyy-MM-dd"));}
}
