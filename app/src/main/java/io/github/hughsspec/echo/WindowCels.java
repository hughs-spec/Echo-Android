package io.github.hughsspec.echo;

import android.graphics.Canvas;
import static io.github.hughsspec.echo.Skeleton.*;

/** Side-on animation inserts. A pose sheet's chest pivots at the belt, which
 * cannot carry a head once the hips have gone off stage. Here the collar,
 * shoulder cap and mitten overlap in the frame of the window instead.
 * Columns are time, collar reach, collar drop, shoulder roll, slip, grip.
 * Both costumes use their own painted collar, shoulder, sleeve and hand. */
final class WindowCels {
    static final float[][] SEEK={
        {0,0,0,0,0,0},{78,-1,-.8f,-2,1.6f,0},{168,-4,3,9,5,2},
        {262,-4,2,7,5,3.2f},{375,-1,1,2,3,1},{512,4,-1.6f,-4,-2,2.8f},
        {633,2,-1,-2,-1,1},{871,-.5f,0,1,.2f,0},{1040,0,0,0,0,0}};
    static final float[][] PEEP={
        {0,0,0,0,0,0},{62,0,0,-1,1,0},{126,-5,1,6,3,1},
        {221,-5,3,7,3.5f,3},{349,-2,1,2,1,1},{487,3,-2,-7,-2,3},
        {593,4,-1,-6,-1,4},{718,2,0,1,-1,1},{926,0,0,0,0,0}};
    final float[] key=new float[6];
    final boolean plush;
    float facing,pivot,drop,roll,shoulder,elbow;
    WindowCels(boolean plush){this.plush=plush;}
    void sample(float ms,int side,float border,float depth,float chin,float bob){
        float[][] reel=plush?PEEP:SEEK;
        int i=1;while(i<reel.length-1&&ms>reel[i][0])i++;
        float[] prev=reel[i-1],next=reel[i];
        float blend=ease((ms-prev[0])/(next[0]-prev[0]));
        for(int k=1;k<6;k++)key[k]=mix(prev[k],next[k],blend);
        facing=-side;
        pivot=border+facing*(depth*.60f+2.6f+key[1]*.50f);
        drop=chin-(plush?5:3)+key[2]*.48f;
        roll=facing*((plush?53:49)+key[3]+bob*1.4f);
        shoulder=pivot+facing*(plush?6:5);
        elbow=drop+(plush?13:12)+key[2]*.5f;
    }

    // Carry the legs and shoes with the disappearing hem during the turn.
    // The incoming action uses the same path in reverse.
    void lowerBody(Skeleton b,float t){
        for(Layer l:b.bind.layers)if(l.id==CHEST&&!l.hem){
            float dy=-l.art.dst.top-1.6f;
            float fromX=b.x[CHEST],fromY=b.y[CHEST];
            float x=mix(fromX+b.costume.window.travelX,pivot-dy*sin(roll),t);
            float y=mix(fromY,drop+dy*cos(roll),t);
            float delta=t*(roll-b.angle[CHEST]),co=cos(delta),sn=sin(delta);
            for(int id=TL;id<=FR;id++){
                float x0=b.x[id]-fromX,y0=b.y[id]-fromY;
                b.x[id]=x+x0*co-y0*sn;b.y[id]=y+x0*sn+y0*co;b.angle[id]+=delta;
                x0=b.endX[id]-fromX;y0=b.endY[id]-fromY;
                b.endX[id]=x+x0*co-y0*sn;b.endY[id]=y+x0*sn+y0*co;b.endAngle[id]+=delta;
            }
            break;
        }
    }
    // The hips leave the window. Paint the foreshortened three-quarter
    // collar in front of the trailing hair and underneath the chin instead.
    boolean paint(Canvas c,Skeleton b,Layer l,Part p){
        if(l.id!=CHEST&&l.id!=UL&&l.id!=UR)return false;
        boolean chest=l.id==CHEST;
        boolean near=facing>0?l.id==UR:l.id==UL;
        if(!chest&&!near)return false;
        float t=b.costume.window.exposure;
        float u=chest?t:ease((t-.08f)/.91f);
        float angle=chest?roll:facing*(39+key[3]*.6f);
        float dy=chest?-p.dst.top-1.6f:0;
        float x=(chest?pivot:shoulder)-dy*sin(angle),y=(chest?drop:elbow)+dy*cos(angle);
        // During entry the shoulder leads and the folded arm follows.
        float px=b.x[l.id]+b.costume.window.travelX;
        float py=b.y[l.id];
        float turn=mix(b.angle[l.id],angle,u);
        int m=c.save();c.translate(mix(px,x,u),mix(py,y,u));c.rotate(turn);
        if(l.flip)c.scale(-1,1);
        if(chest)b.turn(c,b.bodyTurn*(1-u),0);
        b.piece(c,p);c.restoreToCount(m);
        return true;
    }
}
