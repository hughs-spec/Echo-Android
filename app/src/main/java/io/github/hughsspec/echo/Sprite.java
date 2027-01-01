package io.github.hughsspec.echo;

import android.content.*;
import android.graphics.*;
import android.view.*;
import android.os.*;
import java.io.*;

class Sprite extends View {
    Bitmap atlas,extra;
    String hd="";
    boolean pink,large;
    String performance="";
    long startEffect;
    final Props props=new Props();
    final Acting acting=new Acting(this);
    final Stillness still=new Stillness(this);
    final Handling handling=new Handling(this);
    final Skeleton bones=new Skeleton(this);
    final ReadingBeat reading=new ReadingBeat(this);
    // Ratio of this edge viewport to the normal stage. This is not a drawing scale.
    float windowFraction(){
        if(!(getContext() instanceof FloatPet))return 1;
        FloatPet f=(FloatPet)getContext();
        if(f.sprite!=this||f.naturalHeight<=0||getHeight()<=0)return 1;
        return Math.min(1f,getHeight()/(float)f.edge.available(f.rail));
    }
    boolean natural(){return large&&role!=null&&(role.skin.quiet!=null||bones.ready());}
    boolean performing(long now){return !performance.isEmpty()&&now-startEffect<duration;}
    boolean settled(){return !dizzy&&!striding&&!leaving&&!holding&&mode!=17;}
    boolean cue(String which){
        if(!natural()||handling.touch())return false;
        if(handling.phase==Handling.RELEASE||handling.phase==Handling.LAND)handling.clear();
        if(!performance.isEmpty()&&!performing(SystemClock.elapsedRealtime()))stopScene();
        return still.start(which);
    }
    int duration,clipMillis,poseMs;
    // Use the existing wall cels backwards on departure. After the interaction
    // the regular wall tick takes over from the first cel, on the original side.
    long departUntil;
    long leaveRail(long now){
        if(bones.quad!=null||bones.costume!=null)return now;
        if(mode!=13||wall==0||leaving)return now;
        if(departUntil==0){
            removeCallbacks(tick);
            departUntil=now+65L*(1+Math.min(3,frame));
        }
        return Math.max(now,departUntil);
    }
    void returnToRail(){
        if(departUntil==0)return;
        departUntil=0;
        if(mode==13&&wall!=0&&!leaving){frame=0;schedule();}
    }
    int railCel(long now){return (int)Math.max(0,Math.min(3,(departUntil-now-1)/65));}
    void scene(String key){scene(key,0);}
    void scene(String key,int pick){
        String resolved=role.skin.resolve(key);
        int ms=role.skin.duration(resolved);
        startScene(resolved,SystemClock.elapsedRealtime(),ms,false,false,pick);
    }
    void startScene(String id,long now,int length,boolean icon,boolean right,int pick){
        stopScene();clipMillis=length;handling.clear();bones.visible=false;
        if(striding||dizzy||id.isEmpty()||id.equals("none"))return;
        bones.restart();
        still.clear();
        if(!icon&&natural()&&(id.equals("sleep")||id.equals("rest"))&&still.start(id)){
            performance=id;startEffect=still.began;duration=clipMillis=still.length;return;
        }
        performance=id;startEffect=now;duration=length;
        handling.clear();acting.start(id,icon,right,pick);
        duration=length+acting.holdMillis();
        int pose=role.skin.pose(id);
        if(acting.track==null&&!bones.ready())show(pose,pose==10?5200:length);
        else {
            // The keyframes replace all the old stand-in emotes, including on the launcher.
            // The ordinary pose underneath is only for settling after the performance.
            if(mode!=13&&mode!=0)play(0,0);
            if(!icon)startEffect=leaveRail(now);
            end=startEffect+duration;
        }
        invalidate();
    }
    void stopScene(){
        if(reading.phase!=0){
            // Do not fire a stale pre-reading blink or glance during release.
            reading.clear();end=0;schedule();
        }
        bones.knock.clear();performance="";acting.track=null;acting.offer=0;acting.desktop=false;
        if(!still.active())returnToRail();
        invalidate();
    }
    Roles.Role role;
    static final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<>(10);
    static final int[] STILL={2150,130,105,115,180,1650};
    static final int[] THINK={920,280,220,270,510,820};
    int pace(){
        if(still.active())return still.delay();
        if(mode==0&&natural())return still.delay();
        if(mode==13&&!leaving&&role.allowed[Roles.EAT]&&frame==2&&Roles.fed(getContext()))return 7400+still.dice.nextInt(9100);
        if(mode==14&&holding&&frame==4)return 1400;
        if(mode==13)return leaving?85:frame==3?3600+(int)(Math.random()*4600):frame==4?340:118;
        if((mode==12&&frame==3||mode==14&&frame==4)&&end-SystemClock.elapsedRealtime()>520)return (int)(end-SystemClock.elapsedRealtime()-460);
        if(mode==10&&frame==5)return (int)Math.max(100,end-SystemClock.elapsedRealtime()-870);
        if(pink&&(mode==0||mode==7||mode==8))return (mode==0?STILL:THINK)[frame];
        return TIMES[mode][frame];
    }
    float widthUnits(){return pink?(mode==1||mode==2?(large?112f:174f):mode==10?106f:94f):164f;}
    static Bitmap bitmap(Context c,String name){
        try(InputStream f=c.getAssets().open(name)){return BitmapFactory.decodeStream(f);}catch(IOException e){throw new IllegalStateException(e);}
    }
    void refreshSkin(){
        Roles.Role selected=Roles.current(getContext());
        boolean change=role!=selected;role=selected;
        pink=role.tall();
        if(change){
            props.bind(role);
            bones.reset(role);
            String baseFile=role.sheet.optString("base");
            atlas=Cels.available(baseFile)?bitmap(getContext(),baseFile):null;
            String more=role.sheet.optString("expressions","");
            extra=Cels.available(more)?bitmap(getContext(),more):null;
            hd=role.sheet.optString("hd","");
        }
        setContentDescription(role.name);
        if(change){handling.clear();still.clear();stopScene();dizzy=false;motion.clear();striding=false;end=0;mode=frame=base=wall=0;leaving=holding=false;queue=-1;schedule();}
    }
    int wall,facing=1,queue=-1,queuedLength;
    int welcomeSide=-1;
    boolean leaving,holding;
    boolean striding,dizzy,faceIconRight;
    long dizzyAt,strideStart;
    final DragMotion motion=new DragMotion();
    void dizzy(){
        if(role.dizzy==null)return;
        stopScene();play(0,0);dizzy=true;dizzyAt=SystemClock.elapsedRealtime();showDizzy(0);
    }
    void showDizzy(long elapsed){
        DragMotion.Clip clip=role.dizzy;
        if(clip==null||elapsed>=clip.duration){dizzy=false;settle();return;}
        int n=clip.at(elapsed);mode=clip.pose[n];frame=clip.cel[n];end=dizzyAt+clip.duration;
        invalidate();removeCallbacks(tick);
        if(canAnimate())postDelayed(tick,Math.max(1,clip.ends[n]-elapsed));
    }
    float reverseDistance,travel;
    long lastStep,lastMove;
    // Advance by distance, so a stationary finger never produces a running loop.
    void stride(float dx,float dy,int inward){stride(dx,dy,inward,true);}
    void stride(float dx,float dy,int inward,boolean manual){
        int sign=dx<0?-1:dx>0?1:0;
        long now=SystemClock.elapsedRealtime();
        still.clear();if(!performance.isEmpty())stopScene();
        if(manual)motion.add(dx,dy,now);
        if(!striding){
            if(mode==10&&!leaving){exitTo(0,0);return;}
            int direction=Math.abs(dx)>=2?sign:inward;
            int action=direction>0?1:2;
            if(!role.allowed[action])return;
            wall=0;holding=false;play(action,0);striding=true;
            strideStart=lastStep=now;travel=reverseDistance=0;
        }
        if(sign!=0){
            if((mode==1)==(sign>0))reverseDistance=0;
            else if((reverseDistance+=Math.abs(dx))>=6){
                mode=mode==1?2:1;reverseDistance=0;
            }
        }
        if(manual)handling.carry(dx,dy,now);
        lastMove=now;
        travel=Math.min(36,travel+(float)Math.hypot(dx,dy));
        stepStride(now);
    }
    void stepStride(long now){
        removeCallbacks(tick);
        if(now-lastMove>=125){frame=1;invalidate();return;}
        // Drain accumulated movement between sparse input events. Never skip a footfall.
        if(travel>=8&&now-lastStep>=42){
            frame=(frame+1)%8;lastStep=now;travel=Math.max(0,travel-12);
        }
        invalidate();
        long wait=125-(now-lastMove);
        if(travel>=8)wait=Math.min(wait,Math.max(1,42-(now-lastStep)));
        if(canAnimate())postDelayed(tick,wait);
    }
    void finishStride(boolean land){
        if(!striding)return;
        striding=false;removeCallbacks(tick);
        if(land&&handling.land(SystemClock.elapsedRealtime())){
            mode=frame=base=0;end=0;queue=-1;leaving=false;schedule();return;
        }
        handling.clear();
        if(land&&SystemClock.elapsedRealtime()-strideStart>=60){frame=1;end=SystemClock.elapsedRealtime()+74;invalidate();if(canAnimate())postDelayed(tick,80);}
        else play(0,0);
    }
    void wall(int edge){
        if(!role.allowed[13]||wall==edge)return;
        still.clear();
        wall=edge;
        if(mode==13&&edge!=facing){exitTo(0,0);return;}
        if(edge!=0&&mode==0)play(13,0);
        else if(edge!=0&&mode>=10&&mode!=13)exitTo(0,0);
    }
    int region(float x,float y){
        if(still.resting()&&still.sheet()!=null)return still.region(x,y);
        if(bones.visible){
            if(bones.quad!=null){
                int offer=bones.quad.offerHit(x,y);
                if(offer!=0)return offer;
            }
            if(bones.costume!=null){
                int offer=bones.costume.offerHit(x,y);
                if(offer!=0)return offer;
            }
            return bones.hit(x,y);
        }
        long now=SystemClock.elapsedRealtime();
        if(!bones.visible&&acting.track!=null&&now>=startEffect&&performing(now)&&getHeight()>0){
            float time=acting.phase(now-startEffect,clipMillis);
            int target=acting.offerHit(x,y,time);
            if(target!=0)return target;
            int key=acting.pose(time);
            float u=getHeight()/156f;
            if((key==25||key==26||key==27||key==28||key==8||key==47||key==48||key>=50&&key<=56||key>=59&&key<=64||key==14||key==15)
                &&Math.hypot((x-getWidth()*.5f)/u-acting.reachX(time),y/u-acting.reachY(time))<14)return 3;
        }
        if(!pink){
            if(getWidth()==0||getHeight()==0)return -2;
            float ax=x/getWidth(),ay=y/getHeight();
            if(mode==13&&facing<0)ax=1-ax;
            if(ay<.17f||ay>.96f||ax<(mode==13?.31f:.08f))return -2;
            if(mode==13&&ax>.81f&&ay>.48f)return 3;
            return ay<.58f?11:ay>.82f?4:ax>.77f||ax<.25f?3:12;
        }
        if(mode==13)return Cels.hit(this,x,y);
        if(mode==14&&frame>=2&&frame<=4&&x>getWidth()*.15f&&x<getWidth()*.42f&&y>getHeight()*.18f&&y<getHeight()*.40f)return 3;
        float scale=Math.min(getWidth()/widthUnits(),getHeight()/208f);
        if(scale==0)return -1;
        float a=(x-getWidth()/2f)/scale,b=104+(y-getHeight()/2f)/scale;
        if(a<-54||a>54||b<25||b>202)return -2;
        if(mode==10&&frame>=4&&frame<=6)return b<86?-2:b<135?11:12;
        if(b<68)return Math.abs(a)<27?11:-2;
        if(b<116)return Math.abs(a)<16?12:Math.abs(a)<38?3:-2;
        return Math.abs(a)<(b<145?39:20)?10:-2;
    }
    static final int[][] TIMES={{280,110,110,140,140,320},{120,120,120,120,120,120,120,220},{120,120,120,120,120,120,120,220},{140,140,140,280},{140,140,140,140,280},{140,140,140,140,140,140,140,240},{150,150,150,150,150,260},{120,120,120,120,120,220},{150,150,150,150,150,280},{145,145,145,145,145,145,145,145,145,145,145,145,145,145,145,145},{115,105,100,125,150,2600,150,115,105,115},{155,125,155,1140,180,155},{125,130,170,1200,195,190},{120,120,130,4800,400},{110,120,145,400,700,200},{170,210,275,620,390,290},{120},{280,350,380,1020,560,1700}};
    static final int[] samples={0,3,4,7,8,6,1,2,5,9};
    static final String[] names={"发呆","向右跑","向左跑","打招呼","跳起来","失落","等你回应","深度思考","仔细检查","环顾四周","坐下来","在听你说","抱着机器人","靠墙","掌心相贴","掩嘴打哈欠","起身","吃米饭"};
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    int mode=-1,frame,base;
    long end;
    void play(int m,int length){
        handling.clear();still.clear();bones.lastMode=-1;poseMs=length;
        if(m==14){bones.modeSince=SystemClock.elapsedRealtime();bones.palmRelease=0;bones.lastMode=m;bones.restart();}
        dizzy=false;striding=false;mode=m;frame=0;leaving=false;queue=-1;
        if(m==13)facing=wall;
        end=SystemClock.elapsedRealtime()+length;schedule();
    }
    void settle(){
        int action=queue,length=queuedLength;queue=-1;
        if(action>0)play(action,length);
        else if(wall!=0&&role.allowed[13])play(13,0);
        else play(base,0);
    }
    void exitTo(int next,int ms){
        still.clear();queue=next;queuedLength=ms;
        if(leaving)return;
        leaving=true;end=0;
        if(mode==13)frame=Math.min(frame,3);
        if(mode==10&&frame>5)frame=10-frame;
        if(mode==15&&frame<=3)frame=4;
        if(mode==12&&frame==3)frame=4;
        if(mode==14&&frame>=3)frame=5;
        schedule();
    }
    final Runnable tick=new Runnable(){public void run(){
        if(!canAnimate())return;
        long now=SystemClock.elapsedRealtime();
        if(dizzy){showDizzy(now-dizzyAt);return;}
        if(handling.touch()||departUntil>0&&acting.track!=null&&performing(now))return;
        if(still.active()){still.tick(now);return;}
        if(mode==0&&natural()&&base==0&&wall==0&&!leaving&&!striding&&!performing(now)){
            // The timer may win the race with onDraw on the last reading frame.
            // stopScene already scheduled the next idle cue. Consuming one now
            // would turn a completed clarification straight into a second one.
            if(reading.phase!=0){stopScene();return;}
            if(!performance.isEmpty())stopScene();
            if(RoleSpeech.live()){schedule();return;}
            still.tick(now);return;
        }
        if(striding){
            stepStride(now);
            return;
        }
        if(leaving){
            if(mode==13||mode==10){if(frame>0){frame--;schedule();return;}}
            else if(frame<TIMES[mode].length-1){frame++;schedule();return;}
            settle();return;
        }
        if(mode==13&&role.allowed[Roles.EAT]&&frame==2&&Roles.fed(getContext())&&!leaving){
            if(getContext().getSharedPreferences("local",0).getLong(Presence.MUTE,0)>System.currentTimeMillis()
                    ||!cue("glance"))schedule();
            return;
        }
        if(mode==13){frame=frame>=4?3:frame+1;schedule();return;}
        if(mode==14&&holding&&frame==4){schedule();return;}
        if(mode>=10){
            if(mode==10&&frame==5&&end-now>960){schedule();return;}
            if(frame>=TIMES[mode].length-1){settle();return;}
            frame++;schedule();return;
        }
        if(now>=end&&mode!=base){settle();return;}
        if(mode==0&&wall!=0&&role.allowed[13]){play(13,0);return;}
        frame=(frame+1)%TIMES[mode].length;schedule();
    }};
    Sprite(Context c){
        super(c);
        mode=0;refreshSkin();
    }
    // isShown() covers the view and its ancestors, not the window. A later
    // state change must not restart a timer in a temporarily hidden window.
    private boolean windowVisible;
    private boolean canAnimate(){return windowVisible&&isShown();}
    void schedule(){removeCallbacks(tick);invalidate();if(canAnimate())postDelayed(tick,pace());}
    void state(int m){
        base=m;
        if(striding||dizzy||mode>=10||leaving)return;
        if(wall!=0&&role.allowed[13]&&mode==0){play(13,0);return;}
        if(SystemClock.elapsedRealtime()>=end&&mode!=m)settle();
    }
    void show(int m,int length){
        if(striding)return;
        if(dizzy){dizzy=false;play(0,0);}
        if(still.active()){still.clear();schedule();}
        m=role.resolve(m);
        if(m==16){if(mode>=10&&mode!=13)exitTo(0,0);return;}
        if(mode==17&&m!=17)return;
        if(m==0&&length==0){play(0,0);return;}
        if(m==13&&wall==0)return;
        if(mode==13&&m==0)return;
        if(mode==m&&!leaving){
            if(m==13){frame=role.allowed[Roles.EAT]&&Roles.fed(getContext())?2:4;schedule();}
            else if(m==10&&frame==5){end=SystemClock.elapsedRealtime()+length;schedule();}
            return;
        }
        if(mode==13||mode==10||mode==12||mode==14||mode==15||leaving){exitTo(m,length);return;}
        play(m,length);
    }
    protected void onWindowVisibilityChanged(int v){
        super.onWindowVisibilityChanged(v);windowVisible=v==VISIBLE;
        if(windowVisible)schedule();else removeCallbacks(tick);
    }
    protected void onVisibilityChanged(View view,int v){
        super.onVisibilityChanged(view,v);
        if(tick!=null){if(v==VISIBLE)schedule();else removeCallbacks(tick);}
    }
    // During attach the root can still report its pre-layout visibility.
    // Start with ancestor visibility and observe subsequent window events.
    protected void onAttachedToWindow(){super.onAttachedToWindow();windowVisible=true;schedule();}
    protected void onDetachedFromWindow(){windowVisible=false;removeCallbacks(tick);super.onDetachedFromWindow();}
    protected void onDraw(Canvas c){
        long now=SystemClock.elapsedRealtime(),elapsed=now-startEffect;
        bones.visible=false;
        if(handling.draw(c,now))return;
        if(mode==13&&now<departUntil){
            frame=railCel(now);Cels.draw(c,this);
            if(canAnimate())postInvalidateDelayed(Math.max(1,departUntil-now-frame*65L));
            return;
        }
        if(!performance.isEmpty()&&elapsed>=duration)stopScene();
        boolean active=!performance.isEmpty();
        float t=active?acting.phase(elapsed,clipMillis):0;
        if(still.active()||!active&&natural()&&mode==0&&!leaving&&!striding&&!dizzy){
            if(!bones.quiet(c,now))still.draw(c);return;
        }
        if(active&&reading.draw(c,elapsed,now))return;
        if(active&&bones.scene(c,t,now))return;
        if(!active&&bones.basic(c,now)){
            if(dizzy)motion.orbit(c,getWidth(),getHeight(),role.dizzy,now-dizzyAt);
            return;
        }
        if(active&&acting.track!=null)acting.draw(c,t,true);
        else{
            int layer=c.save();
            if(faceIconRight&&(mode==3||mode==14))c.scale(-1,1,getWidth()*.5f,0);
            if(mode>=13)Cels.draw(c,this);
            else paintPose(c);
            c.restoreToCount(layer);
            if(active)props.onPet(c,this,t);
        }
        if((active||dizzy&&role.dizzy.stars>0)&&canAnimate())postInvalidateOnAnimation();
        if(dizzy)motion.orbit(c,getWidth(),getHeight(),role.dizzy,SystemClock.elapsedRealtime()-dizzyAt);
    }
    void drawFallback(Canvas c){
        if(bones.play(c,"idle",0,SystemClock.elapsedRealtime(),false,false)||atlas==null)return;
        int m=mode,f=frame;mode=frame=0;paintPose(c);mode=m;frame=f;
    }
    void paintPose(Canvas c){
        if(atlas==null){drawFallback(c);return;}
        int col=mode==10&&frame>5?10-frame:frame%8,row=mode==9?9+frame/8:mode>=10?mode-10:mode;
        float scale=Math.min(getWidth()/widthUnits(),getHeight()/208f);
        float w=192*scale,h=208*scale,l=(getWidth()-w)/2,t=(getHeight()-h)/2;
        if(large&&!hd.isEmpty()&&mode!=1&&mode!=2&&mode!=9&&mode!=4){
            String path=hd+"/"+mode+"-"+col+".webp";
            Bitmap b=cache.get(path);
            if(b==null&&Cels.available(path)){b=bitmap(getContext(),path);if(b!=null)cache.put(path,b);}
            if(b!=null){c.drawBitmap(b,null,new RectF(l,t,l+w,t+h),paint);return;}
        }
        c.drawBitmap(mode>=10&&extra!=null?extra:atlas,new Rect(col*192,row*208,(col+1)*192,(row+1)*208),new RectF(l,t,l+w,t+h),paint);
    }
}
