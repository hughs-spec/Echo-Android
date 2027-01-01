package io.github.hughsspec.echo;

import android.content.*;
import android.os.*;
import android.media.*;
import java.util.*;
import java.util.concurrent.*;
import com.k2fsa.sherpa.onnx.*;

// Streaming here means a queue in RAM. There is no audio file, socket, or
// dependency on a system RecognitionService. Only a completed turn can commit.
final class LocalVoice implements PressVoice.Engine {
    static final int RATE=16000;
    static final ExecutorService capture=Executors.newSingleThreadExecutor();
    static final ExecutorService decode=Executors.newSingleThreadExecutor();
    static final short[] END=new short[0];

    final Context app;
    Run active;
    // Process-local, changed on the main thread only. Retrying merely arms the
    // next explicit press; it never opens the microphone or reuses old audio.
    static volatile boolean safeMode,retryPending,bilingualConfirmed;
    static void fallback(){
        safeMode=true;retryPending=false;bilingualConfirmed=false;
    }
    static boolean requestRetry(){
        if(!safeMode)return false;
        safeMode=false;retryPending=true;
        return true;
    }
    static void recognized(boolean basic,boolean dual){
        if(basic||safeMode)return;
        retryPending=false;bilingualConfirmed=dual;
    }
    LocalVoice(Context c){app=c.getApplicationContext();}
    final class Run implements ServiceConnection {
        final CountDownLatch bound=new CountDownLatch(1);
        volatile Messenger worker;
        boolean registered;
        final Messenger replies=new Messenger(new Handler(Looper.getMainLooper(),this::receive));
        boolean receive(Message m){
            if(!cancel&&owner.current(id)){
                if(japanese!=Lang.ja(app)){owner.abort(null);return true;}
                String words=m.getData().getString("text","");
                if(m.what==SpeechWorker.PARTIAL&&owner.down)hint(partial(words,basic,japanese));
                if(m.what==SpeechWorker.DONE&&lift){
                    Roles.Role current=Roles.current(app);
                    boolean sameRole=current.id==speaker&&speaker==ChatPortrait.mode(app);
                    String line=normalize(words,sameRole?current:null,basic);
                    if(!line.isEmpty())recognized(basic,m.getData().getBoolean("dual"));
                    owner.result(id,line);
                }
                if(m.what==SpeechWorker.DUAL_ERROR){
                    fallback();
                    fail(japanese?"中国語・英語の認識に失敗し、送信しませんでした。次回は中国語のみです。設定から再試行できます。":"双语识别失败，这句没发送。下次按住说普通话，可在设置中重试双语。");
                }else if(m.what==SpeechWorker.ERROR){
                    fallback();
                    fail(japanese?"認識できず送信しませんでした。長押しして中国語で話してください。":"识别未完成，这句没发送。请再按住说普通话。");
                }
            }
            return true;
        }
        public void onServiceConnected(ComponentName name,IBinder service){
            if(!cancel)worker=new Messenger(service);
            bound.countDown();
        }
        public void onServiceDisconnected(ComponentName name){lost();}
        public void onBindingDied(ComponentName name){lost();}
        public void onNullBinding(ComponentName name){lost();}
        void lost(){
            bound.countDown();if(cancel||!owner.current(id))return;
            fallback();fail(japanese?"認識が中断し、送信しませんでした。次回は中国語で話してください。設定から再試行できます。":"语音服务已中断，这句没发送。下次按住说普通话，可在设置中重试。");
        }
        void send(int what,short[] pcm)throws RemoteException{
            Message msg=Message.obtain(null,what);msg.replyTo=replies;
            if(pcm!=null)msg.getData().putShortArray("pcm",pcm);
            if(what==SpeechWorker.BEGIN)msg.getData().putBoolean("simple",basic);
            worker.send(msg);
        }
        final boolean basic=safeMode,japanese=Lang.ja(app);
        final int speaker=ChatPortrait.mode(app);
        final PressVoice owner;
        final int id;
        final BlockingQueue<short[]> blocks=new LinkedBlockingQueue<>(400);
        volatile boolean lift,cancel;
        Run(PressVoice v,int i){owner=v;id=i;}
        void hint(String text){owner.h.post(()->{if(!cancel&&owner.current(id)&&owner.down)owner.host.hint(text);});}
        void blocked(String text){
            cancel=true;
            owner.h.post(()->owner.captureProblem(id,text));
        }
        void fail(String text){
            cancel=true;
            owner.h.post(()->owner.failed(id,text));
        }
    }
    public void listen(PressVoice owner,int id){
        close();
        Run r=active=new Run(owner,id);
        r.registered=app.bindService(new Intent(app,SpeechWorker.class),r,Context.BIND_AUTO_CREATE);
        if(!r.registered){r.lost();return;}
        capture.execute(()->record(r));
    }
    public void stop(){if(active!=null)active.lift=true;}
    public void close(){
        Run r=active;active=null;
        if(r!=null){
            r.cancel=true;r.blocks.clear();r.blocks.offer(END);r.bound.countDown();
            if(r.registered){r.registered=false;app.unbindService(r);}
        }
    }
    private AudioRecord open(){
        if(app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED)return null;
        int min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        for(int src:new int[]{MediaRecorder.AudioSource.MIC,MediaRecorder.AudioSource.VOICE_RECOGNITION}){
            AudioRecord a=null;
            try{
                a=new AudioRecord(src,RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(16384,min*2));
                if(a.getState()==AudioRecord.STATE_INITIALIZED){
                    a.startRecording();
                    if(a.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)return a;
                }
            }catch(RuntimeException ignored){}
            if(a!=null)a.release();
        }
        return null;
    }
    // Translate the worker's UI suffix, never the transcript or final submission.
    static String partial(String words,boolean basic,boolean japanese){
        if(!japanese)return (basic?"普通话 · ":"")+words;
        String suffix="\n松开发送 · 上滑取消";
        if(words.endsWith(suffix))words=words.substring(0,words.length()-suffix.length());
        return (basic?"中国語 · ":"")+words+"\n離して送信 · 上にスワイプでキャンセル";
    }
    static String check(int count,int peak){return check(count,peak,false);}
    static String check(int count,int peak,boolean japanese){
        if(count<RATE/5)return japanese?"短すぎて聞き取れません。マイクの準備ができたら話し、離して送信してください。":"说得太短啦。等到「在听」再说，松开发送。";
        if(peak<=2)return japanese?"録音できません。端末のマイク設定を確認するか、Echo の入力欄の横にあるマイクを長押ししてください。":"没录到声音。请打开系统麦克风开关，或回到 Echo 长按输入框旁的麦克风。";
        if(peak<48)return japanese?"声が小さいようです。少し近づいて話してください。":"声音太轻了，靠近一点再说吧。";
        return null;
    }
    void record(Run r){
        AudioRecord source=null;
        try{
            if(r.cancel)return;
            if(r.lift){r.fail(check(0,0,r.japanese));return;}
            source=open();
            if(source==null){r.blocked(r.japanese?"マイクを起動できません。通話や録音を終了してから Echo でお試しください。":"麦克风未能启动。请结束通话或录音，回到 Echo 再试。");return;}
            boolean dual=r.japanese&&!r.basic&&VoicePack.installed(VoicePack.root(app));
            r.owner.h.post(()->{
                if(!r.cancel&&r.owner.current(r.id)&&r.owner.down){
                    r.owner.host.captureReady();
                    r.owner.host.hint(r.japanese?(dual?"中国語・英語":"中国語")+"でどうぞ。離して送信 · 上にスワイプでキャンセル"
                        :r.basic?"在听普通话，松开发送 · 上滑取消":"在听，松开发送 · 上滑取消");
                }
            });
            decode.execute(()->recognize(r));
            int total=0,peak=0;
            while(!r.lift&&!r.cancel&&total<30*RATE){
                short[] b=new short[1600];
                int n=source.read(b,0,b.length,AudioRecord.READ_BLOCKING);
                if(n<=0){r.blocked(r.japanese?"録音が中断しました。指を離してもう一度お試しください。":"录音中断了，请松开再试。");return;}
                for(int i=0;i<n;i++)peak=Math.max(peak,Math.abs((int)b[i]));
                total+=n;
                if(!r.blocks.offer(n==b.length?b:Arrays.copyOf(b,n))){r.fail(r.japanese?"音声が長すぎるため送信しませんでした。":"语音太长，没发出去。");return;}
            }
            String problem=check(total,peak,r.japanese);
            if(!r.cancel&&problem!=null){
                if(total>=RATE/5&&peak<=2)r.blocked(problem);else r.fail(problem);
            }
        }catch(RuntimeException e){r.blocked(r.japanese?"録音できません。Echo の画面でお試しください。":"录音未成功，请在 Echo 内再试。");}
        finally{
            if(source!=null){try{source.stop();}catch(Exception ignored){}source.release();}
            r.blocks.offer(END);
        }
    }
    static OnlineRecognizerConfig config(){
        OnlineRecognizerConfig cfg=new OnlineRecognizerConfig();
        cfg.setDecodingMethod("modified_beam_search");
        cfg.setHotwordsFile("asr/words.txt");cfg.setHotwordsScore(1.5f);
        cfg.setEnableEndpoint(false);cfg.getFeatConfig().setSampleRate(RATE);cfg.getFeatConfig().setFeatureDim(80);
        OnlineModelConfig mc=cfg.getModelConfig();
        mc.setProvider("cpu");mc.setModelType("zipformer");mc.setModelingUnit("cjkchar");
        mc.setNumThreads(2);mc.setTokens("asr/tokens.txt");
        OnlineTransducerModelConfig t=mc.getTransducer();
        t.setEncoder("asr/encoder.onnx");t.setDecoder("asr/decoder.onnx");t.setJoiner("asr/joiner.onnx");
        return cfg;
    }
    // The fallback decoder sometimes confuses both the name and the verb.
    // Demand that exact pair. A real name + “开放了” can be a plain statement.
    static String address(String line,Roles.Role speaker,boolean basic){
        CastNames catalog=CastNames.catalog;
        if(line.length()>80)return line;
        for(Map.Entry<String,String> e:catalog.phonetic.entrySet()){
            String alias=e.getKey();
            if(!line.startsWith(alias)||line.equals(alias))continue;
            if(catalog.names.containsKey(alias.toLowerCase(Locale.ROOT)))continue;
            if(speaker!=null&&!speaker.name.equals(e.getValue()))return line;
            Roles.Role role=catalog.names.get(e.getValue().toLowerCase(Locale.ROOT));
            if(role==null)continue;
            org.json.JSONArray cues=role.dialogue.optJSONArray("voiceMealCues");
            if(cues==null)continue;
            String rest=line.substring(alias.length());
            for(int i=0;i<cues.length();i++){
                String cue=cues.optString(i);
                if(cue.isEmpty()||!rest.contains(cue))continue;
                if(basic&&role==speaker&&role.allowed[Roles.EAT]&&rest.replaceFirst("[。！!]+$","").equals(cue))
                    return role.name+"开饭了";
                return line; // discussion, question or quote — keep the original name
            }
        }
        return CastNames.heard(line);
    }
    static String normalize(String words){return normalize(words,null,false);}
    static String normalize(String words,Roles.Role speaker,boolean basic){
        if(LocalPrivacy.reserved(words))return words.trim();
        String s=words.trim().replaceAll("(?<=[一-龥]) +(?=[一-龥])","");
        s=s.replaceAll("(?i)\\bchat\\s*g\\s*p\\s*t\\b","ChatGPT").replaceAll("(?i)\\bdeep\\s*seek\\b","DeepSeek");
        if(s.matches("^(?:今天|明天|后天|昨天)(?:是)?(?:星期|礼拜|周)$"))return s+"几";
        // Only descriptions of a pet, never arbitrary dictation or file names.
        if(s.contains("捉宠")&&s.matches("(?i)(?:echo|你|她|它|这|那)\\s*(?:是|就是|真是)(?:一个|一只|我的)?(?:(?:非常|真|很|超|最|挺)?(?:可爱|有趣|好玩|聪明|漂亮)的?)?捉宠[啊呀啦吗呢]?[。？！!?]*"))
            s=s.replace("捉宠","桌宠");
        return address(s,speaker,basic);
    }
    static float[] convert(short[] pcm){
        float[] samples=new float[pcm.length];
        for(int i=0;i<pcm.length;i++)samples[i]=pcm[i]*(1f/32768);
        return samples;
    }
    void recognize(Run r){
        try{
            if(!r.bound.await(8,TimeUnit.SECONDS)||r.worker==null){
                if(!r.cancel)r.fail(r.japanese?"音声認識を開始できません。指を離してもう一度お試しください。":"语音服务没有启动，请松开再试。");return;
            }
            if(r.cancel)return;
            r.send(SpeechWorker.BEGIN,null);
            while(!r.cancel){
                short[] b=r.blocks.poll(35,TimeUnit.SECONDS);
                if(r.cancel)return;
                if(b==null){r.fail(r.japanese?"時間切れのため送信しませんでした。":"语音超时，未发送。");return;}
                if(b==END){r.send(SpeechWorker.END,null);return;}
                r.send(SpeechWorker.BLOCK,b);
            }
        }catch(Exception e){r.owner.h.post(r::lost);}
    }
}
