package io.github.hughsspec.echo;

import android.graphics.Canvas;

// One physical response shared by the skins. The overlay is always directly under
// the finger. Only the choice of drawing and the small vertical lift have inertia.
final class Handling {
    static final int NONE=0, CARRIED=1, LAND=2, STROKE=3, RELEASE=4;
    final Sprite owner;
    int phase,patSide,swipes,from;
    long start,lastMove,integrated,changed;
    float lag,velocity,vertical,dropFrom;
    Handling(Sprite s){owner=s;}
    Stillness.Sheet sheet(){return owner.role.skin.handling;}
    boolean enabled(){return owner.large&&(sheet()!=null||owner.bones.ready());}
    boolean active(){return phase!=NONE;}
    boolean touch(){return phase==STROKE;}
    int duration(String key){
        int base=key.equals("strokeThreshold")?5:key.equals("pickupMs")?175:key.equals("settleMs")?720:key.equals("patMs")?850:320;
        return Math.max(1,sheet()==null?base:sheet().profile.optInt(key,base));
    }
    void clear(){phase=NONE;swipes=patSide=0;lag=velocity=vertical=0;}
    void begin(long now){
        clear();phase=CARRIED;start=lastMove=integrated=now;
    }
    static float clamp(float x,float n){return Math.min(n,Math.max(-n,x));}
    // A damped second-order response sampled on elapsed time. Never integrate
    // a long suspension as one large step, or feed render deltas back into input.
    void update(long now){
        if(now<=integrated)return;
        long ms=now-integrated;integrated=now;
        if(ms>430){lag=velocity=vertical=0;return;}
        float weight=sheet()==null?owner.bones.bind.weight:(float)sheet().profile.optDouble("weight",1);
        while(ms>0){
            long slice=Math.min(ms,8);ms-=slice;float dt=slice*.001f;
            velocity+=(-184*lag/weight-17*velocity)*dt;
            lag=clamp(lag+velocity*dt,55);
            vertical*=1-12*dt;
        }
    }
    void carry(float dx,float dy,long now){
        if(!enabled())return;
        if(phase!=CARRIED)begin(now);
        update(now);lag=clamp(lag-dx*.84f,55);
        vertical=clamp(vertical-dy*.24f,5);
        lastMove=now;owner.invalidate();
    }
    int swing(){
        float v=lag;
        if(v< -20)return 5;
        if(v< -4)return 6;
        if(v>20)return 8;
        if(v>4)return 7;
        return 4;
    }
    boolean land(long now){
        if(phase!=CARRIED)return false;
        update(now);
        from=cel(now);dropFrom=height(now);start=now;phase=LAND;
        owner.invalidate();return true;
    }
    void pet(long now){
        clear();phase=STROKE;start=changed=now;owner.invalidate();
    }
    void brush(float dx,long now){
        if(!touch())return;
        int direction=dx>=0?1:-1;
        if(direction!=patSide){
            swipes++;changed=now;patSide=direction;
            owner.invalidate();
        }
    }
    void release(boolean cancelled,long now){
        if(!touch())return;
        if(cancelled){clear();owner.invalidate();return;}
        from=cel(now);phase=RELEASE;start=now;owner.invalidate();
    }
    int blinkAfter(){return duration("settleMs");}
    int blinkCycle(){return 3100+duration("settleMs");}
    int cel(long now){
        long age=Math.max(0,now-start);
        switch(phase){
            case CARRIED:
                int ms=duration("pickupMs");
                if(age<ms/3)return 2;
                if(age<ms)return 3;
                long pause=now-lastMove-blinkAfter();
                if(pause>=0)return pause%blinkCycle()<225?9:4;
                return swing();
            case LAND:
                float t=age/(float)duration("landMs");
                if(t<.14f)return from;
                if(t<.27f)return from==5?6:from==8?7:4;
                return t<.44f?10:t<.67f?11:t<.88f?12:1;
            case STROKE:
                if(age<85)return 13;
                if(swipes==0)return age<540?14:15;
                if(now-changed>550)return 14;
                return patSide>0?15:14;
            case RELEASE:
                if(age<75)return from;
                if(age<175)return 13;
                return age<duration("patMs")-130?16:1;
            default:return 1;
        }
    }
    float height(long now){
        if(phase==CARRIED){
            float up=DeskEffect.ease((now-start)/(float)duration("pickupMs"));
            return up*(-4f+vertical);
        }
        if(phase==LAND){
            float f=(now-start)/(float)duration("landMs");
            return dropFrom*(1-DeskEffect.ease(f/.42f));
        }
        return 0;
    }
    boolean draw(Canvas c,long now){
        if(!active())return false;
        if(phase==LAND&&now-start>=duration("landMs")||phase==RELEASE&&now-start>=duration("patMs")){
            clear();owner.schedule();return false;
        }
        if(phase==CARRIED)update(now);
        if(owner.bones.handle(c,now))return true;
        if(sheet()==null)return false;
        int n=cel(now);
        Stillness.Sheet set=sheet();Acting.Pose p=set.poses[n];
        float u=owner.getHeight()/156f;
        int restore=c.save();
        c.translate(owner.getWidth()*.5f,u*height(now));c.scale(u,u);
        c.drawBitmap(Acting.page(owner.getContext(),set.file),p.src,p.dst,owner.paint);
        c.restoreToCount(restore);
        if(owner.isShown()){
            if(phase==CARRIED){
                if(now-lastMove<425)owner.postInvalidateOnAnimation();
                else {
                    long pause=now-lastMove-blinkAfter();
                    if(pause<0)owner.postInvalidateDelayed(-pause);
                    else{
                        long offset=pause%blinkCycle();
                        owner.postInvalidateDelayed((offset<225?225:blinkCycle())-offset);
                    }
                }
            }else if(phase==STROKE){
                if(now-start<85)owner.postInvalidateDelayed(85-(now-start));
                else if(now-changed<=550)owner.postInvalidateDelayed(551-(now-changed));
            }else if(phase==LAND)owner.postInvalidateOnAnimation();
            else {
                long age=now-start,stop=duration("patMs");
                long next=age<75?75:age<175?175:age<stop-130?stop-130:stop;
                owner.postInvalidateDelayed(Math.max(1,next-age));
            }
        }
        return true;
    }
}
