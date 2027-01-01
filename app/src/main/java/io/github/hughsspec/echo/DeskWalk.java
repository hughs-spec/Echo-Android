package io.github.hughsspec.echo;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.*;
import static io.github.hughsspec.echo.HomeGuide.*;

// A short local excursion. User coordinates are saved only by FloatPet.save().
final class DeskWalk implements Runnable {
    interface Source {
        int generation();
        boolean ready(long now);
        Page read(FloatPet s,boolean scan);
    }
    final FloatPet s;
    DeskWalk(FloatPet host){s=host;}
    static final int REST=0,NOTICE=1,OUT=2,ACT=3,BACK=4;
    int phase,startX,startY,startWall,revision,window,visits,lastKind,dir;
    int tx,ty,ix,iy;
    long since,delay,until,check,next,lastScan,contactCheck;
    boolean tasted,invited,recorded;
    float arc;long emptyUntil;
    int destX;
    Source source;
    Roles.Role lastRole;
    final int[] seen=new int[ActionBook.kinds.length];
    Target target;
    String act="";
    DeskEffect fx;
    WindowManager.LayoutParams area;
    boolean running(){return phase!=REST;}
    boolean free(){return free(running()&&invited);}
    boolean free(boolean requestedByUser){
        return !s.hidden&&!s.touch.held&&!s.gatePress&&!s.voice.working()&&!s.mind.busy&&!s.mind.testing
            &&!s.own&&s.bubble.getVisibility()!=View.VISIBLE&&!s.sprite.dizzy
            &&!ChatPortrait.fixed(s)&&(requestedByUser||!s.prefs.getBoolean(Explore.PAUSE,false)&&s.prefs.getLong(Presence.MUTE,0)<=System.currentTimeMillis());
    }
    void interrupt(){s.mind.play.cancelGoal();next=SystemClock.elapsedRealtime()+45000;stop(false);}
    void stop(boolean restore){
        if(!running())return;
        s.h.removeCallbacks(this);Choreographer.getInstance().removeFrameCallback(frame);removeEffect();
        phase=REST;invited=false;source=null;target=null;act="";
        ix=iy=tx=ty=destX=0;arc=0;
        s.sprite.stopScene();s.sprite.faceIconRight=false;s.sprite.motion.clear();s.sprite.finishStride(false);s.sprite.wall=0;s.sprite.play(0,0);
        if(restore){s.pos.x=startX;s.pos.y=startY;s.wall=startWall;}
        else s.wall=0;
        s.sprite.wall(s.wall);s.place();s.edge.returned();Presence.rail=s.wall!=0;
        s.quiet=SystemClock.elapsedRealtime()+22000;
    }
    void removeEffect(){
        if(fx!=null)try{s.wm.removeViewImmediate(fx);}catch(RuntimeException ignored){}
        fx=null;area=null;
    }
    static int clamp(int x,int hi){return Math.max(0,Math.min(x,hi));}
    String gesture(Target t){
        if(t==null)return "rest";
        Roles.Role role=s.sprite.role;
        String intent=role.skin.forIcon(t.kind,s.mind.play.goal!=0?0:seen[t.kind]);
        // Some idle poses (sleep) have no desktop contact track. Stay with
        // an authored action for this icon instead of an empty ripple.
        if(!role.skin.hasTrack(intent))intent=role.skin.forIcon(t.kind,0);
        return role.skin.hasTrack(intent)?intent:"none";
    }
    // Pick the side with space for the whole pet. Reject clipped or obscured targets.
    boolean aim(Target t){
        int w=s.naturalWidth,h=s.naturalHeight,limitY=s.height-h-s.button.height-s.dp(12);
        if(limitY<0||s.width<w+s.dp(48))return false;
        if(t==null){
            tx=s.pos.x<(s.width-w)/2?0:s.width-w;
            ty=clamp(s.pos.y+(s.pos.y>limitY/2?-1:1)*s.dp(30),limitY);
            dir=tx>0?1:-1;return true;
        }
        Rect b=t.rect;
        ix=b.centerX()-s.offsetX;
        iy=b.top+Math.min(b.height()/2,Math.round(b.width()*.48f))-s.offsetY;
        dir=ix>s.width/2?1:-1;
        tx=dir>0?b.left-s.offsetX-w-s.dp(3):b.right-s.offsetX+s.dp(3);
        String intent=gesture(t);
        float reach=96;
        Skeleton sk=s.sprite.bones;
        if(sk!=null&&sk.ready()&&("bonk".equals(intent)||"touch".equals(intent))){
            reach=sk.quad!=null?108:sk.bind.dy[Skeleton.ROOT]+sk.bind.dy[Skeleton.UL]+3;
        }
        ty=clamp(iy-Math.round(h*reach/156f),limitY);
        if("rice".equals(intent)&&Math.abs(iy-ty-Math.round(h*96/156f))>h*.25f)return false;
        if(tx<0||tx+w>s.width||ix<0||iy<0||ix>=s.width||iy>=s.height)return false;
        return true;
    }
    // Score both approaches, including the button below the actor. Only the
    // allowlisted shapes on this snapshot are used. Keep no extra node tree.
    double cost(Page page,Target t,int left){
        int width=s.naturalWidth,height=s.naturalHeight;
        int x=left+s.offsetX,y=ty+s.offsetY;
        int middle=x+width/2;
        double cover=0;
        for(Target other:page.icons){
            if(other==t)continue;
            Rect box=other.rect;
            int px=box.centerX(),py=box.centerY();
            if(px>=x&&px<x+width&&py>=y&&py<y+height)cover+=1.4;
            if(Math.abs(px-middle)<s.button.width/2+s.dp(12)&&py>=y+height&&py<y+height+s.button.height+s.dp(12))cover+=2;
        }
        return cover+Math.hypot(left-s.pos.x,ty-s.pos.y)/Math.hypot(s.width,s.height);
    }
    Target choose(Page page){
        Target best=null;double score=Double.NEGATIVE_INFINITY;
        Play p=s.mind.play;boolean asked=p.goal!=0;long now=SystemClock.elapsedRealtime();
        Explore.Choice choice=new Explore.Choice(s,now);
        for(Target t:page.icons){
            if(asked&&(p.goal!=t.kind||p.alias!=t.alias))continue;
            if(!asked&&p.trips.recent(t.kind,now))continue;
            String what=gesture(t);
            if(what.equals("none")||!aim(t))continue;
            if(what.equals("rice")&&(Roles.fed(s)||!s.sprite.role.allowed[Roles.EAT]||s.prefs.getLong("noRice36",0)>System.currentTimeMillis()))continue;
            if(!asked&&what.equals("tea")&&CarePreferences.avoid(s.mind,what))continue;
            double interest=asked?0:choice.score(t.kind,what)-(lastKind==t.kind?4:0)-Math.min(3,seen[t.kind])*3.55;
            if(!Double.isFinite(interest))continue;
            int a=tx,b=dir>0?t.rect.right-s.offsetX+s.dp(3):t.rect.left-s.offsetX-s.naturalWidth-s.dp(3);
            double cost=cost(page,t,a);
            if(b>=0&&b+s.naturalWidth<=s.width){
                double other=cost(page,t,b);
                if(other+.025<cost){cost=other;a=b;}
            }
            double n=interest-Math.min(1.3,cost*.45);
            if(n>score){score=n;best=t;destX=a;}
        }
        if(best!=null){aim(best);tx=destX;dir=ix>tx+s.naturalWidth/2?1:-1;}
        return best;
    }
    void poll(Source guide,long now){
        if(lastRole!=s.sprite.role){lastRole=s.sprite.role;lastKind=NONE;visits=0;next=emptyUntil=0;java.util.Arrays.fill(seen,0);}
        boolean asked=s.mind.play.requested(now);
        if(guide==null||running()||!asked&&(now<next||s.sprite.performing(now)||s.sprite.still.active())
            ||!guide.ready(now)||!free(asked)||s.sprite.striding
            ||s.sprite.leaving||s.sprite.mode!=0&&s.sprite.mode!=13||!s.sprite.role.allowed[1]||!s.sprite.role.allowed[2])return;
        if(!asked&&s.mind.play.effort.value(s,now)<18){next=now+45000;return;}
        next=now+6500;
        Page page=guide.read(s,true);if(page==null)return;
        target=choose(page);
        if(asked&&target==null){
            boolean ambiguous=page.ambiguous(s.mind.play.alias);
            s.mind.play.cancelGoal();
            s.hint(ambiguous?"这里有几个相似的图标，等分开了再去。":"这页没找到它，或者旁边没有落脚的地方。");return;
        }
        if(target==null){
            if(!page.icons.isEmpty()||s.wall!=0||now<emptyUntil||!aim(null)||Math.abs(tx-s.pos.x)<s.dp(32)){
                next=now+18000;return;
            }
            emptyUntil=now+420000;
        }
        source=guide;window=page.window;revision=guide.generation();
        startX=s.edge.walkX();startY=s.edge.walkY();startWall=s.wall;act=gesture(target);invited=asked;
        s.mind.play.cancelGoal();
        s.h.removeCallbacks(s.beg);s.edge.leave();s.wall=0;s.sprite.wall(0);s.sprite.motion.clear();
        if(startWall==0)s.sprite.show(8,470);
        phase=NOTICE;since=now;check=now+185;lastScan=now;
        s.h.postDelayed(this,42);
    }
    boolean valid(boolean scan){
        Page page=source.read(s,scan);
        return page!=null&&page.window==window&&(!scan||page.has(target));
    }
    void travel(long now,boolean back){
        s.sprite.stopScene();s.sprite.faceIconRight=false;s.sprite.play(0,0);s.sprite.wall=0;s.wall=0;
        phase=back?BACK:OUT;since=now;
        double distance=Math.hypot(startX-tx,startY-ty)/s.getResources().getDisplayMetrics().density;
        // Ease into and out of a shallow arc instead of sliding diagonally
        // at constant heading. Return on a slightly different, bounded path.
        float freeTop=Math.min(startY,ty),freeBottom=s.height-s.naturalHeight-s.button.height-s.dp(12)-Math.max(startY,ty);
        float bend=Math.min(s.dp(23),Math.abs(tx-startX)*.13f);
        boolean below=back?freeBottom>=bend:freeTop<bend&&freeBottom>freeTop;
        arc=below?Math.min(bend,Math.max(0,freeBottom)):-Math.min(bend,Math.max(0,freeTop));
        delay=Math.min(4200,Math.max(450,Math.round(distance*1000/s.sprite.role.pace)));
    }
    void move(long now){
        float f=Math.max(0,Math.min(1,(now-since)/(float)delay));
        float e=f*f*(3-2*f);if(phase==BACK)e=1-e;
        int x=Math.round(startX+(tx-startX)*e),y=Math.round(startY+(ty-startY)*e+arc*(4*e*(1-e)));
        int dx=x-s.pos.x,dy=y-s.pos.y;
        if(dx!=0||dy!=0){
            float density=s.getResources().getDisplayMetrics().density;
            s.sprite.stride(dx/density,dy/density,(tx>=startX?1:-1)*(phase==BACK?-1:1),false);
            s.pos.x=x;s.pos.y=y;s.place();
        }
        if(f>=1){
            s.sprite.finishStride(false);
            if(phase==BACK){
                lastKind=target==null?NONE:target.kind;visits++;seen[lastKind]++;
                if(target!=null&&recorded&&!s.hushed()){
                    Play play=s.mind.play;
                    if(play.nextBeat.isEmpty())
                        play.nextBeat=act.matches("notes|dance|photo|ball|gift|heart")?"pleased":act.matches("book|mail|map")?"tidy":"wonder";
                    play.beatAt=now+620;
                }
                next=now+(visits==1&&target!=null?19000:target==null?78000:42000)+(long)(Math.random()*22000);
                stop(true);
            }else if(!valid(true))stop(true);
            else arrive(now);
        }
    }
    void arrive(long now){
        phase=ACT;since=now;lastScan=now;tasted=recorded=false;
        if(target==null){s.wall=dir;s.sprite.wall(dir);s.place();until=now+3300;return;}
        boolean rice=act.equals("rice"),punch=act.equals("bonk"),tap=act.equals("touch");
        contactCheck=punch?Knock.FIRST-80:tap?Knock.TAP-80:rice?330:Long.MAX_VALUE;
        s.sprite.faceIconRight=(punch||tap)&&dir>0;

        s.sprite.startScene(act,now,rice?920:punch?1790:2450,true,dir>0,0);
        until=now+(rice?5350:punch?1790:2450);
        int handX=tx+s.pos.width/2,handY=ty+Math.round(s.pos.height*.62f);
        if(punch||tap){
            // Xiaomi's accessibility rectangle often includes the caption.
            float rim=Math.min(s.dp(28),target.rect.width()*.415f);
            float unit=s.pos.height/156f;
            s.sprite.bones.knock.connect((Math.abs(ix-handX)-rim)/unit,(iy-ty)/unit);
        }
        int pad=s.dp(68);
        int l=Math.max(0,Math.min(handX,ix)-pad),top=Math.max(0,Math.min(handY,iy)-pad-s.dp(22));
        top=Math.min(top,ty);
        int w=Math.min(s.width,Math.max(handX,ix)+pad)-l,h=Math.min(s.height,Math.max(handY,iy)+pad)-top;
        if(punch||tap||rice){
            int bottom=Math.min(s.height,Math.max(top+h,Math.max(ty+s.pos.height,iy+s.dp(120))));
            top=Math.max(0,Math.min(top,iy-s.dp(127)));h=bottom-top;
        }
        area=s.window(w,h);area.x=l;area.y=top;area.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        area.alpha=.74f;
        fx=new DeskEffect(s,act,ix-l,iy-top,handX-l,handY-top,dir);
        fx.attach(s.sprite,tx-l,ty-top,s.pos.width,s.pos.height);
        if(rice)fx.mealTarget(Math.min(s.dp(28),target.rect.width()*.415f));
        try{s.wm.addView(fx,area);}catch(RuntimeException ignored){stop(true);}
    }
    void perform(long now){
        long elapsed=now-since;
        if(target!=null&&!recorded){
            long beat=act.equals("bonk")?Knock.FIRST:act.equals("touch")?Knock.TAP:act.equals("rice")?920:1000;
            if(elapsed>=beat){
                if(!valid(true)||act.equals("rice")&&Roles.fed(s)){stop(true);return;}
                recorded=true;
                s.mind.play.trips.performed(s.mind.play,s.sprite.role,target.kind,act,now);
            }
        }
        if(fx!=null){
            fx.time=elapsed;fx.frame=s.sprite.frame;fx.invalidate();
            if(act.equals("rice")&&elapsed>=920&&!tasted){
                tasted=true;s.sprite.stopScene();s.sprite.play(Roles.EAT,4400);
                long meal=System.currentTimeMillis();
                s.prefs.edit().putLong("pet_meal",meal).apply();
            }
            if(elapsed>(act.equals("rice")?1090:act.equals("bonk")?1740:2260))removeEffect();
        }
        if(now>=until){
            if(s.wall!=0){s.wall=0;s.sprite.wall(0);s.place();until=now+450;}
            else travel(now,true);
        }
    }
    private final Choreographer.FrameCallback frame=this::nextFrame;
    private void nextFrame(long stamp){
        s.h.removeCallbacks(this);
        run();
    }
    public void run(){
        if(!running())return;
        Choreographer.getInstance().removeFrameCallback(frame);
        long now=SystemClock.elapsedRealtime();
        if(!free()||!source.ready(now)||revision!=source.generation()){stop(true);return;}
        // The launcher can rearrange icons without changing pages. Re-read
        // the target just before each contact, never once per animation frame.
        boolean imminent=phase==ACT&&target!=null&&now-since>=contactCheck;
        if(now>=check||imminent){
            boolean scan=imminent||target!=null&&phase!=BACK&&now-lastScan>=780;
            if(!valid(scan)){stop(true);return;}
            if(imminent){
                if(act.equals("bonk")&&now-since<Knock.SECOND-80)contactCheck=Knock.SECOND-80;
                else if(act.equals("rice")&&now-since<410)contactCheck=410;
                else contactCheck=Long.MAX_VALUE;
            }
            check=now+240;if(scan)lastScan=now;
        }
        if(phase==NOTICE){if(now-since>=500)travel(now,false);}
        else if(phase==ACT)perform(now);
        else move(now);
        if(!running())return;
        if(phase==NOTICE||phase==ACT&&fx==null)s.h.postDelayed(this,85);
        else {
            // A launcher under load can stop sending frames. Keep cancellation and
            // target checks alive until the next vsync, without advancing twice.
            Choreographer.getInstance().postFrameCallback(frame);
            s.h.postDelayed(this,42);
        }
    }
}
