package io.github.hughsspec.echo;

import android.graphics.*;
import android.os.SystemClock;
import java.util.Random;
import org.json.*;

// Small unvoiced gestures. Each step is drawn once, including the long pauses.
// The same sequence plays against any skin which supplies its semantic poses.
final class Stillness {
    static final class Sheet {
        final String file,restFile;
        final JSONObject profile;
        final Acting.Pose[] poses;
        Sheet(JSONObject spec)throws Exception{
            profile=spec;file=spec.getString("file");restFile=spec.optString("restFile",file);
            JSONArray list=spec.getJSONArray("poses");
            poses=new Acting.Pose[list.length()+1];
            for(int i=1;i<poses.length;i++)poses[i]=new Acting.Pose(list.getJSONArray(i-1),spec.getInt("sole"));
        }
        String map(String cue){
            JSONObject use=profile.optJSONObject("use");
            return use==null?cue:use.optString(cue,cue);
        }
    }
    final Sprite s;
    final Random dice=new Random();
    String cue="",last="";
    long lastWonder=-15000,lastTidy=-15000,lastGlance=-15000;
    boolean recent(String name,long now){
        if(name.equals("wonder"))return now-lastWonder<12500;
        if(name.equals("tidy"))return now-lastTidy<12500;
        if(name.equals("glance"))return now-lastGlance<12500;
        return false;
    }
    JSONArray steps;
    int frame=1,step;
    private int[] until=new int[8];
    Vitals.Effort recovery;
    boolean mirrored;
    long deadline,began;
    int length;
    Stillness(Sprite sprite){s=sprite;}
    Sheet sheet(){return s.role.skin.quiet;}
    boolean active(){return !cue.isEmpty();}
    boolean nap(){return cue.equals("sleep")||cue.equals("rest");}
    boolean resting(){return active()&&(frame>=10||nap()&&s.bones.canDoze());}
    boolean asleep(){return frame>=11&&frame<=14&&active();}
    boolean held(){return cue.equals("palm")||cue.equals("listen");}
    void clear(){
        boolean wasActive=active();recovery=null;
        cue="";frame=1;step=0;steps=null;deadline=0;mirrored=false;
        if(wasActive)s.returnToRail();
    }
    boolean start(String requested){
        Sheet sheet=sheet();
        if(sheet==null&&!s.bones.ready()||s.striding||s.dizzy||s.leaving||s.mode!=0&&s.mode!=13||!s.performance.isEmpty())return false;
        String name=sheet==null?requested:sheet.map(requested);
        JSONArray series=ActionBook.library.optJSONObject("quietCues").optJSONArray(name);
        if(series==null||series.length()==0)return false;
        recovery=null;cue=name;steps=series;step=0;last=cue;
        mirrored=s.wall!=0?s.wall>0:(cue.equals("glance")||cue.equals("wonder"))&&dice.nextBoolean();
        began=s.leaveRail(SystemClock.elapsedRealtime());length=0;
        s.bones.restart();
        if(cue.equals("wonder"))lastWonder=began;
        if(cue.equals("tidy"))lastTidy=began;
        if(cue.equals("glance"))lastGlance=began;
        // Draw the jitter once. Pose, callback and the end of the clip share one timeline.
        if(until.length<series.length()/3)until=new int[series.length()/3];
        for(int i=0;i<series.length();i+=3){
            int jitter=series.optInt(i+2);
            length+=series.optInt(i+1)+(jitter>0?dice.nextInt(jitter):0);
            until[i/3]=length;
        }
        advance(began);return true;
    }
    // Only an uninterrupted, repeated night nap needs a longer middle.
    // Keep the wind-down, waking frames and the held pose's transition intact.
    void linger(int ms){
        if(!cue.equals("sleep")||ms<=0||step!=3)return;
        int middle=steps.length()/6;
        for(int i=middle;i<steps.length()/3;i++)until[i]+=ms;
        length+=ms;
    }
    void advance(long now){
        // A late callback skips elapsed frames. A held palm or listening pose
        // stays on its last cel until the input ends.
        while(step<steps.length()){
            frame=steps.optInt(step);deadline=began+until[step/3];step+=3;
            if(now<deadline||held()&&step==steps.length()){s.schedule();return;}
        }
        if(recovery!=null&&nap())recovery.performed(cue,now);
        boolean finished=nap()&&cue.equals(s.performance);
        clear();
        if(finished)s.stopScene();
        s.schedule();
    }
    int delay(){
        if(active())return (int)Math.max(1,deadline-SystemClock.elapsedRealtime());
        return 2250+dice.nextInt(3650);
    }
    void tick(long now){
        if(active()){
            if(held()&&step>=steps.length())return;
            else if(now>=deadline)advance(now);
            else s.schedule();
            return;
        }
        // Most of the time just blink. A glance has no notification or dialogue.
        int p=dice.nextInt(100);
        String which=p<60?"blink":p<76?"glance":p<88?"breathe":p<95?"wonder":"tidy";
        if(!which.equals("blink")&&(which.equals(last)||recent(which,now)||
            s.getContext().getSharedPreferences("local",0).getLong(Presence.MUTE,0)>System.currentTimeMillis()))which="blink";
        if(which.equals("blink")&&(s.bones.attention.recentBlink(now)||
            s.bones.bind!=null&&s.bones.bind.profile.optBoolean("fixedEmbroidery"))){s.schedule();return;}
        if(!start(which))s.schedule();
    }
    void draw(Canvas canvas){
        Sheet sheet=sheet();
        if(sheet==null){s.drawFallback(canvas);return;}
        Acting.Pose f=sheet.poses[frame];
        float u=s.getHeight()/156f;
        int save=canvas.save();
        canvas.translate(s.getWidth()*.5f,0);canvas.scale(mirrored?-u:u,u);
        canvas.drawBitmap(Acting.page(s.getContext(),frame>8?sheet.restFile:sheet.file),f.src,f.dst,s.paint);
        canvas.restoreToCount(save);
    }
    int region(float x,float y){
        float u=s.getHeight()/156f;
        if(u<=0)return -2;
        float xx=(x-s.getWidth()*.5f)/u*(mirrored?-1:1),yy=y/u;
        Acting.Pose p=sheet().poses[frame];
        if(!p.dst.contains(xx,yy))return -2;
        float v=(yy-p.dst.top)/p.dst.height();
        if(v>.84f)return 10;
        if(v<sheet().profile.optDouble("seatedHead",.55))return 11;
        return Math.abs(xx)>p.dst.width()*.25f?3:12;
    }
}
