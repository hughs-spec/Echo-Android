package io.github.hughsspec.echo;
import android.view.*;

// Only drags and direct touches belong to the figure. Never opens a window.
final class Pocket implements View.OnTouchListener {

    interface Host {
        int region(float x,float y);
        void move(int dx,int dy);
        void save();
        void cancelDrag();
        void react(int region);
        boolean blocked();
        void contact(boolean touching);
        default boolean strokeStart(){return false;}
        default float strokeDistance(){return 0;}
        default void strokeMove(float dx){}
        default void strokeEnd(boolean cancelled){}
    }
    final Host host;final int slop;
    boolean held,drag,palm,petting;
    float guide;
    final Runnable pat=this::beginPat;
    void beginPat(){
        if(held&&!drag&&!palm&&!host.blocked()&&host.strokeStart()){
            petting=true;guide=x;
        }
    }
    final android.os.Handler timer=new android.os.Handler(android.os.Looper.getMainLooper());
    final Runnable meet=this::meet;
    int hit;
    float x,y,lastX,lastY;
    Pocket(Host owner,int threshold){host=owner;slop=threshold;}
    void meet(){
        if(!held||drag||host.blocked())return;
        palm=true;host.contact(true);
    }
    void release(){timer.removeCallbacks(pat);timer.removeCallbacks(meet);if(palm){palm=false;host.contact(false);}}
    void endPat(boolean cancelled){
        if(petting){petting=false;host.strokeEnd(cancelled);}
    }
    void cancel(){release();endPat(true);held=false;if(drag)host.cancelDrag();drag=false;}
    public boolean onTouch(View v,MotionEvent e){
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN){
            cancel();if(host.blocked())return true;
            hit=host.region(e.getX(),e.getY());
            if(hit==3)timer.postDelayed(meet,380);
            if(hit==11)timer.postDelayed(pat,235);
            held=hit!=-2;x=lastX=e.getRawX();y=lastY=e.getRawY();
            return true;
        }
        if(!held)return true;
        if(a==MotionEvent.ACTION_CANCEL||e.getPointerCount()!=1||host.blocked()){cancel();return true;}
        float xx=e.getRawX(),yy=e.getRawY();
        if(petting){
            float reach=Math.min(slop*2.6f,Math.max(slop,host.strokeDistance()*4.5f));
            if(Math.abs(xx-x)>reach||Math.abs(yy-y)>slop*1.4f){
                endPat(true);drag=true;
            }else{
                if(Math.abs(xx-guide)>=Math.max(slop*.40f,host.strokeDistance())){host.strokeMove(xx-guide);guide=xx;}
                if(a==MotionEvent.ACTION_UP){endPat(false);cancel();}
                return true;
            }
        }
        if(Math.hypot(xx-x,yy-y)>slop){drag=true;release();}
        if(drag){
            // Keep the remainder so even tiny high-frequency movements add up.
            int dx=Math.round(xx-lastX),dy=Math.round(yy-lastY);
            if(dx!=0||dy!=0){host.move(dx,dy);lastX+=dx;lastY+=dy;}
        }
        if(a==MotionEvent.ACTION_UP){
            if(drag){drag=false;host.save();}
            else if(!palm&&e.getEventTime()-e.getDownTime()<500)host.react(hit);
            cancel();
        }
        return true;
    }
}
