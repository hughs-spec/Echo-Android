package io.github.hughsspec.echo;
import org.json.*;
import java.util.*;
import java.util.regex.*;

// Accept an arrival or salutation, optionally with a social follow-up. Anything
// that could be a second task or question must keep going to the regular router.
final class Reunion {
    static String greeting(String s){
        String text=s.replaceFirst("^(?:好久没见|好久不见|(?:[一二两三四五六七八九十几半0-9]+个?)?(?:天|星期|周|个月)没见|出差结束|下班了|放学了)[，,。！! ]+","");
        String core=text.replaceFirst("[，,。！! ]+(?:有没有想我|想我了没|想我吗|猜猜我是谁|(?:你)?(?:还)?记得(?:怎么叫我|我是谁|我叫什么)(?:吗)?)[呀啊呢嘛]*$","")
                .replaceFirst("[呀啊呢哟哦~～]+$","");
        if(core.matches("早安|晚安|早上好"))return core;
        if(core.matches("(?:我)?(?:今天|终于|刚刚|刚|已经)?(?:回来|到家|回家)(?:了|啦|咯)"))return "我回来了";
        if(s.matches("好久不见[，,。！! ]+(?:你)?(?:还)?记得(?:怎么叫我|我是谁|我叫什么)(?:吗)?"))return "我回来了";
        return null;
    }

    // One local visit per character. Its ID and gesture live in the encrypted
    // journal alongside the source row. There is no wakeup or secondary inbox.
    static String key(int role){return "visit61."+role;}
    static final class Change{
        final int role;
        final String action;
        final long at;
        Change(int role,String action,long at){this.role=role;this.action=action;this.at=at;}
        void apply(JSONObject data,String id)throws Exception{
            if(action.isEmpty())data.remove(key(role));
            else data.put(key(role),new JSONObject().put("id",id).put("action",action)
                .put("at",at).put("day",day(at,1)));
        }
    }
    static void erased(JSONObject data,String id){
        ArrayList<String> remove=new ArrayList<>();
        for(Iterator<String> it=data.keys();it.hasNext();){
            String k=it.next();
            if(!k.startsWith("visit61."))continue;
            JSONObject entry=data.optJSONObject(k);
            if(id==null||entry==null||id.equals(entry.optString("id")))remove.add(k);
        }
        for(String k:remove)data.remove(k);
    }
    static int day(long at,int shift){
        Calendar c=Calendar.getInstance();c.setTimeInMillis(at);c.add(Calendar.DATE,shift);
        return c.get(Calendar.YEAR)*10000+(1+c.get(Calendar.MONTH))*100+c.get(Calendar.DATE);
    }
    static final Pattern NEXT=Pattern.compile(
        "^(?:(?:好，那|那就|那|不对|说错了|好|我们|改成|改为)[，, ]*){0,2}明天(?:回来时|我回来(?:时|后)?|再见面时|见面时)?[，, ]*(?:我们|咱俩|咱们|你)?(?:就|改成|改为)?(?:和我|陪我|跟我|再|继续|接着|一起){1,3}((?:看|读|翻)(?:会儿?|一会儿?|一页)?书|看星星|数星星|观星|喝(?:一杯|杯|点)?茶)(?:吧|好吗|好不好|好嘛|呀|哦|啦)?$");
    static String wish(String s){
        Matcher hit=NEXT.matcher(s);if(!hit.matches())return "";
        String what=hit.group(1);return what.endsWith("书")?"book":what.endsWith("茶")?"tea":"stars";
    }
    static boolean can(Roles.Role role,String scene,PetMind m){
        return scene.matches("book|stars|tea")&&!CarePreferences.avoid(m,scene)&&
            scene.equals(role.skin.resolve(scene))&&role.skin.hasTrack(scene);
    }
    static LocalActions.Answer answer(PetMind m,Roles.Role role,String line,String act,Change change){
        m.facts.handled=true;
        boolean still=act.isEmpty();
        if(!still)m.play.prepare(role.skin,act,android.os.SystemClock.elapsedRealtime());
        LocalActions.Answer out=new LocalActions.Answer(line,still?0:role.skin.pose(act),act.equals("sleep")?4:1);
        out.visit=change;return out;
    }
    private static final Pattern CANCEL=Pattern.compile(
        "(?:那|请|还是|我们|请你|以后)?(?:取消|算了[，, ]*取消|忘掉|别再提|不用再提|不要再提|别再问)"+
        "(?:上次|之前|刚才|刚刚|明天|今天|昨天(?:约好|说好|定下)?)?(?:一起)?(?:的?(?:看书|读书|喝茶|看星星))?的?(?:那?个)?约定(?:吧|了)?"+
        "|(?:我们)?(?:今天|明天)就?(?:不|不用|不要|先不|别)(?:再|一起|接着|陪我)?(?:看书|读书|看星星|喝茶)了吧?");
    static boolean cancellation(String s){return CANCEL.matcher(s).matches();}
    private static LocalActions.Answer cancelVisit(PetMind m,Roles.Role role,String s,long now,Change clear)throws Exception{
        JSONObject visit=m.visit(role.id);
        String specified=s.contains("茶")?"tea":s.contains("星星")?"stars":s.contains("书")?"book":"";
        if(visit==null||!specified.isEmpty()&&!specified.equals(visit.optString("action")))
            return answer(m,role,"我们还没约这件事。","",null);
        int target=visit.optInt("day"),today=day(now,0),tomorrow=day(now,1);
        long made=visit.optLong("at");
        if(target<today)return answer(m,role,"那次约定已经过了。","",clear);
        // "Yesterday" refers to making the promise. "Today" and "tomorrow"
        // refer to meeting. An unrelated date must leave the active visit intact.
        if(now<made||target>tomorrow||(s.contains("今天")&&target!=today)||
                (s.contains("明天")&&target!=tomorrow)||(s.contains("昨天")&&day(made,0)!=day(now,-1)))
            return answer(m,role,"那天我们没约这件事。","",null);
        return answer(m,role,target==today?"嗯，今天的约定取消了。":"嗯，明天的约定取消了。","",clear);
    }
    static LocalActions.Answer reply(PetMind m,Roles.Role role,String s,long now)throws Exception{
        boolean ja=Lang.ja(m.context);
        String salutation=ja&&s.matches("ただいま[〜～ー]*|帰ったよ")?"我回来了":greeting(s),action=wish(s);
        boolean cancel=cancellation(s);
        if(action.isEmpty()&&!cancel&&salutation==null)return null;
        Change clear=new Change(role.id,"",now);
        boolean quiet=m.prefs.getLong(Presence.MUTE,0)>now||Presence.systemQuiet(m);
        if(cancel)return cancelVisit(m,role,s,now,clear);
        if(!action.isEmpty()){
            if(!can(role,action,m))return answer(m,role,"这次先不约这个，换一件一起做的事吧。","",null);
            String what=action.equals("book")?"看书":action.equals("tea")?"喝茶":"看星星";
            String line=Conversation.say(role,"promise","好，明天你回来时，我们一起{事}。").replace("{事}",what);
            return answer(m,role,line,quiet?"":"heart",new Change(role.id,action,now));
        }
        boolean sleep=salutation.equals("晚安");
        String name=Recall.name(LocalActions.memory(m));
        String caller=name.isEmpty()?"":name+"，";
        JSONObject visit=sleep?null:m.visit(role.id);
        Change change=null;
        if(visit!=null){
            int today=day(now,0),target=visit.optInt("day");
            if(today>=target||now<visit.optLong("at"))change=clear;
            String scene=visit.optString("action");
            if(today==target&&now>=visit.optLong("at")&&can(role,scene,m)&&!quiet){
                String line=Conversation.say(role,"meet_"+scene,
                    scene.equals("book")?"昨天说好一起看书。翻到下一页吧。":scene.equals("tea")?"昨天约的茶，趁热喝吧。":"昨天说好要一起看星星。看这颗。");
                return answer(m,role,caller+line,scene,clear);
            }
        }
        // A single explicit appointment takes precedence over a standing
        // greeting only once. Never discard the user's regular routine.
        if(!sleep){
            String arrival=salutation.equals("我回来了")?salutation:s;
            LocalActions.Answer custom=CarePreferences.respond(m,role,arrival,arrival);
            if(custom!=null){custom.visit=change;return custom;}
        }
        String slot=sleep?"night":salutation.startsWith("早")?"morning":"return";
        if(slot.equals("return")){
            if(!quiet&&change==null&&!s.contains("记得")&&!s.contains("猜猜")&&!s.contains("想我")){
                LocalActions.Answer related=m.returnGreeting(role,caller,now);
                if(related!=null)return related;
            }
            if(ja){
                String line=Motive.greeting(m.context,role,"welcome","おかえり。");
                return answer(m,role,caller+line,quiet?"":"hello",change);
            }
            JSONArray rows=m.recent();
            for(int i=rows.length()-1;i>=0;i--){
                JSONObject row=rows.optJSONObject(i);
                if(row==null||row.optInt("skin",-1)!=role.id||row.has("file")||row.has("promptedBy")&&!row.optBoolean("arrival70")||row.optString("a").isEmpty())continue;
                long prev=row.optLong("at"),gap=now-prev;
                if(prev>0&&gap>=0){
                    if(gap>=3*86400000L)slot="returnLong";
                    else if(gap>=3600000L&&day(prev,1)==day(now,0))slot="returnNext";
                    else if(gap>=2*86400000L)slot="returnLong";
                    else if(gap<180000L&&"我回来了".equals(greeting(row.optString("q").replaceFirst("[。！!？?]+$",""))))slot="returnAgain";
                }
                break;
            }
        }
        String fallback=sleep?"晚安。":salutation.startsWith("早")?"早安。":"欢迎回来。";
        String line=Conversation.say(role,"visit_"+slot,Conversation.say(role,slot,fallback));
        return answer(m,role,caller+line,quiet?"":sleep?"sleep":"hello",change);
    }
}
