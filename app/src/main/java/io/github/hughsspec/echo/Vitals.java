package io.github.hughsspec.echo;
import android.content.*;
import java.util.Calendar;
final class Vitals {
    static SharedPreferences store(Context c){return c.getSharedPreferences("local",0);}
    static int energy(Context c){
        SharedPreferences p=store(c);
        long age=Math.max(0,System.currentTimeMillis()-p.getLong("vTime",System.currentTimeMillis()));
        return (int)Math.max(0,Math.min(100,p.getInt("vEnergy",82)+age/180000));
    }
    // Motion only costs energy during this session. No preferences writes on
    // animation frames or idle timers. Short rests and time restore the reserve.
    static final class Effort {
        int spent;
        long last;
        void reset(){spent=0;last=0;}
        int value(Context context,long now){
            if(now<last)reset();
            if(spent>0&&now-last>=120000){
                long recovered=(now-last)/120000;
                spent=Math.max(0,spent-(int)Math.min(spent,recovered));last+=recovered*120000;
            }
            return Math.max(0,energy(context)-spent);
        }
        void performed(String action,long now){
            if(spent==0)last=now;
            int cost;
            switch(action){
                case "dance":case "ball":case "bonk":cost=5;break;
                case "highfive":case "bubble":case "mail":case "game":cost=3;break;
                case "sleep":cost=-12;break;
                case "rest":cost=-6;break;
                case "tea":case "rice":cost=-3;break;
                default:cost=1;
            }
            spent=Math.max(0,Math.min(70,spent+cost));
        }
    }
    static int mood(Context c){
        SharedPreferences p=store(c);
        long elapsed=System.currentTimeMillis()-p.getLong("vTime",0);
        if(elapsed<0||elapsed>1200000)return night()?4:0;
        int mood=p.getInt("vMood",0);
        return mood<0||mood>6?0:mood;
    }
    static void event(Context c,int action,int mood){
        SharedPreferences p=store(c);
        int change=action==10?4:action==12?1:-2;
        if(System.currentTimeMillis()-p.getLong("vTime",0)<30000)change=0;
        p.edit().putInt("vEnergy",Math.max(0,Math.min(100,energy(c)+change)))
            .putLong("vTime",System.currentTimeMillis()).putInt("vMood",mood).apply();
    }
    static boolean night(){int h=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);return h<6||h>=23;}
    static String summary(Context c,int pose){
        return summary(c,pose,energy(c));
    }
    static String summary(Context c,int pose,int e){
        String[] moods={"平静","开心","好奇","牵挂","困倦","害羞","困惑"};
        String mood=e<25?"疲倦":moods[mood(c)];
        return mood+"  ·  "+Sprite.names[pose]+"  ·  精力 "+e;
    }
    static long touchAt=-100000;
    static boolean respond(){
        long t=android.os.SystemClock.elapsedRealtime();
        if(t-touchAt<2700)return false;touchAt=t;return true;
    }
    static String react(Context c,int act){
        event(c,act,act==10?(night()||energy(c)<30?4:0):act==11?5:1);
        return act==10?"嗯，陪你坐一会儿。":act==12?"它也在这里。":act==3?"嗯。我看见你了。":"我在听。";
    }
}
