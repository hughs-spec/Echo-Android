package io.github.hughsspec.echo;

import android.graphics.Canvas;
import static io.github.hughsspec.echo.Skeleton.*;

// The hand, eyes and moving object use one clock, including on a skipped
// frame. All contact points are in the same 156-unit space as hit testing.
final class Pastime {
    static final float RELEASE=.462f, PUFF=.344f;
    static boolean accepts(String id){return "mail".equals(id)||"bubble".equals(id);}
    static float beat(float t,float a,float b,float c,float d){
        return ease((t-a)/(b-a))*(1-ease((t-c)/(d-c)));
    }
    float px,py,tipX,tipY,span,firstX,firstY;
    float heldX,heldY;
    long lastThrow=-1;
    float lift,prepare,send,follow,watch,lower;
    void timing(float t,boolean plane){
        lift=beat(t,.016f,.291f,plane?.535f:.577f,plane?.864f:.881f);
        prepare=beat(t,.132f,.307f,.35f,.476f);
        send=plane?beat(t,.336f,.515f,.552f,.716f):beat(t,.279f,.393f,.52f,.675f);
        follow=beat(t,.407f,.586f,.686f,.884f);
        watch=beat(t,plane?.37f:.31f,.55f,.797f,.981f);
        lower=beat(t,0,.115f,.24f,.472f);
    }
    void pose(Skeleton b,float t){
        boolean plane=b.s.performance.equals("mail");
        timing(t,plane);
        float[] p=b.p;
        float side=plane?1:-1,energy=pin(b.bind.fit.energy,.68f,1.1f);
        boolean sewn=b.bind.profile.optBoolean("fixedEmbroidery");
        float switchWeight=side*(plane?4*send-2.7f*prepare:2.2f*send);
        p[0]=switchWeight*.45f;
        p[1]=1.7f*prepare-.57f*send+.45f*follow;
        p[2]=switchWeight+side*1.7f*follow;
        p[3]=side*(2.5f*prepare-5.1f*watch);
        p[8]=(prepare*6-send*11+follow*4)*energy;
        p[9]=sewn?0:beat(t,.278f,.302f,.319f,.352f);
        p[12]=-.25f*switchWeight;
        p[13]=side*(3*lower+10*watch);
        p[14]=9*lower+3*prepare-10*watch;
        p[23]=sewn?0:side*(.22f*lower+.91f*watch);
        p[24]=sewn?0:.8f*lower-.89f*watch;
        float tall=ease((b.bind.dy[LL]+b.bind.dy[HL]-24)/6);
        b.cuddle=tall;
        // Let one sleeve lead. The other hand steadies the fold or balances
        // the wand, then drops away before the eyes follow the flight.
        for(int i=0;i<2;i++){
            int u=i==0?UL:UR;
            boolean lead=plane==(i==1);
            float steady=beat(t,.042f,.214f,plane?.26f:.38f,plane?.523f:.638f);
            float w=lead?lift:steady;
            float elbow=lead?(plane?9+34*send:13+4*prepare):12;
            float longCuff=ease((b.bind.fit.wrist-10)/6.5f);
            float turn=lead?(plane?135+7*prepare+24*send-13*longCuff:
                    145+4*send-19*longCuff):mix(68,112,tall);
            float rest=Math.abs(b.bind.rest[u]),gain=Math.max(.1f,b.bind.armGain);
            float reach=w*(lead?.46f:.31f);
            float depth=pin(reach*b.bind.fit.reach,0,1);
            p[15+i]=w*(lead?1.5f:1)+send*(lead?1.6f:-.64f);
            p[19+i]=sewn?0:lead&&plane?beat(t,RELEASE-.027f,.523f,.666f,.785f):0;
            p[21+i]=reach;
            p[4+2*i]=(w*(elbow-rest)-depth*4)/gain;
            p[5+2*i]=(w*(-turn-elbow+Math.abs(b.bind.rest[u+1]))+
                    depth*depth*(4+b.bind.fit.forearmClearance))/gain;
            p[17+i]=w*(lead?-5:3);
        }
    }
    float animal(InkCels ink,float t,float blend){
        boolean plane=ink.s.performance.equals("mail");
        timing(t,plane);
        float[] rest=ink.reels.get("idle").frame(0),p=ink.state,a=ink.prior;
        // The animal puts weight on the other three paws, then follows
        // through with the near paw. No humanoid elbow is added to its art.
        float move=plane?8*prepare-8*send:-6*send;
        p[0]=mix(a[0],rest[0]+move*.32f+3*watch,blend);
        p[1]=mix(a[1],rest[1]+3*lower+1.7f*prepare-9*watch,blend);
        p[2]=mix(a[2],-5*lower+9*watch+2*follow,blend);
        p[3]=mix(a[3],beat(t,.28f,.314f,.331f,.367f),blend);
        p[4]=mix(a[4],-.23f*lower-.84f*watch,blend);
        p[5]=mix(a[5],rest[5]+3*prepare-5*send,blend);
        p[6]=mix(a[6],rest[6]+move*.35f,blend);
        p[7]=mix(a[7],rest[7]+2.2f*send,blend);
        p[8]=mix(a[8],rest[8]+1.5f*prepare-2.1f*follow,blend);
        p[9]=mix(a[9],rest[9]+lift*(plane?8*prepare-11*send:-5-5*send),blend);
        p[10]=mix(a[10],rest[10]-lift*(plane?17+14*send:19+4*send),blend);
        for(int i=11;i<17;i++)p[i]=mix(a[i],rest[i],blend);
        return .85f*lower-.81f*watch;
    }
    void paint(Canvas c,Skeleton b,String id,float t,float remaining){
        Props f=b.s.props;
        float k=b.s.role.skin.scale;
        float edge=b.s.getWidth()*.5f/b.unit();
        boolean plane=id.equals("mail");
        int j=plane&&b.quad==null?HR:HL;
        float x=b.x[j],y=b.y[j];
        float size=k*remaining*ease((t-.053f)/.096f);
        if(plane){
            float side=b.quad==null?1:-1;
            float z=pin((t-RELEASE)/.43f,0,1),air=1-(1-z)*(1-z)*(1-z)*(1-z);
            if(z<=0||lastThrow!=b.s.startEffect){
                heldX=x;heldY=y;lastThrow=b.s.startEffect;
            }
            float top=Math.max(13,b.bind.dy[ROOT]+b.bind.dy[HEAD]-32);
            float scale=size*(.74f-.28f*z)*(1-ease((z-.76f)/.24f));
            span=23.4f*scale;
            // Break contact once, then let the plane glide independently of
            // the retracting hand. Gain clearance before climbing past eyes.
            px=mix(heldX,side*(edge-17.5f*k),air)+side*4*k*ease((z-.42f)/.56f);
            py=mix(heldY,top,ease(z/.82f))+3*ease((z-.82f)/.18f);
            if(scale<=0)return;
            int m=c.save();c.translate(px,py);c.scale(side*scale,scale);
            c.rotate(16-22*beat(t,.31f,.5f,.53f,.753f)+17*ease((z-.48f)/.52f));
            // The crease, not the centroid of the paper, is the pinch point.
            c.translate(3,-4);
            f.path.rewind();f.path.moveTo(-15,-2);f.path.lineTo(16,-9);f.path.lineTo(3,12);
            f.path.lineTo(-3,4);f.path(c,0xfffffcf7);
            f.path.rewind();f.path.moveTo(-3,4);f.path.lineTo(16,-9);f.path.lineTo(-7,10);
            f.path(c,0xffacc9fa);f.line(c,-3,4,3,12,0xff655e8c,1);
            c.restoreToCount(m);
            return;
        }
        px=x;py=y;
        float meet=beat(t,.14f,.311f,.551f,.78f);
        float mouthY=b.y[HEAD]+b.s.role.skin.mouth-b.bind.dy[ROOT]-b.bind.dy[HEAD];
        tipX=mix(x+5*k,b.x[HEAD]-(b.quad!=null?13:7)*k,meet);
        tipY=mix(y-12*k,mouthY+(b.quad!=null?14:0),meet);
        size*=1-ease((t-.698f)/.121f);
        if(size<=0&&t<PUFF)return;
        if(size>0){
            float r=size*4.35f,dx=tipX-x,dy=tipY-y;
            float len=Math.max(.1f,(float)Math.hypot(dx,dy));
            float u=pin(1-r/len,0,1);
            float ax=x+dx*u,ay=y+dy*u;
            f.line(c,x,y,ax,ay,0xff534f7d,2.6f*size);
            f.line(c,x,y,ax,ay,0xffeabbc7,1.18f*size);
            f.pen(0xff625381,2.45f*size);c.drawCircle(tipX,tipY,r,f.p);
            f.pen(0xffffc7b7,1.13f*size);c.drawCircle(tipX,tipY,r,f.p);
        }
        for(int i=0;i<3;i++){
            float z=(t-PUFF-i*.072f)/(.449f+i*.012f);
            if(z<=0||z>=1)continue;
            float radius=(5.4f+i*.9f)*k*remaining*ease(z/.194f)*(1-ease((z-.789f)/.211f));
            float wind=1-(1-z)*(1-z)*(1-z)*(1-z);
            float bx=mix(tipX,-edge*(i==1?.65f:.81f),wind)+3*k*Props.wave(z)*wind;
            float source=mix(tipY,b.s.role.skin.mouth+(b.quad!=null?9:0),ease(z/.27f));
            float by=mix(source,Math.max(9,b.bind.dy[ROOT]+b.bind.dy[HEAD]-42+i*6),ease(z));
            bx=pin(bx,-edge+radius+1,edge-radius-1);
            if(i==0){firstX=bx;firstY=by;}
            f.dot(c,bx,by,radius,0x96bdefff);
            f.pen(0xff586495,Math.min(radius*.52f,1.25f*k));c.drawCircle(bx,by,radius,f.p);
            f.dot(c,bx-radius*.35f,by-radius*.36f,radius*.25f,0xfffdfdfd);
        }
    }
}
