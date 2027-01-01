package io.github.hughsspec.echo;

import java.util.Calendar;
import java.util.Locale;
import java.text.SimpleDateFormat;
import org.json.JSONObject;

// Offline, whole-utterance Japanese requests. Never infer appointments or
// observations of the user from a word that happens to mention a clock.
final class JapanesePlay {
    private JapanesePlay(){}
    private static String name(Roles.Role r){
        JSONObject profile=r.art.optJSONObject("profile");
        JSONObject ja=profile==null?null:profile.optJSONObject("ja");
        return ja==null?r.name:ja.optString("name",r.name);
    }
    private static String format(Calendar now,String pattern){
        SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.JAPAN);
        f.setTimeZone(now.getTimeZone());
        return f.format(now.getTime());
    }
    static LocalActions.Answer reply(PetMind m,Roles.Role role,String text,Calendar now){
        if(text.length()>60)return null;
        String q=Motive.Episode.words(text).replaceFirst("^(?:ねえ|ねぇ|すみません)","");
        String v=q.replaceFirst("(?:教えてください|教えて|ですか|です|かな|なの|だっけ|だい)$","");
        if(v.matches("(?:いま|今|現在|今は|現在の|今の|いまは)?(?:何時(?:何分)?|なんじ|時間|時刻|時間を|時刻を|時間は|時刻は)|现在几点了?|现在几点钟|几点了|现在是几点")){
            m.care.deviceTurn=true;
            return LocalActions.say("今は"+format(now,"H時mm分")+"だよ。");
        }
        if(v.matches("(?:おととい|きのう|昨日|今日|きょう|明日|あした|明後日|あさって|今)?(?:は|の)?(?:何月何日(?:何曜日)?|何日|何曜日|何曜|日付(?:を|は)?|何年何月何日)|今天几号|今天星期几|今天周几|今天几月几号")){
            int offset=v.startsWith("おととい")?-2:v.startsWith("昨日")||v.startsWith("きのう")?-1:
                v.startsWith("明日")||v.startsWith("あした")?1:v.startsWith("明後日")||v.startsWith("あさって")?2:0;
            Calendar d=(Calendar)now.clone();d.add(Calendar.DAY_OF_MONTH,offset);
            String day=new String[]{"一昨日","昨日","今日","明日","明後日"}[offset+2];
            m.care.deviceTurn=true;
            return LocalActions.say(day+"は"+format(d,"yyyy年M月d日、EEEE")+"だよ。");
        }
        if(v.matches("(?:あなたの|君の|きみの)?(?:お名前|名前)(?:は何|はなに|はなん|は|を)?|(?:あなた|君|きみ)(?:は)?(?:誰|だれ)|なんて呼べばいい|你叫什么|你是谁|你叫什么名字"))
            return LocalActions.say(name(role)+"だよ。");
        String id,key,line;
        if(q.matches("こんにちは|こんにちわ|やっほー?|やあ|你好|你好呀|hi|hello|嗨")){id="hello";key="greet";line="こんにちは。会えてうれしいな。";}
        else if(q.matches("おはよう(?:ございます)?|おはよ|早上好|早安")){id="hello";key="morning";line="おはよう。今日もよろしくね。";}
        else if(q.matches("こんばんは|晚上好")){id="hello";key="evening";line="こんばんは。今日もお疲れさま。";}
        else if(q.matches("ただいま|我回来了")){id="hello";key="welcome";line="おかえり。";}
        else if(q.matches("おやすみ(?:なさい)?|晚安")){id="sleep";key="night";line="おやすみ。ゆっくり休んでね。";}
        else if(q.matches("(?:どうも|本当に|いつも)?ありがとう(?:ございます|ね)?|ありがと|どうも|感謝します|谢谢你?|多谢")){id="heart";key="thanks";line="こちらこそ、ありがとう。";}
        else if(q.matches(".*[ぁ-ヿ].*")&&Homecoming.feeling(text).equals("joy")){
            id="stars";key="glad";line="それを聞いて、私までうれしくなったよ。";
        }
        else if(q.matches("疲れた|つかれた|ちょっと疲れた|さみしい|寂しい|悲しい|つらい|辛い")){id="comfort";key="comfort";line="ここにいるよ。無理に話さなくてもいいからね。";}
        else return null;
        line=Motive.greeting(m.context,role,key,line);
        long nowMs=android.os.SystemClock.elapsedRealtime();
        if(id.equals("comfort")||id.equals("sleep")){
            m.play.calm(nowMs);
            if(id.equals("sleep"))m.play.settleUntil=nowMs+540000;
        }
        // During quiet hours a short text reply is enough.
        if(m.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis()||Presence.systemQuiet(m))
            return new LocalActions.Answer(line,0);
        return m.play.answer(role.skin,id,line,nowMs);
    }
    static String command(String q){
        if(q.matches("じゃんけん(?:しよう|しよ|して)?|ジャンケン(?:しよう|しよ|して)?"))return "game";
        if(q.matches("プレゼント(?:ちょうだい|をちょうだい|ある)?|何かちょうだい"))return "gift";
        if(q.matches("キャッチボール(?:しよう|して)?|ボール(?:を)?(?:投げて|で遊ぼう)"))return "ball";
        if(q.matches("踊って|おどって|ダンスして|踊ろう"))return "dance";
        if(q.matches("歌って|歌を歌って|一曲歌って|リズムを取って"))return "notes";
        if(q.matches("手を振って|手をふって|挨拶して"))return "hello";
        if(q.matches("ハイタッチ(?:しよう|して)?"))return "highfive";
        if(q.matches("握手(?:しよう|して)?|手をつないで"))return "touch";
        if(q.matches("ぎゅー?ってして|ハグして|そばにいて|抱きしめて"))return "comfort";
        if(q.matches("ハート(?:を)?(?:作って|して|ちょうだい)"))return "heart";
        if(q.matches("本(?:を)?読んで|一緒に本を読もう"))return "book";
        if(q.matches("お花(?:を)?(?:ちょうだい|見せて)"))return "flower";
        if(q.matches("シャボン玉(?:を)?(?:吹いて|見せて)"))return "bubble";
        if(q.matches("星(?:を)?見せて|星を見よう"))return "stars";
        if(q.matches("蛍(?:を)?見せて|ほたるを見せて"))return "firefly";
        if(q.matches("紙飛行機(?:を)?飛ばして"))return "mail";
        if(q.matches("お茶(?:を)?(?:飲もう|入れて|ちょうだい)"))return "tea";
        return "";
    }
    private static final String[] HANDS={"グー","チョキ","パー"};
    static String hand(int pick,int user,String result){
        return "私は"+HANDS[pick]+"、あなたは"+HANDS[user]+"。"+line(result);
    }
    static String line(String id){
        switch(id){
            case "ball":return "いくよ！　取れたら投げ返してね。";
            case "game":return "じゃんけんしよう。グー、チョキ、パー、どれにする？";
            case "gift":return "小さなプレゼント。開けてみる？";
            case "win":return "私の勝ち！";
            case "lose":return "負けちゃった。";
            case "draw":return "あいこだね。";
            case "flower":return "このお花、どうぞ。";
            case "stars":return "星がきらきらしてるね。";
            case "heart":return "小さなハート、受け取って。";
            case "mail":return "紙飛行機、飛んでいけ！";
            case "bonk":return "えいっ！";
            case "bubble":return "シャボン玉、どこまで飛ぶかな。";
            case "tea":return "お茶をどうぞ。熱いから気をつけて。";
            case "touch":return "はい、どうぞ。";
            case "comfort":return "そばにいるよ。";
            case "photo":return "撮るまねだよ。はい、チーズ。";
            case "dance":return "いち、に。いっしょに踊ろう。";
            case "notes":return "いっしょにリズムを取ろう。";
            case "hello":return "やっほー。ここだよ。";
            case "highfive":return "せーの、ハイタッチ！";
            case "book":return "一緒に、このページを読もう。";
            case "firefly":return "見て、ほのかな光。";
            case "sleep":case "rest":return "少し休もうね。";
            case "rain":return "傘の下においで。";
            default:return "うん、ここにいるよ。";
        }
    }
    static String doing(String id){
        switch(id){
            case "waiting":return "今、準備してるところ。";
            case "book":return "本を読んでたよ。";
            case "tea":return "お茶が冷めるのを待ってたの。";
            case "map":return "地図を見てたよ。";
            case "look":case "curious":return "ちょっと考えごと。";
            case "clock":return "時間を数えてたの。";
            case "notes":return "リズムを取ってたよ。";
            case "flower":return "お花を眺めてたよ。";
            case "firefly":return "小さな光を追ってたの。";
            case "stars":return "星を眺めてたの。";
            case "wall":case "rest":case "sit":case "sleep":case "yawn":return "ちょっと休んでたよ。";
            case "companion":return "ぎゅっと抱きしめてたの。";
            default:return line(id);
        }
    }
}
