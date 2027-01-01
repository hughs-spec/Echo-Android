package io.github.hughsspec.echo;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;
public final class Reminders extends BroadcastReceiver {
    static final String DATA="local_alarms33",CHANNEL="echo_notes";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("local",0);}
    static JSONObject plans(Context c)throws Exception{
        return prefs(c).contains(DATA)?PetMind.get(c).open(prefs(c).getString(DATA,"")):new JSONObject();
    }
    static void save(Context c,JSONObject o)throws Exception{
        if(!prefs(c).edit().putString(DATA,PetMind.get(c).seal(o)).commit())throw new java.io.IOException();
    }
    static long next(long time,long now){
        Calendar d=Calendar.getInstance();d.setTimeInMillis(time);
        while(d.getTimeInMillis()<=now)d.add(Calendar.DATE,1);
        return d.getTimeInMillis();
    }
    static PendingIntent token(Context c,int id){
        return PendingIntent.getBroadcast(c,id,new Intent(c,Reminders.class).putExtra("id",id),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void schedule(Context c,int id,long t){
        c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,t,token(c,id));
    }
    static void notify(Context c,int id,String line){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,Lang.ja(c)?"リマインダーと完了通知":"提醒与任务完成",NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent home=PendingIntent.getActivity(c,5,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,CHANNEL).setContentTitle("Echo")
            .setContentText(line).setSmallIcon(R.drawable.status).setAutoCancel(true).setContentIntent(home)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setStyle(new Notification.BigTextStyle().bigText(line)).build();
        try{nm.notify(id,n);}catch(SecurityException ignored){}
    }
    public void onReceive(Context c,Intent intent){
        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())||Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))FloatPet.restore(c);
        try{
            JSONObject o=plans(c);
            int selected=intent.getIntExtra("id",-1);
            long now=System.currentTimeMillis();
            JSONArray ids=o.names();if(ids==null)return;
            for(int i=0;i<ids.length();i++){
                String k=ids.getString(i);int id=Integer.parseInt(k);
                if(selected!=-1&&id!=selected)continue;
                JSONObject row=o.getJSONObject(k);long t=row.getLong("t");
                if(t<=now){
                    String message=row.getString("text");
                    notify(c,id,message);
                    try{PetMind.get(c).received(message);}catch(Exception ignored){}
                    if(!row.optBoolean("daily")){o.remove(k);continue;}
                    t=next(t,now);row.put("t",t);
                }
                schedule(c,id,t);
            }
            save(c,o);
        }catch(Exception ignored){}
    }
}
