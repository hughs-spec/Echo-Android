package io.github.hughsspec.echo;

import java.util.Arrays;
import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;

// A short visit is one interaction. Store only its authored action, never
// launcher labels, package names, icon bounds, screenshots or app contents.
final class Explore {
    static final String PAUSE="icon_excursions_paused";
    static final long GAP=185000L;
    private final long[] completed=new long[ActionBook.kinds.length];
    private long expires,repeatUntil;
    private int owner=-1;
    private String scene="";
    void reset(){
        Arrays.fill(completed,0);
        forget();
    }
    boolean recalls(Roles.Role r,String act,long now){return owner==r.id&&now<expires&&scene.equals(act);}
    void forget(){owner=-1;scene="";expires=repeatUntil=0;}
    boolean recent(int kind,long now){return completed[kind]>0&&now-completed[kind]<GAP;}
    // Rank only targets that passed the launcher's visibility filters. A direct
    // request never enters this competition. A favorite cannot monopolize a page.
    static final class Choice {
        final int hour,energy,mood;
        final boolean tired;
        final JSONArray likes;
        final String last;
        Choice(FloatPet s,long now){
            hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            energy=s.mind.play.effort.value(s,now);mood=Vitals.mood(s);
            tired=energy<36||mood==4;
            JSONObject cfg=s.sprite.role.journey;
            likes=cfg==null?null:cfg.optJSONArray(hour>=18?"evening":"day");
            last=s.mind.play.last;
        }
        double score(int kind,String action){
            String type=ActionBook.kinds[kind];
            if(energy<18)return Double.NEGATIVE_INFINITY;
            if(energy<36&&action.matches("bonk|ball|dance|highfive|win"))return Double.NEGATIVE_INFINITY;
            double result=0;
            if(likes!=null)for(int i=0;i<likes.length();i++){
                if(type.equals(likes.optString(i))){result+=Math.max(.5,3.0-i*.95);break;}
            }
            // Prefer a real two-way contact to just looking at a nearer icon.
            // Keep the fallback available if it is the only safe choice.
            if(action.equals("look"))result-=.8;
            if(action.equals("rice"))result+=6;
            if(mood==3||tired){
                if(action.matches("book|tea|look|touch|rain|flower|notes"))result+=1.6;
                if(action.matches("bonk|ball|dance"))result-=2;
            }else if(mood==1&&action.matches("stars|ball|dance|bubble|highfive"))result+=.65;
            if(hour<10&&type.matches("calendar|weather|clock"))result+=1.4;
            if(action.equals(last))result-=1.75;
            return result;
        }
    }

    private static JSONArray story(Roles.Role role,String action){
        JSONObject set=role.journey==null?null:role.journey.optJSONObject("stories");
        JSONArray line=set==null?null:set.optJSONArray(action);
        if(line==null)line=Roles.souvenirs.optJSONArray(action);
        return line!=null&&line.length()==3?line:null;
    }
    // Called at the actual contact or the end of the pose, not when queued.
    void performed(Play play,Roles.Role r,int kind,String action,long now){
        completed[kind]=now;
        play.seen(action,now);
        forget();
        JSONArray line=story(r,action);
        if(line==null)return;
        owner=r.id;scene=action;expires=now+90000;play.why=line.optString(0);
    }
    LocalActions.Answer reply(PetMind m,Roles.Role role,String raw,long now){
        if(raw.length()>48)return null;
        String q=raw.replaceAll("[\\s，,。.!！?？]","").replaceFirst("^(?:请你|请|你能不能|麻烦你)","").replaceFirst("(?:好吗|好不好|吧)$","");
        boolean stop=q.matches("(?:先|以后)?(?:别|不要|不许|不用|停止)(?:再)?(?:自己|主动)?(?:去)?(?:找|碰|摸|动|玩|靠近|戳|敲|探索)(?:我的)?(?:桌面上?的?)?(?:应用)?图标(?:玩|了|互动|玩了)?");
        boolean resume=q.matches("(?:又|重新)?(?:可以|恢复|继续|允许|开启)(?:你)?(?:自己|主动)?(?:去)?(?:找|碰|摸|玩|探索)?(?:桌面上?的?)?图标(?:玩|了|互动|玩了)?");
        stop|=q.matches("(?:先|暂时)?(?:暂停|停止|关闭)(?:自主|自动)?(?:桌面)?图标(?:互动|探索)(?:了)?");
        if(stop||resume){
            if(stop&&recalls(role,m.play.context,now)){m.play.context=m.play.why="";m.play.remember=0;}
            m.facts.handled=true;m.play.forgetStory();m.play.forgetPlan();
            m.prefs.edit().putBoolean(PAUSE,stop).apply();reset();
            return new LocalActions.Answer(stop?"好，我不再自己去碰图标了。":"好，空闲时我会再去找图标玩。",0);
        }
        q=ActionBook.simple(raw);
        if(owner!=role.id||now>=expires){forget();return null;}
        boolean why=q.matches("(?:你)?(?:刚刚|刚才|刚)?(?:你)?(?:为什么|怎么|为啥)(?:又)?(?:要)?(?:跑过去|跑那边|跑去那边|去那儿|去那边|跑到那边|跑去那里|去那里|过去|去找它)(?:了)?(?:呢|呀|啊)?|(?:你)?(?:刚才|刚刚|刚)(?:跑|去|跑到|去了|跑去)(?:哪儿|哪里|哪)(?:去|了|去啦)?(?:呢|呀|啊)?");
        boolean show=q.matches("(?:你)?(?:刚才|刚刚|刚)?(?:从那边)?(?:带回来?|捡到|找到|拿回了?|带了)(?:了)?(?:什么|啥)(?:回来)?(?:了|呀|啊|呢)?");
        boolean repeat=now<repeatUntil&&q.matches("(?:再)?(?:给我|让我)?(?:看一?看|看下|看一下|来一次|来一遍|展示一下)");
        if(!why&&!show&&!repeat){
            if(Conversation.changeTopic(q)||Conversation.listen(q))forget();
            else repeatUntil=0;
            return null;
        }
        JSONArray line=story(role,scene);if(line==null)return null;
        m.facts.handled=true;
        if(why)return new LocalActions.Answer(line.optString(0),0);
        String gift=role.skin.resolve(line.optString(1));
        if(gift.equals("none")||!role.skin.hasTrack(gift)||CarePreferences.avoid(m,gift))
            return new LocalActions.Answer(line.optString(0),0);
        repeatUntil=now+18000;
        return m.play.answer(role.skin,gift,repeat?"这次，靠近一点看。":line.optString(2),now);
    }
}
