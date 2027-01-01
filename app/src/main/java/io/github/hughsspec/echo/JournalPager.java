package io.github.hughsspec.echo;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.os.Build;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

// This view contains only the lists and their empty states. Search, composition,
// voice and system back gestures keep their own touch streams.
final class JournalPager extends FrameLayout {
    final Journal home;
    final int slop,minTravel,minSpeed;
    private final int[] origin=new int[2];
    private float downX,downY;
    private long downAt;
    private boolean candidate,dragging;
    private VelocityTracker tracker;
    private ValueAnimator settle;
    int neighbor=-1;
    private int prepared;
    JournalPager(Journal home){
        super(home.getContext());this.home=home;
        ViewConfiguration cfg=ViewConfiguration.get(getContext());
        slop=cfg.getScaledTouchSlop();
        minTravel=Math.max(home.dp(28),2*slop);
        minSpeed=Math.max(home.dp(520),cfg.getScaledMinimumFlingVelocity());
        setClipChildren(true);
    }
    private boolean edge(MotionEvent e){
        if((e.getEdgeFlags()&(MotionEvent.EDGE_LEFT|MotionEvent.EDGE_RIGHT))!=0)return true;
        int left=home.dp(20),right=left;
        WindowInsets insets=getRootWindowInsets();
        if(Build.VERSION.SDK_INT>=29&&insets!=null){
            left=Math.max(left,insets.getSystemGestureInsets().left);
            right=Math.max(right,insets.getSystemGestureInsets().right);
        }
        getLocationInWindow(origin);
        float x=origin[0]+e.getX();
        return x<=left||x>=getRootView().getWidth()-right;
    }
    private void release(){
        candidate=dragging=false;
        if(tracker!=null){tracker.recycle();tracker=null;}
    }
    void reset(){
        release();
        if(settle!=null){ValueAnimator old=settle;settle=null;old.cancel();}
        neighbor=-1;prepared=0;
        for(int i=0;i<getChildCount();i++){
            View v=getChildAt(i);
            v.setTranslationX(0f);
            v.setVisibility(i==home.current?VISIBLE:INVISIBLE);
            v.setImportantForAccessibility(i==home.current?IMPORTANT_FOR_ACCESSIBILITY_AUTO:IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
    }
    void invalidatePreview(){
        prepared=0;
        if(dragging&&neighbor>=0)prepare(neighbor);
    }
    private void prepare(int index){
        int bit=1<<index;
        if((prepared&bit)!=0)return;
        home.sheets[index].populate();
        prepared|=bit;
    }
    private void start(MotionEvent e){
        reset();
        if(getWidth()==0||edge(e)||e.getPointerCount()!=1||home.voice.working())return;
        candidate=true;
        downX=e.getX();downY=e.getY();downAt=e.getEventTime();
        tracker=VelocityTracker.obtain();tracker.addMovement(e);
    }
    private boolean move(MotionEvent e){
        if(!candidate)return false;
        tracker.addMovement(e);
        float dx=e.getX()-downX,dy=e.getY()-downY;
        if(!dragging){
            if(e.getEventTime()-downAt>=ViewConfiguration.getLongPressTimeout()||
                    Math.abs(dy)>slop&&Math.abs(dx)<Math.abs(dy)*1.25f){
                release();return false;
            }
            if(Math.abs(dx)<=slop||Math.abs(dx)<Math.abs(dy)*1.25f)return false;
            dragging=true;
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        int next=home.current+(dx<0?1:-1);
        if(next<0||next>=getChildCount())next=-1;
        if(next!=neighbor){
            if(neighbor>=0)getChildAt(neighbor).setVisibility(INVISIBLE);
            neighbor=next;
            if(neighbor>=0){
                prepare(neighbor);
                getChildAt(neighbor).setVisibility(VISIBLE);
            }
        }
        float max=neighbor<0?home.dp(26):getWidth();
        float shift=neighbor<0?dx*.15f:dx;
        position(Math.max(-max,Math.min(max,shift)));
        return true;
    }
    private void position(float delta){
        getChildAt(home.current).setTranslationX(delta);
        if(neighbor>=0)getChildAt(neighbor).setTranslationX(delta+(neighbor-home.current)*getWidth());
    }
    private void finish(MotionEvent e,boolean cancel){
        if(!dragging){release();return;}
        int from=home.current;
        float delta=getChildAt(from).getTranslationX();
        boolean switchTab=false;
        if(!cancel&&neighbor>=0){
            tracker.addMovement(e);tracker.computeCurrentVelocity(1000);
            float dx=e.getX()-downX,v=tracker.getXVelocity();
            long time=e.getEventTime()-downAt;
            if(v==0&&time>0&&time<=140)v=1000*dx/time;
            float distance=dx*(from-neighbor),speed=v*(from-neighbor);
            switchTab=speed>-minSpeed&&(distance>=Math.min(home.dp(145),getWidth()*.27f)
                    ||distance>=minTravel&&speed>=minSpeed);
        }
        release();
        if(switchTab){
            int to=neighbor;neighbor=from;
            home.switchPage(to,true);
            delta+=(to-from)*getWidth();
        }
        if(Math.abs(delta)<1||!ValueAnimator.areAnimatorsEnabled()){reset();return;}
        position(delta);
        settle=ValueAnimator.ofFloat(delta,0);
        settle.setInterpolator(new DecelerateInterpolator(1.6f));
        settle.setDuration(115+Math.round(105*Math.abs(delta)/Math.max(1,getWidth())));
        settle.addUpdateListener(anim->position((float)anim.getAnimatedValue()));
        settle.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator anim){
                if(settle==anim){settle=null;reset();}
            }
        });
        settle.start();
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                boolean settling=settle!=null;
                start(e);
                // A finger stopping a slide must not also open the row under it.
                return settling;
            case MotionEvent.ACTION_MOVE:return move(e);
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:release();break;
        }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        // An empty page may have no clickable child, so track it here as well.
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE:move(e);break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:finish(e,true);break;
            case MotionEvent.ACTION_UP:finish(e,false);break;
        }
        return true;
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);
        if(w!=oldW)reset();
    }
    @Override protected void onDetachedFromWindow(){reset();super.onDetachedFromWindow();}
}
