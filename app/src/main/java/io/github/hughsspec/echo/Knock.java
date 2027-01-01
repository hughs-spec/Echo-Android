package io.github.hughsspec.echo;
import android.graphics.Canvas;
import static io.github.hughsspec.echo.Skeleton.*;

// One timeline serves both the rig and authored cels. The marked contact is
// on the near rim of the icon, not at the center of the launcher's label.
final class Knock {
    static final int FIRST=427, SECOND=1032, TAP=695;
    final Skeleton b;
    float targetX,targetY,beat,guard,drive,tilt,advance,recoil,load;
    boolean isTap,live,linked;
    int at;
    Knock(Skeleton skeleton){b=skeleton;}
    void connect(float span,float height){
        targetX=span;targetY=height;linked=true;
    }
    void clear(){live=linked=false;beat=guard=drive=recoil=advance=0;}
    static float smooth(float t,float begin,float end){return ease((t-begin)/(end-begin));}
    static float pulse(float t,float begin,float top,float hold,float end){
        return smooth(t,begin,top)*(1-smooth(t,hold,end));
    }
    void begin(float time){
        live=true;
        isTap="touch".equals(b.s.performance);
        at=Math.round(time*(isTap?2450:1790));
        int a=isTap?TAP:FIRST;
        float second=isTap?0:pulse(at,SECOND-222,SECOND,SECOND+66,SECOND+347);
        beat=pulse(at,a-(isTap?328:178),a,a+(isTap?118:56),a+(isTap?570:315))+second;
        guard=pulse(at,0,isTap?320:203,isTap?1200:1280,isTap?1830:1660);
        float pull=pulse(at,12,a-201,a-170,a-36);
        if(!isTap)pull+=pulse(at,595,790,818,994);
        load=pull;
        recoil=pulse(at,a+36,a+150,a+154,a+355)+(isTap?0:pulse(at,1074,1197,1210,1500));
        drive=beat*(second>0?1:.93f)-.52f*pull-.28f*recoil;
        tilt=(isTap?.69f:1f)*drive;
        // Front foot advances before the leading hand. Hold that ground
        // between contacts; the second hit comes from the shoulder.
        advance=pulse(at,isTap?155:133,a-8,isTap?1058:1190,isTap?1610:1615);
    }
    void anticipate(float[] p){
        float mass=b.bind.fit.energy,light=isTap?.71f:1;
        float push=isTap?0:pulse(at,640,815,1048,1270);
        p[0]=-mass*(2.5f*tilt+.8f*guard);p[1]=((2.6f+push*2.4f)*load+1.9f*beat+recoil)*light;
        p[2]=-((5.6f+4*push)*tilt+1.2f*guard)*light;p[3]=(-2*guard+(3.5f+3*push)*load+1.3f*beat)*light;
        p[4]=18*guard;p[5]=34*guard;p[6]=(14+9*tilt)*guard;p[7]=(42-12*tilt)*guard;
        p[8]=((7+9*push)*load-(12+5*push)*beat+6*recoil)*light;
        p[9]=isTap?0:pulse(at,1052,1090,1111,1194);
        p[10]=4*(pulse(at,155,290,305,isTap?600:422)+pulse(at,1230,1378,1420,1606));
        p[11]=2.6f*(pulse(at,285,382,422,588)+pulse(at,1160,1260,1305,1427));
        p[12]=2*tilt;p[13]=-15*guard-6*tilt;p[14]=2*guard+3.5f*load-1.4f*beat;
        p[15]=2*beat;p[16]=-.9f*beat;p[19]=isTap?guard:0;p[20]=0;
        p[23]=-guard;p[24]=.33f*guard;
    }
    void reach(){
        if(!b.bind.fit.wrists())return;
        float len=b.bind.dy[LL]+b.bind.fit.wrist;
        float theta=101-12*beat+14*load;
        float wx=b.x[UL]-len*(.29f+.67f*beat-.12f*load);
        float wy=b.y[UL]+len*(.24f+.12f*load-.165f*beat);
        // Keep wrists inside the triangle. Lever lengths are bound per skin.
        b.aimWrist(UL,1,guard,wx,wy,theta,.90f);
        float support=b.bind.dy[LR]+b.bind.fit.wrist;
        b.aimWrist(UR,-1,.86f*guard,b.x[UR]-support*(.18f-.16f*drive),
            b.y[UR]+support*(.52f+.12f*drive),141+11*drive,.82f);
    }
    void ground(){
        if(!live||!linked)return;
        float radius=b.quad!=null?6:b.bind.fit.palm*.76f;
        float reach=-targetX+radius*.67f;
        float shift=reach-b.x[HL];
        // Screen-space footwork uses a stable contact reference. Do not drag
        // the entire body back and forth with the retracting hand.
        float arm=b.quad==null?Math.abs(b.bind.dx[UL])+b.bind.dy[LL]+b.bind.fit.wrist+b.bind.fit.palm+4:48;
        float base=Math.min(0,reach+arm);
        float dx=advance*mix(base,shift,beat);
        float dy=advance*mix(targetY-(b.quad==null?b.bind.dy[ROOT]+b.bind.dy[UL]+3:108),
                             targetY-b.y[HL],beat);
        for(int i=0;i<b.x.length;i++){
            b.x[i]+=dx;b.endX[i]+=dx;b.y[i]+=dy;b.endY[i]+=dy;
        }
    }
    // Re-use the live drawing for the few pixels extending outside the
    // touch window. The extra overlay cannot take taps or open an app.
    void outside(Canvas c,float x,float y){
        if(!live||!linked||!b.visible||advance<=0)return;
        int save=c.save();c.translate(x,y);
        c.clipOutRect(0,0,b.s.getWidth(),b.s.getHeight());b.paint(c);
        c.restoreToCount(save);
    }
}
