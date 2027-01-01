package io.github.hughsspec.echo;

import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.util.*;
import java.util.regex.Pattern;
import org.json.JSONObject;

// Voice names are vendor-specific. Never store them or use them as identity.
final class SpeechStyle {
    final int voice,pause;
    final float pitch,rate,expression;
    final String sample;

    final boolean japanese;

    SpeechStyle(Roles.Role role){this(role,false);}
    SpeechStyle(Roles.Role role,boolean japanese){
        this.japanese=japanese;
        JSONObject spec=role.skin.spec.optJSONObject("speech");
        if(spec==null)spec=new JSONObject();
        voice=Math.max(0,spec.optInt("voice",0));
        pause=Math.max(60,Math.min(400,spec.optInt("pause",160)));
        pitch=bounded(spec.optDouble("pitch",1),.78f,1.32f);
        rate=bounded(spec.optDouble("rate",1),.78f,1.24f);
        expression=bounded(spec.optDouble("expression",1),.5f,1.5f);
        sample=japanese?spec.optString("sampleJa","こんにちは。声、届いてる？")
            :spec.optString("sample","你好，我是"+role.name+"。");
    }

    // Keep role identity stable across sentences. Comfort and sleep take
    // precedence over punctuation, including e.g. a reassuring question.
    static int tone(String line,int mood){
        if(mood==3||mood==4||mood==5||line.contains("晚安")||line.contains("别怕")||
            line.contains("慢慢来")||line.contains("我陪着你")||line.contains("おやすみ")||
            line.contains("大丈夫")||line.contains("ゆっくり")||line.contains("そばにいる"))return 2;
        if(line.indexOf('？')>=0||line.indexOf('?')>=0)return 3;
        if(mood==1||line.indexOf('！')>=0||line.indexOf('!')>=0)return 1;
        return 0;
    }
    float pitch(int tone){
        return bounded(pitch*(1+expression*(tone==1?.037f:tone==2?-.035f:tone==3?.024f:0)),.78f,1.32f);
    }
    float rate(int tone){
        return bounded(rate*(1+expression*(tone==1?.043f:tone==2?-.068f:tone==3?-.022f:0)),.78f,1.24f);
    }
    int pause(int tone){
        return Math.max(70,Math.min(470,pause+Math.round(expression*(tone==2?85:tone==3?55:tone==1?-22:0))));
    }

    private static float bounded(double value,float low,float high){
        return Double.isFinite(value)?Math.max(low,Math.min(high,(float)value)):1;
    }

    static boolean installed(Voice v){return installed(v,false);}
    @SuppressWarnings("deprecation")
    static boolean installed(Voice v,boolean japanese){
        if(v==null||v.getLocale()==null||v.isNetworkConnectionRequired()||
           v.getName()==null||v.getName().trim().isEmpty())return false;
        String lang=v.getLocale().getLanguage();
        if(japanese?!"ja".equals(lang)&&!"jpn".equals(lang):!"zh".equals(lang)&&!"cmn".equals(lang))return false;
        Set<String> flags=v.getFeatures();
        return flags!=null&&!flags.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            &&!flags.contains(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS);
    }

    // Android has no portable gender field. Use only explicit labels and keep
    // opaque engine-specific IDs neutral (in particular, "male" in "female").
    private static final Pattern WOMAN=Pattern.compile("女声|女性|(?:^|[^a-z])(?:woman|female)(?:$|[^a-z])",Pattern.CASE_INSENSITIVE);
    private static final Pattern MAN=Pattern.compile("男声|男性|(?:^|[^a-z])(?:man|male)(?:$|[^a-z])",Pattern.CASE_INSENSITIVE);
    private int rank(Voice v){
        String label=v.getName()+" "+v.getFeatures();
        String country=v.getLocale().getCountry();
        int region=(japanese?"JP":"CN").equals(country)?0:country.isEmpty()||"cmn".equals(v.getLocale().getLanguage())?3:6;
        if(WOMAN.matcher(label).find())return region;
        return region+(MAN.matcher(label).find()?2:1);
    }
    Voice choose(Collection<Voice> choices){
        if(choices==null)return null;
        ArrayList<Voice> local=new ArrayList<>();int best=Integer.MAX_VALUE;
        for(Voice v:choices)if(installed(v,japanese)){
            int current=rank(v);
            if(current<best){local.clear();best=current;}
            if(current==best)local.add(v);
        }
        if(local.isEmpty())return null;
        local.sort(Comparator.comparingInt((Voice v)->(japanese?"JP":"CN").equals(v.getLocale().getCountry())?0:1)
            .thenComparing(Comparator.comparingInt(Voice::getQuality).reversed())
            .thenComparingInt(Voice::getLatency).thenComparing(Voice::getName));
        return local.get(voice%local.size());
    }

    // Only a short excerpt. Never spell out links, account numbers or citations.
    private static final Pattern PRIVATE=Pattern.compile(
        "账号|帐号|卡号|收款码|身份证|住址|手机号|密码|口令|余额|授权码|激活码|验证码|密钥|"
        +"暗証|パスワード|パスコード|認証コード|確認コード|アクティベーションコード|口座|口座番号|カード番号|"
        +"残高|電話番号|携帯番号|住所|アカウント|マイナンバー|メールアドレス|秘密鍵|APIキー|個人情報|カルテ|"
        +"(?:\\p{Nd}[\\s\\p{Z}\\p{Cf}-]*){6}|[\\w.-]+@[\\w.-]+|\\b(?:pin|secret|token)\\b",
        Pattern.CASE_INSENSITIVE);
    // Normalize a separate scan buffer. Never change the actual spoken content.
    private static final Pattern SPACES=Pattern.compile("[\\p{Z}\\p{Cf}\\s]");
    static String scan(String text){
        return SPACES.matcher(java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFKC)).replaceAll("");
    }
    static boolean confidential(String text){
        return PRIVATE.matcher(text).find()||PRIVATE.matcher(scan(text)).find();
    }
    private static final Pattern CUT=Pattern.compile(
        "https?://|www\\.|(?:[a-z0-9_-]{1,63}\\.)+[a-z]{2,24}(?![a-z0-9-])|\\x60{3}",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern SOURCE=Pattern.compile(
        "(?:出典|引用元|情報源|参照元|参考情報|ソース|资料来源|参考(?:资料|来源|链接|文献)|来源|\\bsources?|\\breferences?)\\s*[:：]|https?://",Pattern.CASE_INSENSITIVE);
    static String[] lines(String reply){return lines(reply,false,false);}
    static String[] forPlayback(String reply){return forPlayback(reply,false);}
    static String[] forPlayback(String reply,boolean japanese){return lines(reply,true,japanese);}
    private static String[] readInJournal(boolean japanese){return new String[]{japanese?"少し長いから、続きは「記憶」で読んでね。":"这段有点长，完整内容在记忆里。"};}
    private static String[] lines(String reply,boolean spoken,boolean japanese){
        if(reply==null||reply.length()>6000||LocalPrivacy.reserved(reply))return new String[0];
        java.util.regex.Matcher sources=SOURCE.matcher(reply);
        boolean source=sources.find();
        if(source)reply=reply.substring(0,sources.start());
        if(confidential(reply))return new String[0];
        java.util.regex.Matcher cut=CUT.matcher(reply);
        boolean link=cut.find();
        String text=(link?reply.substring(0,cut.start()):reply).trim();
        if(spoken&&(source||link)){
            // An inline link can strand the first half of a sentence.
            int boundary=text.length();
            while(boundary>0&&"。？！!?…".indexOf(text.charAt(boundary-1))<0)boundary--;
            if(boundary>0)text=text.substring(0,boundary);
            else if(link||source&&sources.group().startsWith("http"))return new String[0];
        }
        if(KnowledgeMode.SENSITIVE.matcher(text).find())return new String[0];
        text=text.replaceAll("[*#\\x60_~>\\[\\]\\p{Cf}]","").replaceAll("\\s+"," ").trim();
        if(confidential(text)||LocalPrivacy.reserved(text))return new String[0];
        ArrayList<String> out=new ArrayList<>();
        int limit=Math.min(78,text.codePointCount(0,text.length())),start=0;
        int end=text.offsetByCodePoints(0,limit);
        // Never read a clipped claim. The text-only formatter can still excerpt.
        if(spoken&&end<text.length())return readInJournal(japanese);
        for(int i=0;i<end&&out.size()<3;i++){
            if("。？！!?；;…".indexOf(text.charAt(i))<0&&i!=end-1)continue;
            while(i+1<end&&"。？！!?；;…”’」".indexOf(text.charAt(i+1))>=0)i++;
            int stop=i+1;
            if(stop==end&&end<text.length()&&"。？！!?；;…”.’」".indexOf(text.charAt(i))<0){
                if(!out.isEmpty())break;
                int comma=Math.max(text.lastIndexOf('，',i),text.lastIndexOf('、',i));
                if(comma>16)stop=comma;
            }
            String line=text.substring(start,stop).trim();
            if(line.codePoints().anyMatch(Character::isLetterOrDigit))out.add(line);
            start=i+1;
        }
        if(spoken&&start<text.length()&&!text.substring(start).trim().isEmpty())return readInJournal(japanese);
        return out.toArray(new String[0]);
    }
}
