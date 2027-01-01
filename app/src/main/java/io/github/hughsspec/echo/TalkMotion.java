package io.github.hughsspec.echo;

/**
 * A spoken phrase borrows the existing pose. Eyes settle on the listener,
 * the head marks a word, then the shoulder line follows. No audio polling,
 * separate clock, root translation, or changes to the selected animation.
 */
final class TalkMotion {
    private final Skeleton owner;
    private long last=-1;
    private boolean live;
    private float pitch;
    private float follow,beat,shoulders,tilt,up;
    float amount;

    TalkMotion(Skeleton owner){this.owner=owner;}
    void reset(){
        last=-1;live=false;
        amount=follow=beat=shoulders=tilt=up=0;
    }
    boolean active(){return live;}

    private boolean free(String key){
        Sprite s=owner.s;
        if(!s.large||s.wall!=0||!s.settled()||s.handling.active()||s.reading.phase!=0
                ||s.acting.desktop||!s.performance.isEmpty()||s.still.resting()
                ||s.still.nap()||s.mode==10||s.mode>=12&&s.mode<=15)return false;
        switch(key){
            case "idle":case "listen":case "wonder":case "glance":
            case "blink":case "breathe":case "sad":case "look":break;
            default:return false;
        }
        if(!(s.getContext() instanceof FloatPet))return true;
        FloatPet f=(FloatPet)s.getContext();
        return f.sprite==s&&!f.hidden&&!f.gatePress&&!f.touch.held&&f.mind!=null
            &&!f.mind.busy&&!f.mind.testing&&f.voice!=null&&!f.voice.working()&&!f.walk.running();
    }

    void sample(String key,long now){
        Sprite s=owner.s;
        float a=TalkBeat.amount(s,now);
        // Onset is zero at the exact playback callback. Keep that frame alive.
        if((a<=0&&TalkBeat.amount(s,now+1)<=0)||!free(key)){
            if(live)reset();
            return;
        }
        float pulse=TalkBeat.sample(s,now);
        int tone=TalkBeat.tone(s);
        float energy=Skeleton.pin(owner.bind.fit.energy,.65f,1.2f);
        float reach=Skeleton.pin(owner.bind.fit.gesture,.68f,1.16f);
        if(!live){
            // Perspective acts around the neck. Protect tall foreheads
            // from foreshortening more than short ones on the same beat.
            pitch=1;
            for(Skeleton.Layer layer:owner.bind.layers){
                if(layer.id==Skeleton.HEAD&&!layer.back){
                    pitch=Skeleton.pin(41/Math.max(1,-layer.art.dst.top),.56f,1);
                    break;
                }
            }
        }
        if(!live||now<last||now-last>320)follow=0;
        else follow+=(pulse-follow)*(float)(1-Math.exp(-(now-last)*energy/72.0));
        last=now;live=true;amount=a;
        float pressure=a*energy*(tone==1?1.17f:tone==2?.70f:.92f);
        beat=pressure*pulse;
        shoulders=pressure*follow;
        // A question holds a curious incline between words. Gentle answers
        // settle toward the listener without a repeated side-to-side sway.
        tilt=a*reach*(tone==3?-3.5f:tone==2?1.8f:tone==1?1.2f:.58f);
        up=a*(tone==3?1f:tone==1?.54f:.18f);
    }

    void upright(float[] p){
        if(!live)return;
        boolean cloth=owner.bind.profile.optBoolean("fixedEmbroidery");
        if(!cloth){
            p[23]*=1-.65f*amount;
            p[24]=p[24]*(1-.6f*amount)-.32f*up-.27f*beat;
        }
        p[13]=p[13]*(1-.38f*amount)+tilt*.76f;
        p[14]+=pitch*(beat*(cloth?10f:8.4f)-2.75f*up);
        p[3]+=tilt*(cloth?1.32f:1f)+beat*.92f;
        p[2]+=.22f*tilt+.32f*shoulders;
        p[15]-=.72f*shoulders+.14f*tilt;
        p[16]-=.72f*shoulders-.14f*tilt;
    }

    // Follow the quadruped's drawn shoulder and back contours, preserving
    // the paw contacts, eyelid drawings and every authored transition.
    float cel(float[] state){
        if(!live)return 0;
        state[1]+=3.4f*beat-1.6f*up;
        state[2]+=tilt-1.5f*beat;
        state[4]*=1-.65f*amount;
        state[5]+=1.9f*shoulders;
        state[7]+=.78f*shoulders;
        return -.32f*up-.27f*beat;
    }
}
