package io.github.hughsspec.echo;

import android.content.Context;
import android.os.SystemClock;
import java.util.regex.Pattern;

/** One-shot permission to speak the final answer of a microphone turn.
 * Only opaque UI tokens are kept here, never a view, prompt, recording or reply.
 * Dispatch and playback are both confined to the main thread. */
final class SpokenReply {
    private static final Pattern PRIVATE=Pattern.compile(
        "提醒|日程|闹钟|备忘|记住|记下|记忆|资料|文档|附件|通讯录|聊天记录|"
        +"予定|リマイン|アラーム|メモ|覚えて|記憶|資料|ファイル|添付|連絡先|会話履歴|会議中|"
        +"在开会|安静一点|不要说话|别说话|别出声|不要出声|不要读|别读|静音|不要打扰|别打扰|我想静静|让我静静|"
        +"密码|口令|凭据|验证码|激活码|账号|帐号|卡号|余额|身份证|病历|住址|"
        +"(?:passcode|password|token|api[_ -]?key|secret|account number)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern QUIET=Pattern.compile(
        "只(?:用|要)?(?:打字|发文字|文字|文本)|(?:用|改成)(?:文字|文本)(?:回答|回复|说|告诉)|"
        +"(?:别|不要|不用|无需|不许|不能|停止|不必|禁止|不想听)(?:再|给我|用|大声)?(?:朗读|念|发声|播放|读出|语音|说出来|读|出声|说话)|"
        +"(?:文字|テキスト)(?:で|だけ|のみ)|読み上げ(?:ない|を?止め|禁止|なし)|読まない|声に出さない|"
        +"静かに|黙って|話さない|しゃべらない|音声(?:なし|不要|オフ)|ミュート|"
        +"textonly|don['’]?t(?:speak|read)|donot(?:speak|read)|noaudio|novoice",Pattern.CASE_INSENSITIVE);
    private Object owner;
    private int revision,role;
    private boolean pending,japanese;
    private long expires;

    void begin(Context context,Object source,String prompt){
        RoleSpeech.stop();
        owner=null;pending=false;
        if(source==null||prompt==null||!RoleSpeech.enabled(context)||QUIET.matcher(
            SpeechStyle.scan(prompt).replaceAll("[，。、,！!？?]","")).find()||ChatPortrait.fixed(context)
            ||KnowledgeMode.privateQuery(prompt)||Grounding.asks(prompt)||PRIVATE.matcher(prompt).find()
            ||PRIVATE.matcher(SpeechStyle.scan(prompt)).find()
            ||SpeechStyle.confidential(prompt))return;
        owner=source;japanese=Lang.ja(context);role=Roles.current(context).id;revision=RoleSpeech.revision();
        expires=SystemClock.elapsedRealtime()+45000;pending=true;
    }

    void cancel(Object source){
        if(source!=owner||owner==null)return;
        if(revision==RoleSpeech.revision())RoleSpeech.stop();
        owner=null;pending=false;
    }

    // A failed send, an unsaved note or an answer that used local excerpts
    // must never leave permission behind for a later observer refresh.
    void discard(){
        if(pending){pending=false;owner=null;}
    }

    void answer(PetMind m,String q,String text,boolean personal){
        if(!pending)return;
        pending=false;
        Context context=m.context;
        if(personal||!m.status.isEmpty()||text==null||text.isEmpty()
            ||japanese!=Lang.ja(context)||revision!=RoleSpeech.revision()||SystemClock.elapsedRealtime()>expires
            ||!RoleSpeech.enabled(context)||ChatPortrait.fixed(context)||role!=m.replyRole
            ||m.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis()
            ||Grounding.localSummary(q,text)||PRIVATE.matcher(text).find()||PRIVATE.matcher(SpeechStyle.scan(text)).find()
            ||KnowledgeMode.IDENTIFYING.matcher(text.replace("我叫"+Roles.current(context).name,"")).find())return;
        RoleSpeech.speak(context,Roles.current(context),text,m.mood);
        revision=RoleSpeech.revision();
    }
}
