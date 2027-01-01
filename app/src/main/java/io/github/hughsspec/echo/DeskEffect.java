package io.github.hughsspec.echo;

import android.content.Context;
import android.graphics.*;
import android.view.View;

// Local, non-touchable decoration only. The launcher icon never moves or receives input.
final class DeskEffect extends View {
    final float x,y,d;
    float hx,hy,originX,originY,unit;
    Acting actor;
    void attach(Sprite s,int l,int top,int w,int h){
        actor=s.acting;originX=l+w*.5f;originY=top;unit=h/156f;
    }
    MealPose meal;
    void mealTarget(float radius){
        if(actor==null||unit<=0||actor.s.bones.costume==null||!actor.s.role.allowed[Roles.EAT])return;
        meal=actor.s.bones.costume.meal;
        meal.connect((x-dir*radius-originX)/unit,(y-originY)/unit,dir);
    }
    void sample(float t){
        if(actor!=null&&actor.track!=null){
            hx=originX+unit*actor.reachX(t);
            hy=originY+unit*actor.reachY(t);
        }
    }
    final int dir;
    final String action;
    final Props props=new Props();
    long time;
    int frame;
    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path shape=new Path();
    static final int NAVY=0xff193562,IVORY=0xfffffbec,GOLD=0xffffce55;
    DeskEffect(Context c,String a,int x,int y,int ox,int oy,int dir){
        super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        action=a;this.x=x;this.y=y;hx=ox;hy=oy;this.dir=dir;d=getResources().getDisplayMetrics().density;
        ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeJoin(Paint.Join.ROUND);
    }
    static float unit(float v){return Math.min(1,Math.max(0,v));}
    static float ease(float v){v=unit(v);return v*v*(3-2*v);}
    void fill(int color){ink.setColor(color);ink.setStyle(Paint.Style.FILL);}
    void pen(int color,float width){ink.setColor(color);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(width);}
    void body(Canvas c,int color,float w){
        fill(color);c.drawPath(shape,ink);pen(NAVY,w);c.drawPath(shape,ink);
    }
    void spark(Canvas c,float x,float y,float r,int color){
        shape.rewind();shape.moveTo(x,y-r);shape.lineTo(x+r*.25f,y-r*.29f);shape.lineTo(x+r,y);
        shape.lineTo(x+r*.25f,y+r*.29f);shape.lineTo(x,y+r);shape.lineTo(x-r*.25f,y+r*.29f);
        shape.lineTo(x-r,y);shape.lineTo(x-r*.25f,y-r*.29f);shape.close();fill(color);c.drawPath(shape,ink);
    }
    void ripple(Canvas c,float x,float y,float k,boolean hit){
        if(k<0||k>=1)return;
        c.save();c.translate(x,y);c.scale(d,d);
        float a=1-k,rad=9+20*(1-a*a);
        pen(hit?GOLD:0xffe6e3ff,3*a+.5f);ink.setAlpha((int)(250*a));
        c.drawCircle(0,0,rad,ink);
        for(int n=0;n<8;n++){
            double angle=n*Math.PI/4+.1+k*.16;
            float dx=(float)Math.cos(angle),dy=(float)Math.sin(angle),r=rad+5+n%3;
            if(n%2==0)spark(c,r*dx,r*dy,8*a,hit?GOLD:IVORY);
            else{
                pen(IVORY,a*3);c.drawLine(dx*r,dy*r,dx*(r+10*a),dy*(r+10*a),ink);
            }
        }
        c.restore();
    }
    void rice(Canvas c){
        if(meal!=null){
            meal.outside(c,originX-actor.s.getWidth()*.5f,originY);
            float flash=unit((time-383)/334f);
            if(flash>0&&flash<1&&meal.taking){
                float cx=originX+unit*meal.targetX,cy=originY+unit*meal.targetY;
                float k=(float)Math.sin(Math.PI*flash);
                int mark=c.save();c.translate(cx,cy);c.scale(dir*d,d);
                float ring=6+17*ease(flash);
                pen(IVORY,1.95f);ink.setAlpha(Math.round(245*(1-flash)));
                c.drawArc(-ring,-ring,ring,ring,-64,128,false,ink);
                c.restoreToCount(mark);
                for(int i=0;i<4;i++){
                    float dx=dir*(i*6-3+4*flash),dy=-4-18*flash-8*k+(i%2)*6;
                    spark(c,cx+d*dx,cy+d*dy,d*k*(i==1?4.1f:2.6f),i%2==0?IVORY:GOLD);
                }
            }
            return;
        }
        ripple(c,x,y,(time-100)/460f,false);
        float p=ease((time-315)/615f),up=(float)Math.sin(Math.PI*p);
        float cx=x+(hx-x)*p,cy=y+(hy-y)*p-d*(23+20*up)*(1-p)-d*17*up;
        float size=ease(time/235f)*(1+.12f*up-.24f*p)*(1-ease((time-906)/100f));
        if(size<=0)return;
        c.save();c.translate(cx,cy);c.scale(size*d,size*d);
        fill(0xffdcefff);c.drawRoundRect(-6,6,6,11,2,2,ink);pen(NAVY,1.4f);c.drawRoundRect(-6,6,6,11,2,2,ink);
        shape.rewind();shape.moveTo(-14,-1);shape.quadTo(-13,-7,-9,-7);
        shape.quadTo(-7,-12,-2,-10);shape.quadTo(2,-13,6,-9);shape.quadTo(11,-10,12,-5);
        shape.quadTo(15,-5,14,0);shape.close();body(c,0xffffffff,1.6f);
        pen(0xffc5d8fc,1.2f);
        for(int i=0;i<5;i++){float v=-9+i*4.2f,b=-4-i%2*2;c.drawLine(v,b,v+1,b-1,ink);}
        shape.rewind();shape.moveTo(-15,-2);shape.lineTo(15,-2);shape.cubicTo(14,13,-14,13,-15,-2);
        body(c,0xff4fafff,1.8f);
        pen(IVORY,1.5f);c.drawLine(-13,0,13,0,ink);
        for(int i=-1;i<2;i++)c.drawArc(i*6-3,3,i*6+3,9,185,170,false,ink);
        for(int i=-1;i<2;i++){
            float t=(time%550)/550f,dx=i*6,h=-13-(i==0?3:0)-3*t;
            shape.rewind();shape.moveTo(dx,h);shape.cubicTo(dx+4,h-3,dx-4,h-4,dx+1,h-8);
            pen(IVORY,1.7f);ink.setAlpha((int)(230-110*t));c.drawPath(shape,ink);
        }
        c.restore();
    }
    void contact(Canvas c,boolean tap){
        Skeleton b=actor.s.bones;
        Knock k=b.knock;
        k.outside(c,originX-actor.s.getWidth()*.5f,originY);
        if(!k.linked)return;
        float cx=originX+dir*k.targetX*unit,cy=originY+k.targetY*unit;
        // The drawing lands on the near edge, pauses under compression,
        // then leaves a short set of pressure marks on that edge only.
        for(int hit=0;hit<(tap?1:2);hit++){
            long at=tap?Knock.TAP:hit==0?Knock.FIRST:Knock.SECOND;
            float u=(time-at)/(tap?324f:254f);
            if(u<0||u>=1||!k.live||k.at<at)continue;
            float fall=1-ease(u),burst=1-(1-u)*(1-u);
            int mark=c.save();c.translate(cx,cy);c.scale(dir*d,d);
            if(tap){
                pen(0xff725780,1.55f*fall+.2f);ink.setAlpha((int)(fall*224));
                float radius=4+burst*11;
                c.drawArc(-radius,-radius,radius,radius,-62,124,false,ink);
            }else{
                // Keep the palm visible against the target edge as the
                // impact expands toward the icon and away from the knuckles.
                c.translate(2.9f+burst*1.35f,0);
                float r=1.35f+3.45f*fall;
                shape.rewind();shape.moveTo(-r*.5f,-r*.38f);shape.lineTo(r*1.05f,-r*1.6f);
                shape.lineTo(r*.54f,-r*.34f);shape.lineTo(r*1.61f,-r*.16f);
                shape.lineTo(r*.4f,r*.28f);shape.lineTo(r*.88f,r*1.59f);
                shape.lineTo(-r*.58f,r*.32f);shape.close();
                fill(0xffffd57e);ink.setAlpha((int)(fall*255));c.drawPath(shape,ink);
                pen(0xff713744,1.1f*fall);ink.setAlpha((int)(fall*216));c.drawPath(shape,ink);
            }
            for(int i=0;i<3;i++){
                float dx=i==0?.55f:i==1?-.16f:.28f,dy=i==2?1:-1;
                float start=6+10*burst,length=(tap?3:7)*fall+start;
                pen(tap?0xff997cc4:0xfffffbe3,1.9f*fall+.2f);ink.setAlpha((int)(fall*255));
                c.drawLine(dx*start,dy*start,dx*length,dy*length,ink);
            }
            c.restoreToCount(mark);
        }
    }
    void glint(Canvas c){
        float p=ease((time-170)/560f);
        float a=unit((time-175)/220f)*unit((1050-time)/350f);
        float sx=hx,sy=hy;
        for(int i=0;i<6;i++){
            float u=unit(p-i*.055f);
            float px=sx+(x-sx)*u,py=sy+(y-sy)*u-(float)Math.sin(Math.PI*u)*17*d;
            spark(c,px,py,d*a*(8-i*1.25f),i%2==0?IVORY:0xffffafcd);
        }
        ripple(c,x,y,(time-696)/710f,false);
    }
    protected void onDraw(Canvas c){
        float t=unit(time/2450f);
        if(action.equals("rice")){sample(Math.min(.84f,time/920f));rice(c);}
        else if(actor!=null&&(action.equals("bonk")||action.equals("touch")))contact(c,action.equals("touch"));
        else if(action.equals("touch")||action.equals("look")){sample(.30f);glint(c);}
        else if(action.equals("mail")){
            sample(Math.min(.523f,t));
            float p=ease((t-.523f)/.33f);
            float cx=hx+(x-hx)*p,cy=hy+(y-hy)*p-(float)Math.sin(p*Math.PI)*29*d;
            props.draw(c,action,cx,cy-4*d,d*.72f,t);
            ripple(c,x,y,(t-.80f)*7,false);
        }else{
            // The actor holds the prop. Only the target responds here.
            float cue=action.equals("photo")?.403f:action.equals("ball")?.31f:action.equals("gift")?.55f:.38f;
            ripple(c,x,y,(t-cue)*3,false);
        }
    }
}
