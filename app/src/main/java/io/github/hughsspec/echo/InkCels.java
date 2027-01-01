package io.github.hughsspec.echo;
import android.graphics.*;
import org.json.*;
import java.util.*;
import static io.github.hughsspec.echo.Skeleton.*;

// A drawing list, independent of the upright character joint solver. Each drawing
// specifies an original back and belly silhouette, paw contacts and expression.
// Renderers publish the same head/hand/foot landmarks for touch and interaction.
final class InkCels {
    static final int COUNT=17;
    private static final int[] BEHIND_EDGE={ROOT,CHEST,TAIL,FL,FR};
    static final class Reel {
        final int length;
        final float loopJoin;
        final float[][] cels;
        Reel(JSONObject poses,JSONArray order)throws Exception{
            int n=order.length();float[][] key=new float[n][COUNT];int[] times=new int[n];
            String endDrawing=order.getJSONArray(n-1).getString(1);
            int join=-1;
            for(int i=0;i<n;i++){
                JSONArray k=order.getJSONArray(i);
                times[i]=k.getInt(0);
                if(i==0?times[i]!=0:times[i]<=times[i-1]||times[i]>16000)throw new JSONException("exposure");
                String drawing=k.getString(1);
                if(join<0&&i<n-1&&drawing.equals(endDrawing))join=times[i];
                JSONArray pose=poses.getJSONArray(drawing);
                if(pose.length()!=COUNT)throw new JSONException("drawing");
                for(int j=0;j<COUNT;j++)key[i][j]=f(pose,j);
            }
            length=times[n-1];
            loopJoin=Math.max(0,join)/(float)length;
            int count=(length+23)/24; cels=new float[count+1][COUNT];
            for(int i=0,k=0;i<=count;i++){
                float at=length*i/(float)count;
                while(k+2<n&&at>times[k+1])k++;
                float u=(at-times[k])/(times[k+1]-times[k]);
                // Hold drawings, short smears and long pauses are timed by the artist.
                float blend=.48f*u+.52f*ease(u);
                for(int j=0;j<COUNT;j++)cels[i][j]=mix(key[k][j],key[k+1][j],blend);
            }
        }
        float[] frame(float phase){
            return cels[Math.round(pin(phase,0,1)*(cels.length-1))];
        }
    }
    final Map<String,Reel> reels=new HashMap<>();
    final JSONObject actions;
    final float[] state=new float[COUNT],prior=new float[COUNT];
    final Quadruped q;
    final Skeleton b;
    final Sprite s;
    final FourLeggedWindow window;
    String last="";
    long since,stamp;
    int ms;
    boolean awake,enteredFresh;
    float curl,flung,priorDown;
    float peek,unit=1;
    int edge;
    float bodyX,bodyY;
    long startled=-1;
    boolean peeking(){return peek>0;}
    void caught(long now,int hit){
        if(peek>.85f&&startled<0&&(hit==11||hit==3)){
            startled=now;
            s.invalidate();
        }
    }
    int peekHit(float x,float y){
        for(int j=HL;j<=HR;j+=3)
            if(Math.hypot(x-b.x[j],y-b.y[j])<10*unit)return 3;
        float dx=(x-b.x[HEAD])/unit,dy=(y-b.y[HEAD])/unit;
        int region=q.hit(b.x[HEAD]+dx,b.y[HEAD]+dy);
        return region==11?11:-2;
    }
    InkCels(Quadruped actor,JSONObject spec)throws Exception{
        q=actor;b=q.b;s=b.s;actions=spec.getJSONObject("actions");
        window=new FourLeggedWindow(this);
        JSONObject clips=spec.getJSONObject("clips");
        for(Iterator<String> it=clips.keys();it.hasNext();){
            String key=it.next();reels.put(key,new Reel(spec.getJSONObject("drawings"),clips.getJSONArray(key)));
        }
    }
    String choose(String key){
        if(b.knock.live)return "strike";
        if(s.handling.active()){
            if(key.equals("hold")||key.equals("land")||key.equals("stroke"))return key;
            return "idle";
        }
        if(key.equals("dizzy"))return key;
        if(s.striding||key.equals("step"))return "stride";
        if(s.still.active()){
            String cue=s.still.cue;
            if(cue.equals("listen")||cue.equals("wake")||cue.equals("blink"))return cue;
            if(cue.equals("rest")||cue.equals("sleep")&&b.last-s.still.began<650)return "rest";
            if(cue.equals("sleep")||s.still.asleep())return "sleep";
            if(s.still.resting())return "rest";
            if(cue.equals("breathe"))return "idle";
            if(cue.equals("palm")||cue.equals("welcome"))return "hello";
            return "look";
        }
        // Follow the same cue changes as the standing rigs, including the
        // look back after closing a comic. Keep the quadruped's own contour.
        if(s.reading.phase!=0){
            if(key.equals("listen")||key.equals("wonder"))return "listen";
            if(key.equals("glance"))return "look";
        }
        if(s.performing(b.last)){
            String reel=actions.optString(s.performance,"");
            if(reels.containsKey(reel))return reel;
        }
        if(s.mode==13&&s.wall!=0&&!s.leaving)return "edge";
        switch(key){
            case "stroke":case "sad":case "hello":case "blink":case "listen":case "highfive":return key;
            case "glance":case "wonder":case "reach":return "look";
            case "pleased":case "notes":case "dance":return "bounce";
            case "palm":return "hello";
            default:return s.mode==10?"rest":"idle";
        }
    }
    void expose(String key,float t,long now,boolean flip){
        boolean fresh=b.last<0||now<b.last||now-b.last>1500;
        if(fresh)b.epoch=now;
        b.knock.live=key.equals("strike");
        if(b.knock.live)b.knock.begin(t);
        b.last=now;b.lastKey=key;
        String name=choose(key);
        if(!name.equals(last)||b.restarting||fresh){
            if(!fresh&&Pastime.accepts(b.carriedProp)&&b.mirrored==flip){
                b.departingProp=b.carriedProp;b.departingTime=b.carriedTime;b.departAt=now;
            }
            enteredFresh=fresh;
            priorDown=b.p[24];
            System.arraycopy(state,0,prior,0,COUNT);
            // A sleeping view may get no frames while occluded. On return,
            // sample its current pose instead of restarting from standing.
            since=now;
            if(fresh&&s.still.nap()&&(name.equals("sleep")||name.equals("rest")))
                since=Math.min(now,s.still.began+(name.equals("sleep")?650:0));
            b.changed=now;last=name;b.restarting=false;
        }
        ms=(int)(now-since);
        Reel reel=reels.get(name);
        boolean walk=name.equals("stride"),rail=name.equals("edge");
        boolean atEdge=rail||s.wall!=0&&s.mode==13&&s.handling.phase==Handling.LAND;
        if(atEdge)edge=s.wall;
        // The first draw can follow a long pause. A partially closed window
        // still needs the corresponding intermediate pose on that first frame.
        if(atEdge){
            float travel=1-(float)s.role.sheet.optDouble("edgeScale",.72);
            peek=pin((1-s.windowFraction())/Math.max(.01f,travel),0,1);
            if(peek>.99f)peek=1;
        }else peek=fresh?0:Math.max(0,peek-Math.max(0,now-stamp)/246f);
        boolean loop=walk||rail||name.equals("idle")||name.equals("hold")||name.equals("sleep");
        boolean turnEyes=s.reading.phase!=0&&flip&&(key.equals("glance")||key.equals("wonder"));
        if(peeking()||atEdge)flip=edge>0;
        else if(walk)flip=s.mode==1;
        else if(s.reading.phase!=0)flip=false; // look with the eyes, never flip a crouching body
        else if(!b.knock.live&&!s.performing(now))flip=false;
        b.mirrored=flip;
        float phase=loop?(ms%reel.length)/(float)reel.length:t;
        // Play the open-eyed lead-in once. On later breaths hold the matching
        // tucked drawing through that interval, preserving the artist's cadence.
        if(name.equals("sleep")&&ms>=reel.length)phase=Math.max(phase,reel.loopJoin);
        if(name.equals("rest"))phase=Math.min(1,ms/2300f);
        if(name.equals("land"))phase=Math.min(1,ms/500f);
        if(b.knock.live)phase=b.knock.at/1790f;
        float[] drawing=reel.frame(phase);
        // Blend only adjoining contour drawings, never cross-fade two heads.
        // After a hidden interval the previous drawing is stale (or all
        // zeroes). Never reintroduce it on frame two after snapping to frame one.
        float blend=enteredFresh?1:ease(ms/(walk?80f:rail?245f:name.equals("rest")?280f:126f));
        for(int i=0;i<COUNT;i++)state[i]=mix(prior[i],drawing[i],blend);
        if(turnEyes)state[4]=mix(prior[4],-drawing[4],blend);
        q.rail=rail?blend:0;q.down=name.equals("sleep")||name.equals("rest")?blend:0;
        boolean spread=name.equals("book")||name.equals("comic");
        float down=spread?1:0;
        if(name.equals("hello")&&(s.still.cue.equals("welcome")||s.performance.equals("hello"))){
            boolean quiet=s.still.cue.equals("welcome");
            float meet=ease((t-.078f)/.157f)*(1-ease((t-.72f)/.179f));
            float dip=ease((t-.274f)/.132f)*(1-ease((t-.413f)/.146f));
            state[4]*=1-meet*blend*.91f;
            down=-meet*.21f+dip*.45f;
            if(quiet){
                // A single low paw and a sleepy tilt, relative to the resting
                // drawing. The spoken response retains the two paw beats.
                float[] rest=reel.frame(0);
                float raise=ease((t-.14f)/.222f)*(1-ease((t-.536f)/.223f));
                int side=s.welcomeSide;
                float look=ease(t/.107f)*(1-ease((t-.15f)/.171f));
                float lean=ease((t-.12f)/.233f)*(1-ease((t-.50f)/.32f));
                state[4]=mix(prior[4],side*.74f*look,blend);
                state[0]=mix(state[0],rest[0]+side*3.2f*lean,blend);
                // Keep the opposite forepaw planted. Swapping the entire
                // drawing would also switch the rose and move both hind feet.
                state[9]=mix(state[9],rest[9]-(side<0?16*raise:0),blend);
                state[10]=mix(state[10],rest[10]-(side<0?23*raise:0),blend);
                state[11]=mix(state[11],rest[11]+(side>0?14*raise:0),blend);
                state[12]=mix(state[12],rest[12]-(side>0?24*raise:0),blend);
                state[2]=mix(state[2],side*(5*meet-3*dip),blend);
                state[1]=mix(state[1],rest[1]-4.7f*meet+3*dip,blend);
                state[3]=mix(state[3],ease((t-.357f)/.046f)*(1-ease((t-.412f)/.053f)),blend);
            }
        }
        if("hug".equals(name)&&"comfort".equals(s.performance)){
            // Brace the hind paws. Open the front pair, wait, and then tuck
            // one paw after the other beneath the cheek for a single nuzzle.
            float[] rest=reel.frame(0);
            float lead=ease(t/.14f)*(1-ease((t-.17f)/.16f));
            float meet=ease((t-.045f)/.21f)*(1-ease((t-.716f)/.236f));
            float curl=ease((t-.285f)/.20f)*(1-ease((t-.664f)/.198f));
            float settle=ease((t-.387f)/.17f)*(1-ease((t-.63f)/.161f));
            float far=ease((t-.078f)/.194f)*(1-ease((t-.657f)/.245f));
            float near=ease((t-.135f)/.192f)*(1-ease((t-.691f)/.25f));
            state[0]=mix(prior[0],rest[0]+3.1f*meet-5.8f*curl,blend);
            state[1]=mix(prior[1],rest[1]-6.8f*meet+9*settle,blend);
            state[2]=mix(prior[2],5*meet-11*settle,blend);
            state[3]=mix(prior[3],ease((t-.415f)/.075f)*(1-ease((t-.606f)/.065f)),blend);
            state[4]=mix(prior[4],-.74f*lead+.18f*curl,blend);
            down=-.22f*lead+.47f*settle;
            state[5]=mix(prior[5],rest[5]-3*meet+9*settle,blend);
            state[6]=mix(prior[6],rest[6]-1.8f*curl,blend);
            state[7]=mix(prior[7],rest[7]+4.8f*meet,blend);
            state[8]=mix(prior[8],rest[8]+5.5f*settle,blend);
            state[9]=mix(prior[9],rest[9]+far*(-15+20*curl),blend);
            state[10]=mix(prior[10],rest[10]-far*(19-9*settle),blend);
            state[11]=mix(prior[11],rest[11]+near*(4-12*curl),blend);
            state[12]=mix(prior[12],rest[12]-near*(6-5*settle),blend);
            for(int i=13;i<17;i++)state[i]=mix(prior[i],rest[i],blend);
        }
        if(spread&&s.performance.equals("book")){
            float weight=BookStyle.attention(t)*blend;
            state[4]=mix(state[4],BookStyle.scan(t,InkBook.TURN),weight);
            state[2]+=2.6f*weight*BookStyle.scan(t-.032f,InkBook.TURN);
            down=BookStyle.attention(t);
        }else if(spread&&s.performance.equals("tea")){
            float watch=BookStyle.offering(t);
            state[4]=mix(state[4],-.78f*watch,BookStyle.attention(t)*blend);
            state[1]+=blend*(1.6f*BookStyle.offering(t-.053f)-1.45f*BookStyle.attention(t-.128f));
            down=watch;
        }
        if("reach".equals(key)&&!s.acting.desktop&&Pastime.accepts(s.performance))
            down=b.pastime.animal(this,t,blend);
        b.voice.sample(peeking()||atEdge?"edge":name,now);
        down+=b.voice.cel(state);
        q.offer=0;q.eyelids=state[3];b.p[23]=state[4];b.p[24]=mix(priorDown,down,blend);
        b.closed=q.eyelids>.55f;
        flung=name.equals("hold")?pin(s.handling.lag*.58f,-6,6):0;
        b.x[HEAD]=state[0]-flung*.3f;b.y[HEAD]=state[1];b.angle[HEAD]=state[2]+flung;
        b.x[ROOT]=b.x[CHEST]=state[6]-43;b.y[ROOT]=b.y[CHEST]=(state[5]+state[7])*.5f+4;
        b.x[TAIL]=b.x[CHEST]+38;b.y[TAIL]=b.y[CHEST]-12;
        for(int i=0;i<4;i++){
            int id=Quadruped.joints[i]+2;
            b.x[id]=state[9+2*i]+flung;b.y[id]=state[10+2*i];
        }
        awake=!loop||walk||ms<300||name.equals("hold");
        unit=1;bodyX=bodyY=0;
        if(!atEdge)startled=-1;
        if(peeking())frameEdge(now);
        stamp=now;
    }
    // Keep the source face at its standing size, even while the actual
    // window moves. Joint positions remain in the shared 156-unit hit space.
    void frameEdge(long now){
        float fraction=s.windowFraction();
        unit=1/fraction;
        float side=-s.getWidth()*.5f*156/s.getHeight()*fraction;
        float age=startled<0?2000:now-startled;
        if(age>=1550)startled=-1;
        awake|=peek<1||startled>=0;
        window.frame(age,fraction,side);
        for(int id:BEHIND_EDGE){
            b.x[id]=(b.x[id]+bodyX)*unit;b.y[id]=(b.y[id]+bodyY)*unit;
        }
    }
    // The low contour swells over tucked paws, the pouncing contour flattens
    // through the shoulders. There are no humanoid limb rotations or limb textures.
    void draw(Canvas c){
        float bottom=state[8],rear=state[6],back=state[7],front=state[5];
        float x=b.x[CHEST]/unit-(state[6]-43),y=b.y[CHEST]/unit-((front+back)*.5f+4);
        float lead=state[0]-18;
        int mark=c.save();c.scale(unit,unit);c.translate(x,y);
        Path p=q.path;
        if(peeking()&&window.facingIn){
            c.translate(window.edge-x,-y);
            window.behind(c);
            int layer=c.save();
            c.translate(b.x[HEAD]/unit-window.edge,b.y[HEAD]/unit);
            c.rotate(b.angle[HEAD]);
            b.piece(c,q.head);
            for(float[] eye:q.eyes)q.eye(c,eye);
            c.restoreToCount(layer);
            window.front(c);
            c.restoreToCount(mark);
            return;
        }
        claw(c,2,rear-25,back+12,true);
        claw(c,0,lead+5,front+4,true);
        p.rewind();p.moveTo(lead,front-4);
        p.cubicTo(lead+10,front-23,rear-33,back-21,rear-12,back-14);
        p.cubicTo(rear+5,back-9,rear+5,back+10,rear-6,back+16);
        p.cubicTo(rear-15,bottom,lead+25,bottom+3,lead+9,bottom-4);
        p.cubicTo(lead-3,bottom-9,lead-5,front+2,lead,front-4);p.close();
        q.fill(c,q.coat);q.stroke(c,q.line,2.45f);
        claw(c,3,rear-14,back+8,false);claw(c,1,lead+23,front+5,false);
        if(peek>.22f){
            int layer=c.save();c.translate(window.edge-x-window.slip,-y);
            window.behind(c);window.front(c);c.restoreToCount(layer);
        }
        int face=c.save();c.translate(b.x[HEAD]/unit-x,b.y[HEAD]/unit-y);c.rotate(b.angle[HEAD]);
        b.piece(c,q.head);
        for(float[] eye:q.eyes)q.eye(c,eye);
        if(last.equals("strike")&&b.knock.guard>.5f){
            for(int i=0;i<2;i++){
                float[] eye=q.eyes[i];float side=i==0?-1:1;
                p.rewind();p.moveTo(eye[0]+side*5,eye[1]-7);p.lineTo(eye[0]-side*4,eye[1]-4);
                q.stroke(c,q.line,1.7f);
            }
        }
        c.restoreToCount(face);
        if(!peeking()&&state[10]<125){
            pad(c,state[9],state[10]);
        }
        if(!peeking()&&s.still.cue.equals("welcome")&&s.welcomeSide>0&&state[12]<125)
            pad(c,state[11],state[12]);
        c.restoreToCount(mark);
    }
    void pad(Canvas c,float ax,float ay){
        q.dot(c,q.line,ax,ay,7.35f);q.dot(c,q.coat,ax,ay,5.7f);
        if(last.equals("hello")||last.equals("highfive")||peeking()){
            q.dot(c,0xffeda5c7,ax,ay+1,2.6f);
            for(int i=-1;i<=1;i++)q.dot(c,0xffed9abb,ax+i*2.5f,ay-2.5f+Math.abs(i)*.9f,1.02f);
        }
    }
    void claw(Canvas c,int i,float sx,float sy,boolean behind){
        float px=state[9+2*i]+flung,py=state[10+2*i],width=behind?10.8f:12.2f;
        if(i<2&&peeking()){
            int j=i==0?HL:HR;
            px=b.x[j]/unit-bodyX;py=b.y[j]/unit-bodyY;
            sx=mix(sx,px-14,ease(peek));sy=mix(sy,py,ease(peek));
        }
        float outward=i<2?-1:1;
        Path p=q.path;
        p.rewind();p.moveTo(sx,sy);
        p.cubicTo(sx+outward*2,sy+6,px-outward*4,py-1.7f,px,py);
        q.stroke(c,q.line,width+3.7f);q.stroke(c,behind?q.shade:q.coat,width);
        if(!behind)q.dot(c,q.coat,sx,sy,width*.5f+2.15f);
    }
}
