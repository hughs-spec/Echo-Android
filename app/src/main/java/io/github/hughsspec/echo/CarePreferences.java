package io.github.hughsspec.echo;

import android.os.SystemClock;
import java.util.HashMap;
import java.util.regex.*;
import org.json.*;

// Only an explicit, whole sentence in the active memory list can select
// one of these on-screen gestures. No files, transcript, URLs, icon actions,
// reminders, or model-supplied instructions are interpreted here.
final class CarePreferences {
    static final String DAY_OFF="skip_companion54";
    static final String EVENT="(?:等|当|在)?我(?:有点|觉得|感觉|很|好|特别)?(不开心|心情不好|难过|伤心|委屈|失落|疲惫|疲倦|累|开心|高兴|回来|回家|到家)(?:了)?(?:的时候|的時候|时|时候|之后|以后)?";
    static final Pattern RULE=Pattern.compile("^(?:以后|下次|今后|往后|每次|如果|要是)?"+EVENT+
        "[，,、 ]*(?:就|请|记得|希望|想让|喜欢|想要|想|可以|要|你|能|给我|帮我|和我|跟我|陪我|我们|一起|来){0,6}(.{1,16}?)(?:吧|就好|就行|就好了)?$");
    static final Pattern ASK=Pattern.compile("^(?:你还记得|还记得|你记得)?"+EVENT+
        "[，, ]*(?:你会|你要|你应该|我喜欢你|我想让你|希望你|你是)?(?:怎么陪我|做什么|做点什么|怎么办|怎么哄我)(?:吗|呢|呀)?$");
    static final Pattern NO_TEA=Pattern.compile("^我(?:现在|已经|很|最|真的|其实|再也)?(?:不喜欢|不想|不再喜欢|讨厌|不爱|不)(?:喝)?(?:热|绿|红)?茶(?:了)?$|^(?:不要|别|不许)(?:再)?(?:给我)?(?:递|送|泡|倒)(?:杯)?(?:热)?茶(?:了)?$");
    final String event,scene;
    CarePreferences(String kind,String act){event=kind;scene=act;}
    static String kind(String word){
        switch(word){
            case "累":case "疲惫":case "疲倦":return "tired";
            case "高兴":case "开心":return "happy";
            case "回来":case "回家":case "到家":return "return";
            default:return "sad";
        }
    }
    static String gesture(String text){
        String s=text.replaceFirst("^(?:就|请|希望|想要|你|和我|陪我|跟我|一起|给我){1,4}","");
        if(s.matches("(看|读|翻)(会儿?|一会儿?|一本|本|一页)?书"))return "book";
        if(s.matches("(递|倒|泡|送|端|喝|来)(给我)?(一杯|杯|点)?(热)?茶"))return "tea";
        if(s.matches("(碰|击)(个|一下|一)?掌|high[ -]?five"))return "highfive";
        if(s.matches("比(个|一颗)?心|比爱心"))return "heart";
        if(s.matches("(送|给|递)(我)?(一朵|朵|束|一束)?(小|鲜)?花"))return "flower";
        if(s.matches("抱抱我?|抱我一下|拥抱我?"))return "comfort";
        if(s.matches("挥挥?手|招招?手"))return "hello";
        if(s.matches("(想|喜欢|让我)?(安静|静静)(地)?(待|坐)?(一会儿?|一会|陪我|就好)?|别说话|只听我说"))return "quiet";
        return "";
    }
    static CarePreferences rule(String fact){
        if(fact.length()>60)return null;
        Matcher m=RULE.matcher(fact.trim());
        if(!m.matches())return null;
        String act=gesture(m.group(2));
        return act.isEmpty()?null:new CarePreferences(kind(m.group(1)),act);
    }
    static boolean sameEvent(String a,String b){
        CarePreferences p=rule(a);
        if(p==null)return false;
        CarePreferences q=rule(b);
        return q!=null&&q.event.equals(p.event);
    }
    // Match a whole utterance. A feeling in the first clause must never
    // intercept a question or a separate task in the next clause.
    static final Pattern NOW=Pattern.compile(
        "^(?:我|今天|现在|这会儿|刚才|最近|刚刚|终于|工作了一整?天|上了一整?天班|刚?下班了?|忙了一整?天|加班到现在|回到家|真的|真|特别|有点|太|很|好|觉得|感觉|超级|非常|还是|又|有些|实在|[，,、 ]){0,12}+"+
        "(累|疲惫|疲倦|不开心|心情不好|难过|伤心|委屈|失落|开心|高兴|回来|到家|回家|考过|考上|通过|得奖|获奖|成功|做到了|完成|拿到offer|收到offer)"+
        "(?:了|啦|啊|呀|哦|呢|喽|坏了|死了|极了|耶|～|~|…|[！!。 ]){0,8}+"+
        "(?:[，, ]*(?:今天|现在|这次|先)?(?:不用|不要|别|先不|只想静静|就想静静|不想说话|得不想说话)(?:再)?(?:给我|陪我)?(?:看书|读书|说话|递茶|送花|比心|击掌|抱抱|安慰我|陪我|打扰我)?(?:了|啦)?[。！! ]*)?$");
    static String current(String s){
        if(s.length()>80)return "";
        Matcher match=NOW.matcher(s.trim());
        if(!match.matches())return "";
        String value=match.group(1);
        if(value.matches("考过|考上|通过|得奖|获奖|成功|做到了|完成|拿到offer|收到offer"))return "happy";
        return kind(value);
    }
    static String description(String scene){
        switch(scene){
            case "book":return "陪你看书";
            case "highfive":return "和你击掌";
            case "heart":return "给你比心";
            case "flower":return "送你一朵花";
            case "hello":return "朝你挥手";
            case "tea":return "给你递杯茶";
            case "comfort":return "抱抱你";
            default:return "安静陪着你";
        }
    }

    // Short-lived context holds opaque IDs only. A snooze belongs to that
    // exact revision of a preference, so edits do not inherit the old one.
    static final class State {
        int role=-1;
        String id="";
        long until;
        boolean deviceTurn;
        // Only authored options live here, never the user's reply. Once a
        // prompt has gone away, at most the next turn may refer to it.
        private Motive.Episode queued,turn;
        private long queueEnd;
        private boolean expired;
        void closed(Motive.Episode episode,long now,boolean timedOut){
            if(timedOut&&episode!=turn){queued=episode;queueEnd=now+15000;}
        }
        void beginTurn(Play p){
            long now=SystemClock.elapsedRealtime();
            turn=p.question;
            if(turn==null&&p.invite.isEmpty()&&now<queueEnd)turn=queued;
            queued=null;
            expired=!p.awaiting(now);
            // An idle tick may arrive much later than the original deadline.
            if(p.motives==null||p.motives.last!=turn||now-p.spoken>60000)turn=null;
        }
        LocalActions.Answer closeReply(PetMind m,Roles.Role role,String text){
            Motive.Episode e=turn;turn=null;
            Play p=m.play;
            if(e==null||p.question!=null||p.motives==null||p.motives.role!=role)return null;
            boolean paused=m.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis()||Presence.systemQuiet(m);
            if(!expired&&!paused)return null;
            boolean opinion=e.opinionAsked(text),no=e.decline(text);
            if(!opinion&&!no&&e.choose(text)==null)return null;
            if(expired&&!paused&&text.matches("嗯+|好呀?|行|可以|ok"))return null;
            JSONObject lines=role.skin.spec.optJSONObject("careLines");
            String reply=paused?"嗯，先安静一会儿。":"刚刚收起来了。下次再玩吧。";
            if(lines!=null)reply=lines.optString(paused?"paused":"late",reply);
            if(!paused)reply=no?e.no:opinion?e.opinion:reply;
            m.facts.handled=true;p.forgetPlan();p.cancelGoal();p.finishCue="";
            return new LocalActions.Answer(reply,0);
        }
        // Presentation counters are separate from memory context. They use
        // the finite set of gesture IDs and never store text, names or facts.
        private int voice=-1;
        private final HashMap<String,Integer> nextLine=new HashMap<>();
        String phrasing(Roles.Role r,JSONObject lines,String key,String first){
            if(voice!=r.id){voice=r.id;nextLine.clear();}
            JSONObject variants=lines==null?null:lines.optJSONObject("alternates");
            JSONArray options=variants==null?null:variants.optJSONArray(key);
            if(options==null||options.length()==0)return first;
            int n=nextLine.getOrDefault(key,0);
            nextLine.put(key,(n+1)%(options.length()+1));
            return n==0?first:options.optString(n-1,first);
        }
        void reset(){role=-1;id="";until=0;turn=queued=null;queueEnd=0;expired=false;}
        void bind(Roles.Role r,String key,long now){role=r.id;id=key;until=now+90000;}
        boolean valid(Roles.Role r,long now){return role==r.id&&now<until&&!id.isEmpty();}
    }
    static boolean noTea(JSONArray facts){
        for(int i=facts.length()-1;i>=0;i--){
            String f=facts.optString(i);
            if(f.length()>32||!f.contains("茶"))continue;
            if(NO_TEA.matcher(f).matches())return true;
            if(f.matches("我(?:现在|最近|又)?(?:很|最)?喜欢(?:喝)?(?:热)?茶"))return false;
        }
        return false;
    }
    static boolean avoid(PetMind m,String gesture){
        if(!"tea".equals(gesture))return false;
        try{return noTea(LocalActions.memory(m));}catch(Exception e){return true;}
    }
    static void clear(PetMind m,long now){
        Play p=m.play;
        p.forgetStory();p.cancelGoal();p.calm(now);
        p.previous=p.pending=p.context="";p.remember=0;
    }
    static LocalActions.Answer respond(PetMind m,Roles.Role role,String s,String raw)throws Exception{
        State state=m.care;
        long now=SystemClock.elapsedRealtime();
        LocalActions.Answer closing=state.closeReply(m,role,s);
        if(closing!=null)return closing;
        if(!state.valid(role,now))state.reset();
        if(Conversation.changeTopic(s)||Conversation.listen(s)){state.reset();return null;}
        if(state.valid(role,now)&&s.matches("(?:今天|这次|现在|先)?(?:不用了?|不要了|先不用了?|算了|停下|先停一下|别了|不用陪我了)(?:吧)?")){
            if(s.startsWith("今天"))m.prefs.edit().putString(DAY_OFF,m.day()+"."+state.id).apply();
            clear(m,now);state.reset();m.facts.handled=true;
            return new LocalActions.Answer(s.startsWith("今天")?"好，今天先不做了。":"好，先停在这里。",0);
        }
        Matcher ask=ASK.matcher(s);
        boolean read=ask.matches();
        String event=read?kind(ask.group(1)):current(raw);
        if(event.isEmpty()){
            if(state.valid(role,now)&&s.matches("(?:我|现在|我现在)?(?:好些了|好点了|好多了|没事了|缓过来了|不难过了|没那么难过了)")){
                clear(m,now);state.reset();m.conversation.reset();m.facts.handled=true;
                return new LocalActions.Answer(Conversation.say(role,"relief","嗯。听到你这么说，我放心了一点。"),0);
            }
            if(!s.matches("(?:嗯+|谢谢你?|好呀?|还在吗|然后呢)"))state.reset();
            return null;
        }
        LocalPrivacy store=LocalPrivacy.read(m);
        String gesture="",id="";
        for(int i=store.facts.length()-1;i>=0;i--){
            CarePreferences rule=rule(store.facts.getString(i));
            if(rule!=null&&rule.event.equals(event)){gesture=rule.scene;id=store.ids.getString(i);break;}
        }
        boolean sad=event.equals("sad")||event.equals("tired");
        boolean noDrink=noTea(store.facts);
        if(gesture.equals("tea")&&noDrink)gesture="quiet";
        if(read){
            m.facts.handled=true;
            return LocalActions.say(gesture.isEmpty()?"这件事我们还没约好。":"记得，"+description(gesture)+"。");
        }
        boolean decline=s.matches(".*(?:不用|不要|(?<!特)别|先不|只想静静|就想静静|不想说话).*");
        if(gesture.isEmpty()&&!decline){state.reset();return null;}
        boolean pause=decline||m.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis()||Presence.systemQuiet(m)
            ||(!id.isEmpty()&&(m.day()+"."+id).equals(m.prefs.getString(DAY_OFF,"")));
        if(pause||!role.skin.resolve(gesture).equals(gesture)||!role.skin.hasTrack(gesture))gesture="quiet";
        JSONObject lines=role.skin.spec.optJSONObject("careLines");
        if(!pause&&state.valid(role,now)&&state.id.equals(id)){
            // The same feeling, a few seconds later, is a continuation.
            // Acknowledge it without putting a second prop in her hands.
            m.facts.handled=true;
            String key=sad?"patience":"joy";
            String line=Conversation.say(role,key,sad?"嗯，我还在。":"我也跟着高兴。");
            line=state.phrasing(role,lines,key,line);
            return new LocalActions.Answer(line,0,sad?3:1);
        }
        clear(m,now);m.facts.handled=true;
        if(!pause)state.bind(role,id,now);else state.reset();
        if(!sad&&!gesture.equals("quiet"))m.play.settleUntil=0;
        String response=lines==null?"":lines.optString(gesture);
        boolean still=gesture.equals("quiet");
        if(response.isEmpty())response=still?"嗯，我在旁边陪你。":role.skin.line(gesture);
        if(!still)response=state.phrasing(role,lines,gesture,response);
        if(!still)m.play.prepare(role.skin,gesture,now);
        if(!still&&event.equals("return")){
            String who=Recall.name(store.facts);
            response=(who.isEmpty()?"欢迎回来。":"欢迎回来，"+who+"。")+response;
        }
        m.conversation.offlineRole=role.id;m.conversation.offlineMood=sad?3:1;
        m.conversation.until=now+15*60000L;
        return new LocalActions.Answer(response,still?0:role.skin.pose(gesture),sad?3:1);
    }
}
