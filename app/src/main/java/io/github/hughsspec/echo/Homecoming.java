package io.github.hughsspec.echo;

import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.regex.Pattern;

/** A single social continuation, initiated by a greeting. Never polled on wake.
 * Store only the source row ID alongside that row in the encrypted journal.
 * Re-evaluate its eligibility on use; don't mine older turns after a correction. */
final class Homecoming {
    private static final String PREFIX="arrival70.";
    private static final String QUIET="arrivalQuiet71.";
    private static final long MIN=3600000L, MAX=36*MIN;
    private static final Pattern TERMINAL=Pattern.compile("[。.!！～~…]+$");
    private static String plain(String q){return TERMINAL.matcher(q.trim()).replaceFirst("").trim();}
    static final class Link {
        final String source;
        final boolean first;
        final int preference;
        Link(String source,boolean first){this.source=source;this.first=first;preference=0;}
        Link(int mode){source=null;first=false;preference=mode;}
        void apply(JSONObject data,int role,String id)throws Exception{
            if(preference<0)data.put(QUIET+role,id);
            if(preference>0)data.remove(QUIET+role);
        }
    }
    private String waiting="";
    private long until;
    void reset(){waiting="";until=0;}
    void saved(String id,Link link){
        reset();
        if(link!=null&&link.first){waiting=id;until=SystemClock.elapsedRealtime()+5*60000L;}
    }

    // Exact first-person disclosures only. Never infer private circumstances
    // from the model's reply, a remembered fact, a document, or a quoted story.
    static String feeling(String raw){
        if(raw.length()>64)return "";
        String q=plain(raw);
        if(q.matches(".*(?:别再|不用|不要|先不|静静|不想(?!动了$)|不必|拒绝|别问|别说|别给|别陪|别打扰|别安慰|别递|别送|别抱|别碰).*"))return "";
        if(q.matches("(?:今日(?:は|も)?|今|私(?:は|も)?)?(?:とても|すごく|ちょっと|少し|本当に)?(?:疲れた|つかれた)(?:よ|な)?"))return "tired";
        if(q.matches("(?:今日(?:は|も)?|今|私(?:は|も)?)?(?:とても|すごく|ちょっと|少し)?(?:悲しい|寂しい|さみしい|つらい|辛い)(?:よ|な)?"))return "low";
        if(q.matches("(?:今日(?:は|も)?|今|私(?:は|も)?)?(?:とても|すごく|本当に)?(?:嬉しい|うれしい|やった|合格した)(?:よ|な)?"))return "joy";
        if(q.matches(".*(?<!特)别.*"))return "";
        if(q.matches("(?:我)?(?:今天|现在)?(?:真的|有点|挺|特别|很)?(?:心情不太好|不太开心|很失落|有点委屈)(?:了|啊|呀)?"))return "low";
        if(q.matches("(?:我)?(?:今天|现在)?(?:工作|加班|上班|忙完了[，, ]*)?(?:真的|已经|简直|都)?(?:累坏了|累瘫了|累趴了|累得不想动了|累得走不动了)"))return "tired";
        switch(CarePreferences.current(q)){
            case "tired":return "tired";
            case "sad":return "low";
            case "happy":return "joy";
            default:return "";
        }
    }
    private static boolean eligible(JSONObject row){
        if(row==null||row.has("file")||row.has("promptedBy")||row.has("documentRefs")||
                row.optBoolean("external")||row.optBoolean("private")||row.optBoolean("dialogueEnd")||
                row.optString("a").isEmpty()||LocalPrivacy.fileTurn(row)||LocalPrivacy.legacyReply(row))return false;
        JSONArray facts=row.optJSONArray("factRefs");
        return !row.has("factRefs")||facts!=null&&facts.length()==0;
    }
    static void record(JSONObject data,JSONObject row,PetMind m)throws Exception{
        int role=row.optInt("skin",-1);
        String key=PREFIX+role;
        String raw=row.optString("q");
        String s=plain(raw);
        // Goodnight is deliberately private, as it may contain a form of
        // address. A note with the same words must not act as a greeting.
        if(row.optBoolean("local")&&!row.optString("a").isEmpty()&&!row.has("file")
                &&!row.has("promptedBy")&&!row.has("documentRefs")&&s.matches("晚安|おやすみ(?:なさい)?"))return;
        if(!eligible(row)){data.remove(key);return;}
        // A simple goodnight can close the conversation without changing it.
        if(s.matches("谢谢你?|嗯+|ありがとう"))return;
        data.remove(key);
        if(!data.has(QUIET+role)&&!feeling(s).isEmpty()&&m.prefs.getLong(Presence.MUTE,0)<=row.optLong("at")&&!Presence.systemQuiet(m))
            data.put(key,row.getString("id"));
    }
    static void erase(JSONObject data,String id){
        ArrayList<String> remove=new ArrayList<>();
        for(Iterator<String> it=data.keys();it.hasNext();){
            String key=it.next();
            if((key.startsWith(PREFIX)||key.startsWith(QUIET))&&(id==null||id.equals(data.optString(key))))remove.add(key);
        }
        for(String key:remove)data.remove(key);
    }
    private static JSONObject source(PetMind m,Roles.Role r,JSONArray rows,String id)throws Exception{
        if(rows==null||id.isEmpty())return null;
        for(int i=rows.length()-1;i>=0;i--){
            JSONObject row=rows.optJSONObject(i);
            if(row!=null&&id.equals(row.optString("id")))
                return row.optInt("skin",-1)==r.id&&eligible(row)&&!LocalPrivacy.read(m).excluded(row)?row:null;
        }
        return null;
    }
    static LocalActions.Answer greet(PetMind m,Roles.Role role,JSONObject data,String caller,long now)throws Exception{
        String id=data.optString(PREFIX+role.id);
        if(data.has(QUIET+role.id)||id.isEmpty()||m.prefs.getLong(Presence.MUTE,0)>now||Presence.systemQuiet(m))return null;
        JSONObject row=source(m,role,data.optJSONArray("journal34"),id);
        if(row==null)return null;
        long gap=now-row.optLong("at");
        if(gap<MIN||gap>MAX)return null;
        String key=feeling(row.optString("q"));
        JSONObject variants=role.dialogue.optJSONObject("homecoming");
        JSONObject pair=variants==null?null:variants.optJSONObject(key);
        if(pair==null)return null;
        String language=Lang.ja(m.context)?"ja":"zh";
        String use=ArrivalRhythm.visit(m,role,data.optJSONArray("journal34"),key,language,now);
        return use==null?null:respond(m,role,key,id,true,caller,use);
    }
    // A durable preference requires an explicit instruction about returning.
    // It is owned by the private command row, not inferred from silence.
    private static int preference(String input){
        if(input.length()>60)return 0;
        String s=plain(input).replace("，","").replace(",","").replace("、","").replace(" ","");
        if(s.matches("(?:以后|今后|往后|下次)?(?:在)?我?(?:回来|回家|到家)(?:时|的时候|以后|后)?(?:请|就|也)?(?:不用|别|不要|不许)(?:再)?(?:追问|问|提起|提)(?:我|我的)?(?:的)?(?:心情|情绪|之前的心情|心情怎么样|感觉怎么样)(?:了|吧)?|(?:これからは|今後は)?帰ってきた(?:ら|とき|時)(?:に|は)?(?:気分|気持ち)(?:のこと)?(?:を|は)?聞かないで(?:ね)?"))return -1;
        if(s.matches("(?:以后|今后|往后|下次)?我?(?:回来|回家|到家)(?:时|的时候|以后|后)?(?:可以|能)(?:再|继续|重新)?问(?:问)?(?:我|我的)?(?:的)?(?:心情|情绪|心情怎么样)(?:了|啦|吧)?|(?:恢复|重新开启)(?:回家|回来)(?:时的)?心情回访|(?:これからは|今後は)?帰ってきた(?:ら|とき|時)(?:に|は)?(?:また)?(?:気分|気持ち)(?:のこと)?(?:を|は)?聞いて(?:もいいよ|ね)?"))return 1;
        return 0;
    }
    private static LocalActions.Answer setPreference(PetMind m,int mode){
        long now=SystemClock.elapsedRealtime();
        CarePreferences.clear(m,now);m.care.reset();m.facts.handled=true;
        boolean ja=Lang.ja(m.context);
        String message=mode<0?(ja?"うん。帰ってきたら、おかえりだけにするね。":"好，以后你回来，我就不主动提之前的心情了。")
            :(ja?"うん。また帰ってきたときに、話の続きをしようね。":"好。以后你回来，我们可以接着聊上次的心情。");
        LocalActions.Answer answer=new LocalActions.Answer(message,0);
        answer.home=new Link(mode);
        return answer;
    }
    private static String reaction(String input){
        if(input.length()>34)return "";
        String s=plain(input).replaceFirst("[，,、。 ]+(?:谢谢你?|ありがとう)$","");
        if(s.matches("(?:我|现在|我现在|已经|现在已经|我已经|嗯[，, ]*)?(?:好多了|好些了|好点了|缓过来了|休息好了|不累了|没事了|没那么累了|没那么难过了|不难过了|恢复了)(?:呀|啦|啊|呢)?|(?:もう|今は)?(?:大丈夫|元気になった|楽になった|よくなった)(?:だよ|です|よ)?"))return "recovered";
        if(s.matches("(?:我)?(?:现在)?(?:还|还是|仍然)(?:很|好|有点|有些|挺)?(?:累|疲惫|难过|委屈|伤心|没缓过来|不好受|不舒服|不开心|没好)(?:呢|啊|呀)?|(?:我)?(?:还没|没)(?:好转|好些|缓过来)|まだ(?:疲れてる|疲れた|悲しい|つらい|寂しい|だめ)"))return "still";
        if(s.matches("(?:先|今天|现在|这次)?(?:算了|不用了|别问了?|别再问了?|不要再问了?|不用问了?|不想聊这个了?|到此为止|不聊了?|不聊这个了?|不想聊了?|不想说了?|不提了|不要问了?|别提了|不说了|我想静静)|(?:今は|今日は)?(?:聞かないで|話したくない|やめて|そっとしておいて)"))return "space";
        if(s.matches("(?:我想|我来|我还想|让我|我想再)?(?:接着说|继续说|继续聊|跟你说说|讲给你听|说给你听|说说看|和你聊聊)(?:吧|呀)?|(?:もう少し|続きも)?(?:聞いて|話したい|話していい)"))return "share";
        if(s.matches("(?:好呀?[，, ]*)?(?:我们|陪我|和我)?(?:一起)?(?:庆祝|庆祝一下|庆祝下)(?:吧|呀)?|(?:一緒に)?(?:お祝いしよう|祝って)"))return "celebrate";
        return "";
    }
    LocalActions.Answer next(PetMind m,String input)throws Exception{
        long mono=SystemClock.elapsedRealtime();
        String last=waiting;
        boolean active=!last.isEmpty()&&mono<until;
        reset();
        int mode=preference(input);
        if(mode!=0)return setPreference(m,mode);
        if(!active||m.prefs.getLong(Presence.MUTE,0)>m.reunionClock.getAsLong()||Presence.systemQuiet(m))return null;
        String key=reaction(input);
        if(key.isEmpty())return null;
        Roles.Role role=Roles.current(m.context);
        JSONArray rows=m.recent();
        JSONObject previous=rows.optJSONObject(rows.length()-1);
        if(previous==null||!last.equals(previous.optString("id"))||previous.optInt("skin",-1)!=role.id)return null;
        long gap=m.reunionClock.getAsLong()-previous.optLong("at");
        if(gap<0||gap>=300000)return null;
        String id=previous.optString("promptedBy");
        JSONObject row=source(m,role,rows,id);
        if(row==null)return null;
        String kind=feeling(row.optString("q"));
        if(kind.isEmpty()||key.equals("celebrate")&&!kind.equals("joy")||
            kind.equals("joy")&&key.matches("recovered|still"))return null;
        return respond(m,role,key,id,false,"",ArrivalRhythm.answer(role,rows,key,m.reunionClock.getAsLong()));
    }
    private static LocalActions.Answer respond(PetMind m,Roles.Role role,String key,String id,boolean first,String prefix,String variant){
        JSONObject lines=role.dialogue.optJSONObject("homecoming");
        JSONObject response=lines==null?null:lines.optJSONObject(key);
        if(response==null)return null;
        String lang=Lang.ja(m.context)?"ja":"zh";
        String text=response.optString(lang);
        if(!variant.isEmpty())text=response.optString(lang+variant,text);
        if(text.isEmpty())return null;
        String scene=response.optString("scene"+variant,response.optString("scene"));
        if(key.equals("space")||!scene.equals(role.skin.resolve(scene))||!role.skin.hasTrack(scene)||CarePreferences.avoid(m,scene))scene="";
        long mono=SystemClock.elapsedRealtime();
        m.play.forgetPlan();m.play.forgetStory();m.play.cancelGoal();m.care.reset();m.facts.handled=true;
        boolean gentle=key.matches("low|tired|still|share");
        if(gentle||key.equals("space"))m.play.calm(mono);
        if(!scene.isEmpty())m.play.prepare(role.skin,scene,mono);
        LocalActions.Answer answer=new LocalActions.Answer(prefix+text,scene.isEmpty()?0:role.skin.pose(scene),
            gentle?3:key.matches("joy|celebrate")?1:0);
        answer.home=new Link(id,first);
        return answer;
    }
}
