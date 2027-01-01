package io.github.hughsspec.echo;
import android.graphics.*;
import org.json.*;
import java.io.IOException;

// Coordinates are dp. Only sufficiently long, alternating strokes count.
// Both axes share the same thresholds and the effect only fires once per drag.
final class DragMotion {
    static final class Axis {
        float path;
        int direction,turns;
        long start,previous;
        void reset(){path=0;direction=turns=0;start=previous=0;}
        boolean add(float delta,long now){
            if(now-previous>370||now-start>1100)reset();
            if(direction==0)start=now;
            int sign=delta>0?1:-1;
            if(Math.abs(delta)<.2f)return false;
            if(sign==direction){path=0;return false;}
            path+=Math.abs(delta);
            if(path<28)return false;
            if(direction!=0)turns++;
            previous=now;direction=sign;path=0;
            return turns>=3;
        }
    }
    final Axis x=new Axis(),y=new Axis();
    long until,cooldown;
    void add(float dx,float dy,long time){
        if(time<cooldown)return;
        boolean horizontal=x.add(dx,time),vertical=y.add(dy,time);
        if(horizontal||vertical)until=time+500;
    }
    boolean release(long now){
        boolean fire=until>now&&now>=cooldown;
        clear();if(fire)cooldown=now+4300;
        return fire;
    }
    void clear(){x.reset();y.reset();until=0;}
    static final class Clip {
        final String line;
        final int[] pose,cel,ends;
        final int duration,stars;
        Clip(JSONObject spec,JSONArray names,boolean[] enabled)throws Exception{
            line=spec.optString("line","");stars=Math.min(5,Math.max(0,spec.optInt("stars",0)));
            JSONArray frames=spec.getJSONArray("frames");
            int n=frames.length(),t=0;
            if(n==0||n>90)throw new IOException("Empty or long clip");
            pose=new int[n];cel=new int[n];ends=new int[n];
            for(int i=0;i<n;i++){
                JSONArray frame=frames.getJSONArray(i);
                int a=Roles.index(names,frame.getString(0)),c=frame.getInt(1),ms=frame.getInt(2);
                if(a>8||enabled!=null&&!enabled[a]||c<0||c>=Sprite.TIMES[a].length||ms<24||ms>2000)throw new IOException("Invalid clip");
                pose[i]=enabled==null?0:a;cel[i]=enabled==null?0:c;ends[i]=t+=ms;
            }
            duration=t;
        }
        int at(long elapsed){int i=0;while(i<ends.length-1&&elapsed>=ends[i])i++;return i;}
    }
    final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path spark=new Path();
    void orbit(Canvas c,int w,int h,Clip clip,long elapsed){
        if(clip.stars==0)return;
        float p=Math.min(1f,elapsed/(float)clip.duration);
        float intensity=Math.max(0,Math.min(1,Math.min(p*7,(1-p)*5)));
        for(int i=0;i<clip.stars;i++){
            double angle=Math.PI*2*(i/(double)clip.stars+2.8*p-.65*p*p);
            float depth=(float)(.5+.5*Math.sin(angle));
            float x=w*.5f+w*.32f*(float)Math.cos(angle),y=h*(.094f+.034f*(float)Math.sin(angle))+.045f*(x-w*.5f);
            float radius=h*(.023f+.014f*depth)*intensity;
            spark.rewind();
            for(int j=0;j<10;j++){
                double a=j*Math.PI/5+angle*.55;
                float r=(j%2==0?radius:radius*.47f),sx=x+r*(float)Math.cos(a),sy=y+r*(float)Math.sin(a);
                if(j==0)spark.moveTo(sx,sy);else spark.lineTo(sx,sy);
            }
            spark.close();pen.setStrokeJoin(Paint.Join.ROUND);pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(h*.009f);pen.setColor(0xff544183);pen.setAlpha((int)(220*intensity));c.drawPath(spark,pen);
            pen.setStyle(Paint.Style.FILL);pen.setColor(i==1?0xffb7eaff:0xffffdf79);pen.setAlpha((int)(255*intensity));c.drawPath(spark,pen);
        }
    }
}
