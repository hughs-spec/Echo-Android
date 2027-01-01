package io.github.hughsspec.echo;

import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.util.*;
import org.json.*;

// Joint positions are in a 156-unit stage. One FK tree, two analytic knee
// constraints, and a spring on the trailing attachment. No per-frame bitmaps.
final class Skeleton {
    static final int ROOT=0,CHEST=1,HEAD=2,TAIL=3,UL=4,LL=5,HL=6,UR=7,LR=8,HR=9,TL=10,SL=11,FL=12,TR=13,SR=14,FR=15;
    static final String[] JOINTS={"root","chest","head","tail","upperL","lowerL","palmL","upperR","lowerR","palmR","thighL","shinL","footL","thighR","shinR","footR"};
    static final String[] CHANNELS={"shift","sink","spine","neck","armL","bendL","armR","bendR","tail","shut","stepL","stepR","hip","yaw","nod","shoulderL","shoulderR","wristL","wristR","spreadL","spreadR","towardL","towardR","eyesX","eyesY","grip"};
    static final int N=CHANNELS.length;
    static final float RAD=(float)(Math.PI/180);
    static JSONObject read(Context c,String file)throws Exception{
        try(InputStream in=c.getAssets().open(file);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] block=new byte[4096];int n;
            while((n=in.read(block))!=-1)out.write(block,0,n);
            return new JSONObject(out.toString("UTF-8"));
        }
    }
    static int joint(String name){
        for(int i=0;i<JOINTS.length;i++)if(JOINTS[i].equals(name))return i;
        throw new IllegalArgumentException(name);
    }
    static float f(JSONArray a,int index)throws Exception{return (float)a.getDouble(index);}
    static float pin(float x,float lo,float hi){return Math.min(hi,Math.max(lo,x));}
    static float ease(float t){return DeskEffect.ease(t);}

    // Shape-preserving cubic Hermite splines. Zero velocity at a reversal
    // prevents wrists from overshooting an authored contact.
    static final class Clip {
        final float[] time;
        final float[][] value,tangent;
        Clip(JSONArray frames)throws Exception{
            int count=frames.length();time=new float[count];value=new float[count][N];tangent=new float[count][N];
            for(int j=0;j<count;j++){
                JSONArray row=frames.getJSONArray(j);
                time[j]=f(row,0);
                if(row.length()!=N+1||j>0&&time[j]<=time[j-1])throw new IOException("key order");
                for(int i=0;i<N;i++)value[j][i]=f(row,i+1);
            }
            if(time[0]!=0||time[count-1]!=1000)throw new IOException("key length");
            for(int j=1;j<count-1;j++)for(int i=0;i<N;i++){
                float a=(value[j][i]-value[j-1][i])/(time[j]-time[j-1]);
                float b=(value[j+1][i]-value[j][i])/(time[j+1]-time[j]);
                if(a*b>0)tangent[j][i]=2*a*b/(a+b);
            }
        }
        void sample(float phase,float[] out){
            float t=pin(phase,0,1)*1000;int j=0;
            while(j+2<time.length&&time[j+1]<t)j++;
            float span=time[j+1]-time[j],u=(t-time[j])/span,s=u*u*(3-2*u);
            for(int i=0;i<N;i++)out[i]=value[j][i]*(1-s)+value[j+1][i]*s+
                span*u*(1-u)*((1-u)*tangent[j][i]-u*tangent[j+1][i]);
        }
    }
    static final class Book {
        final Map<String,Clip> clips=new HashMap<>();
        final int[] parent=new int[16];
        final JSONObject scenes,cues,fallback;
        final JSONArray modes;
        Book(JSONObject data)throws Exception{
            if(data.getInt("version")!=1)throw new IOException("bone version");
            for(int i=0;i<N;i++)if(!CHANNELS[i].equals(data.getJSONArray("channels").getString(i)))throw new IOException("channel");
            JSONObject tree=data.getJSONObject("joints"),keys=data.getJSONObject("clips");
            for(int i=1;i<16;i++){
                parent[i]=joint(tree.getString(JOINTS[i]));
                if(parent[i]>=i)throw new IOException("hierarchy");
            }
            for(Iterator<String> it=keys.keys();it.hasNext();){
                String name=it.next();clips.put(name,new Clip(keys.getJSONArray(name)));
            }
            scenes=data.getJSONObject("sceneMap");cues=data.getJSONObject("cues");
            modes=data.getJSONArray("modes");fallback=data.getJSONObject("fallback");
        }
    }
    static Book library;
    static synchronized Book book(Context c)throws Exception{
        if(library==null)library=new Book(read(c,"bones.json"));
        return library;
    }
    static final class Part {
        final Rect src;
        final RectF dst;
        final float adjust;
        Part(JSONArray a)throws Exception{
            src=new Rect(a.getInt(0),a.getInt(1),a.getInt(2),a.getInt(3));
            float x=f(a,4),y=f(a,5),k=f(a,6);
            dst=new RectF(k*(src.left-x),k*(src.top-y),k*(src.right-x),k*(src.bottom-y));
            adjust=(float)a.optDouble(7,0);
        }
    }
    static final class Layer {
        final Part art,alternate;final int id;final boolean flip,back,hem;
        Layer(JSONArray a,Map<String,Part> parts)throws Exception{
            hem="hem".equals(a.getString(1));
            back="backHair".equals(a.getString(1));id=joint(a.getString(0));art=parts.get(a.getString(1));flip=a.optBoolean(2);
            if(art==null)throw new IOException("missing layer");
            alternate=parts.get(id==HEAD&&!back?"blink":id==LL||id==LR?"open":"");
        }
    }
    static final class Bind {
        final Book book;
        final String file;
        final Layer[] layers;
        final float[] dx=new float[16],dy=new float[16],rest=new float[16];
        final float sole,stance,gain,flex,armGain,hipSwing,spring,weight;
        final JSONObject use,profile;
        final Part wink,shush;
        final Fit fit;
        final BookStyle reading;
        Bind(Book b,JSONObject data)throws Exception{
            if(data.getInt("version")!=1)throw new IOException("binding version");
            book=b;file=data.getString("file");profile=data;
            use=data.optJSONObject("use");
            sole=(float)data.getDouble("sole");stance=(float)data.getDouble("stance");
            gain=(float)data.optDouble("gain",1);flex=(float)data.optDouble("flex",1);
            armGain=(float)data.optDouble("armGain",1);hipSwing=(float)data.optDouble("hipSwing",1);
            spring=(float)data.optDouble("spring",1);weight=(float)data.optDouble("weight",1);
            for(int i=0;i<16;i++){
                JSONArray a=data.getJSONObject("sockets").getJSONArray(JOINTS[i]);
                dx[i]=f(a,0);dy[i]=f(a,1);rest[i]=(float)a.optDouble(2,0);
            }
            Map<String,Part> parts=new HashMap<>();JSONObject pieces=data.getJSONObject("parts");
            for(Iterator<String> it=pieces.keys();it.hasNext();){
                String key=it.next();parts.put(key,new Part(pieces.getJSONArray(key)));
            }
            wink=parts.get("wink");shush=parts.get("shush");
            fit=new Fit(data,parts);reading=new BookStyle(data);
            JSONArray order=data.getJSONArray("layers");layers=new Layer[order.length()];
            for(int i=0;i<layers.length;i++)layers[i]=new Layer(order.getJSONArray(i),parts);
        }
        String use(String name){return use==null?name:use.optString(name,name);}
    }
    final Sprite s;
    Bind bind;
    Bitmap art;
    KneeSurface kneeSurface;
    final Knock knock=new Knock(this);
    final Pastime pastime=new Pastime();
    final QuietAttention attention=new QuietAttention(this);
    final TalkMotion voice=new TalkMotion(this);
    Quadruped quad;
    InkCels ink;
    RigExtras costume;
    final float[] x=new float[16],y=new float[16],angle=new float[16];
    final float[] p=new float[N],previous=new float[N];
    float cuddle,previousCuddle;
    long last=-1,changed,modeSince,epoch,palmRelease;
    int lastMode=-1;
    boolean visible,mirrored,closed,restarting,repeatedScene;
    String carriedProp="",departingProp="";
    float carriedTime,departingTime;
    long departAt;
    // Two performances can share a curve. Keep the last displayed pose as
    // the start of the new transition even when the curve name does not change.
    void restart(){restarting=true;}
    String lastKey="";
    float lag,velocity,tilt,previousSpine;
    Skeleton(Sprite owner){s=owner;}
    void reset(Roles.Role r){
        voice.reset();
        knock.clear();ink=null;quad=null;costume=null;bind=null;art=null;kneeSurface=null;visible=false;last=-1;lastMode=-1;lastKey="";
        restarting=repeatedScene=false;carriedProp=departingProp="";
        lag=velocity=tilt=previousSpine=0;neutral();
        Arrays.fill(p,0);Arrays.fill(previous,0);
        String path=r.sheet.optString("binding","");
        if(path.isEmpty())return;
        try{
            Context c=s.getContext();
            Bind next=new Bind(book(c),read(c,path));
            if(!Cels.available(next.file))throw new IOException("missing atlas");
            bind=next;
            if(next.profile.has("quadruped")){
                quad=new Quadruped(this,next.profile.getJSONObject("quadruped"));
                if(next.profile.has("flipbook"))ink=new InkCels(quad,read(c,next.profile.getString("flipbook")));
            }
            else if(!r.sheet.has("base")&&r.skin.boneOffers)costume=new RigExtras(this,r);
        }catch(Exception bad){
            if(!r.sheet.has("base"))throw new IllegalArgumentException("No valid costume",bad);
        }
    }
    boolean ready(){return bind!=null;}
    void place(int i,float dx,float dy,float rotation){
        int parent=bind.book.parent[i];
        double a=angle[parent]*RAD;float co=(float)Math.cos(a),si=(float)Math.sin(a);
        x[i]=x[parent]+co*dx-si*dy;y[i]=y[parent]+si*dx+co*dy;
        angle[i]=angle[parent]+bind.rest[i]+rotation;
    }
    void joint(int i,float rotation){place(i,bind.dx[i],bind.dy[i],rotation);}
    // Attachment geometry belongs to the costume. Existing one-piece sleeves
    // and boots can still be played without cut lines for the wrist and ankle.
    static final class Fit {
        final Part cuff,grip,spread,calf,shoe,leg;
        final JSONObject kneeSpec;
        final float wrist,palm,ankle,energy,turn,shoulder,reach,swing,headLift,forearmClearance,standingBias,gesture;
        final float elbowCover,holdHeight,forearmDepth;
        final Eye[] eyes;
        Fit(JSONObject profile,Map<String,Part> parts)throws Exception{
            JSONObject a=profile.optJSONObject("articulation");
            if(a==null)a=new JSONObject();
            cuff=parts.get("cuff");grip=parts.get("grip");spread=parts.get("spread");
            calf=parts.get("calf");shoe=parts.get("shoe");
            leg=parts.get("leg");kneeSpec=a.optJSONObject("kneeSurface");
            wrist=(float)a.optDouble("wrist",0);palm=(float)a.optDouble("palm",0);
            ankle=(float)a.optDouble("ankle",0);
            energy=(float)a.optDouble("energy",1);turn=(float)a.optDouble("turn",1);
            shoulder=(float)a.optDouble("shoulder",1);reach=(float)a.optDouble("reach",1);
            swing=(float)a.optDouble("legSwing",1);headLift=(float)a.optDouble("headLift",.35);
            elbowCover=(float)a.optDouble("elbowCover",1.4);
            holdHeight=(float)a.optDouble("holdHeight",.44);
            forearmDepth=(float)a.optDouble("forearmDepth",.67);
            forearmClearance=(float)a.optDouble("forearmClearance",0);
            standingBias=(float)a.optDouble("standingBias",0);
            gesture=(float)a.optDouble("gesture",1);
            JSONArray positions=a.optJSONArray("pupil");
            eyes=new Eye[positions==null?0:positions.length()];
            for(int i=0;i<eyes.length;i++)eyes[i]=new Eye(positions.getJSONArray(i),parts.get("head"));
        }
        boolean wrists(){return wrist>0&&cuff!=null&&grip!=null&&spread!=null;}
        boolean ankles(){return ankle>0&&calf!=null&&shoe!=null;}
    }
    // Local aperture in the open-eye sprite. Only the iris moves inside it.
    static final class Eye{
        final Path lid=new Path();
        final Rect src;
        final RectF dst;
        final float rx,ry;
        Eye(JSONArray pos,Part head)throws Exception{
            float scale=head.dst.width()/head.src.width();
            int cx=pos.getInt(0),cy=pos.getInt(1),w=pos.getInt(2),h=pos.getInt(3);
            float x=head.dst.left+scale*(cx-head.src.left),y=head.dst.top+scale*(cy-head.src.top);
            rx=w*scale;ry=h*scale;
            src=new Rect(cx-w,cy-h,cx+w,cy+h);
            dst=new RectF(x-rx,y-ry,x+rx,y+ry);
            lid.addOval(dst,Path.Direction.CW);
        }
    }
    final Paint white=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Matrix perspective=new Matrix();
    final float[] projection=new float[9];
    final float[] extent=new float[16],endAngle=new float[16],endX=new float[16],endY=new float[16],size=new float[16];
    float swayLag,pendulum,pat,patSpeed,bodyTurn,nod,suspended;
    static float sin(float angle){return (float)Math.sin(angle*RAD);}
    static float cos(float angle){return (float)Math.cos(angle*RAD);}
    static float mix(float a,float b,float t){return a+(b-a)*t;}
    void neutral(){
        Arrays.fill(extent,1);Arrays.fill(size,1);
        swayLag=pendulum=pat=patSpeed=bodyTurn=nod=suspended=0;
        white.setColor(0xfffff8f3);
    }
    // Hold the plant in world space. A bent knee moves mostly towards the
    // camera. Project its depth onto the side plane only in small proportion.
    // When carried, switch to gravity-biased targets with staggered leg swing.
    void leg(int hip,int side,float lift,float sway,float pulse){
        joint(hip,0);
        int knee=hip+1,foot=hip+2;
        float upper=bind.dy[knee],lower=bind.dy[foot],length=upper+lower;
        float loose=suspended*bind.fit.swing;
        float sideKick=side<0?.36f:-.21f;
        float hangX=x[hip]+length*(sway*.0108f-side*.024f+sideKick*.035f*pulse);
        float hangY=y[hip]+length*(.993f-(side<0?.023f:.057f)-.011f*pulse*side);
        float goalX=mix(side*bind.stance,hangX,suspended);
        float goalY=mix(bind.sole-lift,hangY,suspended);
        float toe=(-side*4+1.1f*sway+3*pulse)*loose;
        float shoe=bind.fit.ankles()?lower-bind.fit.ankle:0;
        float a=upper,b=lower-shoe;
        float dx=goalX+sin(toe)*shoe-x[hip],dy=goalY-cos(toe)*shoe-y[hip];
        float d=(float)Math.hypot(dx,dy);
        // A tiny amount of extension keeps the heels planted during hip roll.
        float reach=pin(d,Math.abs(a-b)+.001f,a+b);
        float axis=(a*a+reach*reach-b*b)/(2*reach);
        float radius=(float)Math.sqrt(Math.max(0,a*a-axis*axis));
        float plane=side*(.155f-.18f*suspended);
        float kx=x[hip]+(dx*axis+dy*radius*plane)/reach;
        float ky=y[hip]+(dy*axis-dx*radius*plane)/reach;
        x[knee]=kx;y[knee]=ky;
        angle[hip]=(float)Math.atan2(x[hip]-kx,ky-y[hip])/RAD;
        extent[hip]=(float)Math.hypot(kx-x[hip],ky-y[hip])/a;
        endX[knee]=goalX+sin(toe)*shoe;endY[knee]=goalY-cos(toe)*shoe;
        float ux=endX[knee]-kx,uy=endY[knee]-ky;
        angle[knee]=(float)Math.atan2(-ux,uy)/RAD;
        extent[knee]=(float)Math.hypot(ux,uy)/b;
        endAngle[knee]=toe;
        x[foot]=goalX;y[foot]=goalY;angle[foot]=toe;
    }
    void arm(int upper,int side,float breath){
        int i=side<0?0:1,elbow=upper+1,hand=upper+2;
        Fit f=bind.fit;
        float reach=pin(p[21+i]*f.reach,0,1);
        float shrug=p[15+i]*f.shoulder;
        float shoulder=bind.dx[upper]*cos(bodyTurn)-side*reach*.4f;
        float lift=shrug*.54f;
        float out=p[4+2*i]*bind.armGain+breath+reach*4;
        float curl=p[5+2*i]*bind.armGain-.64f*breath-reach*reach*(4+f.forearmClearance);
        // Pull the leading shoulder forward, then extend the palm in depth.
        // The hand remains full size as the upper and lower links foreshorten.
        place(upper,shoulder,bind.dy[upper]-lift,-side*out);
        extent[upper]=cos(56*reach);extent[elbow]=cos(21*reach);
        place(elbow,bind.dx[elbow],bind.dy[elbow]*extent[upper],-side*curl);
        float roll=p[17+i]*f.energy;
        if(!f.wrists()){place(hand,0,bind.dy[hand]*extent[elbow],0);return;}
        float length=f.wrist*extent[elbow];
        if(cuddle>0){
            // As the hand turns through depth, shorten the projected sleeve
            // before it gets to the midline. Keep the full palm visible.
            float inward=side*sin(angle[elbow]);
            float forward=Math.max(0,cos(angle[elbow]));
            length*=1-.63f*cuddle*forward*forward*ease(reach/.43f);
            if(inward>.05f){
                float room=side*(x[elbow]-x[CHEST])-3.2f
                        -side*sin(angle[elbow]-side*roll)*f.palm*(1+.32f*reach*reach);
                length=mix(length,pin(room/inward,1.4f,length),cuddle);
            }
            extent[elbow]=length/f.wrist;
        }
        endX[elbow]=x[elbow]-sin(angle[elbow])*length;
        endY[elbow]=y[elbow]+cos(angle[elbow])*length;
        float a=endAngle[elbow]=angle[elbow]-side*roll;
        size[elbow]=1+.32f*reach*reach;
        x[hand]=endX[elbow]-sin(a)*f.palm*size[elbow];
        y[hand]=endY[elbow]+cos(a)*f.palm*size[elbow];angle[hand]=a;
        if(p[25]>0)grasp(upper,side,ease(p[25]));
    }
    // Reach the two lower corners of a book. Both hands share the same target
    // frame, while the projected elbow and wrist offsets follow limb lengths.
    void grasp(int upper,int side,float weight){
        Fit f=bind.fit;
        int elbow=upper+1,hand=upper+2;
        float span=bind.dy[elbow]+f.wrist+f.palm;
        float k=s.role.skin.scale;
        float gx=x[CHEST]+side*(k*10.9f-pin(f.palm-f.wrist*.6f,0,1.35f));
        float gy=y[CHEST]+bind.dy[upper]+f.holdHeight*span+side*sin(angle[CHEST])*10*k;
        float a=side*102;
        aimWrist(upper,side,weight,gx+sin(a)*f.palm*size[elbow],gy-cos(a)*f.palm*size[elbow],a);
    }
    void aimWrist(int upper,int side,float weight,float wx,float wy,float a){
        aimWrist(upper,side,weight,wx,wy,a,bind.fit.forearmDepth);
    }
    void aimWrist(int upper,int side,float weight,float wx,float wy,float a,float depth){
        Fit f=bind.fit;
        int elbow=upper+1,hand=upper+2;
        float finger=f.palm*size[elbow];
        float vx=wx-x[upper],vy=wy-y[upper],dist=Math.max(.01f,(float)Math.hypot(vx,vy));
        float link=bind.dy[elbow],shortLink=pin(f.wrist*depth,Math.abs(dist-link)+.1f,f.wrist);
        float run=(link*link+dist*dist-shortLink*shortLink)/(2*dist);
        float perp=(float)Math.sqrt(Math.max(0,link*link-run*run));
        float ex=x[upper]+(vx*run+side*vy*perp)/dist;
        float ey=y[upper]+(vy*run-side*vx*perp)/dist;
        x[elbow]=mix(x[elbow],ex,weight);y[elbow]=mix(y[elbow],ey,weight);
        endX[elbow]=mix(endX[elbow],wx,weight);endY[elbow]=mix(endY[elbow],wy,weight);
        float dx=x[elbow]-x[upper],dy=y[elbow]-y[upper];
        angle[upper]=(float)Math.atan2(-dx,dy)/RAD;
        extent[upper]=(float)Math.hypot(dx,dy)/bind.dy[elbow];
        dx=endX[elbow]-x[elbow];dy=endY[elbow]-y[elbow];
        angle[elbow]=(float)Math.atan2(-dx,dy)/RAD;
        extent[elbow]=(float)Math.hypot(dx,dy)/f.wrist;
        endAngle[elbow]=angle[hand]=mix(angle[hand],a,weight);
        x[hand]=endX[elbow]-sin(angle[hand])*finger;
        y[hand]=endY[elbow]+cos(angle[hand])*finger;
    }
    // Notice the returning person, meet their eyes, then nod. The open-hand
    // clip still drives shoulder, elbow and wrist. Feet never leave the floor.
    void greet(float t,boolean quiet){
        float energy=pin((bind.fit.energy-.71f)/.34f,0,1);
        float express=ease((t-.035f)/.20f)*(1-ease((t-.71f)/.24f));
        float yes=ease((t-(quiet?.195f:.27f))/.17f)*(1-ease((t-(quiet?.405f:.455f))/.177f));
        float look=ease(t/.104f)*(1-ease((t-.139f)/.148f));
        p[23]=-.56f*look;
        p[24]=-.21f*express+.54f*yes;
        p[14]=yes*mix(10.8f,7.6f,energy)-express*.78f;
        p[3]*=mix(.37f,.89f,energy)*(quiet?.67f:1);
        p[2]*=quiet?.45f:.78f;p[0]*=quiet?.38f:.83f;
        p[1]=p[1]*.45f+yes*mix(.48f,.94f,energy);
        p[13]*=(quiet?.31f:.55f)*(1-.49f*express);
        p[9]=0; // One short acknowledging blink, away from the returning gaze.
        if(quiet||bind.wink==null)p[9]=ease((t-.356f)/.039f)*(1-ease((t-.409f)/.042f));
        float lift=quiet?mix(.63f,.77f,energy):mix(.89f,1,energy);
        p[4]*=lift;p[5]*=lift;p[15]*=lift;
        p[17]*=quiet?.32f:mix(.53f,.95f,energy);
        p[7]*=quiet?.56f:.91f;
        // Keep a raised palm even in a little wave. Lowering every angle
        // equally would leave the forearm and fingers pointing sideways.
        float turn=express*ease(p[19]);
        if(quiet){
            p[4]-=turn*3;
            p[5]+=turn*mix(8,3,energy);
            p[17]+=turn*mix(36,9,energy);
            // The eyes find the user first. The chest follows, then the
            // offering shoulder settles as the hand opens. Keep feet planted.
            float notice=ease((t-.045f)/.16f)*(1-ease((t-.29f)/.31f));
            float offer=ease((t-.12f)/.20f)*(1-ease((t-.54f)/.29f));
            float settle=ease((t-.28f)/.15f)*(1-ease((t-.61f)/.19f));
            p[13]-=notice*mix(8,11,energy);
            p[3]-=notice*mix(1.6f,2.8f,energy);
            p[2]-=offer*mix(1.7f,3.0f,energy);
            p[15]+=offer*1.25f-settle*.54f;
            p[16]-=offer*.45f;
            p[17]+=settle*mix(6,9,energy);
        }else p[17]+=turn*mix(10,0,energy);
        if(bind.profile.optBoolean("fixedEmbroidery"))p[19]=0;
    }
    // The stance is fitted in joint space. The near hand finds the viewer
    // first, then both wrists curl to either side of an imaginary shoulder.
    // Compute the closing angle from each costume's span instead of making
    // the same elbow turn on a long forearm and a short plush paw.
    void comfort(float t){
        Fit f=bind.fit;
        float lively=pin((f.energy-.70f)/.37f,0,1);
        boolean sewn=bind.profile.optBoolean("fixedEmbroidery");
        float notice=ease(t/.115f)*(1-ease((t-.145f)/.16f));
        float attend=ease((t-.046f)/.153f)*(1-ease((t-.30f)/.33f));
        float embrace=ease((t-.31f)/.213f)*(1-ease((t-.67f)/.202f));
        float nod=ease((t-.397f)/.167f)*(1-ease((t-.62f)/.17f));
        float rest=ease((t-.162f)/.202f)*(1-ease((t-.713f)/.252f));
        p[0]=-.82f*attend+.6f*embrace;
        p[1]=-.2f*attend+1.5f*nod;
        p[2]=-2.4f*attend+2.9f*embrace;
        p[3]=-(sewn?5.6f:3.8f)*attend+mix(4.5f,6.5f,lively)*nod;
        p[13]=-8.3f*attend+3.5f*nod;
        p[14]=-1.9f*attend+mix(9.8f,6.5f,lively)*nod;
        p[23]=sewn?0:-.56f*notice+.22f*embrace;
        p[24]=sewn?0:-.25f*notice+.49f*nod;
        p[9]=sewn?0:ease((t-.476f)/.049f)*(1-ease((t-.599f)/.053f));
        p[8]=lively*(-5.2f*attend+8.6f*nod-2.2f*rest);
        p[12]=.51f*attend-.4f*embrace;
        for(int i=0;i<2;i++){
            int u=i==0?UL:UR;
            float delay=i==0?0:.044f;
            float span=bind.dy[u+1]+bind.dy[u+2];
            float tall=ease((span-24)/6);
            float reach=ease((t-.046f-delay)/.22f)*(1-ease((t-.68f-delay)/.267f));
            float curl=ease((t-.283f-delay+.048f*tall)/(.222f+.06f*tall))*
                    (1-ease((t-.702f-delay+.054f*tall)/(.23f+.054f*tall)));
            float lift=ease((t-.068f-delay)/.158f)*(1-ease((t-.605f-delay)/.23f));
            p[15+i]=1.2f*reach+.66f*attend-.68f*nod;
            p[19+i]=sewn?0:ease((t-.096f-delay)/.136f)*(1-ease((t-.438f-delay)/.136f));
            p[21+i]=reach*mix(.55f,.72f,lively);
            float depth=pin(p[21+i]*f.reach,0,1);
            float base=Math.abs(bind.rest[u]),turn=Math.abs(bind.rest[u+1]);
            float elbowOpen=mix(38,46,lively);
            cuddle=tall;
            // On long arms the elbows hang close to the ribs. The leading
            // hand settles high first, the other cups it from below.
            float elbowClose=mix(32,i==0?10:15,tall);
            float angle=mix(elbowOpen,elbowClose,curl);
            float wrist=lift*(1-curl)*mix(31,22,lively)-5*curl;
            float arc=bind.dy[u+1]*cos(56*depth)*sin(elbowClose);
            float width=Math.abs(bind.dx[u]);
            float palm=f.palm*(1+.32f*depth*depth);
            float near=Math.max(3.3f,f.palm*1.04f)+width*.155f;
            float length=f.wrists()?palm+f.wrist*cos(21*depth):bind.dy[u+2]*cos(21*depth);
            float fold=(float)Math.asin(pin((width+arc-near)/Math.max(1,length),.06f,.985f))/RAD;
            fold=mix(fold,i==0?148:127,tall);
            p[4+2*i]=(reach*(angle-base-4*depth))/Math.max(.1f,bind.armGain);
            p[5+2*i]=(reach*(mix(10+lift*(45+4*lively),-fold,curl)-angle+turn)+depth*depth*(4+f.forearmClearance))/Math.max(.1f,bind.armGain);
            p[17+i]=wrist;
        }
    }
    void solve(String key,float t,long now,boolean flip){
        boolean fresh=last<0||now<last||now-last>500;
        int elapsed=fresh?0:(int)(now-last);
        final int frameStep=fresh?-1:elapsed;
        if(fresh){
            neutral();epoch=now;lag=velocity=tilt=previousSpine=0;changed=now-500;
            previousCuddle=0;
            carriedProp=departingProp="";repeatedScene=false;
        }else if(restarting||!key.equals(lastKey)){
            // Let a raised hand finish its arc before the repeated stroke.
            repeatedScene=restarting&&key.equals(lastKey)&&!s.performance.isEmpty();
            System.arraycopy(p,0,previous,0,N);changed=now;
            previousCuddle=cuddle;
            if(!carriedProp.isEmpty()&&mirrored==flip){
                departingProp=carriedProp;departingTime=carriedTime;departAt=now;
            }else if(mirrored!=flip)departingProp="";
        }
        restarting=false;
        lastKey=key;last=now;mirrored=flip;
        Clip clip=bind.book.clips.get(bind.use(key));
        if(clip==null)clip=bind.book.clips.get("idle");
        // Enter and release at a human pace even when the nap itself is long.
        if("doze".equals(key)){
            float ms=Math.max(0,now-s.still.began),left=Math.max(0,s.still.length-ms);
            t=ms<1750?.24f*ms/1750f:left<1600?1-.24f*left/1600f:
                .24f+.52f*(ms-1750)/Math.max(1,s.still.length-3350);
            clip.sample(t,p);
            float relax=ease(ms/1800)*ease(left/1600);
            float drift=relax*(float)Math.sin(ms*.00134);
            if("sleep".equals(s.still.cue)){
                p[3]+=relax*3.1f;p[14]+=relax*2.1f;
                p[4]+=relax*2;p[5]-=relax*6;p[7]-=relax*3;
            }
            p[14]+=drift*1.35f;p[3]+=drift*.64f;
            p[15]-=drift*.23f;p[16]-=drift*.23f;
            if(bind.profile.optBoolean("fixedEmbroidery"))p[9]=0;
        }else clip.sample(t,p);
        cuddle=0;
        if("comfort".equals(key))comfort(t);
        if("reach".equals(key)&&!s.acting.desktop&&Pastime.accepts(s.performance))pastime.pose(this,t);
        voice.sample(key,now);
        attention.pose(key,p,now,fresh);
        voice.upright(p);
        if("notes".equals(s.performance))HandTempo.pose(this,t);
        if("hello".equals(key)&&("welcome".equals(s.still.cue)||"hello".equals(s.performance)))
            greet(t,"welcome".equals(s.still.cue));
        if(("read".equals(key)&&"book".equals(s.performance))||
           ("offer".equals(key)&&"tea".equals(s.performance))){
            bind.reading.attend(p,t,"read".equals(key),bind.profile.optBoolean("fixedEmbroidery"));
        }
        if(costume!=null)costume.meal.prepare(key,now);
        knock.live="strike".equals(key);
        if(knock.live){
            knock.begin(t);knock.anticipate(p);
        }
        Handling h=s.handling;
        float carry=0,raised=h.height(now);
        if(h.active()){
            if(h.phase==Handling.CARRIED)carry=ease(t);
            else if(h.phase==Handling.LAND)carry=1-ease(t*2.5f);
            if(carry>0){
                p[4]+=carry*Math.max(0,h.lag)*.19f;p[6]+=carry*Math.max(0,-h.lag)*.19f;
            }
        }
        if(costume!=null&&s.facing>0&&(key.equals("rail")||key.equals("lean"))||
           flip&&(key.equals("glance")||key.equals("wonder"))||
           s.welcomeSide>0&&"hello".equals(key)&&"welcome".equals(s.still.cue)){
            // Reverse the posing direction only. Keep the costume's asymmetry.
            mirrored=false;p[0]*=-1;p[2]*=-1;p[3]*=-1;
            float a=p[4],b=p[5];p[4]=p[6];p[5]=p[7];p[6]=a;p[7]=b;
            p[12]*=-1;p[13]*=-1;p[23]*=-1;
            for(int i=15;i<=21;i+=2){float z=p[i];p[i]=p[i+1];p[i+1]=z;}
        }
        float mix=ease((now-changed)/(key.equals("land")?86f:key.equals("hold")?110f:key.equals("blink")?60f:repeatedScene?360f:175f));
        cuddle=mix(previousCuddle,cuddle,mix);
        // A look leads the shoulders, the hand settles last. Direct manipulation,
        // footfalls, grip, impacts and eyelids retain the authored timing.
        if(costume!=null&&costume.follow>0&&!repeatedScene&&!h.active()&&
            !s.striding&&!knock.live&&!key.equals("blink")&&!key.equals("feed")&&
            !key.equals("land")&&!key.equals("hold")&&!key.equals("palm")){
            float q=(now-changed)/costume.follow;
            if(q<1.17f)for(int i=0;i<N;i++){
                float w=i==9||i>=25?mix:i==23||i==24?ease(q*2.1f):
                        i==13||i==14||i==3?ease(q*1.34f):
                        i==17||i==18||i==5||i==7?ease(q-.15f):
                        i==4||i==6||i==8?ease(q-.065f):ease(q*1.09f);
                p[i]=mix(previous[i],p[i],w);
            }
        }else if(mix<1)for(int i=0;i<N;i++)p[i]=previous[i]+(p[i]-previous[i])*mix;
        float sec=((now-epoch)%3600000)*.001f;
        float breath=(float)Math.sin(sec*1.74f-.5f)*.84f+(float)Math.sin(sec*3.48f-.8f)*.16f;
        float sway=(float)Math.sin(sec*.97f)*bind.fit.gesture;
        float follow=h.phase==Handling.STROKE?h.patSide:0;
        float target=carry*h.lag*.76f;
        int ms=elapsed;
        while(ms>0){
            int sub=Math.min(8,ms);ms-=sub;float dt=sub*.001f;
            patSpeed+=((follow-pat)*191-22*patSpeed)*dt;pat+=patSpeed*dt;
            pendulum+=((target-swayLag)*137/bind.weight-14*pendulum)*dt;
            swayLag=pin(swayLag+pendulum*dt,-12,12);
            tilt+=(swayLag-tilt)*dt*16;
        }
        // Suspend the body from the point of contact. Hips lead the lower legs
        // and the head stays under the finger even when direction changes.
        suspended=carry;
        float trail=carry*tilt*bind.fit.swing;
        if(costume!=null)costume.weight(key,frameStep);
        float spine=bind.gain*(p[2]+.55f*sway+pat*1.06f)-trail*.74f;
        if(costume!=null)spine+=costume.lean*.86f;
        float aim=bind.spring*(p[8]+3.1f*breath+1.7f*sway+trail*2.3f);
        if(elapsed>0)velocity+=pin((spine-previousSpine)*-9,-30,30);
        previousSpine=spine;
        while(elapsed>0){
            int step=Math.min(10,elapsed);elapsed-=step;float dt=step*.001f;
            velocity+=((aim-lag)*121/bind.weight-15*velocity)*dt;
            lag=pin(lag+velocity*dt,-24,24);
        }
        closed=!bind.profile.optBoolean("fixedEmbroidery")&&
            (p[9]>.52f||(!key.equals("blink")&&attention.blink(key,p,now)));
        bodyTurn=p[13]*bind.fit.turn;nod=p[14];
        float relaxed=(1-carry)*bind.fit.standingBias;
        float hip=p[12]*bind.fit.energy-trail*.57f+relaxed*1.55f;
        x[ROOT]=bind.dx[ROOT]+p[0]*bind.hipSwing+trail*.58f+relaxed*(1+.27f*sway);
        if(costume!=null)x[ROOT]+=costume.lean;
        y[ROOT]=bind.dy[ROOT]+p[1]*bind.flex+raised;
        angle[ROOT]=hip;
        float bounce=.34f*breath*bind.gain;
        place(CHEST,bind.dx[CHEST],bind.dy[CHEST]-bounce,spine-hip-relaxed*1.37f);
        float neck=(p[3]+4.3f*pat-sway*.55f)*bind.gain-spine*.45f;
        float down=nod*.122f+Math.abs(pat)*bind.fit.headLift;
        place(HEAD,bind.dx[HEAD]+sin(bodyTurn)*1.36f,bind.dy[HEAD]-bounce*.52f+down,neck);
        joint(TAIL,lag-spine*.45f);
        if(quad!=null){
            quad.pose(key,t,now,frameStep,breath,sway,carry,trail);
            return;
        }
        arm(UL,-1,breath);arm(UR,1,breath);
        s.props.pose(this,t);
        if("notes".equals(s.performance))HandTempo.hands(this,t);
        if("book".equals(s.performance)&&"read".equals(key)&&bind.fit.wrists())bind.reading.pose(this,t);
        float kick=(float)Math.sin(3.6*sec);
        leg(TL,-1,p[10]*bind.flex,trail,kick);
        leg(TR,1,p[11]*bind.flex,trail,kick);
        if(costume!=null){costume.pose(key,t,frameStep);costume.meal.hands();}
        if(knock.live)knock.reach();
    }

    // A pinhole projection of a rigid local attachment around its own pivot.
    void turn(Canvas c,float yaw,float pitch){
        float[] m=projection;
        m[0]=cos(yaw);m[1]=sin(yaw)*sin(pitch);m[2]=0;
        m[3]=0;m[4]=cos(pitch);m[5]=0;
        m[6]=-sin(yaw)/152f;m[7]=-sin(pitch)*cos(yaw)/152f;m[8]=1;
        perspective.setValues(m);c.concat(perspective);
    }
    void piece(Canvas c,Part part){
        if(part.adjust==0){c.drawBitmap(art,part.src,part.dst,s.paint);return;}
        int mark=c.save();c.rotate(part.adjust);
        c.drawBitmap(art,part.src,part.dst,s.paint);c.restoreToCount(mark);
    }
    void gaze(Canvas c){
        if(bind.profile.optBoolean("fixedEmbroidery")||closed||Math.abs(p[23])+Math.abs(p[24])<.015f)return;
        for(Eye eye:bind.fit.eyes){
            int mark=c.save();c.clipPath(eye.lid);
            c.drawPath(eye.lid,white);
            c.translate(eye.rx*p[23]*.22f,eye.ry*p[24]*.24f);
            c.drawBitmap(art,eye.src,eye.dst,s.paint);c.restoreToCount(mark);
        }
    }
    void tip(Canvas c,Layer item,boolean hand){
        int id=item.id,mark=c.save();
        c.translate(endX[id],endY[id]);c.rotate(endAngle[id]);
        float z=size[id];c.scale(item.flip?-z:z,z);
        Fit f=bind.fit;
        if(hand){
            float open=ease(p[id==LL?19:20]);
            // Turn through an edge-on wrist before the fingers extend.
            // Never superimpose an open hand and a closed hand.
            if(open<.38f){
                c.scale(1-.26f*ease(open/.38f),1);
                piece(c,f.grip);
            }else{
                float unfold=ease((open-.38f)/.62f);
                c.scale(.58f+.42f*unfold,.89f+.11f*unfold);
                piece(c,f.spread);
            }
        }else piece(c,f.shoe);
        c.restoreToCount(mark);
    }
    float unit(){return s.getHeight()/156f*(costume==null?1:costume.window.unit);}
    void paint(Canvas c){
        final int layer=c.save();float u=unit();
        c.translate(s.getWidth()*.5f,0);c.scale(mirrored?-u:u,u);
        if(ink!=null){ink.draw(c);c.restoreToCount(layer);return;}
        if(quad!=null){quad.draw(c);c.restoreToCount(layer);return;}
        Fit f=bind.fit;
        for(Layer item:bind.layers){
            int id=item.id;
            boolean wrist=(id==LL||id==LR)&&f.wrists();
            boolean ankle=(id==SL||id==SR)&&f.ankles();
            boolean alt=id==HEAD?closed:(id==LL&&p[19]>.5f||id==LR&&p[20]>.5f);
            Part part=wrist?f.cuff:ankle?f.calf:alt&&item.alternate!=null?item.alternate:item.art;
            if(costume!=null&&costume.window.exposure>0&&costume.window.cels.paint(c,this,item,part))continue;
            boolean winking=id==HEAD&&!item.back&&costume!=null&&costume.winking;
            if(winking)part=bind.wink;
            if(kneeSurface!=null && (ankle || id==TL || id==TR)){
                kneeSurface.draw(c,this,item,ankle);
                if(ankle)tip(c,item,false);
                continue;
            }
            int mark=c.save();c.translate(x[id],y[id]);c.rotate(angle[id]);
            if(id==CHEST)turn(c,bodyTurn,0);
            // The waistband overlaps the torso, so the pleated hem can trail
            // a turn without opening a visible gap at the waist.
            if(item.hem)c.rotate(pin(lag*.22f-angle[CHEST]*.27f,-3.2f,3.2f),0,part.dst.top+1.2f);
            if(item.back){
                if(costume!=null&&costume.window.exposure>0){
                    float tuck=costume.window.exposure;
                    c.translate(costume.window.side*tuck*7,-tuck*11);
                }
                c.rotate(pin(lag*.38f-angle[HEAD]*.25f,-8,8));
            }
            else if(id==HEAD)turn(c,bodyTurn*.45f+p[23]*6,nod);
            c.scale(item.flip?-1:1,extent[id]);
            // Match the cuff seam to the elbow while keeping the painted edge.
            if((id==UL||id==UR)&&f.wrists()&&part.dst.bottom>0){
                float span=bind.dy[id+1]+f.elbowCover;
                c.scale(1,pin(span/part.dst.bottom,.8f,1.12f));
            }
            if(costume!=null)costume.roundSleeves(c,id,part);
            boolean halt=id==HEAD&&!item.back&&costume!=null&&costume.extra!=null&&costume.stop>.52f;
            if(halt)c.drawBitmap(costume.extra,costume.halt.src,costume.halt.dst,s.paint);
            else piece(c,part);
            if(id==HEAD&&!item.back&&!winking&&!halt){
                gaze(c);
                if(costume!=null)costume.expression(c);
            }
            c.restoreToCount(mark);
            if(wrist&&costume!=null&&costume.hand(c,id))continue;
            if(wrist||ankle)tip(c,item,wrist);
        }
        c.restoreToCount(layer);
    }
    void accent(Canvas c,String id,float t,float remaining){
        int save=c.save();float u=s.getHeight()/156f;
        c.translate(s.getWidth()*.5f,0);c.scale(mirrored?-u:u,u);
        float k=s.role.skin.scale;
        Props fx=s.props;
        if(!s.acting.desktop&&Pastime.accepts(id)){
            pastime.paint(c,this,id,t,remaining);c.restoreToCount(save);return;
        }
        if(fx.held(c,this,id,t,remaining)){c.restoreToCount(save);return;}
        if(quad!=null&&quad.prop(c,id,t,remaining)){c.restoreToCount(save);return;}
        if(quad==null&&id.equals("book")&&bind.fit.wrists()){bind.reading.paint(c,this,t,remaining);c.restoreToCount(save);return;}
        if(costume!=null&&costume.prop(c,id,t,remaining)){c.restoreToCount(save);return;}
        switch(id){
        case "book":case "map":
            if(t>.145f&&t<.89f){
                float grip=k*.82f;
                fx.draw(c,id,(x[HL]+x[HR])*.5f,(y[HL]+y[HR])*.5f-(p[25]>0?3.8f:5)*grip,
                    grip*remaining*ease((t-.145f)/.115f)*(1-ease((t-.786f)/.104f)),t);
                if(p[25]>0&&bind.fit.wrists()){
                    for(Layer item:bind.layers)if(item.id==LL||item.id==LR)tip(c,item,true);
                }
            }break;
        case "clock":
            if(t>.115f&&t<.893f)fx.draw(c,id,x[HL],y[HL]-7*k,.78f*k*remaining*ease((t-.115f)/.115f)*
                (1-ease((t-.773f)/.12f)),t);
            break;
        case "ball":fx.disk(c,x[HL],y[HL]-k*(7+24*Props.arc(t)),k*7*Props.arc(t),Props.GOLD);break;
        case "game":case "draw":case "win":break;
        case "highfive":
            float a=(t-.339f)/.158f;
            if(a>0&&a<1){fx.pen(0xc0fff0a0,2*(1-a));c.drawCircle(x[HL],y[HL],(7+9*a)*k,fx.p);}
            break;
        case "dance":case "notes":
            fx.draw(c,id,0,Math.max(17,s.role.skin.head+6),k*.78f,t);break;
        case "stars":
            for(int i=0;i<3;i++)fx.star(c,(i-1)*17,14+6*Props.wave(t+i*.25f),k*6*Props.arc(t),Props.GOLD);
            break;
        case "firefly":
            for(int i=0;i<4;i++){
                float f=t+i*.25f;
                float r=k*(3+Props.wave(2*f))*Props.arc(t);
                float xx=x[HL]+(8+6*Props.wave(f))*Props.wave(f),yy=y[HL]-10+10*Props.wave(f+.25f);
                fx.dot(c,xx,yy,r*1.5f,0x66ffdf63);fx.dot(c,xx,yy,r*.7f,Props.GOLD);
            }break;
        case "curious":
            if(t>.24f&&t<.86f)fx.draw(c,id,x[HR],y[HR]-4,k*.6f,(t-.24f)/.62f);break;
        case "comfort":case "hello":case "look":case "touch":break;
        default:
            if(!s.acting.desktop)fx.draw(c,id,(x[HL]+x[HR])*.5f,(y[HL]+y[HR])*.5f-6,k*.78f,t);
        }
        c.restoreToCount(save);
    }
    boolean play(Canvas c,String key,float t,long now,boolean flip,boolean props){
        if(!ready())return false;
        if(art==null){
            art=Acting.page(s.getContext(),bind.file);
            if(art!=null){
                art.setHasMipMap(true);
                kneeSurface=KneeSurface.create(bind,art);
            }
        }
        if(art==null)return false;
        if(ink!=null)ink.expose(key,t,now,flip);else solve(key,t,now,flip);
        knock.ground();visible=true;
        if(costume!=null)costume.window.apply(this,now);
        if(costume!=null&&costume.meal.taking&&costume.meal.step>0)costume.meal.overlap(c);
        else{
            paint(c);
            if(costume!=null)costume.after(c,key,t);
        }
        // Keep a held object anchored to the palms while the arms release it.
        if(!departingProp.isEmpty()){
            if(now-departAt>=132||props&&t>=.115f)departingProp="";
            else accent(c,departingProp,departingTime,1-ease((now-departAt)/132f));
        }
        carriedProp="";
        if(props){
            String id=s.performance;
            accent(c,id,t,1);
            switch(id){
            case "mail":case "bubble":
                if(!s.acting.desktop&&t>.053f&&t<.94f){carriedProp=id;carriedTime=t;}
                break;
            case "book":case "map":case "photo":case "tea":case "clock":case "flower":
                if(t>.115f&&t<.893f){carriedProp=id;carriedTime=t;}
                break;
            }
        }
        if(s.isShown()&&s.large&&s.getWindowVisibility()==android.view.View.VISIBLE){
            if(voice.active())s.postInvalidateOnAnimation();
            else if(ink!=null)s.postInvalidateDelayed(ink.awake?22:72);
            else if(costume!=null&&costume.rail>.985f)s.postInvalidateDelayed(48);
            else if(quad!=null&&quad.settled(now))s.postInvalidateDelayed(80);
            else if("doze".equals(key)&&t>.16f&&t<.84f)s.postInvalidateDelayed(94);
            else if("idle".equals(key)&&now-changed>360)s.postInvalidateDelayed(72);
            else if(("listen".equals(key)||"palm".equals(key)||"hold".equals(key))&&t>=1&&
                (!s.handling.active()||now-s.handling.lastMove>440))s.postInvalidateDelayed(49);
            else s.postInvalidateOnAnimation();
        }
        return true;
    }
    boolean handle(Canvas c,long now){
        if(!ready())return false;
        Handling h=s.handling;
        switch(h.phase){
        case Handling.CARRIED:return play(c,"hold",(now-h.start)/(float)h.duration("pickupMs"),now,false,false);
        case Handling.LAND:return play(c,"land",(now-h.start)/(float)h.duration("landMs"),now,false,false);
        case Handling.STROKE:return play(c,"stroke",(now-h.start)/740f,now,false,false);
        case Handling.RELEASE:return play(c,"breathe",(now-h.start)/(float)h.duration("patMs"),now,false,false);
        }
        return false;
    }
    boolean canDoze(){
        return ready()&&quad==null&&s.still.sheet()==null&&bind.book.clips.containsKey(bind.use("doze"));
    }
    boolean quiet(Canvas c,long now){
        if(!ready())return false;
        Stillness q=s.still;
        if(!q.active())return play(c,"idle",0,now,false,false);
        String key=q.nap()&&canDoze()?"doze":bind.book.cues.optString(q.cue,"");
        if(key.isEmpty()&&q.sheet()!=null)return false;
        if(key.isEmpty())key="breathe";
        float t=(now-q.began)/(float)Math.max(1,q.length);
        return play(c,key,t,now,q.mirrored&&(key.equals("glance")||key.equals("wonder")),false);
    }
    boolean scene(Canvas c,float t,long now){
        if(!ready()||!s.large&&s.atlas!=null)return false;
        boolean needsCels=s.acting.track!=null;
        if("bonk".equals(s.performance)||"touch".equals(s.performance)&&s.acting.desktop&&knock.linked)
            return play(c,"strike",t,now,s.acting.mirror,false);
        if(s.acting.desktop&&needsCels)return false;
        if(!s.acting.desktop&&Pastime.accepts(s.performance))return play(c,"reach",t,now,s.acting.mirror,true);
        if(costume!=null&&"rice".equals(s.performance)&&s.role.allowed[Roles.EAT])return play(c,"feed",costume.meal.feed(t,now),now,false,false);
        String id=s.performance,key=bind.book.scenes.optString(id,"");
        if(key.isEmpty()){
            if(needsCels)return false;
            key=bind.book.fallback.optString(id,"idle");
        }
        return play(c,key,t,now,s.acting.mirror,true);
    }
    boolean basic(Canvas c,long now){
        if(!ready())return false;
        int m=s.mode;
        if(s.dizzy&&s.large)return play(c,"dizzy",(now-s.dizzyAt)/(float)s.role.dizzy.duration,now,false,false);
        // A palm reaction uses the same joints and feet as its neighbours.
        // Leave launcher-specific artwork and unbound skins on the cel path.
        if(m==14&&s.large&&!s.striding&&!s.faceIconRight&&s.wall==0&&
            bind.book.clips.containsKey(bind.use(bind.book.modes.optString(m,"palm")))){
            long elapsed=Math.max(0,now-modeSince);
            float t=Math.min(1,elapsed/620f);
            if(s.holding)palmRelease=now;
            else if(elapsed>1120){
                long release=Math.max(modeSince+1120,palmRelease);
                t=Math.max(0,1-(now-release)/565f);
            }
            return play(c,bind.book.modes.optString(m,"palm"),t,now,false,false);
        }
        if(s.atlas!=null&&(!s.large||s.striding||s.leaving||m==1||m==2||m==10||m==12||m>=13))return false;
        if(lastMode!=m){lastMode=m;modeSince=now;}
        float duration=m==1||m==2?670:s.poseMs>0?s.poseMs:2780;
        float t=(now-modeSince)/duration;
        if(costume!=null&&m==13){
            boolean plead=costume.pleads&&!Roles.fed(s.getContext());
            float railTime=(now-modeSince)/(plead?3650f:6900f);
            return play(c,plead?"rail":"lean",railTime-(float)Math.floor(railTime),now,false,false);
        }
        if(costume!=null&&m==17)return play(c,"feed",costume.meal.feed((now-modeSince)/4290f,now),now,false,false);
        if(m==1||m==2||s.poseMs<=0&&(m==7||m==8))t-=(float)Math.floor(t);
        return play(c,bind.book.modes.optString(m,"idle"),t,now,s.faceIconRight&&(m==3||m==14),false);
    }
    int hit(float px,float py){
        float u=unit();
        if(u<=0)return -2;
        if(ink==null&&atHand(px,py))return 3;
        float xx=(px-s.getWidth()*.5f)/u*(mirrored?-1:1),yy=py/u;
        if(ink!=null&&ink.peeking())return ink.peekHit(xx,yy);
        if(ink!=null&&atHand(px,py))return 3;
        if(quad!=null)return quad.hit(xx,yy);
        for(int j=bind.layers.length-1;j>=0;j--){
            Layer layer=bind.layers[j];if(layer.back)continue;int id=layer.id;
            double r=angle[id]*RAD;
            float a=xx-x[id],b=yy-y[id];
            float localX=(float)(a*Math.cos(r)+b*Math.sin(r))*(layer.flip?-1:1);
            float localY=(float)(b*Math.cos(r)-a*Math.sin(r));
            RectF rect=layer.art.dst;
            if(localX<rect.left-1||localX>rect.right+1||localY<rect.top-1||localY>rect.bottom+1)continue;
            if(id==HEAD)return 11;
            if(id==LL||id==LR||id==UL||id==UR)return 3;
            if(id>=TL)return s.pink?10:4;
            return 12;
        }
        return -2;
    }
    boolean atHand(float px,float py){
        float u=unit();if(!visible||u<=0)return false;
        float xx=(px-s.getWidth()*.5f)/u*(mirrored?-1:1),yy=py/u;
        float radius=s.pink?7.5f:9.6f;
        return Math.hypot(xx-x[HL],yy-y[HL])<radius||Math.hypot(xx-x[HR],yy-y[HR])<radius;
    }
}
