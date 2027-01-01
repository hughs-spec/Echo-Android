package io.github.hughsspec.echo;

import android.graphics.*;
import android.content.Context;
import org.json.*;
import java.io.IOException;

// The clock belongs to the performance. A skin only maps a key pose to artwork,
// a planted foot, a scale and the hand that touches the object.
final class Acting {
    static final int COUNT=64;
    static final int[] HAND={14,28,27}; // rock, scissors, paper
    static final class Track {
        final int[] times,poses;
        Track(JSONArray a)throws Exception {
            int n=a.length()/2;
            if(n<2||n*2!=a.length()||a.getInt(0)!=0)throw new IOException("keyframes");
            times=new int[n];poses=new int[n];
            for(int i=0;i<n;i++){
                times[i]=a.getInt(2*i);poses[i]=a.getInt(2*i+1);
                if(times[i]>=1000||i>0&&times[i]<=times[i-1]||poses[i]<0||poses[i]>COUNT)throw new IOException("key");
            }
        }
        int at(float t,int choice){
            int i=times.length-1;
            while(i>0&&t*1000<times[i])i--;
            return poses[i]==0?HAND[choice]:poses[i];
        }
    }
    static final class Pose {
        final Rect src;
        final RectF dst;
        final float x,y;
        Pose(JSONArray a,float sole)throws Exception{
            src=new Rect(a.getInt(0),a.getInt(1),a.getInt(2),a.getInt(3));
            float ax=a.getInt(4),ay=a.getInt(5),u=(float)a.getDouble(6)/(ay-src.top);
            if(src.isEmpty()||ay<=src.top||u<=0)throw new IOException("invalid pivot");
            dst=new RectF((src.left-ax)*u,sole+(src.top-ay)*u,(src.right-ax)*u,sole+(src.bottom-ay)*u);
            x=(a.getInt(7)-ax)*u;y=sole+(a.getInt(8)-ay)*u;
        }
    }
    // Cache pages across roles with a byte budget. Removing a key never recycles
    // a bitmap still referenced by a canvas or by the preloader.
    static final android.util.LruCache<String,Bitmap> pages=new android.util.LruCache<String,Bitmap>(44*1024*1024){
        protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}
    };
    static Bitmap page(Context context,String file){
        return Cels.load(pages,context,file);
    }
    static final class Rig {
        final Pose[] poses=new Pose[COUNT+1];
        final String[] files;
        // Legacy poses are optional. A complete three-page set also supports the
        // newer gesture ids using the mapping below if its fourth page is absent.
        static Rig optional(JSONObject spec)throws Exception{
            if(spec==null)return null;
            JSONArray files=spec.optJSONArray("files"),poses=spec.optJSONArray("poses");
            if(files==null||poses==null)return null;
            int pages=0;
            while(pages<4&&pages<files.length()&&poses.length()>=(pages+1)*16&&
                    Cels.available(files.optString(pages)))pages++;
            return pages<3?null:new Rig(spec,pages);
        }
        private Rig(JSONObject spec,int pages)throws Exception{
            files=new String[pages];
            for(int i=0;i<files.length;i++)files[i]=spec.getJSONArray("files").getString(i);
            for(int i=1;i<=pages*16;i++)poses[i]=new Pose(spec.getJSONArray("poses").getJSONArray(i-1),spec.getInt("sole"));
        }
        // A role using the earlier three-sheet layout can still play a new timeline.
        static final int[] OLD={32,41,42,26,26,26,31,26,32,41,9,18,3,19,47,8};
        int cel(int n){return n<=files.length*16?n:OLD[n-49];
        }
        Bitmap prepare(Context c,int page){return Acting.page(c,files[page]);}
    }

    final Sprite s;
    final Props props;
    static final int BALL=101,GIFT=102,GAME=103;
    int offer;
    int choice;
    boolean desktop,mirror;
    Track track;
    Rig rig;
    Acting(Sprite owner){s=owner;props=owner.props;}
    void start(String id,boolean atIcon,boolean right,int pick){
        desktop=atIcon;mirror=right;choice=Math.min(2,Math.max(0,pick));
        rig=s.role.skin.rig;
        track=rig==null?null:ActionBook.tracks.get(id);
        offer=atIcon||!s.large||track==null&&!((s.bones.quad!=null||s.bones.costume!=null)&&s.role.skin.boneOffers)?0:offerCode(id);
    }
    static int offerCode(String id){
        return "ball".equals(id)?BALL:"gift".equals(id)?GIFT:"game".equals(id)?GAME:0;
    }
    int holdMillis(){return offer==0||track==null&&s.bones.quad==null&&s.bones.costume==null?0:3800;}
    // Keep the original toss, reveal and withdrawal timings. During the
    // invitation the arms briefly relax and extend again, using the same cels.
    float phase(long elapsed,int length){
        if(length<=0)return 1;
        int wait=holdMillis();
        if(wait==0)return DeskEffect.unit(elapsed/(float)length);
        float out=offer==BALL?.898f:offer==GIFT?.668f:.536f;
        float since=elapsed-length*out;
        if(since<0)return DeskEffect.unit(elapsed/(float)length);
        if(since>=wait)return DeskEffect.unit((elapsed-wait)/(float)length);
        float relaxed=offer==BALL?.862f:offer==GIFT?.590f:.473f;
        float distance=Math.min(Math.abs(since-1270),Math.abs(since-2750));
        return lerp(out,relaxed,ease(1-distance/330f));
    }
    // Use the same art-space coordinates as draw(), including the skin's scale.
    // Never turn the whole character into a button while a spoken invitation
    // is still pending. The ball crossing the face on its way up is decorative.
    int offerHit(float x,float y,float t){
        if(offer==0||track==null||desktop||t<0||t>=1||s.getHeight()<=0||
            x<0||y<0||x>=s.getWidth()||y>=s.getHeight())return 0;
        float unit=s.getHeight()/156f;
        float px=(x-s.getWidth()*.5f)*(mirror?-1:1)/unit,py=y/unit;
        float scale=s.role.skin.scale;
        int n=pose(t);Pose p=rig.poses[n];
        float cy=p.y,radius;
        if(offer==BALL){
            if(t<CATCH||t>.94f)return 0;
            cy=ballY(t,8.3f*scale);
            radius=Math.max(13,15*scale);
        }else if(offer==GIFT){
            if(t<.46f||t>.89f)return 0;
            float size=packageScale(true,t,n,scale);
            if(size<=0)return 0;
            cy-=10*size;
            radius=Math.max(14,18*size);
        }else{
            if(n!=13&&n!=14)return 0;
            if(px*p.x<=0||Math.abs(px)<Math.min(7f,Math.abs(p.x)*.4f))return 0;
            radius=15;
        }
        float dx=px-p.x,dy=py-cy;
        return dx*dx+dy*dy<=radius*radius?offer:0;
    }
    int pose(float t){return rig.cel(track.at(t,choice));}
    Pose hand(float t){return rig.poses[pose(t)];}
    float reachX(float t){return hand(t).x*(mirror?-1:1);}
    float reachY(float t){return hand(t).y;}
    // Coordinates are in the 156-unit stage, origin at the centre of its top.
    void draw(Canvas c,float t,boolean withProps){
        float u=s.getHeight()/156f;
        int layer=c.save();
        c.translate(s.getWidth()*.5f,0);c.scale(mirror?-u:u,u);
        int n=pose(t),page=(n-1)/16;
        Pose p=rig.poses[n];
        Bitmap art=rig.prepare(s.getContext(),page);
        if(art==null){c.restoreToCount(layer);s.drawFallback(c);return;}
        c.drawBitmap(art,p.src,p.dst,s.paint);
        if(withProps)interact(c,s.performance,t,n,p.x,p.y);
        c.restoreToCount(layer);
    }
    static float ease(float v){return DeskEffect.ease(v);}
    static float lerp(float a,float b,float t){return a+(b-a)*t;}
    static float packageScale(boolean gift,float t,int n,float scale){
        if(n==7||n==32||n==45||n==46)return 0;
        float reveal=ease((t-(gift?.345f:.211f))/.115f);
        return scale*reveal*(1-ease((t-.84f)/.11f))*(n==8||n==48?1:.77f);
    }
    static final float RELEASE=.312f, CATCH=.658f;
    float ballY(float t,float r){
        if(t<RELEASE||t>=CATCH)return hand(t).y-r*.78f;
        float a=rig.poses[3].y-r*.78f,b=rig.poses[6].y-r*.78f;
        float k=(t-RELEASE)/(CATCH-RELEASE);
        // Solve the apex for unequal release and landing heights.
        float top=r+3,delta=lerp((float)Math.sqrt(a-top),-(float)Math.sqrt(b-top),k);
        return top+delta*delta;
    }
    void ball(Canvas c,float t,float scale){
        float k=DeskEffect.unit((t-RELEASE)/(CATCH-RELEASE)),r=8.3f*scale;
        float x=hand(t).x;
        if(t>=RELEASE&&t<CATCH)x=lerp(rig.poses[3].x,rig.poses[6].x,k)+s.role.skin.side*1.11f*(float)Math.sqrt(Math.max(0,Props.arc(k)));
        float size=scale*ease(t/.078f)*(1-ease((t-.91f)/.082f));
        c.save();c.translate(x,ballY(t,r));c.scale(size,size);
        props.disk(c,0,0,8.3f,Props.GOLD);
        props.pen(Props.INK,1.2f);
        c.drawArc(-15+3*Props.wave(k),-8,2+3*Props.wave(k),8,-70,140,false,props.p);
        props.dot(c,-3,-3,1.9f,Props.CREAM);c.restore();
    }
    void interact(Canvas c,String id,float t,int n,float x,float y){
        ActionBook.Skin skin=s.role.skin;
        float k=skin.scale,side=skin.side;
        float a=DeskEffect.unit(t*10)*DeskEffect.unit((1-t)*9);
        switch(id){
        case "rice":case "bonk":case "touch":case "look":return;
        case "ball":ball(c,t,k);return;
        case "photo":
            if(n==32)return;
            props.draw(c,id,x,y-1,k*(n==11||n==12?.84f:.68f),t);
            return;
        case "gift":case "flower":
            k=packageScale(id.equals("gift"),t,n,k);
            if(k>0)props.draw(c,id,x,y-10*k,k,t);
            return;
        case "tea":case "book":case "clock":case "map":
            if(t<.10f||t>.878f)return;
            float offered=ease((t-.10f)/.098f)*(1-ease((t-.784f)/.094f));
            k*=(id.equals("tea")?.78f:.87f)*offered;
            // Follow the palms between exposure changes, not the face centre.
            float phase=1000*t;
            for(int i=1;i<track.times.length;i++){
                float delta=phase-track.times[i];
                if(Math.abs(delta)>14)continue;
                Pose from=rig.poses[rig.cel(track.poses[i-1])],to=rig.poses[rig.cel(track.poses[i])];
                float amount=ease((delta+14)/28f);
                x=lerp(from.x,to.x,amount);y=lerp(from.y,to.y,amount);break;
            }
            props.draw(c,id,x,y-(id.equals("tea")?9:6)*k,k,t);return;
        case "mail":
            if(desktop||t>=.875f)return;
            if(t>=.523f){
                float u=DeskEffect.unit((t-.523f)/.35f);
                x=lerp(rig.poses[20].x,side*1.4f,u);
                y=lerp(rig.poses[20].y,skin.head+5,u)-12*Props.arc(u);
                k*=1-ease((u-.76f)/.24f);
            }
            props.draw(c,id,x,y-4*k,k*.77f,t);return;
        case "comfort":case "heart":case "hello":
            if(id.equals("heart")&&n==15){
                props.heart(c,x,y,.35f*k*a,Props.PINK);
            }else if(id.equals("heart")&&t>=.565f&&t<.82f){
                float u=(t-.565f)/.255f;
                props.heart(c,lerp(rig.poses[20].x,-side,u),lerp(rig.poses[20].y-10*k,14,u),
                        (.46f+Props.arc(u)*.33f)*k*(1-ease((u-.8f)*5)),Props.PINK);
            }else if(n==29||n==27){
                props.heart(c,side*.82f,skin.head+19,.6f*k*a,Props.PINK);
            }
            return;
        case "highfive":
            if(n==27||n==55||n==31&&rig.files.length==3){
                float u=(t-(t>=.669f?.669f:.313f))/.19f;
                if(u>=0&&u<1){
                    props.pen(0xb3fff5ab,2.4f*(1-u));
                    c.drawCircle(x,y,(12+12*u)*k,props.p);
                }
            }return;
        case "game":return;
        case "win":case "lose":case "draw":
            if(t<.46f)return;
            props.draw(c,id,side*.63f,skin.head+5,.72f*k,t);return;
        case "rain":
            if(n==30||n==31){
                float h=Math.max(13,y-24*k),w=n==30?k:Math.max(.18f,k*.45f);
                props.line(c,x,h,x,y,Props.INK,1.5f);
                props.draw(c,id,x,h,w,t);
            }return;
        case "bubble":
            for(int i=0;i<6;i++){
                float u=(t-(i<3?.236f:.611f)-i%3*.042f)/.30f;
                if(u<=0||u>=1)continue;
                float xx=rig.poses[20].x+(i%2==0?-1:1)*side*u*.8f;
                float yy=lerp(rig.poses[20].y-8*k,skin.head,u);
                float r=k*(5+i%3)*Props.arc(u);
                props.dot(c,xx,yy,r,0xada9eeff);props.pen(0xff6664a1,k);c.drawCircle(xx,yy,r,props.p);
                props.dot(c,xx-r*.3f,yy-r*.38f,r*.25f,Props.CREAM);
            }return;
        case "firefly":
            float close=ease((t-.295f)/.226f)*(1-ease((t-.708f)/.17f));
            for(int i=0;i<5;i++){
                float v=t+i*.2f,xx=lerp(side*Props.wave(v),x,close);
                float yy=lerp(skin.mouth+20*Props.wave(v+.25f),y-6*k,close);
                float r=(4+Props.wave(2*v))*k*a;
                props.dot(c,xx,yy,r*1.4f,0x68ffdf63);props.dot(c,xx,yy,r*.62f,Props.GOLD);props.dot(c,xx,yy,r*.32f,Props.CREAM);
            }return;
        case "curious":
            if(n==11||n==12)props.draw(c,id,x-9*k,y-1,k*.7f,t);return;
        case "stars":
            if(t>=.31f){
                float u=ease((t-.31f)/.19f);
                props.draw(c,id,lerp(rig.poses[31].x,0,u),lerp(rig.poses[31].y-6,skin.head+4,u),.79f*k,t);
            }return;
        default:props.draw(c,id,side*.55f,skin.head+9,.72f*k,t);
        }
    }
}
