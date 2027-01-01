package io.github.hughsspec.echo;

import android.graphics.Canvas;

// A task can finish between frames. Only the current beat is drawn, never a
// queue of reactions to obsolete results. No prompt, source or text lives here.
final class ReadingBeat {
    static final int START=1, AGAIN=2, FOUND=3, ANSWER=4, UNSURE=5;
    private final Sprite s;
    int phase;
    private int bindUntil;
    private boolean lookRight;
    ReadingBeat(Sprite actor){s=actor;}
    void clear(){phase=bindUntil=0;}

    void begin(int next,long now,boolean inward){
        // Someone asked a follow-up before the page had settled. Keep the
        // wrists on the book until it closes; add only the new response.
        if(phase!=0&&s.performance.equals("book")&&now-s.startEffect<s.clipMillis&&next!=START){
            if(next==AGAIN)return;
            phase=next;
            bindUntil=s.clipMillis;
            s.duration=bindUntil+(next==UNSURE?1970:1280);
            s.end=s.startEffect+s.duration;
            s.invalidate();
            return;
        }
        boolean book=next==FOUND&&s.role.skin.resolve("book").equals("book");
        String scene=book?"book":next==UNSURE?"curious":"look";
        if(!s.role.skin.resolve(scene).equals(scene))return;
        int ms=book?s.role.skin.duration(scene)*3/4:
               next==UNSURE?2270:next==ANSWER?1940:next==AGAIN?1480:1850;
        s.startScene(scene,now,ms,false,false,0);
        if(!scene.equals(s.performance))return;
        phase=next;
        bindUntil=book?ms:0;
        lookRight=inward;
    }

    boolean draw(Canvas canvas,long elapsed,long now){
        if(phase==0||elapsed<bindUntil)return false; // normal book art, page turn and hand IK
        float t=Skeleton.pin((elapsed-bindUntil)/(float)(s.duration-bindUntil),0,1);
        String key;
        boolean flip=false;
        if(phase==UNSURE){
            key="wonder";
            flip=lookRight;
        }else if(phase==AGAIN||bindUntil!=0||phase==ANSWER&&t>=.59f){
            // The listening clip normally holds its final pose for the mic.
            // Release it here after a small acknowledgement toward the user.
            key="listen";
            if(phase==ANSWER&&bindUntil==0)t=(t-.59f)/.41f;
            t=.75f*Skeleton.ease(t/.5f)*(1-Skeleton.ease((t-.68f)/.32f));
        }else{
            key="glance";
            if(phase==ANSWER)t/=.59f;
            flip=phase==START?!lookRight:lookRight;
        }
        return s.bones.play(canvas,key,t,now,flip,false);
    }
}
