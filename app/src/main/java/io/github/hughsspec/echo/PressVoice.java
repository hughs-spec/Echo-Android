package io.github.hughsspec.echo;

import android.os.*;

import android.view.*;


// A physical press owns one recognition session. No result may commit until lift.
final class PressVoice implements View.OnTouchListener {
    interface Host {
        boolean available();
        void light(boolean active);
        default void captureReady(){}
        void hint(String text);
        void submit(String text);
        default void voiceUnavailable(){
            hint(this instanceof android.content.Context&&Lang.ja((android.content.Context)this)
                ?"Echo にマイクの使用を許可してください。":"请先允许 Echo 使用麦克风。");
        }
        default void captureProblem(String message){hint(message);}
    }
    interface Engine {
        void listen(PressVoice owner,int id);
        void stop();
        void close();
    }
    final Handler h=new Handler(Looper.getMainLooper());
    final Host host;final Engine engine;
    final float range;
    boolean down,listening,waiting,stoppedSpeech,japanese;
    int session;
    float x,y;
    String text="";
    final Runnable begin=this::begin,timeout=()->abort(japanese?"時間切れのため送信しませんでした。":"语音超时，未发送");
    PressVoice(Host owner,Engine engine,float density){this.host=owner;this.engine=engine;range=density*42;}
    boolean current(int id){return session==id&&listening;}
    boolean working(){return down||listening;}
    void begin(){
        if(!down||listening)return;
        if(!host.available()){reset();host.voiceUnavailable();return;}
        listening=true;host.light(true);host.hint(japanese?"マイクを起動中…":"正在打开麦克风…");h.postDelayed(timeout,30000);
        try{engine.listen(this,session);}catch(RuntimeException e){abort(japanese?"マイクの権限を確認してください。":"麦克风不可用，请检查语音权限");}
    }
    void result(int id,String value){
        if(!current(id))return;
        text=value==null?"":value.trim();
        if(text.isEmpty()){failed(id,japanese?"聞き取れなかったため送信しませんでした。":"没听清，未发送");return;}
        if(down){host.hint(japanese?"離して送信 · 上にスワイプでキャンセル":"已听清，松开发送 · 上滑取消");return;}
        if(!waiting)return;
        String line=text;boolean ok=host.available();
        reset();
        if(!ok)host.hint(japanese?"キャンセルしました":"已取消");else if(line.length()>600)host.hint(japanese?"音声が長すぎるため送信しませんでした。":"语音过长，未发送");else host.submit(line);
    }
    void captureProblem(int id,String msg){if(current(id)){reset();host.captureProblem(msg);}}
    void failed(int id,String msg){if(current(id))abort(msg);}
    void reset(){
        session++;down=listening=waiting=false;text="";
        h.removeCallbacks(begin);h.removeCallbacks(timeout);host.light(false);
        try{engine.close();}catch(RuntimeException ignored){}
    }
    void abort(String msg){reset();if(msg!=null)host.hint(msg);}
    boolean outside(MotionEvent e){return Math.abs(e.getRawX()-x)>range*1.6f||e.getRawY()<y-range||e.getRawY()>y+range*1.6f;}
    public boolean onTouch(View v,MotionEvent e){
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN){
            stoppedSpeech=RoleSpeech.live();
            RoleSpeech.stop(); // interrupt playback before the microphone opens
            if(down){abort(japanese?"キャンセルしました":"已取消");return true;}
            if(working())return true;
            japanese=Lang.ja(engine instanceof LocalVoice?((LocalVoice)engine).app:v==null?null:v.getContext());
            session++;down=true;x=e.getRawX();y=e.getRawY();h.postDelayed(begin,240);return true;
        }
        if(!down)return true;
        if(engine instanceof LocalVoice&&Lang.ja(((LocalVoice)engine).app)!=japanese){abort(null);return true;}
        if(a==MotionEvent.ACTION_CANCEL||e.getPointerCount()!=1||outside(e)){
            abort(japanese?"キャンセルしました":"已取消");return true;
        }
        if(a==MotionEvent.ACTION_UP){
            down=false;h.removeCallbacks(begin);
            if(!listening){reset();if(!stoppedSpeech)host.hint(japanese?"長押しで話し、離して送信。日本語は文字入力のみ。":"按住说话，松开发送");return true;}
            waiting=true;host.light(false);
            if(!text.isEmpty()){result(session,text);return true;}
            host.hint(japanese?"端末内で認識中…":"正在本机识别…");h.removeCallbacks(timeout);h.postDelayed(timeout,engine instanceof LocalVoice?22000:8500);
            try{engine.stop();}catch(RuntimeException ex){abort(japanese?"認識が中断したため送信しませんでした。":"识别中断，未发送");}
        }
        return true;
    }
}
