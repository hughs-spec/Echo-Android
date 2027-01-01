package io.github.hughsspec.echo;

import java.lang.ref.WeakReference;

// One active voice in the process. All events are dispatched on the UI thread.
// Never retain the spoken content, PCM, an Activity, or an overlay service.
final class TalkBeat {
    private static WeakReference<Sprite> target=new WeakReference<>(null);
    private static int role=-1,inflection,lastRange;
    private static long onset,accentAt,priorAt,fall=-1,limit;
    private static float period,priorStrength,strength,atRelease;
    private TalkBeat(){}
    static void start(Sprite s,int tone,long now,int syllables,float rate){
        clear();
        if(s==null||s.role==null)return;
        target=new WeakReference<>(s);role=s.role.id;inflection=tone;
        period=Math.max(625,Math.min(1230,(tone==2?1060:tone==1?760:915)/Math.max(.65f,rate)));
        limit=now+Math.min(28000,Math.max(2300,(long)(syllables*410/Math.max(.65f,rate))+1600));
        onset=accentAt=now;priorAt=now-900;
        strength=1;priorStrength=0;lastRange=-1;
        s.invalidate();
    }
    static void accent(int start,int end,long now){
        Sprite s=target.get();
        if(s==null||fall>=0||now<onset||start<0||start<=lastRange||end<=start)return;
        lastRange=start;
        // A one-character callback is not a new nod. Group neighbouring marks.
        if(now-accentAt<period*.68f)return;
        priorAt=accentAt;priorStrength=strength;accentAt=now;
        strength=Math.min(.84f,.54f+(end-start)*.059f);
        s.invalidate();
    }
    static void release(long now){
        Sprite s=target.get();
        if(s==null||fall>=0)return;
        atRelease=amount(s,now);fall=now;s.invalidate();
    }
    static void clear(){
        Sprite old=target.get();
        target.clear();role=-1;fall=-1;
        if(old!=null)old.invalidate();
    }
    private static boolean owns(Sprite s){return s!=null&&s==target.get()&&s.role!=null&&s.role.id==role;}
    private static float ease(float t){return t<=0?0:t>=1?1:t*t*(3-2*t);}
    static int tone(Sprite s){return owns(s)?inflection:0;}
    static float amount(Sprite s,long now){
        if(!owns(s)||now<onset)return 0;
        if(fall>=0)return atRelease*(1-ease((now-fall)/260f));
        return ease((now-onset)/170f)*(1-ease((now-limit)/260f));
    }
    private static float pulse(long age){
        if(age<0||age>=620)return 0;
        float head=ease(age/205f)*(1-ease((age-212)/215f));
        float recoil=ease((age-265)/165f)*(1-ease((age-438)/182f));
        return head-.205f*recoil;
    }
    static float sample(Sprite s,long now){
        if(!owns(s)||now<onset||now>=limit+260||fall>=0&&now>=fall+260)return 0;
        long at=fall>=0?Math.min(fall,now):now;
        float event=pulse(at-accentAt)*strength+pulse(at-priorAt)*priorStrength;
        // A marked word takes over gradually from the quiet between-word movement.
        // Slow, non-uniform phrasing also works for engines without range callbacks.
        double phase=(at-onset)/period;
        float flow=(float)(.28*Math.sin(phase*5.91+.31*Math.sin(phase*1.94))+.13*Math.sin(phase*3.12));
        return Math.max(-1,Math.min(1,event+flow*ease((at-onset-270)/530f)));
    }
}
