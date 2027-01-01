package io.github.hughsspec.echo;

import static io.github.hughsspec.echo.Skeleton.*;

/**
 * The window is a viewport. Keep the head and hand artwork in normal stage
 * units as the window narrows, moving the shoulders, hem and feet out of view.
 * The same stage drives hit testing and drawing, including the way back.
 */
final class WindowPeek {
    final boolean enabled,plush;
    final float tilt,inset;
    final WindowCels cels;
    float travelX,exposure,unit=1;
    int side;
    long caught=-1;
    int taps;
    boolean touchedHand;

    WindowPeek(WallPose wall,org.json.JSONObject fit){
        org.json.JSONObject config=fit==null?null:fit.optJSONObject("wallPose");
        plush=wall.peek;cels=new WindowCels(plush);
        enabled=config!=null&&config.optBoolean("windowPeek",wall.beg||plush);
        tilt=enabled?(float)config.optDouble("peekAngle",plush?22:20):0;
        inset=enabled?(float)config.optDouble("cheekInset",plush?10:11):0;
    }
    boolean touch(long now,int hit){
        if(!enabled||exposure<.65f||hit!=11&&hit!=3)return false;
        taps=caught>=0&&now-caught<2200?(taps+1)%3:0;
        caught=now;touchedHand=hit==3;
        return true;
    }
    static float pulse(float t,float begin,float crest,float wait,float end){
        return ease((t-begin)/(crest-begin))*(1-ease((t-wait)/(end-wait)));
    }
    void apply(Skeleton b,long now){
        Sprite s=b.s;
        exposure=0;unit=1;
        if(!enabled||!s.large)return;
        if(s.wall!=0)side=s.wall;
        float fraction=s.windowFraction();
        if(fraction>=.9999f){if(s.wall==0){side=0;caught=-1;}return;}
        if(side==0||s.mode==17||!s.performance.isEmpty()||s.dizzy||s.mode!=13&&s.wall!=0&&!s.striding)return;
        float full=(float)s.role.sheet.optDouble("edgeScale",.72);
        float f=pin((1-fraction)/Math.max(.04f,1-full),0,1);
        // Treat the final sub-pixel of Android layout rounding as contact.
        if(f>.974f)f=1;
        exposure=f;
        unit=1/fraction;
        float half=s.getWidth()*78f*fraction/Math.max(1,s.getHeight());
        float edge=side*half;
        WallPose w=b.costume.edge;
        float elapsed=caught<0?-1:now-caught;
        float duck=pulse(elapsed,0,plush?118:144,216,515);
        float rebound=pulse(elapsed,305,535,575,976);
        float second=taps==2?pulse(elapsed,510,645,790,1080):0;
        float slip=duck*(touchedHand?5:plush?13+taps*3:10+taps*3)+second*7;
        float bob=sin((now%4360)*360f/4360);
        float surprise=pulse(elapsed,430,520,702,874);
        // The near palm catches first. The far one follows a fraction later.
        float lift=plush?2:0;
        float headDepth=inset+1.35f*bob+4*w.glance-slip+rebound*(plush?8:6);
        float angle=tilt+2*bob+3.5f*w.glance-6*duck+7*rebound-5*second;
        float chin=72+lift+(plush?3:0)+1.2f*bob+4*duck-3*rebound-1.4f*w.glance;
        if(plush&&b.bind.wink!=null&&surprise>.55f)b.costume.winking=true;
        if(!plush&&duck>.78f)b.closed=true;
        float body=ease(pin(f*1.18f,0,1));
        float dx=(edge+side*66-b.x[CHEST])*body;
        travelX=-dx;
        cels.sample(elapsed,side,edge,headDepth,chin,bob);
        for(int i=0;i<b.x.length;i++){
            if(i==HEAD||i==LL||i==LR||i==HL||i==HR)continue;
            b.x[i]+=dx;b.endX[i]+=dx;
        }
        cels.lowerBody(b,f);
        b.x[HEAD]=mix(b.x[HEAD],edge-side*headDepth,f);
        b.y[HEAD]=mix(b.y[HEAD],chin,f);
        b.angle[HEAD]=mix(b.angle[HEAD],-side*angle,f);
        b.p[23]=mix(b.p[23],-side*(.46f+.4f*w.glance+.12f*rebound),f);
        float shuffle=pulse(elapsed,140,298,324,552)*(touchedHand?9:2);
        grip(b,side<0?LL:LR,edge,chin-(plush?5:4)+cels.key[4]-shuffle*.47f,side,16,Math.min(1,f*1.16f));
        grip(b,side<0?LR:LL,edge,chin+(plush?15:17)+cels.key[5]+bob,side,-6,
            pin((f-.06f)*1.13f,0,1));
    }
    void grip(Skeleton b,int id,float edge,float y,int side,float bend,float weight){
        float a=side*(90+bend),x=edge-side*((plush?3.6f:4.2f)+(bend<0?3.6f:0));
        float length=b.bind.fit.wrist;
        b.angle[id]=mix(b.angle[id],a,weight);
        b.x[id]=mix(b.x[id],x+sin(a)*length,weight);
        b.y[id]=mix(b.y[id],y-cos(a)*length,weight);
        b.endX[id]=mix(b.endX[id],x,weight);
        b.endY[id]=mix(b.endY[id],y,weight);
        b.endAngle[id]=mix(b.endAngle[id],a,weight);
        b.size[id]=mix(b.size[id],1,weight);
        b.p[id==LL?19:20]*=1-weight;
        b.x[id+1]=b.endX[id]-sin(a)*4;
        b.y[id+1]=b.endY[id]+cos(a)*4;
    }
}
