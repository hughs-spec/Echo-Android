package io.github.hughsspec.echo;
import android.app.NotificationManager;
import android.content.*;
import android.os.SystemClock;
import java.util.*;
import java.text.SimpleDateFormat;
import org.json.*;

// Plan a single optional, contextual return to a topic in the *same* model
// request. No periodic AI calls. Silence and dismissal always take priority.
final class Presence {
    static final String PROMPT=
        "\n你与对方正在用一只屏幕桌宠互动。先体会这一句背后的心情、是否在否定、谁做动作、是否接上上次的事。表现出独立的性格。回答要具体，允许只是短短一句；别每次都安慰或反问，不提程序、标签。"
        +"紧跟心情标签再给一个动作标签，只选[静听][挥手][沉思][坐下][倾听][抱机器人][伸手][哈欠][低头][靠墙][起身]。动作是你自己现在做的，跟话意和前一个姿势衔接；多数时候保持静听。想握手、安慰、击掌时可伸手，只有明确提到小机器人时才抱它。困的时候掩嘴打哈欠，难过时不可打哈欠。靠墙仅限已在屏幕边缘。不重复用户的动作词。示例：[安慰][伸手]手给我。先别急着说。"
        +"只有对方自己将参加面试、考试、汇报、比赛、答辩或演出时，在末尾另起一行写【稍后|明晚|面试后来怎么样了？】。时间只可选半小时、今晚、明午、明晚，必须晚于事件。用你自己的自然短句，最多32字，只针对这次提到的事。避免涉及隐私、健康、金钱、密码、地点和具体姓名；没有合适内容、只是问候、触摸、提醒或不想被打扰就完全省略。对方已给出结果则写【稍后|取消|好】。元数据不会显示。";
    static final String PLAN="concern36",MUTE="silence36",LAST="lastHello36",DAY="helloDay36",COUNT="helloCount36";
    static volatile int pose;
    static volatile boolean rail;
    static long touchAt;
    static String touch="";
    static String lastLine="";
    static long lastAt;
    static void touched(String part){touch=part;touchAt=SystemClock.elapsedRealtime();}
    static String context(PetMind m){
        String now=new SimpleDateFormat("yyyy年M月d日 EEEE HH:mm",Locale.CHINA).format(new Date());
        long elapsed=SystemClock.elapsedRealtime();
        return Vitals.summary(m.context,Math.min(pose,17),m.play.effort.value(m.context,elapsed))+(Roles.current(m.context).allowed[Roles.EAT]?(Roles.fed(m.context)?"，饱饱的":"，有点饿"):"")+"，手机当前的当地时间"+now+"。你知道这台设备的日期和时间，可以据此回答"+(rail?"，在屏幕边缘":"，在屏幕中间")
          +(!touch.isEmpty()&&elapsed-touchAt<90000?"，刚刚"+touch:"");
    }
    static boolean negative(String q){
        return q.matches("(?s).*(别|不想|不要|别再|不需要|不用|不许|不准|没有|并不|不太|不|没|禁止|停止).{0,6}(困|睡|休息|坐|打哈欠|抱|伸手|挥手|碰|贴|站|靠墙|击掌|握手|累).*");
    }
    static int motion(String q,Qwen.Reply r){
        if(negative(q))return 0;
        if(q.matches("(?s).*(难受|想哭|压力|难过|焦虑|心慌|怕|紧张|失落|伤心|担心|委屈).*"))return r.gesture==14?14:11;
        if(q.matches("(?s).*(牵手|握手|击掌|伸出手|贴贴|抱抱|抱一下|拉钩).*"))return 14;
        if(q.matches("(?s).*(困了|想睡|打哈欠|好困|睁不开眼).*"))return 15;
        if(q.matches("(?s).*(坐下|陪我坐|坐一会).*"))return 10;
        if(r.gesture==12&&!q.matches("(?s).*(机器人|电饭锅).*"))return 11;
        if(r.gesture==13)return rail?13:0;
        if(r.gesture==15&&r.mood==3)return 11;
        return r.gesture>=0?r.gesture:DialogueRules.action(q,r.answer,r.mood);
    }
    static LocalActions.Answer silence(PetMind m,String s){
        boolean temporary=s.contains("一会")||s.contains("先")||s.contains("暂时");
        long until=temporary?System.currentTimeMillis()+3600000L:Long.MAX_VALUE;
        if(Lang.ja(m.context))return silenceUntil(m,until,temporary?"うん、これから一時間は静かにしてるね。":"うん、静かにそばにいるね。");
        return silenceUntil(m,until,temporary?"好，接下来一小时我不主动打扰你。":"嗯。我安静地陪你。");
    }
    static LocalActions.Answer silenceUntil(PetMind m,long until,String response){
        m.facts.handled=true;
        m.care.reset();
        m.conversation.reset();
        Play p=m.play;
        p.invite=p.previous=p.context=p.pending="";p.forgetStory();p.forgetPlan();p.cancelGoal();
        // This explicit deadline replaces the short emotional cooldown.
        // Play.after must not add another three minutes for "别打扰".
        p.settleUntil=p.notice=p.walkAfter=0;
        p.responded=true;
        m.prefs.edit().putLong(MUTE,until).remove(PLAN).apply();
        lastLine="";FloatPet.endVisit();
        return new LocalActions.Answer(response,0);
    }
    static LocalActions.Answer command(PetMind m,String s){
        Roles.Role role=Roles.current(m.context);
        s=role.stripCall(s.trim());
        boolean japanese=Lang.ja(m.context);
        // A temporary request for quiet may include the reason in front.
        s=s.replaceFirst("^(?:我)?(?:现在|正在|在|要|得)?(?:开会|上课|工作|学习|赶作业|休息|睡觉)(?:了|呢)?[，,。\\s]+(?=(?:你)?(?:暂时|先)?(?:别|不要|不用))","");
        if(declined(s)){cancel(m);m.facts.handled=true;return new LocalActions.Answer(japanese?"うん、その話はもうしないね。":"嗯，不提了。",0);}
        if(s.matches("^(?:你)?(?:先|暂时)?(?:别|不要|不用|别再)(?:主动|再)?(?:打扰我|来找我|找我|跟我说话|说话|主动说话)(?:了|吧)?$|^(让我|我想)?安静一会儿?$")){
            return silence(m,s);
        }
        if(s.matches("^(你)?(可以|能)(来找我|主动找我|主动说话|说话|找我聊天)了?$")){
            m.play.resume(m,SystemClock.elapsedRealtime());
            return new LocalActions.Answer(japanese?"うん、また話しかけるね。":role.skin.reply("resume","嗯，我在。"),11);
        }
        if(s.matches("^(?:请|帮我)?(?:起身|站起来|起来吧|站好)(吧|了)?$"))return new LocalActions.Answer(japanese?"うん、立つね。":role.skin.reply("stand","嗯。"),16);
        if(s.matches("^(?:来|和我|跟我|我们)?(?:碰个手|握手|牵手|贴贴|击掌|拉钩|把手给我|伸出手)(?:吧|一下|吗)?$"))
            return new LocalActions.Answer(japanese?(s.contains("拉钩")?"うん、約束だよ。":"はい、手をどうぞ。"):s.contains("拉钩")?"嗯，约好了。":role.skin.reply("hand","手给你。"),14);
        if(!m.ready()&&negative(s))return new LocalActions.Answer(japanese?"うん、わかった。":"嗯，听你的。",0);
        if(!m.ready()&&s.matches(".*(我好困|我困了|我想睡了|打个哈欠).*"))return new LocalActions.Answer(japanese?"私も少し眠くなってきた……":"我也有点困了……",15);
        return null;
    }
    static void cancel(PetMind m){
        lastLine="";lastAt=0;
        if(m.prefs.contains(PLAN))m.prefs.edit().remove(PLAN).apply();
    }
    static boolean declined(String q){
        return q.matches("(?s).*(?:(?:别|不必|不用|不要|不许|不想让你|停止)(?:再|主动|继续|来|总是|跟我|问我){0,3}(?:追问|问我|问这|问了|问(?!题)|提起|提这|提了|提(?=面试|考试|汇报|比赛|答辩|演出)|惦记|提醒我这件事)|别再提|不要再提|不想再聊|不想说了).*");
    }
    static boolean finished(String q){
        if(q.matches("(?s).*(?:还没(?:有)?|没有|并未|尚未|暂未|未)(?:结束|搞定|出结果|取消|完成|改期|解决|延期).*"))return false;
        return q.matches("(?s).*(通过了?|过了|没过|考完|完了|结束|搞定|出结果|结果出来了|被拒|被刷|没通过|落选|取消|完成|改期|解决|拿到|说完|不去了|没去|不参加|延期|不用去了|不太顺利|不顺利|很顺利|成功了|失败了).*");
    }
    // Handle refusals and outcomes before any local / remote routing decision.
    static void observe(PetMind m,String q){
        if(Reunion.cancellation(q.replaceFirst("[。！!？?]+$","")))return;
        if(declined(q)||Conversation.changeTopic(q)){cancel(m);return;}
        if(!m.prefs.contains(PLAN)||!finished(q))return;
        try{
            String t=m.open(m.prefs.getString(PLAN,"")).optString("topic");
            if(t.isEmpty()||q.contains(t)||q.contains("考完")&&t.equals("考试")
                ||q.matches(".*(?:这件事|那件事|那个事|已经解决|都结束了|都搞定了).*"))cancel(m);
        }catch(Exception ex){cancel(m);}
    }
    static void erased(PetMind m,String id){
        lastLine="";lastAt=0;
        if(!m.prefs.contains(PLAN))return;
        try{
            JSONObject data=m.open(m.prefs.getString(PLAN,""));
            if(!data.has("source")||data.optString("source").isEmpty()||id.equals(data.optString("source")))cancel(m);
        }catch(Exception ex){cancel(m);}
    }
    // Never schedule a free-form model sentence on the desktop. Both the
    // event and time must fit a narrow, non-sensitive, first-person intent.
    static final java.util.regex.Pattern EVENT=java.util.regex.Pattern.compile(
        "^(?:我)?(?:今天|今晚|明天|明早|明晚|明日|马上|待会儿?|一会儿?|等下|下午|上午)(?:一早|早上|中午|下午|晚上|上午|傍晚)?(?:我)?(?:就|还|马上)?(?:要|得|有|准备|打算|将要)?(?:参加|去|上台|做|有)?(?:一个|个|一场|场|一次|次)?(?:小组|毕业|期中|期末|工作|项目)?(面试|考试|汇报|比赛|答辩|演出)(?:了|啦|呢|呀)?(?:[，,](?:我)?(?:有点|好|很|有些|特别)?(?:紧张|担心|忐忑|期待))?[。！!]*$");
    static String event(String q){
        java.util.regex.Matcher hit=EVENT.matcher(q);
        return hit.matches()?hit.group(1):"";
    }
    static void plan(PetMind m,String q,Qwen.Reply r,long now){
        // A caller without a persisted turn can only propose a local event.
        // Never search backwards through unrelated or retired rows.
        try{
            JSONArray rows=m.recent();
            JSONObject row=rows.optJSONObject(rows.length()-1);
            if(row!=null&&q.equals(row.optString("q"))){
                if(LocalPrivacy.read(m).excluded(row))return;
                plan(m,q,r,now,row.getString("id"));
            }else plan(m,q,r,now,"");
        }catch(Exception ignored){}
    }
    static void plan(PetMind m,String q,Qwen.Reply r,long now,String source){
        observe(m,q);
        if("取消".equals(r.when)){cancel(m);return;}
        String topic=event(q);
        if(topic.isEmpty()||r.later.isEmpty()||r.later.length()>32||m.prefs.getLong(MUTE,0)>now||
            !r.when.matches("半小时|今晚|明午|明晚")||LocalPrivacy.reserved(q))return;
        Calendar due=Calendar.getInstance();due.setTimeInMillis(now);
        if(r.when.equals("半小时")){
            if(!q.matches(".*(马上|待会|一会|等下).*"))return;
            due.add(Calendar.MINUTE,30);
        }else{
            if(!r.when.equals("今晚"))due.add(Calendar.DATE,1);
            due.set(Calendar.HOUR_OF_DAY,r.when.equals("明午")?13:19);
            due.set(Calendar.MINUTE,0);due.set(Calendar.SECOND,0);due.set(Calendar.MILLISECOND,0);
            if(due.getTimeInMillis()<now+1200000)return;
        }
        if(q.contains("明")&&r.when.equals("今晚"))return;
        if(q.matches(".*(明晚|明[天日](傍晚|晚上)).*"))return;
        if(q.matches(".*明[天日](下午|中午).*")&&r.when.equals("明午"))due.set(Calendar.HOUR_OF_DAY,20);
        if(q.matches(".*(今晚|今天晚上).*")&&r.when.equals("今晚"))return;
        try{
            JSONObject data=new JSONObject().put("due",due.getTimeInMillis()).put("topic",topic)
                .put("source",source).put("role",Roles.current(m.context).id).put("schema",61);
            m.prefs.edit().putString(PLAN,m.seal(data)).apply();
        }catch(Exception ignored){}
    }
    static boolean valid(PetMind m,JSONObject data)throws Exception{
        int role=Roles.current(m.context).id;
        String topic=data.optString("topic"),source=data.getString("source");
        if(data.optInt("schema")!=61||data.getInt("role")!=role||!topic.matches("面试|考试|汇报|比赛|答辩|演出"))return false;
        if(source.isEmpty())return true;
        JSONArray rows=m.recent();
        for(int i=rows.length()-1;i>=0;i--){
            JSONObject row=rows.getJSONObject(i);
            if(source.equals(row.optString("id")))
                return row.optInt("skin",-1)==role&&topic.equals(event(row.optString("q")))&&!LocalPrivacy.read(m).excluded(row);
        }
        return false;
    }
    static boolean quiet(PetMind m,long now){
        Calendar c=Calendar.getInstance();c.setTimeInMillis(now);int hour=c.get(Calendar.HOUR_OF_DAY);
        if(hour<8||hour>=22||m.prefs.getLong(MUTE,0)>now)return true;
        if(m.play.settleUntil>SystemClock.elapsedRealtime())return true;
        return systemQuiet(m);
    }
    static boolean systemQuiet(PetMind m){
        try{
            int f=m.context.getSystemService(NotificationManager.class).getCurrentInterruptionFilter();
            if(f!=0&&f!=NotificationManager.INTERRUPTION_FILTER_ALL)return true;
        }catch(Exception ignored){}
        return false;
    }
    // The event is a validated category, never the text of a saved turn.
    static String askAfter(String event,boolean japanese){
        if(!japanese)return event+"顺利吗？";
        switch(event){
            case "面试":return "面接、どうだった？";
            case "考试":return "試験、どうだった？";
            case "汇报":return "発表、うまくいった？";
            case "比赛":return "試合、どうだった？";
            case "答辩":return "口頭試問、どうだった？";
            case "演出":return "本番、どうだった？";
            default:return "";
        }
    }
    static String due(PetMind m,long now)throws Exception{
        SharedPreferences p=m.prefs;
        if(m.busy||m.testing||quiet(m,now)||now-p.getLong(LAST,0)<10800000)return "";
        long mono=SystemClock.elapsedRealtime();
        if(FloatPet.pageVisible()||mono<m.play.notice||mono<m.play.settleUntil||m.play.priority(mono))return "";
        String day=new SimpleDateFormat("yyyyMMdd",Locale.US).format(new Date(now));
        int count=day.equals(p.getString(DAY,""))?p.getInt(COUNT,0):0;if(count>=2)return "";
        Roles.Role role=Roles.current(m.context);
        if(InviteGap.read(p,role,now).until>now)return "";
        String line="",source="";
        if(p.contains(PLAN)){
            try{
                JSONObject data=m.open(p.getString(PLAN,""));
                if(data.optInt("schema")!=61){cancel(m);return "";}
                long at=data.getLong("due");
                if(at>now)return "";
                cancel(m);
                if(now-at>64800000||!valid(m,data))return "";
                source=data.getString("source");
                line=askAfter(data.getString("topic"),Lang.ja(m.context));
            }catch(Exception ignored){cancel(m);return "";}
        }else{
            long gap=now-p.getLong("lastInteraction36",0);
            if(count>0||gap<14400000||gap>259200000)return "";
            String name=Recall.name(LocalActions.memory(m));
            if(name.isEmpty())return "";
            Calendar clock=Calendar.getInstance();clock.setTimeInMillis(now);int h=clock.get(Calendar.HOUR_OF_DAY);
            line=Lang.ja(m.context)?(h<11?"おはよう。":h>=18?"こんばんは。今日もお疲れさま。":"ここにいるよ。")
                :Conversation.say(role,"ambientGreeting",h<11?"早呀。":h>=18?"晚上好。":"我在呢。");
        }
        p.edit().putLong(LAST,now).putInt(COUNT,count+1).putString(DAY,day).apply();
        m.proactive(role.name,line,source);
        return line;
    }
}
