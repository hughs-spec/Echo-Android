package io.github.hughsspec.echo;

import android.os.SystemClock;
import org.json.*;

// Keep the model's optional body language within the local gesture vocabulary.
// No model-chosen command, file name or free text is passed to the action engine.
final class Conversation {
    static final String VOICE=
        "\n先接住这句话。接话时抓住对方刚说的一个具体细节，别把整件事复述一遍。听到结果就顺着结果回应，别又问事情办得怎样。"
        +"可以说自己的小偏好或感受。上一句问过了，这句就给对方留点空隙。少用‘我在’‘慢慢来’‘辛苦了’这类通用开场。没有依据就不要编共同经历。"
        +"身体确实有反应时，原动作标签也可改选一个[比心][拥抱][击掌][送花][庆祝][递茶][招手]，不在正文解释动作。不必每条都动。";
    static final long GAP=2*60*60_000L;
    static String move(String tag){
        switch(tag){
            case "比心":return "heart";
            case "拥抱":return "comfort";
            case "击掌":return "highfive";
            case "送花":return "flower";
            case "庆祝":return "stars";
            case "递茶":return "tea";
            case "招手":return "hello";
            default:return "";
        }
    }
    static boolean changeTopic(String s){
        return s.matches("(?s).*(换个话题|换个话说|聊点别的|别再提(?!醒)|不想再聊|别再问|不用再问|不要再提(?!醒)|不想说这个|先不聊这个).*");
    }
    static boolean listen(String s){
        return s.matches("(?s).*(只想说说|只是想说|就想说说|想吐槽|听我说就好|听我说完|先听我说|只想让你听|别讲道理|别给建议|不需要建议|别安慰我|别追问|别问了).*");
    }
    static boolean eligible(JSONObject row,int role){
        return row!=null&&!row.optBoolean("local",true)&&!row.optBoolean("private")&&!row.optBoolean("external")
            &&!LocalPrivacy.fileTurn(row)&&!LocalPrivacy.legacyReply(row)
            &&!row.has("file")&&row.optInt("skin",0)==role&&!LocalPrivacy.reserved(row.optString("q"))&&!KnowledgeMode.priorDenied(row)
            &&!row.optString("q").isEmpty()&&!row.optString("a").isEmpty();
    }
    // A short exchange can span a restart. Explicit changes of subject and
    // long silences close it. Older relevant material still goes through Grounding.
    static int start(JSONArray rows,int skin,String q,long now){
        if(changeTopic(q))return rows.length();
        int i=rows.length(),count=0;
        boolean resume=q.matches("(?s).*(接着聊|接着说|继续上次|你上次说|上次聊到|上回说).*");
        while(i>0&&count<Qwen.KEEP){
            JSONObject row=rows.optJSONObject(i-1);
            if(row!=null&&row.optInt("skin",0)==skin&&!row.optBoolean("private")&&!row.optString("a").isEmpty()
                    &&changeTopic(row.optString("q")))break;
            if(eligible(row,skin)){
                long at=row.optLong("at",0);
                if(at>0&&now-at>GAP&&!(resume&&count==0))break;
                if(at>0)now=at;
                count++;
            }
            i--;
        }
        return i;
    }
    static String tone(JSONArray rows,int from,int skin,String input){
        if(changeTopic(input))return "对方要换话题，不再提先前的事，也不要设置稍后问候。";
        if(input.matches("(?s).*(你误会|不是这个意思|你理解错|你说反了|不对[，,。！!]|我说的是).*"))
            return "对方正在纠正你。承认刚才误会的那一点，按这次说法接下去。";
        boolean hearing=listen(input),request=input.matches("(?s).*(你觉得|你怎么看|怎么办|给点建议|有什么建议|帮我想).*");
        JSONObject last=null;
        for(int i=rows.length()-1;i>=from;i--){
            JSONObject r=rows.optJSONObject(i);
            if(!eligible(r,skin))continue;
            last=r;break;
        }
        if(hearing||!request&&last!=null&&listen(last.optString("q")))
            return "对方想先说完。只接一句具体、简短的回应，不追问，不给建议，不安排稍后问候，静听。";
        if(last==null)return "";
        if(last.optString("a").matches("(?s).*[?？]\\s*$"))
            return "你刚刚问了一句。留意这次是否是对那句话的简短回答，先回应它。";
        if(last.optInt("m")==3)return "刚才在听对方说心事。留意心情有没有变化，别让对方从头解释。";
        return "";
    }
    static String activity(Play p,long now){
        if(now>=p.remember||ActionBook.actions==null||!ActionBook.actions.has(p.context))return "";
        String what;
        switch(p.context){
            case "ball":what="传球";break;
            case "game":what="邀对方猜拳";break;
            case "win":what="猜拳赢了";break;
            case "lose":what="猜拳输了";break;
            case "draw":what="猜拳打平";break;
            case "photo":what="比划拍照，没开相机";break;
            case "gift":what="藏了个小礼物";break;
            case "comfort":what="靠近安慰对方";break;
            case "highfive":what="和对方击掌";break;
            case "flower":what="递了朵花";break;
            case "heart":what="比了个心";break;
            case "tea":what="做了个递茶的动作";break;
            case "mail":what="折了架纸飞机";break;
            case "firefly":what="接萤火虫";break;
            case "bubble":what="吹泡泡";break;
            case "notes":what="跟着节拍轻轻动了动";break;
            case "dance":what="跳舞";break;
            default:return "";
        }
        return "。刚才在桌宠里"+what+"，若对方接着聊，就顺着这个动作回应。";
    }
    static void enact(PetMind m,String q,Qwen.Reply r,long now){
        if(r.scene.isEmpty()||!m.play.pending.isEmpty()||m.play.awaiting(now)||m.play.requested(now)
                ||m.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis()
                ||Presence.negative(q)||listen(q)||changeTopic(q)
                ||q.matches("(?s).*(别|不要|不许|不想|别再|不需要|不准|停止|禁止|安静|不用|别动|不要动|仅保存|提醒|记住|文件).*"))return;
        String act=Roles.current(m.context).skin.resolve(r.scene);
        if(CarePreferences.avoid(m,act))return;
        if(!ActionBook.actions.has(act)||act.equals(m.play.context)&&now<m.play.remember)return;
        if((r.mood==3||q.matches("(?s).*(难受|想哭|压力|难过|焦虑|失落|伤心|委屈|紧张).*"))
                &&!act.matches("comfort|tea|flower"))return;
        m.play.pending=act;
        m.play.showBy=now+18_000;
    }

    // Minimal offline continuity. Only a mood, expiry and role are retained
    // in memory; no separate copy of the user's words or notes.
    int offlineRole=-1,offlineMood;
    long until;
    void reset(){offlineRole=-1;offlineMood=0;until=0;clearCheckIn();}
    // The optional on-screen question is private. Remember only its opaque
    // row id in this conversation and consume it on the very next turn.
    private String promptId="";
    private long answerUntil;
    // A session-only variation per role and outcome. No event, time or
    // personal history is saved for phrasing. Existing skins need no changes.
    private final java.util.HashSet<String> nextVariant=new java.util.HashSet<>();
    private String outcomeLine(Roles.Role role,String key,String fallback){
        String slot=role.id+"."+key;
        if(nextVariant.remove(slot))return say(role,key+"Again",say(role,key,fallback));
        nextVariant.add(slot);
        return say(role,key,fallback);
    }
    void asked(String id){promptId=id;answerUntil=SystemClock.elapsedRealtime()+300000;}
    void clearCheckIn(){promptId="";answerUntil=0;}
    LocalActions.Answer checkIn(PetMind m,String input)throws Exception{
        long now=SystemClock.elapsedRealtime();
        String id=promptId;
        boolean fresh=!id.isEmpty()&&now<answerUntil;
        clearCheckIn();
        if(!fresh||input.length()>24)return null;
        String s=input.replaceFirst("[。!！~～….]+$","");
        String topic="";
        if(s.matches("我?(?:面试|考试|汇报|比赛|答辩|演出).*")){
            s=s.replaceFirst("^我","");
            topic=s.substring(0,2);s=s.substring(2).replaceFirst("^[，, ]+","");
        }
        String key,scene,fallback;
        int mood;
        if(s.matches("(?:我)?(?:终于|已经)?(?:过了|通过了|考过了|成功了|很顺利|挺顺利的?|顺利|搞定了)(?:啊|呀|啦|哦)?")){
            key="outcomeGood";scene="heart";mood=1;fallback="听到这个，我也笑了。";
        }else if(s.matches("(?:我)?(?:没(?:有)?(?:过|通过|考过|成功)|落选了?|失败了?|被刷了|被拒了|不(?:太|怎么)?顺利|没那么顺利)(?:啊|呀|呢)?")){
            key="outcomeHard";scene="comfort";mood=3;fallback="这一下挺难受的。先缓缓，我陪你。";
        }else if(s.matches("(?:我)?(?:还在等(?:消息|结果)?|还没(?:有)?(?:出结果|结果|消息|结束)|还不知道|结果还没出(?:来)?)(?:呢|啊)?")){
            key="outcomeWait";scene="";mood=0;fallback="那就一起等。想说时再告诉我。";
        }else return null;
        Roles.Role role=Roles.current(m.context);
        JSONArray rows=m.recent();
        JSONObject latest=rows.optJSONObject(rows.length()-1);
        if(latest==null||!id.equals(latest.optString("id"))||latest.optInt("skin",-1)!=role.id)return null;
        String source=latest.optString("promptedBy");
        if(source.isEmpty())return null;
        boolean valid=false;
        for(int i=rows.length()-2;i>=0;i--){
            JSONObject row=rows.optJSONObject(i);
            if(row==null||!source.equals(row.optString("id")))continue;
            String event=Presence.event(row.optString("q"));
            valid=row.optInt("skin",-1)==role.id&&!event.isEmpty()&&(topic.isEmpty()||event.equals(topic))
                &&!LocalPrivacy.read(m).excluded(row);
            break;
        }
        if(!valid)return null;
        m.facts.handled=true;
        m.care.reset();
        Play p=m.play;p.forgetStory();p.forgetPlan();p.cancelGoal();
        if(mood!=1)p.calm(now);
        String gesture=role.dialogue.optString(key+"Gesture",scene);
        int pose=0;
        if(!gesture.isEmpty()&&!Presence.systemQuiet(m)&&m.prefs.getLong(Presence.MUTE,0)<=System.currentTimeMillis()
                &&gesture.equals(role.skin.resolve(gesture))&&role.skin.hasTrack(gesture)){
            p.prepare(role.skin,gesture,now);pose=role.skin.pose(gesture);
        }
        offlineRole=role.id;offlineMood=mood;until=now+15*60000L;
        return new LocalActions.Answer(outcomeLine(role,key,fallback),pose,mood);
    }
    static String say(Roles.Role role,String key,String fallback){
        if(role.dialogue.has(key))return role.dialogue.optString(key,fallback);
        JSONObject lines=role.skin.spec.optJSONObject("replies");
        return lines==null?fallback:lines.optString(key,fallback);
    }
    Qwen.Reply offline(PetMind m,String q)throws java.io.IOException{
        Roles.Role role=Roles.current(m.context);
        q=role.stripCall(q.trim());
        long now=SystemClock.elapsedRealtime();
        int previous=role.id==offlineRole&&now<until?offlineMood:0;
        boolean called=role.called(q);
        String s=q.replaceAll("[，,。.！!？?\\s]","");
        if(s.startsWith(role.name))s=s.substring(role.name.length());
        s=s.replaceFirst("(?i)^echo","");
        String line;
        if(called)line="[平静][招手]"+say(role,"call","我在。");
        else if(changeTopic(q))line="[平静][静听]"+say(role,"topic","嗯，换个话题。");
        else if(listen(q))line="[安慰][静听]"+say(role,"listen","嗯。等你说完。");
        else if(previous==3&&s.matches("(我|现在|我现在)?(好些了|好点了|好多了|没事了|缓过来了|不难过了|没那么难过了|想通了|没那么紧张了)"))
            line="[平静][静听]"+say(role,"relief","嗯。听到你这么说，我放心了一点。");
        else if(previous==3&&s.matches("(你|你还)?(在听吗|在吗|听着吗)|嗯+|然后呢|谢谢你?"))
            line="[安慰][倾听]"+say(role,"stillHere","嗯。还在听。");
        else if(previous==1&&s.matches("嘿嘿+|哈哈+|是呀|对呀|是啊|对啊|嗯+"))
            line="[开心][静听]"+say(role,"joy","我也跟着笑了。");
        else if(!s.matches(".*(没有|不是|并不|不再|没那么|不怎么|不紧张|不难过).*")
                &&s.matches("我?(今天|现在|突然|刚才)?(真的|有点|好|很|特别|太|有些|有一点)?(紧张|难过|委屈|烦|害怕|失落|想哭|不开心|心情不好|孤单)(了|啊|呀|啦)?"))
            line="[安慰][倾听]"+(previous==3?say(role,"patience","要是还难受，就先不用解释。"):say(role,"concern","说不出来的话，就先一起坐一会儿。"));
        else if(s.matches("我?(终于|今天|真的|太|好|很)?(通过了|成功了|搞定了|做到了|完成了|考过了|开心了?|高兴了?)(啦|啊|呀|耶)?"))
            line="[开心][击掌]"+say(role,"celebrate","嗯。真想和你碰一下手。");
        else if(ActionBook.feeling(q).equals("comfort"))
            line="[安慰][倾听]"+(previous==3?say(role,"patience","我在。你可以慢慢说。"):say(role,"tired","辛苦了。先坐一会儿，我陪你。"));
        else if(ActionBook.feeling(q).equals("stars")||KnowledgeMode.celebration(q))
            line="[开心][庆祝]"+say(role,"goodNews","真为你高兴。想听你讲讲那一刻。");
        else if(ActionBook.feeling(q).equals("hello"))
            line="[平静][招手]"+say(role,"hello","回来啦。我在。");
        else if(s.matches("你在吗|在吗|你好|你还在吗|你还好吗"))
            line="[平静][招手]"+say(role,"hello","嗯。听见你叫我了。");
        else if(role.asksIdentity(s))
            line="[平静][招手]"+say(role,"identity","我是"+role.name+"。");
        else if(KnowledgeMode.outside(q))line="[陌生][沉思]"+say(role,"unknown","这个，我没学过。");
        else line="[平静][倾听]"+say(role,"offline","这句我收下了。现在只能留在本机。");
        Qwen.Reply r=new Qwen.Reply(line);
        offlineRole=role.id;offlineMood=r.mood;until=now+15*60_000;
        return r;
    }
}
