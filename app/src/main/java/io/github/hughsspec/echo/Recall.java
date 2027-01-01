package io.github.hughsspec.echo;

import java.util.*;
import java.util.regex.*;
import org.json.*;

// These turns are resolved on the phone. The model only sees non-local turns.
final class Recall {
    static final String AUTO="remember_preferences35";
    static final String VALUE="([\\p{L}\\p{N}·]{1,16})";
    static final Pattern NAME=Pattern.compile("^(?:我叫|我的名字是|以后(?:就)?叫我|你可以叫我|改叫我|从现在起叫我|叫我)"+VALUE+"$");
    static final Pattern PREF=Pattern.compile("^我(?:现在|其实|已经|最近)?(最喜欢|很喜欢|喜欢|不再喜欢|不喜欢|讨厌)(?:的(颜色|花|水果|饮料|食物|歌|季节|地方|动物)是)?"+VALUE+"$");
    static final Pattern NAME_Q=Pattern.compile("^(?:你)?(?:还)?(?:记得|知道)?(?:我叫(什么|啥)(名字)?|我的(名字|称呼)(是|叫)?(什么|啥)?|怎么称呼我|该怎么叫我|我让你叫我什么|你要叫我什么|你叫我什么)(吗|呀|呢|啊)?$");
    static final Pattern PREF_Q=Pattern.compile("^(?:你)?(?:还)?(?:记得|知道)?我(最喜欢|喜欢|不喜欢|讨厌)(?:的)?(吃|喝|听|去|看|玩)?(?:的)?(?:是什么|什么|哪种|哪些|啥)?(颜色|花|水果|饮料|食物|歌|季节|地方|动物)?(?:是什么|是啥)?(?:吗|呀|呢|啊)?$");
    static boolean negative(Matcher m){return m.group(1).matches("不再喜欢|不喜欢|讨厌");}
    // Use the same object for comparing, answering and retiring an explicit
    // "我不喜欢…了" and its automatic counterpart. Leave the saved wording intact.
    static String preference(Matcher m){
        String value=m.group(3);
        return negative(m)&&m.group(2)==null&&value.length()>1&&value.endsWith("了")?
            value.substring(0,value.length()-1):value;
    }
    static String personalField(Matcher m){
        return m.group(1).replaceFirst("^(?:我的|咱的|我)","");
    }
    static boolean safe(String s){
        return !s.matches(".*(什么|谁|怎么|为什么|可以吗|对不对|是不是|不记得|可能|好像|还是|其实|了吗|秘密|电话|密码|住址|地址|银行卡|身份证|生病|过敏|诊断|患有|提醒|你帮我|你能|朋友|外卖|出租车|网约车|救护车|醒我|起床|起床了).*")
            &&!s.matches(".*[吗呢吧啊呀嘛么]$")&&!s.matches(".*[0-9]{5,}.*");
    }
    static String name(JSONArray rows)throws Exception{
        for(int i=rows.length()-1;i>=0;i--){
            Matcher m=NAME.matcher(rows.getString(i));
            if(m.matches()&&safe(m.group(1)))return m.group(1);
        }
        return "";
    }
    static boolean conflict(String fact,String old){
        if(old.equals(fact))return true;
        if(CarePreferences.sameEvent(fact,old))return true;
        if(NAME.matcher(fact).matches()&&NAME.matcher(old).matches())return true;
        Matcher p=PREF.matcher(fact),before=PREF.matcher(old);
        if(p.matches()&&before.matches()){
            return preference(p).equals(preference(before))||
                (p.group(2)!=null&&p.group(2).equals(before.group(2))&&p.group(1).equals("最喜欢")&&before.group(1).equals("最喜欢"));
        }
        Matcher a=MemoryTalk.FIELD.matcher(fact),b=MemoryTalk.FIELD.matcher(old);
        return a.matches()&&b.matches()&&personalField(a).equals(personalField(b));
    }
    static boolean save(PetMind m,String fact)throws Exception{
        JSONArray rows=LocalActions.memory(m);
        for(int i=rows.length()-1;i>=0;i--)if(conflict(fact,rows.getString(i)))rows.remove(i);
        if(rows.length()>=200)return false;
        LocalActions.save(m,rows.put(fact));return true;
    }
    static LocalActions.Answer say(String text){return LocalActions.say(text);}
    static LocalActions.Answer answer(PetMind m,String s,String raw)throws Exception{
        boolean explicitQuestion=raw.endsWith("？")||raw.endsWith("?");
        if(NAME_Q.matcher(s).matches()){
            String who=name(LocalActions.memory(m));
            return say(who.isEmpty()?"我还不知道。想让我怎么叫你？":who+"。我记得。");
        }
        Matcher ask=PREF_Q.matcher(s);
        if(ask.matches()&&s.matches(".*(什么|记得|知道|哪些|哪种|啥|吗).*")){
            boolean neg=ask.group(1).matches("不喜欢|讨厌");
            String category=ask.group(3),verb=ask.group(2);
            JSONArray rows=LocalActions.memory(m);ArrayList<String> likes=new ArrayList<>();
            HashSet<String> seen=new HashSet<>();
            for(int i=rows.length()-1;i>=0&&likes.size()<3;i--){
                Matcher f=PREF.matcher(rows.getString(i));
                if(!f.matches())continue;
                String value=preference(f);
                // Old saves can contain conflicting rows. Decide which is current
                // before filtering by polarity, without rewriting a user's vault.
                if(!seen.add(value)||negative(f)!=neg)continue;
                if(category!=null&&!category.equals(f.group(2)))continue;
                if(verb!=null&&!value.startsWith(verb))continue;
                if("最喜欢".equals(ask.group(1))&&!"最喜欢".equals(f.group(1)))continue;
                likes.add(value);
            }
            if(likes.isEmpty())return say("这件事，我还不记得。");
            return say("我记得。你"+(neg?"不喜欢":ask.group(1))+String.join("、",likes)+"。");
        }
        if(s.matches("我回来了|我回来啦|早安|晚安|早上好")){
            String who=name(LocalActions.memory(m));
            if(!who.isEmpty())return new LocalActions.Answer((s.startsWith("我回")?"欢迎回来":s)+"，"+who+"。",s.equals("晚安")?10:3);
        }
        if(explicitQuestion||!m.prefs.getBoolean(AUTO,true)||!safe(s))return null;
        Matcher n=NAME.matcher(s);
        if(n.matches()&&n.group(1).length()<=10){
            String who=n.group(1);
            if(who.matches(".*(了|你|他|她|我|过来|一下|回家|去|来|做|吃|帮|送|开会).*"))return null;
            if(!save(m,"以后叫我"+who))return say("记忆满了，这次没能记下来。");
            return say(who+"。嗯，以后就这样叫你。");
        }
        Matcher pref=PREF.matcher(s);
        if(pref.matches()){
            String value=preference(pref);
            if(value.matches("^(你|我|他|她|这样|这个|那个|它|这里|今天|现在|当时|跟你|和你|被|让你).*"))return null;
            boolean neg=negative(pref);
            if(value.isEmpty()||value.equals("了"))return null;
            String fact="我"+(neg?"不喜欢":pref.group(1))+(pref.group(2)==null?"":"的"+pref.group(2)+"是")+value;
            if(!save(m,fact))return say("记忆满了，这次没能记下来。");
            return say(neg?"嗯，我记住了。你不喜欢"+value+"。":value+"啊。我会记得的。");
        }
        return null;
    }
}
