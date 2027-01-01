package io.github.hughsspec.echo;

import android.os.SystemClock;

// Resize the actual overlay, not a transformed drawing inside a full-size
// touch target. The sprite and its hit tester always see the same aspect.
final class EdgeDock implements Runnable {
    final FloatPet s;
    EdgeDock(FloatPet host){s=host;}
    private float scale=1,from=1,to=1;
    private long start;
    private int duration,departSide,homeY=-1,returnY=-1;
    private boolean moving;

    private float desired(){
        if(s.wall==0||ChatPortrait.fixed(s))return 1;
        double ratio=s.sprite.role.sheet.optDouble("edgeScale",.8);
        return (float)Math.max(.65,Math.min(1,ratio));
    }
    // Measure the undocked drawing stage once. For peeking characters only
    // the viewport moves, even if the settings rail already caps the stage.
    int available(int rail){
        int full=Math.min(s.naturalHeight,Math.max(s.dp(46),s.room()-s.button.height-s.dp(12)));
        if(rail!=0)full=Math.min(full,Math.max(1,(Math.abs(rail)-s.dp(10))*s.naturalHeight/s.naturalWidth));
        return full;
    }
    int heightFor(int rail){
        int full=available(rail);
        Skeleton b=s.sprite.bones;
        if(b.ink!=null||b.costume!=null&&b.costume.window.enabled)
            return Math.max(1,Math.round(full*scale));
        return Math.min(full,Math.round(s.naturalHeight*scale));
    }
    void stop(){
        s.h.removeCallbacks(this);moving=false;departSide=0;homeY=returnY=-1;
    }
    void reset(){
        stop();scale=desired();
    }
    private void animate(float target){
        if(moving&&target==to&&!s.hidden)return;
        s.h.removeCallbacks(this);
        from=scale;to=target;
        moving=from!=to;
        if(!moving||s.hidden){
            scale=target;moving=false;
            if(!s.hidden&&returnY>=0)layout();
            return;
        }
        start=SystemClock.uptimeMillis();
        duration=target<from?352:256;
        s.h.postDelayed(this,16);
    }
    void settle(){settle(-1);}
    void settle(int y){
        // A cancelled pull from the lower edge can only recover its original
        // Y as the expanding view shrinks back to its docked height.
        departSide=0;returnY=y;
        animate(desired());
    }
    // Growth alone must not cross the 10dp snap threshold after a short
    // drag. Moving the finger back into that band still docks as usual.
    int freeX(int w){
        int x=s.pos.x+s.pos.width/2-w/2,lo=0,hi=s.width-w;
        int snap=s.dp(10);
        if(w>s.pos.width&&s.pos.x>snap&&s.pos.x+s.pos.width<s.width-snap&&hi>=2*(snap+1)){
            lo=snap+1;hi-=snap+1;
        }
        return Math.max(lo,Math.min(x,hi));
    }
    // DeskWalk plans its path at natural size. Expand during the notice
    // pose, keeping the original edge flush; never persist an excursion.
    int walkX(){
        return s.wall<0?0:s.wall>0?s.width-s.naturalWidth:freeX(s.naturalWidth);
    }
    int walkY(){return DeskWalk.clamp(s.pos.y,s.height-s.naturalHeight-s.button.height-s.dp(12));}
    void leave(){
        homeY=s.pos.y;returnY=-1;departSide=s.wall;
        animate(1);
    }
    void returned(){
        departSide=0;returnY=s.wall==0?-1:homeY;homeY=-1;
        animate(desired());
    }
    private void layout(){
        int h=heightFor(s.rail),w=Math.max(1,Math.round((float)s.naturalWidth*h/s.naturalHeight));
        if(h==s.pos.height&&w==s.pos.width&&returnY<0){s.sprite.invalidate();return;}
        int x=freeX(w);
        s.pos.width=w;s.pos.height=h;
        int side=departSide==0?s.wall:departSide;
        if(side!=0)s.pos.x=side<0?0:s.width-w;
        else if(s.rail!=0&&!s.touch.drag&&!s.sprite.striding)
            s.pos.x=(s.rail<0?0:s.width-s.rail)+(Math.abs(s.rail)-w)/2;
        else s.pos.x=x;
        if(returnY>=0)s.pos.y=returnY;
        s.place();
    }
    public void run(){
        if(!moving||s.hidden||!s.body.isAttachedToWindow())return;
        long now=SystemClock.uptimeMillis();
        // Do not move the microphone under a resting finger. A drag away
        // from the wall still expands continuously during the gesture.
        if(s.voice.down||s.gatePress||s.touch.held&&to<from){
            start+=48;s.h.postDelayed(this,48);return;
        }
        float t=Math.min(1,Math.max(0,(now-start)/(float)duration));
        scale=t>=1?to:from+(to-from)*t*t*(3-2*t);
        layout();
        if(t<1)s.h.postDelayed(this,16);
        else{moving=false;departSide=0;returnY=-1;}
    }
}
