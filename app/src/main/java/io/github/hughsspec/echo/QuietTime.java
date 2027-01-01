package io.github.hughsspec.echo;

import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Handle an explicit request before a feeling ("我累了") can consume the
// whole turn. Allow dictation without punctuation, but never match a free
// suffix in quoted text, saved notes or reports of somebody else's request.
final class QuietTime {
    private static final long MINUTE=60000L;
    private static final String CONTEXT="(?:(?:我)?(?:现在|正在|在|要|得|今天)?(?:开会|上课|工作|学习|赶作业|休息|睡觉|(?:有点|好|很|太)?(?:累|难过|困|烦|忙))(?:了|呢)?)?";
    private static final String LENGTH="(?:今天|今晚|一会儿?|半(?:个)?小时|(?:[0-9]{1,4}|(?:[一二两三四五六七八九]?十)?[一二两三四五六七八九]|[一二两三四五六七八九]?十)(?:分钟|(?:个)?小时))";
    private static final Pattern ASK=Pattern.compile(
        "^"+CONTEXT+"(?:接下来|这段时间)?("+LENGTH+")?(?:以?内)?(?:请|麻烦)?(?:你)?(先|暂时)?"
        +"(?:(?:别|不要|不用|不许|停止)(?:再)?(?:主动)?(?:打扰我|来找我|找我|跟我说话|说话|互动|乱跑|乱动|动)|(?:让我|我想|想)?安静)"
        +"("+LENGTH+")?(?:了|吧|好吗|可以吗)?$");
    static LocalActions.Answer respond(PetMind m,String s){
        String q=s.replaceAll("[，,。\\s　]","");
        q=q.replaceFirst("^(?:别|不要|不用)再问了|(?:别|不要|不用)再问了$","");
        long now=System.currentTimeMillis();
        if(q.matches("(?:你)?(?:还要安静多久|还要多久才会主动找我|免打扰还剩多久|还在免打扰吗)")){
            m.facts.handled=true;
            long end=m.prefs.getLong(Presence.MUTE,0);
            String line=end==Long.MAX_VALUE?"等你说「恢复互动」，我再来找你。":
                end<=now?"你设的免打扰时间已经结束了。":
                "还剩 "+((end-now+MINUTE-1)/MINUTE)+" 分钟。说「恢复互动」就能提前结束。";
            return new LocalActions.Answer(line,0);
        }
        Matcher words=ASK.matcher(q);
        if(!words.matches())return null;
        String length=words.group(1)!=null?words.group(1):words.group(3);
        if(length==null&&(q.startsWith("我今天")||q.startsWith("今天")))length="今天";
        if(words.group(1)!=null&&words.group(3)!=null)return clarify(m);
        if(length==null){
            if(q.endsWith("安静")||q.endsWith("安静吧"))return null;
            return Presence.silence(m,words.group(2)==null?"":words.group(2));
        }
        if(length.startsWith("今天")||length.equals("今晚")){
            Calendar next=Calendar.getInstance();next.setTimeInMillis(now);
            next.add(Calendar.DAY_OF_MONTH,1);next.set(Calendar.HOUR_OF_DAY,0);
            next.set(Calendar.MINUTE,0);next.set(Calendar.SECOND,0);next.set(Calendar.MILLISECOND,0);
            return Presence.silenceUntil(m,next.getTimeInMillis(),"嗯，"+length+"我就安静陪着你。");
        }
        if(length.startsWith("一会"))return Presence.silence(m,length);
        long minutes=length.startsWith("半")?30:LocalActions.number(length.replaceFirst("分钟$|个?小时$",""))
            *(length.endsWith("小时")?60L:1L);
        if(minutes<1||minutes>1440)return clarify(m);
        String span=minutes==30?"半小时":minutes%60==0?(minutes/60)+" 小时":minutes+" 分钟";
        return Presence.silenceUntil(m,now+minutes*MINUTE,"好，接下来"+span+"我不主动打扰你。");
    }
    private static LocalActions.Answer clarify(PetMind m){
        m.facts.handled=true;
        return new LocalActions.Answer("要安静多久？可以说「半小时内别打扰我」。",0);
    }
}
