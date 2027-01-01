package io.github.hughsspec.echo;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.*;
import android.media.*;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.function.Consumer;

// Single foreground interaction, owned by the application. Call on the main
// thread. Binder callbacks are always posted, including synchronous init errors.
final class RoleSpeech {
    private static final String KEY="readReply65";
    private static final String UNAVAILABLE="没有可用的本机中文语音，请在系统文字转语音设置里检查。";
    private static final String FAILED="系统语音暂时无法播放，仍可查看文字。";
    private static final String TIMEOUT="语音响应超时，请稍后再试。";
    private static final String MEDIA="媒体音量为零或已静音，请调高媒体音量再试。";
    private static final String RINGER="铃声处于静音或振动，已暂停自动朗读。可在设置中点试听。";
    private static final String NIGHT="22 点到次日 8 点暂停自动朗读，可在设置中点试听。";
    private static final String DND="免打扰已开启，暂停朗读。";
    private static final String DONE="已播放本机语音。";
    private static final String OFF="请先开启语音回复。";
    private static final String INTERRUPTED="已停止朗读。";
    private static String notice(boolean japanese,String text){
        if(!japanese)return text;
        switch(text){
            case MEDIA:return "メディア音量がゼロかミュートになっています。";
            case RINGER:return "マナーモード中は自動再生しません。設定で試聴できます。";
            case NIGHT:return "22 時から翌朝 8 時までは自動で読み上げません。設定で試聴できます。";
            case DND:return "おやすみモード中は読み上げを一時停止します。";
            case UNAVAILABLE:return "日本語のオフライン音声がありません。端末の読み上げ設定を確認してください。";
            case OFF:return "音声での返信をオンにしてください。";
            case INTERRUPTED:return "読み上げを停止しました。";
            case "语音响应超时，请稍后再试。":return "音声の応答がありません。しばらくしてからお試しください。";
            case "锁屏时暂停朗读。":return "画面のロック中は読み上げを休止します。";
            case "夜间或免打扰时暂停朗读。":return "夜間やおやすみモード中は読み上げを休止します。";
            case "请检查静音开关和媒体音量。":return "マナーモードとメディアの音量を確認してください。";
            case "通话或录音时暂停朗读。":return "通話中や録音中は読み上げを休止します。";
            case "其他应用正占用音频，稍后再试。":return "他のアプリが音声を使用中です。後でもう一度お試しください。";
            case "已播放本机语音。":return "端末の音声で再生しました。";
            default:return "音声を再生できません。返信は文字で確認できます。";
        }
    }
    private static Session active;
    private static int serial;
    private RoleSpeech(){}

    static boolean enabled(Context c){return c.getSharedPreferences("local",0).getBoolean(KEY,false);}
    static boolean typed(Context c){return c.getSharedPreferences("local",0).getBoolean("typed69",false);}
    static void typed(Context c,boolean value){
        c.getSharedPreferences("local",0).edit().putBoolean("typed69",value).apply();
        stop();
    }
    static void enable(Context c,boolean value){
        lastFailure="";
        c.getSharedPreferences("local",0).edit().putBoolean(KEY,value).apply();
        stop();
    }
    static int revision(){return serial;}
    static boolean live(){return active!=null;}
    static boolean previewing(){return active!=null&&active.result!=null;}
    static boolean previewStarted(){return previewing()&&active.started;}
    static void stop(){
        serial++;
        if(active!=null)active.end(INTERRUPTED);
    }
    static void speak(Context c,Roles.Role role,String reply){
        begin(c,role,reply,null,0);
    }
    static void speak(Context c,Roles.Role role,String reply,int mood){
        begin(c,role,reply,null,mood);
    }
    static void preview(Context c,Roles.Role role,Consumer<String> result){
        begin(c,role,new SpeechStyle(role,Lang.ja(c)).sample,result,0);
    }
    private static void begin(Context c,Roles.Role role,String reply,Consumer<String> result,int mood){
        stop();
        boolean japanese=Lang.ja(c);
        if(!enabled(c)){if(result!=null)result.accept(notice(japanese,OFF));return;}
        String[] lines=SpeechStyle.forPlayback(reply,japanese);
        if(lines.length==0){if(result!=null)result.accept(notice(japanese,FAILED));return;}
        Session session=new Session(c.getApplicationContext(),role,lines,result,mood);
        active=session;
        try{session.begin();}catch(RuntimeException e){session.end(FAILED);}
        if(active==session)FloatPet.speechChanged();
    }

    interface Engine {
        boolean configure(SpeechStyle style,AudioAttributes attrs);
        default void phrase(float pitch,float rate){}
        boolean play(String text,String id);
        void close();
    }
    interface Factory {
        Engine open(Context app,TextToSpeech.OnInitListener init,UtteranceProgressListener events);
    }
    private static final Factory DEVICE=(a,ready,events)->new DeviceSpeech(a,null,ready,events);
    static final Factory PACK=PackSpeech::new;
    static Factory factory=DEVICE;
    interface Routes { java.util.List<Factory> candidates(Context c,SpeechStyle style); }
    static Routes routes=(c,style)->{
        java.util.List<Factory> choices=new java.util.ArrayList<>();
        if(factory!=DEVICE){choices.add(factory);return choices;}
        choices.add(DEVICE);
        for(String name:DeviceSpeech.alternatives(c))
            choices.add((a,ready,events)->new DeviceSpeech(a,name,ready,events));
        if(!style.japanese&&ReaderPack.selected(c))choices.add(PACK);
        return choices;
    };
    private static String lastFailure="";
    private static long lastNotice=-1;
    static String feedback(Context c){
        return lastFailure.isEmpty()?"":notice(Lang.ja(c),lastFailure);
    }
    private static void report(Context c,String problem){
        long now=SystemClock.elapsedRealtime();
        boolean same=problem.equals(lastFailure);
        lastFailure=problem;
        if(same&&now>=lastNotice&&now-lastNotice<15000)return;
        lastNotice=now;
        try{android.widget.Toast.makeText(c,feedback(c),android.widget.Toast.LENGTH_LONG).show();}
        catch(RuntimeException ignored){}
    }

    private static final class Session extends UtteranceProgressListener {
        final Context app;
        final int roleId,mood;
        final Handler main=new Handler(Looper.getMainLooper());
        final SpeechStyle style;
        final AudioManager audio;
        final long created=SystemClock.elapsedRealtime();
        final BroadcastReceiver interrupt=new BroadcastReceiver(){
            public void onReceive(Context context,Intent intent){
                if(isInitialStickyBroadcast())return;
                String reason=intent.getAction();
                if(Intent.ACTION_SCREEN_OFF.equals(reason)||AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(reason))
                    end(INTERRUPTED);
                else allowed();
            }
        };
        Consumer<String> result;
        String[] lines;
        Engine engine;
        AudioFocusRequest focus;
        boolean watching,ready,granted;
        int index,intonation;
        boolean started;
        float rate;
        String token;
        java.util.List<Factory> choices;
        int cursor,attempt;
        long issued;
        long expires=created+5200;

        Session(Context app,Roles.Role role,String[] lines,Consumer<String> result,int mood){
            this.app=app;this.mood=mood;roleId=role.id;style=new SpeechStyle(role,Lang.ja(app));this.lines=lines;this.result=result;
            audio=app.getSystemService(AudioManager.class);
        }

        private String blocked(){
            if(!enabled(app))return OFF;
            if(Roles.current(app).id!=roleId||style.japanese!=Lang.ja(app))return INTERRUPTED;
            if(SystemClock.elapsedRealtime()>=expires)return "语音响应超时，请稍后再试。";
            if(!app.getSystemService(PowerManager.class).isInteractive()||
               app.getSystemService(KeyguardManager.class).isKeyguardLocked())return "锁屏时暂停朗读。";
            // A quiet spell after an emotional turn suppresses unsolicited activity,
            // never the next explicit question. Keep actual quiet hours and the user's mute.
            PetMind mind=PetMind.get(app);
            int hour=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            if(Presence.systemQuiet(mind))return DND;
            if(result==null&&(hour<8||hour>=22))return NIGHT;
            if(result==null&&mind.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis())return DND;
            if(audio==null||
               audio.isStreamMute(AudioManager.STREAM_MUSIC)||audio.getStreamVolume(AudioManager.STREAM_MUSIC)<=0)
                return MEDIA;
            if(result==null&&audio.getRingerMode()!=AudioManager.RINGER_MODE_NORMAL)return RINGER;
            if(audio.getMode()!=AudioManager.MODE_NORMAL||FloatPet.recording())return "通话或录音时暂停朗读。";
            return null;
        }
        private boolean allowed(){
            if(active!=this)return false;
            try{
                String reason=blocked();
                if(reason==null)return true;
                end(reason);
            }catch(RuntimeException e){end(FAILED);}
            return false;
        }

        private void check(){
            if(allowed())main.postDelayed(this::check,450);
        }
        private void begin(){
            if(!allowed())return;
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            filter.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
            filter.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
            if(Build.VERSION.SDK_INT>=33)app.registerReceiver(interrupt,filter,Context.RECEIVER_NOT_EXPORTED);
            else app.registerReceiver(interrupt,filter);
            watching=true;
            main.postDelayed(this::check,450);
            choices=routes.candidates(app,style);
            open(UNAVAILABLE);
        }
        private void closeEngine(){
            ++attempt;token=null;
            if(engine!=null)try{engine.close();}catch(RuntimeException ignored){}
            engine=null;
            if(granted)try{audio.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}
            granted=false;focus=null;
        }
        // At most one utterance is in flight. Invalidate the listener before
        // closing the binder: some vendors synchronously call onStop here.
        private void open(String problem){
            closeEngine();
            if(active!=this)return;
            if(index!=0||started||choices==null||cursor>=choices.size()){end(problem);return;}
            final int run=attempt;
            ready=false;
            Factory candidate=choices.get(cursor++);
            final int deadline=candidate==PACK?12000:4600;
            expires=SystemClock.elapsedRealtime()+deadline+600;
            if(!allowed())return;
            try{
                engine=candidate.open(app,status->main.post(()->{if(run==attempt)init(status);}),this);
                main.postDelayed(()->{
                    if(active==this&&run==attempt&&!ready)open(TIMEOUT);
                },deadline);
            }catch(RuntimeException failed){open(UNAVAILABLE);}
        }
        private void init(int status){
            if(ready||!allowed())return;
            ready=true;
            try{
                AudioAttributes attrs=new AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA).build();
                if(status!=TextToSpeech.SUCCESS||engine==null||!engine.configure(style,attrs)){
                    open(UNAVAILABLE);return;
                }
                if(!allowed())return;
                final int focused=attempt;
                focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs).setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(change->{if(focused==attempt&&change<0)end(INTERRUPTED);},main).build();
                granted=audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
                if(!granted){end("其他应用正占用音频，稍后再试。");return;}
                expires=SystemClock.elapsedRealtime()+28000;
                next();
            }catch(RuntimeException e){open(FAILED);}
        }
        private void next(){
            if(!allowed())return;
            try{
                token="echo-"+revision()+"-"+attempt+"-"+index;
                started=false;
                intonation=SpeechStyle.tone(lines[index],mood);
                rate=style.rate(intonation);
                engine.phrase(style.pitch(intonation),rate);
                issued=SystemClock.elapsedRealtime();
                final String current=token;
                if(!engine.play(lines[index],token)){open(FAILED);return;}
                main.postDelayed(()->{
                    if(active==this&&!started&&current.equals(token))open(TIMEOUT);
                },engine instanceof PackSpeech?8000:4800);
            }catch(RuntimeException e){open(FAILED);}
        }
        private void mark(String id,int from,int to){
            main.post(()->{
                if(active!=this||token==null||!token.equals(id))return;
                long now=SystemClock.elapsedRealtime();
                if(!started){
                    if(!allowed())return;
                    started=true;
                    if(result!=null&&index==0)FloatPet.speechChanged();
                    TalkBeat.start(FloatPet.speaker(roleId),intonation,now,
                        lines[index].codePointCount(0,lines[index].length()),rate);
                }
                if(from>=0&&from<to&&to<=lines[index].length())TalkBeat.accent(from,to,now);
            });
        }
        @Override public void onStart(String id){mark(id,-1,-1);}
        @Override public void onRangeStart(String id,int from,int to,int frame){
            if(from>=0&&to>from)mark(id,from,to);
        }
        @Override public void onDone(String id){finish(id,null);}
        @Override public void onError(String id){finish(id,FAILED);}
        @Override public void onError(String id,int error){finish(id,FAILED);}
        @Override public void onStop(String id,boolean interrupted){finish(id,INTERRUPTED);}
        private void finish(String id,String problem){
            main.post(()->{
                if(active!=this||token==null||!token.equals(id))return;
                token=null;
                if(started)TalkBeat.release(SystemClock.elapsedRealtime());
                if(problem!=null){
                    if(FAILED.equals(problem)&&!started)open(FAILED);else end(problem);
                    return;
                }
                if(engine instanceof DeviceSpeech&&!started&&SystemClock.elapsedRealtime()-issued<95){
                    open(FAILED);return;
                }
                if(++index>=lines.length)end("已播放本机语音。");
                else main.postDelayed(this::next,result!=null?style.pause:style.pause(intonation));
            });
        }
        private void end(String reason){
            if(active!=this)return;
            active=null;main.removeCallbacksAndMessages(null);
            if(started)TalkBeat.release(SystemClock.elapsedRealtime());
            FloatPet.speechChanged();
            token=null;lines=null;
            if(watching)try{app.unregisterReceiver(interrupt);}catch(RuntimeException ignored){}
            boolean backup=engine instanceof PackSpeech;
            closeEngine();
            Consumer<String> callback=result;result=null;
            if(DONE.equals(reason))lastFailure="";
            else if(!INTERRUPTED.equals(reason)&&!OFF.equals(reason)){
                if(callback==null)report(app,reason);
                else lastFailure=reason;
            }
            if(callback!=null){
                if(backup&&DONE.equals(reason))callback.accept("已使用免费中文备用包朗读。");
                else if(!style.japanese&&UNAVAILABLE.equals(reason)&&!ReaderPack.selected(app))
                    callback.accept("请在系统的文字转语音设置中安装离线中文声线，再点试听。");
                else callback.accept(notice(Lang.ja(app),reason));
            }
        }
    }
}
