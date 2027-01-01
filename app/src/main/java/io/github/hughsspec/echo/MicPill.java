package io.github.hughsspec.echo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** The window stays 48dp square. Only the ink changes during a press. */
final class MicPill extends View {
    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean held,opening,recording,warning,restore,speaking;
    final float density;
    MicPill(Context c){
        super(c);
        density=getResources().getDisplayMetrics().density;
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setTextAlign(Paint.Align.CENTER);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    void state(boolean active,boolean needsPermission){
        restore=needsPermission;
        opening=active;
        if(!active)held=warning=recording=false;
        refresh();
    }
    void ready(){
        if(!opening)return;
        opening=false;recording=true;refresh();
    }
    void finger(boolean down,float up){
        boolean near=down&&up>=24*density;
        if(down==held&&near==warning)return;
        held=down;warning=near;refresh();
    }
    void speech(boolean playing){
        if(speaking==playing)return;
        speaking=playing;refresh();
    }
    void refresh(){
        if(Lang.ja(getContext())){
            setContentDescription(speaking?(restore?"タップで読み上げを停止":"タップで読み上げを停止、長押しで次の入力")
                :restore?"タップで音声入力を再開":warning?"さらに上にスワイプでキャンセル、離すと送信"
                :recording?"録音中。離すと送信、上にスワイプでキャンセル":opening?"マイクを起動中"
                :"長押しで録音、離すと送信、上にスワイプでキャンセル。日本語は文字入力のみ");
        }else setContentDescription(speaking?(restore?"点一下停止朗读":"点一下停止朗读，按住说下一句"):restore?"点一下恢复桌宠语音":warning?"继续上滑取消，松开发送":
            recording?"在听，松开发送，上滑取消":opening?"正在打开麦克风":"按住说话，松开发送，上滑取消");
        invalidate();
    }
    @Override protected void onDraw(Canvas c){
        int saved=c.save();
        c.translate(getWidth()*.5f,getHeight()*.30f);
        float inkScale=Math.min(density, Math.min(getWidth(),getHeight())/48f);
        c.scale(inkScale,inkScale);
        boolean large=recording||opening||warning;
        float w=large?22:held?19:18,h=large?13:held?11.5f:11;
        ink.setStyle(Paint.Style.FILL);
        ink.setColor(0x18313655);
        c.drawRoundRect(-w-.5f,-h+.5f,w+.5f,h+1.5f,h+1,h+1,ink);
        ink.setColor(warning?0xfffff2f3:large?0xf5f4f5ff:held?0xf5eeefff:0xbffafbff);
        c.drawRoundRect(-w,-h,w,h,h,h,ink);
        ink.setStyle(Paint.Style.STROKE);
        ink.setColor(0xccffffff);ink.setStrokeWidth(.8f);
        c.drawRoundRect(-w+.5f,-h+.5f,w-.5f,h-.5f,h,h,ink);
        ink.setColor(warning?0xffa43650:restore?0xff915017:large?0xff5b50ab:0xff464f69);
        if(speaking){
            ink.setStyle(Paint.Style.FILL);ink.setColor(0xff6253bd);
            c.drawRoundRect(-5,-5,5,5,2.5f,2.5f,ink);
        }else if(warning){
            ink.setStrokeWidth(1.6f);
            c.drawLine(0,-5,0,5,ink);
            c.drawLine(0,-5,-4,-1,ink);c.drawLine(0,-5,4,-1,ink);
        }else if(recording){
            // Recording indicator only. No sound samples pass through this view.
            float phase=SystemClock.uptimeMillis()*.009f;
            ink.setStrokeWidth(2.5f);
            for(int i=-3;i<=3;i++){
                float amplitude=1.7f+(5.7f-1.55f*Math.abs(i))*(.6f+.4f*(float)Math.cos(phase+i*1.45));
                c.drawLine(4.4f*i,-amplitude,4.4f*i,amplitude,ink);
            }
            postInvalidateDelayed(40);
        }else if(opening){
            ink.setStyle(Paint.Style.FILL);
            for(int i=-1;i<=1;i++)c.drawCircle(i*6,0,1.5f,ink);
        }else{
            ink.setStyle(Paint.Style.FILL);
            c.drawRoundRect(-2.3f,-6.6f,2.3f,1.9f,2.3f,2.3f,ink);
            ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(1.45f);
            c.drawArc(-4.8f,-5.1f,4.8f,4.5f,0,180,false,ink);
            c.drawLine(-4.8f,-1.4f,-4.8f,-.3f,ink);c.drawLine(4.8f,-1.4f,4.8f,-.3f,ink);
            c.drawLine(0,4.5f,0,6.4f,ink);
        }
        c.restoreToCount(saved);
    }
}
