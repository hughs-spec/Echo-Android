package io.github.hughsspec.echo;

import android.graphics.Canvas;
import android.graphics.Path;
import static io.github.hughsspec.echo.Skeleton.*;

/** The window lip is x=0. Positive x always points into the room. */
final class FourLeggedWindow {
    // Milliseconds, head reach, lift, tilt, blink, shoulder, far and near grips.
    // The shoulder trails the recoil. The lower foreleg pushes off first.
    private static final float[][] CAUGHT={
        {   0,  0, 0,  0,0,  0, 0, 0},
        {  77,  4,-3, -6,1,  2,-1, 1},
        { 258,-48, 8, 12,1,-13, 5,-4},
        { 390,-48, 9, 12,0,-19, 6,-7},
        { 468,-45, 5,  6,0,-17, 4,-7},
        { 604,-14, 1, -9,0, -9,-4,-4},
        { 740,-14, 1, -9,0, -8,-4,-4},
        { 895,-29, 5,  4,0,-11, 3,-5},
        { 990,-27, 4,  3,0,-13, 3,-3},
        {1203,  8,-4, -6,0,  1,-2, 1},
        {1338,  3, 2,  4,1,  3, 2, 2},
        {1416,  2, 1,  2,1,  2, 1, 1},
        {1544,  0, 0,  0,0,  0, 0, 0}
    };
    final float[] pose=new float[8];
    final InkCels ink;
    final Quadruped q;
    final Skeleton b;
    float edge,turn,reach,neck,shoulder,high,low,slip;
    boolean facingIn;
    FourLeggedWindow(InkCels ink){this.ink=ink;q=ink.q;b=ink.b;}
    void frame(float age,float fraction,float side){
        int i=0;
        while(i<CAUGHT.length-2&&age>CAUGHT[i+1][0])i++;
        float[] a=CAUGHT[i],d=CAUGHT[i+1];
        float t=ease((age-a[0])/(d[0]-a[0]));
        for(int j=1;j<pose.length;j++)pose[j]=mix(a[j],d[j],t);
        float u=ink.unit;
        edge=side;
        // Turn behind the jamb, where the hair hides the change in profile.
        facingIn=ink.peek>=.52f;
        float tuck=ease(ink.peek/.52f);
        turn=ease((ink.peek-.52f)/.48f);
        float dip=(ink.state[1]-93)*.43f;
        reach=17+(ink.state[0]+21)*.5f+pose[1];
        neck=156*fraction*.38f+dip+pose[2];
        shoulder=28+pose[5]+dip*.36f-16*(1-turn);
        high=156*fraction*.67f+pose[6]+dip*.45f;
        low=156*fraction*.84f+pose[7]+dip*.18f;
        slip=22*(1-ease((ink.peek-.22f)/.255f));
        b.x[HEAD]=u*mix(b.x[HEAD],edge+mix(-42,reach,turn),tuck);
        b.y[HEAD]=u*mix(b.y[HEAD],mix(neck+13,neck,turn),tuck);
        b.angle[HEAD]=mix(b.angle[HEAD],-17+(ink.state[2]+8)*.55f+pose[3],tuck);
        q.eyelids=mix(q.eyelids,Math.max(q.eyelids*.55f,pose[4]),tuck);
        b.closed=q.eyelids>.55f;
        b.p[23]=mix(b.p[23],.91f,tuck);
        ink.bodyX=-125*tuck;ink.bodyY=-35*tuck;
        b.x[HL]=mix(b.x[HL],edge+7+pose[6]*.28f-slip,tuck)*u;
        b.y[HL]=mix(b.y[HL],high,tuck)*u;
        b.x[HR]=mix(b.x[HR],edge+10+pose[7]*.48f-slip,tuck)*u;
        b.y[HR]=mix(b.y[HR],low,tuck)*u;
    }
    // A far foreleg, then a continuous back, shoulder and bib. The tip of
    // the bib tucks under the jaw even at the very top of a double take.
    void behind(Canvas c){
        float x=shoulder,y=high,foot=low;
        Path p=q.path;
        p.rewind();p.moveTo(-15,y-23);
        p.cubicTo(x-8,y-35,x-3,y-25,x+2,y-10);
        p.cubicTo(x+6,y+3,x+1,foot-4,x-7,foot);
        p.cubicTo(x-17,foot+5,-8,foot-1,-15,foot-8);
        p.close();q.fill(c,q.coat);q.stroke(c,q.line,2.15f);
        p.rewind();p.moveTo(-8,y-11);
        p.cubicTo(x-11,y-23,x-2,y-15,x+1,y-6);
        p.cubicTo(x-4,y+3,4,y+3,-8,y+2);
        p.close();q.fill(c,q.shade);
    }
    // A soft elbow rolls over the chest. The toes curl around the edge,
    // showing their backs rather than two flat paw-print symbols.
    void front(Canvas c){
        float x=shoulder,h=high,y=low;
        Path p=q.path;
        p.rewind();p.moveTo(-5,h-6);
        p.cubicTo(4,h-8,11,h-7,12,h-2);
        p.cubicTo(14,h+5,8,h+8,-6,h+7);
        q.fill(c,q.coat);q.stroke(c,q.line,2.05f);
        p.rewind();p.moveTo(x-2,y-14);
        p.cubicTo(x+3,y-13,x+4,y-3,x-3,y+2);
        p.cubicTo(x-10,y+9,2,y+9,-8,y+6);
        p.lineTo(-8,y-7);
        p.cubicTo(1,y-9,x-13,y-4,x-11,y-10);
        q.fill(c,q.coat);q.stroke(c,q.line,2.15f);
        for(int i=0;i<2;i++){
            float py=i==0?h:y;
            p.rewind();p.moveTo(1,py-1.8f);p.quadTo(3,py-3,6,py-2.4f);
            p.moveTo(1,py+2.4f);p.quadTo(3,py+1,5,py+1.7f);
            q.stroke(c,0xff9a7784,1.15f);
        }
    }
}
