package io.github.hughsspec.echo;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;
import java.io.File;
import java.util.Arrays;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Mandarin fallback for an installed, verified voice pack. The same serial
 * worker loads, uses and destroys native handles, even across interruptions.
 * No worker stays alive when idle. No audio files are written. */
final class PackSpeech implements RoleSpeech.Engine {
    private static final Executor QUEUE=new ThreadPoolExecutor(0,1,1,TimeUnit.SECONDS,
        new LinkedBlockingQueue<>(),r->new Thread(r,"EchoOfflineVoice"));
    interface Synth {
        GeneratedAudio generate(String text,int speaker,float rate);
        void release();
    }
    interface Output {
        void render(short[] pcm,int hz,AudioAttributes attrs,BooleanSupplier cancelled,
                    Runnable started)throws InterruptedException;
    }
    private final Executor queue;
    private final Output output;
    private final UtteranceProgressListener events;
    private Synth model; // serial worker only
    private volatile boolean closed,ready;
    private AudioAttributes attrs;
    private int speaker;
    private float pitch,rate;

    PackSpeech(Context app,TextToSpeech.OnInitListener init,UtteranceProgressListener events){
        this(QUEUE,()->ReaderPack.verified(app)?new Vits(ReaderPack.root(app)):null,PackSpeech::render,init,events);
    }
    PackSpeech(Executor queue,Supplier<Synth> loader,Output output,
               TextToSpeech.OnInitListener init,UtteranceProgressListener events){
        this.queue=queue;this.output=output;this.events=events;
        queue.execute(()->{
            if(closed)return;
            try{model=loader.get();ready=model!=null;}
            catch(RuntimeException|LinkageError|OutOfMemoryError unavailable){ready=false;}
            if(!closed)init.onInit(ready?TextToSpeech.SUCCESS:TextToSpeech.ERROR);
        });
    }

    static OfflineTtsConfig config(File dir){
        OfflineTtsVitsModelConfig vits=new OfflineTtsVitsModelConfig();
        vits.setModel(path(dir,"model.onnx"));
        vits.setTokens(path(dir,"tokens.txt"));
        vits.setLexicon(path(dir,"lexicon.txt"));
        OfflineTtsModelConfig model=new OfflineTtsModelConfig();
        model.setVits(vits);model.setNumThreads(2);model.setDebug(false);model.setProvider("cpu");
        OfflineTtsConfig config=new OfflineTtsConfig();
        config.setModel(model);
        config.setRuleFsts(path(dir,"phone.fst")+","+path(dir,"date.fst")+","+path(dir,"number.fst"));
        return config;
    }
    private static String path(File dir,String name){
        File file=new File(dir,name);
        if(!file.isFile()||file.length()<=0)throw new IllegalStateException("Incomplete voice pack");
        return file.getAbsolutePath();
    }
    private static final class Vits implements Synth {
        private final OfflineTts tts;
        Vits(File dir){tts=new OfflineTts(null,config(dir));}
        public GeneratedAudio generate(String text,int speaker,float rate){
            if(speaker<0||speaker>=tts.numSpeakers())throw new IllegalArgumentException("Invalid speaker");
            return tts.generate(text,speaker,rate);
        }
        public void release(){tts.release();}
    }

    public boolean configure(SpeechStyle style,AudioAttributes attributes){
        attrs=null;
        if(!ready||closed||style.japanese||attributes==null)return false;
        speaker=ReaderPack.speaker(style);
        if(speaker<0)return false;
        attrs=attributes;phrase(style.pitch,style.rate);return true;
    }
    public void phrase(float pitch,float rate){
        this.pitch=Math.max(.78f,Math.min(1.32f,pitch));
        this.rate=Math.max(.78f,Math.min(1.24f,rate));
    }
    public boolean play(String text,String id){
        if(closed||!ready||attrs==null||text==null||text.trim().isEmpty()||id==null)return false;
        final AudioAttributes route=attrs;
        final int voice=speaker;
        // Resampling changes pitch and speed together. Compensate the tempo
        // at synthesis time to retain the character's intended speaking rate.
        final float tone=pitch,speed=rate/tone;
        queue.execute(()->speak(text,id,voice,speed,tone,route));
        return true;
    }
    private void speak(String text,String id,int voice,float speed,float tone,AudioAttributes route){
        if(closed)return;
        short[] pcm=null;
        float[] samples=null;
        boolean ok=false;
        try{
            GeneratedAudio audio=model.generate(text,voice,speed);
            if(closed||audio==null)return;
            int sampleRate=audio.getSampleRate();
            samples=audio.getSamples();
            if(samples==null||sampleRate<8000||sampleRate>48000||
               samples.length<sampleRate/25||samples.length>sampleRate*30)return;
            float peak=0;
            for(float v:samples){
                if(!Float.isFinite(v))return;
                peak=Math.max(peak,Math.abs(v));
            }
            if(closed||peak<.00025f)return;
            // Quiet voices in this 8 kHz pack need modest gain. Never touch
            // the user's volume. Leave headroom at the top of each utterance.
            float gain=Math.min(2.5f,.9f/peak);
            pcm=new short[samples.length];
            for(int i=0;i<pcm.length;i++)pcm[i]=(short)Math.round(samples[i]*gain*32767);
            output.render(pcm,Math.round(sampleRate*tone),route,()->closed,()->{
                if(!closed)events.onStart(id);
            });
            ok=true;
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();
        }catch(RuntimeException|LinkageError|OutOfMemoryError unavailable){
            // The session retains the written answer and reports the error.
        }finally{
            if(samples!=null)Arrays.fill(samples,0f);
            if(pcm!=null)Arrays.fill(pcm,(short)0);
            if(!closed){
                if(ok)events.onDone(id);else events.onError(id,TextToSpeech.ERROR_SYNTHESIS);
            }
        }
    }
    // Each bounded sentence has one mono buffer. Start and completion are
    // reported from actual playback progress, never just the successful write.
    private static void render(short[] pcm,int hz,AudioAttributes attrs,BooleanSupplier cancelled,
                               Runnable started)throws InterruptedException{
        AudioFormat format=new AudioFormat.Builder().setSampleRate(hz)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build();
        AudioTrack track=new AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length*2).build();
        try{
            if(cancelled.getAsBoolean())return;
            if(track.write(pcm,0,pcm.length)!=pcm.length||track.getState()!=AudioTrack.STATE_INITIALIZED)
                throw new IllegalStateException("Audio buffer unavailable");
            if(cancelled.getAsBoolean())return;
            track.play();
            boolean playing=false;
            long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(1800L+1000L*pcm.length/hz);
            while(!cancelled.getAsBoolean()){
                long head=Integer.toUnsignedLong(track.getPlaybackHeadPosition());
                if(head>0&&!playing){started.run();playing=true;}
                if(head>=pcm.length)return;
                if(System.nanoTime()>=deadline)throw new IllegalStateException("Playback stalled");
                Thread.sleep(12);
            }
        }finally{
            try{if(track.getPlayState()==AudioTrack.PLAYSTATE_PLAYING)track.pause();}
            finally{track.release();}
        }
    }
    public void close(){
        if(closed)return;
        closed=true;
        queue.execute(()->{
            Synth old=model;model=null;
            if(old!=null)try{old.release();}catch(RuntimeException|LinkageError ignored){}
        });
    }
}
