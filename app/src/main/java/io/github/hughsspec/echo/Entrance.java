package io.github.hughsspec.echo;

import android.os.SystemClock;
import org.json.JSONArray;

// One short, local interaction. Voice and text use the same explicit command.
// Calling a name or asking about somebody never changes the stored selection.
final class Entrance {
    boolean switching;
    private int visitor=-1;
    private long calledAt;
    private int calls;
    void reset(){visitor=-1;calledAt=0;calls=0;}
    private static LocalActions.Answer line(PetMind m,Roles.Role role,String key,String reply,String act,long now){
        JSONArray entry=role.dialogue.optJSONArray(key);
        if(entry!=null&&entry.length()==2&&role.skin.hasTrack(entry.optString(1))){
            reply=entry.optString(0,reply);act=entry.optString(1,act);
        }
        m.play.cancelGoal();
        if(now<m.play.settleUntil||!role.skin.hasTrack(act))return new LocalActions.Answer(reply,11);
        return m.play.answer(role.skin,act,reply,now);
    }
    LocalActions.Answer change(PetMind m,Roles.Role role,String q,String input){
        long now=SystemClock.elapsedRealtime();
        Roles.Role spoken=CastNames.addressed(input);
        if(spoken!=null&&spoken!=role){
            m.facts.reset();m.facts.handled=true;
            return LocalActions.say("现在是"+role.name+"。想找"+spoken.name+"的话，说「换成"+spoken.name+"」就好。");
        }
        Roles.Role target=CastNames.target(q);
        boolean specific=q.matches("^(?:麻烦你|请你|请|帮我)?(?:把(?:桌宠|角色|伙伴)(?:切换|换)|切换到角色).*");
        if(target==null&&!specific)return null;
        m.facts.reset();reset();
        if(input.contains("?")||input.contains("？"))return LocalActions.say("想换伙伴的话，直接说「换成」加名字就好。");
        if(target==null)return LocalActions.say("没找到这个角色。可以在设置里看看名字。");
        boolean here=target.id==role.id&&!ChatPortrait.fixed(m.context);
        if(!here){
            switching=true;
            try{Roles.choose(m,target);}finally{switching=false;}
        }
        m.facts.handled=true;
        return line(m,target,here?"already":"arrival",here?target.name+"一直在这里呀。":"我是"+target.name+"。","hello",now);
    }
    LocalActions.Answer reply(PetMind m,Roles.Role role,String q){
        long now=SystemClock.elapsedRealtime();
        if(role.called(q)){
            // A name can be the concrete answer to “what does that cloud look like?”
            // Only a pending, explicitly configured ending can outrank a greeting.
            if(m.play.finishingWithName(q,now))return null;
            calls=role.id==visitor&&now-calledAt<14000?calls+1:1;
            visitor=role.id;calledAt=now;
            if(Lang.ja(m.context)){
                if(calls>=3)return LocalActions.say("うん、聞いてるよ。");
                String hello=calls==1?Motive.greeting(m.context,role,"greet","呼んだ？"):"ここにいるよ。どうしたの？";
                return line(m,role,"callJa",hello,"hello",now);
            }
            if(calls>=3)return LocalActions.say(role.dialogue.optString("listening","听见啦。你说，我听着。"));
            return line(m,role,calls==1?"first":"again",Conversation.say(role,"call","我在。"),"hello",now);
        }
        reset();
        if(role.asksIdentity(q))
            return line(m,role,"intro",Conversation.say(role,"identity","我是"+role.name+"。"),"hello",now);
        if(role.dialogue.optJSONArray("hobby")!=null&&q.matches("(?:你)?(?:平时|平常|最|一般|平时最)?(?:都)?(?:喜欢做什么|爱做什么|喜欢干什么|有什么爱好|的爱好是什么|有什么兴趣)(?:呢|呀|啊)?"))
            return line(m,role,"hobby",role.dialogue.optJSONArray("hobby").optString(0),"hello",now);
        return null;
    }
}
