package io.github.hughsspec.echo;

import static io.github.hughsspec.echo.Skeleton.*;

// Opt-in accent for a standing, articulated upper body. The existing motion
// clip owns the duration. No timers, new bitmap layers or character IDs.
final class HandTempo {
    private HandTempo(){}
    private static boolean enabled(Skeleton b){
        return b.bind.profile.optBoolean("keepBeat")&&b.bind.fit.wrists()&&
            b.quad==null&&"notes".equals(b.lastKey);
    }
    private static float reach(float t){
        return ease((t-.038f)/.185f)*(1-ease((t-.765f)/.20f));
    }
    // Four soft taps. The wrist descends faster than it lifts, while the
    // supporting hand yields on contact. Ramp the final accent down.
    private static float tap(float t){
        float beat=(t-.255f)/.158f;
        if(beat<-.48f||beat>3.52f)return 0;
        int index=Math.round(beat);
        float time=beat-index;
        return ease((time+.38f)/.38f)*(1-ease((time-.025f)/.495f));
    }
    static void pose(Skeleton b,float t){
        if(!enabled(b))return;
        float[] p=b.p;
        float w=reach(t),beat=tap(t-.017f)*w;
        float look=ease((t-.028f)/.118f)*(1-ease((t-.645f)/.117f));
        // Let the gaze lead. The nod lands just after the fingers. Keep the
        // quiet hand on the same side even during the arm clip's release.
        p[0]*=.38f;p[2]*=.32f;p[3]*=.28f;p[12]*=.43f;p[13]*=.50f;
        p[14]+=look*4.1f+beat*3.3f;
        p[23]-=look*.21f;p[24]+=look*.65f;
        p[15]+=.48f*w-.43f*beat;p[16]-=.22f*beat;
        p[4]=mix(p[4],6.2f,w);p[5]=mix(p[5],-45,w);
        p[6]=mix(p[6],6.4f,w);p[7]=mix(p[7],-44,w);
        p[9]=0; // Allow the normal attention blink, not two fixed winks.
    }
    static void hands(Skeleton b,float t){
        if(!enabled(b))return;
        float w=reach(t);
        if(w<=0)return;
        float beat=tap(t);
        // Lighter beats yield less without leaving a gap between the palms.
        float accent=1-.30f*ease((t-.295f)/.085f)+.20f*ease((t-.477f)/.06f)-.32f*ease((t-.618f)/.07f);
        float soft=tap(t-.010f)*accent;
        float span=b.bind.dy[LL]+b.bind.fit.wrist+b.bind.fit.palm;
        float center=b.x[CHEST],base=(b.y[UL]+b.y[UR])*.5f+span*(.505f+soft*.025f);
        // Screen-right hand supports the beat. Aim the opposite fingertips
        // just above it. Reuse the solver to retain sleeves and joint depth.
        palm(b,UR,1,w,center+span*.008f,base,87+3*soft);
        palm(b,UL,-1,w,center-span*(.022f+.024f*(1-beat)),base-span*(.252f-.180f*beat),-87+20*beat);
    }
    private static void palm(Skeleton b,int arm,int side,float weight,float x,float y,float angle){
        float reach=b.bind.fit.palm*b.size[arm+1];
        b.aimWrist(arm,side,weight,x+sin(angle)*reach,y-cos(angle)*reach,angle,.71f);
    }
}
