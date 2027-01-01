package io.github.hughsspec.echo;

import static io.github.hughsspec.echo.Skeleton.*;

/**
 * A brief unprompted look between activities. Runs on existing draw times only.
 * All values are additive joint channels, never a transform of the whole body.
 */
final class QuietAttention {
    private final Skeleton owner;
    private Bind skin;
    private final java.util.Random timing=new java.util.Random(0);
    private long lookAt,againAt,blinkAt,openAt,closedAt=-5000;
    private boolean idle,cloth,lookUp;
    private float tempo,reach,direction,dip;
    private int duration;

    QuietAttention(Skeleton owner){this.owner=owner;}

    private void start(Bind bind,long now){
        skin=bind;
        // Different times for different costumes. Existing bindings need no new fields.
        timing.setSeed(now*1009L+bind.file.hashCode());
        cloth=bind.profile.optBoolean("fixedEmbroidery");
        tempo=pin(bind.fit.energy,.65f,1.24f);
        reach=pin(bind.fit.gesture,.68f,1.16f);
        lookUp=idle=false;
        lookAt=openAt=againAt=0;closedAt=now-5000;
        blinkAt=now+1950+timing.nextInt(1910);
    }

    private boolean free(String key){
        Sprite s=owner.s;
        if(!"idle".equals(key)||!s.large||s.wall!=0||s.mode!=0||s.base!=0
                ||!s.performance.isEmpty()||s.still.active()||!s.settled()
                ||s.handling.active()||s.reading.phase!=0)return false;
        if(!(s.getContext() instanceof FloatPet))return true;
        FloatPet f=(FloatPet)s.getContext();
        return f.sprite==s&&!f.hidden&&!f.own&&!f.gatePress&&!f.touch.held&&f.mind!=null
            &&!f.mind.busy&&!f.mind.testing&&f.voice!=null&&!f.voice.working()&&!f.walk.running();
    }

    // Freeze the target once at the start. A rotating display or a rail
    // transition must not swap arms halfway through a greeting.
    static int inward(FloatPet f,int fallback){
        if(f.pos!=null&&f.width>0){
            int center=f.pos.x+f.pos.width/2;
            if(center<f.width*.39f)return 1;
            if(center>f.width*.61f)return -1;
        }
        return fallback;
    }

    private void choose(long now){
        Sprite s=owner.s;
        int side=timing.nextBoolean()?1:-1;
        if(s.getContext() instanceof FloatPet){
            FloatPet f=(FloatPet)s.getContext();
            // Consult quiet hours/DND at the start of an event, never per animation frame.
            if(f.hushed()||ChatPortrait.fixed(f)){againAt=now+5100;return;}
            side=inward(f,side);
        }
        direction=side*(.69f+timing.nextFloat()*.22f);
        dip=lookUp?-.45f:timing.nextFloat()*.68f-.31f;
        lookUp=false;
        duration=(int)((1100+timing.nextInt(485))*(1.28f-.33f*tempo));
        lookAt=now;
        againAt=now+duration+2600+timing.nextInt(3900);
    }

    void pose(String key,float[] p,long now,boolean fresh){
        if(owner.bind==null||owner.quad!=null)return;
        if(fresh||skin!=owner.bind)start(owner.bind,now);
        if(!cloth&&("blink".equals(key)||p[9]>.45f)){
            closedAt=now;openAt=0;
            if(blinkAt<now+1750)blinkAt=now+2800+timing.nextInt(1800);
        }
        if(!free(key)){
            if(!"idle".equals(key))lookUp="read".equals(key)||"offer".equals(key);
            idle=false;lookAt=0;return;
        }
        if(!idle){
            idle=true;
            // A short glance up after closing the book. Other quiet intervals
            // start on an unhurried schedule independent of Android frame rate.
            long after=now+(lookUp?480:850+timing.nextInt(1010));
            againAt=lookUp?after:Math.max(after,againAt);
        }
        if(now>=againAt&&!owner.voice.active())choose(now);
        if(lookAt==0||now-lookAt>=duration)return;
        float t=(now-lookAt)/(float)duration;
        float eyes=ease(t/.145f)*(1-ease((t-.58f)/.19f));
        float head=ease((t-.085f)/.274f)*(1-ease((t-.65f)/.30f));
        float chest=ease((t-.186f)/.344f)*(1-ease((t-.715f)/.285f));
        float available=1-owner.voice.amount;
        eyes*=available;head*=available;chest*=available;
        float orient=direction*reach;
        if(!cloth){
            p[23]+=orient*eyes;
            p[24]+=dip*eyes;
        }
        // Embroidered eyes are sewn in. Let a little extra head motion carry the look.
        p[13]+=orient*head*(cloth?13f:9f);
        p[14]+=head*(dip*4.2f+.28f);
        p[3]+=orient*head*(cloth?4.1f:2.8f);
        p[2]+=orient*chest*.84f;
        p[15]-=orient*chest*.47f;
        p[16]+=orient*chest*.47f;
    }

    boolean recentBlink(long now){return now>=closedAt&&now-closedAt<1240;}

    boolean blink(String key,float[] p,long now){
        if(owner.bind==null||owner.quad!=null||cloth||!idle||!"idle".equals(key)||p[9]>.1f)return false;
        if(now<openAt)return true;
        if(now<blinkAt||recentBlink(now))return false;
        // Keep the contact readable. Blink on release, never during the eye lead.
        if(lookAt!=0&&now-lookAt<duration*.66f)return false;
        closedAt=now;
        openAt=now+110+timing.nextInt(43);
        blinkAt=now+2920+timing.nextInt(2680);
        return true;
    }
}
