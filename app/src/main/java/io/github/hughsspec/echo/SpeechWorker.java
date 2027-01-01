package io.github.hughsspec.echo;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import com.k2fsa.sherpa.onnx.*;
import java.util.concurrent.*;

// Private bound decoder in :speech. It has no recording logic and receives
// only 100 ms PCM blocks for a specific physical press. No disk or network.
public final class SpeechWorker extends Service {
    static final int BEGIN=1,BLOCK=2,END=3,PARTIAL=4,DONE=5,ERROR=6,DUAL_ERROR=7;
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private Messenger inbox;
    private volatile Messenger current;
    private OnlineRecognizer model;
    private OnlineStream stream;
    private int ticks;
    private boolean simple,dual;
    private String last="";
    public void onCreate(){
        super.onCreate();
        inbox=new Messenger(new Handler(Looper.getMainLooper(),this::receive));
    }
    public IBinder onBind(Intent i){return inbox.getBinder();}
    boolean receive(Message m){
        final Messenger listener=m.replyTo;
        if(listener==null||work.isShutdown())return true;
        final int kind=m.what;
        if(kind==BEGIN)current=listener;
        if(!listener.equals(current))return true;
        final short[] samples=m.getData().getShortArray("pcm");
        final boolean basic=m.getData().getBoolean("simple");
        work.execute(()->{
            if(!listener.equals(current))return;
            try{
                if(kind==BEGIN){begin(basic);return;}
                if(stream==null)return;
                if(kind==BLOCK&&samples!=null&&samples.length>0&&samples.length<=1600){
                    stream.acceptWaveform(LocalVoice.convert(samples),LocalVoice.RATE);
                    drain(listener);
                    if(++ticks%5==0){
                        String text=model.getResult(stream).getText().trim();
                        if(!text.isEmpty()&&!text.equals(last)){
                            send(listener,PARTIAL,text.substring(Math.max(0,text.length()-24))+"\n松开发送 · 上滑取消");
                            last=text;
                        }
                    }
                }else if(kind==END){
                    stream.acceptWaveform(new float[8000],LocalVoice.RATE);
                    stream.inputFinished();drain(listener);
                    String text=model.getResult(stream).getText();
                    closeStream();send(listener,DONE,text);
                }
            }catch(Exception|LinkageError|OutOfMemoryError failure){
                // A press that began in bilingual mode must never silently commit a
                // Mandarin-only interpretation. Drop this stream, never replay PCM.
                send(listener,dual?DUAL_ERROR:ERROR,"");
                closeStream();
                if(model!=null){OnlineRecognizer failed=model;model=null;failed.release();}
            }
        });
        return true;
    }
    static OnlineRecognizerConfig settings(boolean basic){
        OnlineRecognizerConfig c=LocalVoice.config();
        if(basic){c.setHotwordsFile("");c.setDecodingMethod("greedy_search");}
        if(!"cjkchar".equals(c.getModelConfig().getModelingUnit()))throw new IllegalStateException("missing Chinese modeling unit");
        return c;
    }
    void begin(boolean basic){
        closeStream();
        java.io.File folder=VoicePack.root(this);
        boolean usePack=!basic&&VoicePack.installed(folder);
        if(model!=null&&(simple!=basic||dual!=usePack)){model.release();model=null;}
        simple=basic;dual=usePack;
        if(model==null)model=dual?new OnlineRecognizer(null,VoicePack.settings(folder))
            :new OnlineRecognizer(getAssets(),settings(basic));
        stream=model.createStream("");ticks=0;last="";
        if(stream==null||stream.getPtr()==0)throw new IllegalStateException();
    }
    void drain(Messenger target){
        while(target.equals(current)&&model.isReady(stream))model.decode(stream);
    }
    void closeStream(){
        if(stream!=null){OnlineStream s=stream;stream=null;s.release();}
    }
    void send(Messenger target,int type,String text){
        if(!target.equals(current))return;
        Message m=Message.obtain(null,type);m.getData().putString("text",text);
        if(type==DONE)m.getData().putBoolean("dual",dual);
        try{target.send(m);}catch(RemoteException ignored){}
    }
    public boolean onUnbind(Intent i){
        current=null;work.execute(this::closeStream);
        return false;
    }
    public void onDestroy(){
        current=null;
        work.execute(()->{closeStream();if(model!=null){model.release();model=null;}});
        work.shutdown();super.onDestroy();
    }
}
