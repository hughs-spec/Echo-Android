package io.github.hughsspec.echo;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import static io.github.hughsspec.echo.Skeleton.*;
import static io.github.hughsspec.echo.Knock.pulse;
import static io.github.hughsspec.echo.Knock.smooth;

/** Two-handed pickup. Only the rim is supplied by the launcher; the pose
 * and the bowl use the live skeleton in its ordinary 156-unit space. */
final class MealPose {
    final Skeleton b;
    final Sprite s;
    long start=-1;
    int side,arm;
    float targetX,targetY,step,grip,extend,drawIn,reach,at;
    boolean taking;
    Paint feather;
    MealPose(Skeleton rig){b=rig;s=b.s;}
    void connect(float x,float y,int dir){
        targetX=x;targetY=y;side=dir;arm=side<0?UL:UR;
        start=s.startEffect;
        // Adjacent parts of the same drawing continue in DeskWalk's 74%
        // non-touchable layer. Soften the join without changing its opacity.
        float rim=dir>0?s.getWidth():0;
        feather=new Paint();
        feather.setShader(new LinearGradient(rim-dir*Math.max(1,s.getHeight()*.097f),0,rim,0,
                0xffffffff,0xbdffffff,Shader.TileMode.CLAMP));
        feather.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }
    boolean taking(){
        return start>=0&&start==s.startEffect&&s.acting.desktop&&"rice".equals(s.performance);
    }
    // The 920 ms icon pickup ends at the original feed clip's first secure
    // hold. Continue from that hold on EAT instead of replaying the pickup.
    float feed(float t,long now){
        if(taking())return .173f*smooth(now-start,456,824);
        if(s.mode==Roles.EAT&&start>=0&&s.startEffect==start&&Math.abs(b.modeSince-start-s.clipMillis)<400)
            return .173f+.827f*pin(t,0,1);
        return t;
    }
    void prepare(String key,long now){
        taking="feed".equals(key)&&taking();
        if(!taking)return;
        at=now-start;
        step=pulse(at,92,393,462,878);
        extend=pulse(at,135,385,458,805);
        reach=pulse(at,226,394,464,640);
        grip=smooth(at,398,535);
        drawIn=smooth(at,492,812);
        float look=pulse(at,0,188,480,775);
        float load=pulse(at,0,96,106,248);
        float arc=pulse(at,448,582,592,853);
        // Eyes lead the lift. The rear wrist opens below the approaching bowl.
        float[] p=b.p;
        p[1]+=1.8f*load+1.6f*reach-.9f*arc;
        p[2]+=side*(9.6f*extend-3*load-3.2f*arc);
        p[3]+=side*(3.3f*look-2.2f*arc);
        p[8]+=side*(-15*step+9*arc);
        int near=side<0?10:11,far=near==10?11:10;
        p[near]+=3.6f*pulse(at,88,208,216,309)+2.9f*pulse(at,642,759,774,879);
        p[far]+=3.1f*pulse(at,225,321,334,411)+3.8f*pulse(at,465,588,603,730);
        p[12]+=side*(2*extend-load);
        p[13]+=side*(20*look+6*reach);
        p[14]+=4*look+5*arc;
        p[side<0?19:20]=pulse(at,108,281,363,459);
        p[23]=side*look;p[24]=.4f*look+.65f*arc;
    }
    void hands(){
        if(!taking)return;
        float length=b.bind.dy[arm+1]+b.bind.fit.wrist;
        float angle=-side*(81+10*reach+12*grip);
        float lift=5.2f*pulse(at,454,582,605,779);
        b.aimWrist(arm,-side,extend,b.x[arm]+side*length*(.65f+.30f*reach),
            b.y[arm]+length*(.27f-.27f*reach)-lift,angle,.93f);
        float support=pulse(at,230,472,604,798);
        int back=arm==UL?UR:UL;
        b.aimWrist(back,side,support,b.x[back]+side*(2.7f+4*grip),
            b.y[back]+length*.64f,-side*113,.82f);
        float dx=step*mix(targetX-side*(Math.abs(b.bind.dx[arm])+length+b.bind.fit.palm+3),
                targetX-b.x[arm+2],reach);
        float dy=step*mix(targetY-b.bind.dy[ROOT]-b.bind.dy[arm],targetY-b.y[arm+2],reach);
        for(int i=0;i<b.x.length;i++){
            b.x[i]+=dx;b.endX[i]+=dx;b.y[i]+=dy;b.endY[i]+=dy;
        }
    }
    void bowl(Canvas c){
        if(grip<=.005f)return;
        int lead=arm+2;
        float x=mix(b.x[lead]+side*5.2f*grip,b.x[CHEST],drawIn);
        float y=mix(b.y[lead]-3.6f*grip,(b.y[HL]+b.y[HR])*.5f-3.6f,drawIn);
        b.costume.rice(c,x,y,grip,0,smooth(at,743,907));
    }
    void overlap(Canvas c){
        int mark=c.saveLayer(0,0,s.getWidth(),s.getHeight(),null);
        b.paint(c);b.costume.after(c,"feed",0);
        c.drawRect(0,0,s.getWidth(),s.getHeight(),feather);
        c.restoreToCount(mark);
    }
    void outside(Canvas c,float left,float top){
        if(!taking||!taking()||!b.visible||step<=0)return;
        int mark=c.save();c.translate(left,top);
        c.clipOutRect(0,0,s.getWidth(),s.getHeight());
        b.paint(c);b.costume.after(c,"feed",0);
        c.restoreToCount(mark);
    }
}
