package io.github.hughsspec.echo;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** One TTS connection. The session owns timeouts, focus, interruption and retry. */
final class DeviceSpeech implements RoleSpeech.Engine {
    private final TextToSpeech tts;
    private final UtteranceProgressListener events;
    private String name;
    private boolean japanese,closed;

    DeviceSpeech(Context app,String enginePackageOrNull,TextToSpeech.OnInitListener init,
                 UtteranceProgressListener events){
        this(enginePackageOrNull==null?new TextToSpeech(app,init):
             new TextToSpeech(app,init,enginePackageOrNull),events);
    }

    DeviceSpeech(TextToSpeech device,UtteranceProgressListener events){
        tts=device;this.events=events;
    }

    // A user-selected default is handled first. Only preinstalled system TTS
    // services are eligible for an automatic alternate, never arbitrary apps.
    @SuppressWarnings("deprecation")
    static List<String> alternatives(Context app){
        List<String> result=new ArrayList<>();
        try{
            String current=Settings.Secure.getString(app.getContentResolver(),Settings.Secure.TTS_DEFAULT_SYNTH);
            Intent intent=new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE);
            List<ResolveInfo> services=app.getPackageManager().queryIntentServices(intent,PackageManager.MATCH_SYSTEM_ONLY);
            if(services!=null)for(ResolveInfo row:services){
                ServiceInfo service=row==null?null:row.serviceInfo;
                if(service==null||!service.enabled||!service.exported)continue;
                ApplicationInfo provider=service.applicationInfo;
                if(provider==null||!provider.enabled||(provider.flags&ApplicationInfo.FLAG_SYSTEM)==0)continue;
                String id=service.packageName;
                if(id==null||id.isEmpty()||!id.equals(provider.packageName)||id.equals(current)||result.contains(id))continue;
                result.add(id);
                if(result.size()==2)break;
            }
        }catch(RuntimeException unavailable){/* Package visibility can be more restrictive on managed profiles. */}
        return result;
    }

    private Voice current(){
        try{
            Voice voice=tts.getVoice();
            return SpeechStyle.installed(voice,japanese)?voice:null;
        }catch(RuntimeException unavailable){return null;}
    }

    private boolean selected(){
        if(closed||name==null)return false;
        Voice voice=current();
        return voice!=null&&name.equals(voice.getName());
    }

    private Voice negotiate(SpeechStyle style){
        List<Voice> catalog=new ArrayList<>();
        try{
            Set<Voice> advertised=tts.getVoices();
            if(advertised!=null)catalog.addAll(advertised);
        }catch(RuntimeException unavailable){/* Some vendors only expose the current voice. */}
        Voice active=current();
        for(int attempt=0;attempt<4&&!catalog.isEmpty();attempt++){
            Voice choice=style.choose(catalog);
            if(choice==null)break;
            if(active!=null&&choice.getName().equals(active.getName()))return active;
            catalog.remove(choice);
            try{tts.setVoice(choice);}catch(RuntimeException stale){/* Recheck the actual voice below. */}
            active=current();
            if(active!=null&&choice.getName().equals(active.getName()))return active;
        }
        // Some engines report an empty catalogue or cannot switch. A verified
        // current offline voice in the requested language is still usable.
        return active;
    }

    public boolean configure(SpeechStyle style,AudioAttributes attrs){
        if(closed)return false;
        name=null;japanese=style.japanese;
        Voice verified=negotiate(style);
        if(verified==null||tts.setAudioAttributes(attrs)!=TextToSpeech.SUCCESS||
           tts.setOnUtteranceProgressListener(events)!=TextToSpeech.SUCCESS)return false;
        name=verified.getName();
        phrase(style.pitch,style.rate);
        return selected();
    }

    public void phrase(float pitch,float rate){
        if(closed||name==null)return;
        // Tuning is optional. Unsupported pitch must not suppress speech
        // or prevent an independent attempt at changing speed.
        try{tts.setPitch(pitch);}catch(RuntimeException ignored){}
        try{tts.setSpeechRate(rate);}catch(RuntimeException ignored){}
    }

    public boolean play(String text,String id){
        return selected()&&tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,id)==TextToSpeech.SUCCESS;
    }

    public void close(){
        if(closed)return;
        closed=true;name=null;
        try{tts.stop();}finally{tts.shutdown();}
    }
}
