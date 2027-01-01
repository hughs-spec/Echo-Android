package io.github.hughsspec.echo;
import android.app.*;
import android.content.*;
import android.os.Build;
import java.util.*;
import java.util.regex.*;
import java.text.SimpleDateFormat;
import org.json.*;
final class LocalActions {
    static final String MEMORY="memory34";
    static final class Answer{
        Reunion.Change visit;
        Homecoming.Link home;
        final String text; final int action,mood;
        Answer(String s,int a){this(s,a,a==12?1:0);}
        Answer(String s,int a,int emotion){text=s;action=a;mood=emotion;}
    }
    static Answer say(String s){return new Answer(s,11);}
    static JSONArray memory(PetMind m)throws Exception{
        return m.prefs.contains(MEMORY)?m.open(m.prefs.getString(MEMORY,"")).getJSONArray("list"):new JSONArray();
    }
    static void save(PetMind m,JSONArray rows)throws Exception{
        LocalPrivacy.save(m,rows);
    }
    static int number(String s){
        if(s==null||s.isEmpty())return 0;
        if(s.matches("[0-9]+"))return Integer.parseInt(s);
        s=s.replace('两','二').replace('〇','零');int t=s.indexOf('十');
        if(t>=0)return (t==0?1:number(s.substring(0,t)))*10+number(s.substring(t+1));
        int n=0;for(char c:s.toCharArray())n=n*10+"零一二三四五六七八九".indexOf(c);return n;
    }
    static final String NUM="([0-9零〇一二两三四五六七八九十]{1,4})";
    static final Pattern REL=Pattern.compile("("+NUM+"|半)\\s*(分钟|分|小时|钟头|天)(?:以|之)?后");
    static final Pattern CLOCK=Pattern.compile("(每天|今天|明天|后天|今晚|明早)?\\s*(凌晨|早上|上午|中午|下午|晚上)?\\s*"+NUM+"(?:点|时|:|：)(半|一刻|三刻|[0-9零一二三四五六七八九十]{1,3})?分?");
    static final class Plan{
        long when; String body;boolean daily;
    }
    static Plan parse(String line,long now){
        String s=line.replaceFirst("^(请|麻烦)?(你)?(帮我|给我)?(设个|设置一个|设置|定个|在)?","").replaceFirst("提醒(一下)?(我)?","").trim();
        if(s.matches(".*(周[一二三四五六日天]|星期|下周|每周|每月|每年|[0-9]+月|[0-9]+号).*"))return null;
        Matcher rel=REL.matcher(s),clk=CLOCK.matcher(s);Plan p=new Plan();
        if(rel.find()){
            String unit=rel.group(3);
            if(rel.group(1).equals("半")&&!unit.matches("小时|钟头"))return null;
            long minutes=rel.group(1).equals("半")?30:number(rel.group(1))*(unit.equals("天")?1440L:unit.startsWith("分")?1L:60L);
            if(minutes<1||minutes>525600)return null;
            p.when=now+minutes*60000;p.body=rel.replaceFirst("");
        }else if(clk.find()){
            String date=clk.group(1),period=clk.group(2),tail=clk.group(4);
            int h=number(clk.group(3)),min="半".equals(tail)?30:"一刻".equals(tail)?15:"三刻".equals(tail)?45:number(tail);
            if(h>23||min>=60)return null;
            if(h<12&&("下午".equals(period)||"晚上".equals(period)||"今晚".equals(date)||"中午".equals(period)&&h<6))h+=12;
            if(h==12&&"凌晨".equals(period))h=0;
            Calendar c=Calendar.getInstance();c.setTimeInMillis(now);c.set(Calendar.HOUR_OF_DAY,h);c.set(Calendar.MINUTE,min);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);
            if("明天".equals(date)||"明早".equals(date))c.add(Calendar.DATE,1);
            if("后天".equals(date))c.add(Calendar.DATE,2);
            p.daily="每天".equals(date);
            if(c.getTimeInMillis()<=now){
                if("今天".equals(date)||"今晚".equals(date))return null;
                c.add(Calendar.DATE,1);
            }
            p.when=c.getTimeInMillis();p.body=clk.replaceFirst("");
        }else return null;
        p.body=p.body.replaceAll("^[，,。！!：:\\s]*(帮我|给我|请|记得|到时候|在)?[，,。！!：:\\s]*","").trim();
        if(p.body.isEmpty()||p.body.length()>160||p.body.matches(".*(下周|星期|周[一二三四五六日天]|每周|每月|每年|[0-9]+月|[0-9]+号|每天|明天|后天|提醒).*"))return null;
        return p;
    }
    static String time(long when,boolean daily){return new SimpleDateFormat(daily?"每天 HH:mm":"M月d日 HH:mm",Locale.CHINA).format(new Date(when));}
    static Answer followUp(PetMind m,String s)throws Exception{
        boolean cancel=s.matches("^(请)?(帮我)?(取消|删除)(刚才|刚刚|上一条|上一个|刚设)(的)?(那条|那个)?提醒$");
        Matcher move=Pattern.compile("^(?:请)?(?:帮我)?(?:把刚才的提醒)?(提前|推迟|延后)(半|"+NUM+")(分钟|小时|分)$").matcher(s);
        if(!cancel&&!move.matches())return null;
        Context c=m.context;JSONObject data=Reminders.plans(c);
        int id=m.prefs.getInt("lastAlarm35",-1);
        JSONObject row=data.optJSONObject(""+id);
        long now=System.currentTimeMillis();
        if(row==null||!row.has("created")||now-row.optLong("created")>600000||row.optLong("t")<=now)
            return say("没找到刚设的提醒。可以对我说「查看提醒」。");
        long previous=row.getLong("t");
        if(cancel){
            data.remove(""+id);Reminders.save(c,data);
            c.getSystemService(AlarmManager.class).cancel(Reminders.token(c,id));
            return say("好，已经取消「"+row.getString("text")+"」的提醒。");
        }
        boolean hours="小时".equals(move.group(4));
        if("半".equals(move.group(2))&&!hours)return say("要改几分钟？");
        long minutes="半".equals(move.group(2))?30:number(move.group(2))*(hours?60L:1L);
        long next=previous+("提前".equals(move.group(1))?-1:1)*minutes*60000;
        if(minutes<=0||minutes>1440||next<=now||row.optBoolean("daily")&&minutes>=1440)
            return say("这个时间不合适，原提醒还在。");
        row.put("t",next);
        Reminders.schedule(c,id,next);
        try{Reminders.save(c,data);}catch(Exception e){Reminders.schedule(c,id,previous);throw e;}
        return say("好，改成"+time(next,row.optBoolean("daily"))+"提醒你"+row.getString("text")+"。");
    }
    static Answer reminders(PetMind m,String s)throws Exception{
        Context c=m.context;
        Matcher cancel=Pattern.compile("^(?:请|帮我)?(?:取消|删除)(?:提醒[，,：: ]*(.+)|(.+?)的?提醒)$").matcher(s);
        if(cancel.matches()){
            String subject=(cancel.group(1)==null?cancel.group(2):cancel.group(1)).trim();
            JSONObject data=Reminders.plans(c);String found=null;
            for(Iterator<String> it=data.keys();it.hasNext();){
                String key=it.next();JSONObject r=data.getJSONObject(key);
                if(!subject.equals(r.getString("text"))&&!("第"+(Integer.parseInt(key)-99)+"条").equals(subject))continue;
                if(found!=null)return say("有同名的提醒。先说「查看提醒」，再告诉我要取消第几条。");found=key;
            }
            if(found==null)return say("没找到这条。可以说「查看提醒」。");
            String what=data.getJSONObject(found).getString("text");data.remove(found);Reminders.save(c,data);
            c.getSystemService(AlarmManager.class).cancel(Reminders.token(c,Integer.parseInt(found)));
            return say("嗯，已经取消「"+what+"」。");
        }
        if(s.matches(".*(取消|移除|删除|不用|别再|不要|别|停止|不想).*提醒.*"))return say("我没修改提醒。可以说「取消提醒」加具体内容。");
        if(s.matches(".*(有哪些提醒|查看提醒|我的提醒|提醒列表|什么提醒|还有.*提醒吗).*")){
            JSONObject all=Reminders.plans(c);StringBuilder b=new StringBuilder();
            for(Iterator<String> i=all.keys();i.hasNext();){String k=i.next();JSONObject item=all.getJSONObject(k);b.append(Integer.parseInt(k)-99).append(" · ").append(time(item.getLong("t"),item.optBoolean("daily"))).append("  ").append(item.getString("text")).append("\n");}
            return say(b.length()==0?"还没有要提醒你的事。":b.toString().trim());
        }
        Plan p=parse(s,System.currentTimeMillis());
        if(p==null)return say("告诉我具体时间和事情吧。比如「十分钟后提醒我喝水」或「明天早上八点提醒我出门」。");
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel chan=nm.getNotificationChannel(Reminders.CHANNEL);
        if(!nm.areNotificationsEnabled()||chan!=null&&chan.getImportance()==0||
            Build.VERSION.SDK_INT>=33&&c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            return say("还没设好。请在系统设置里允许 Echo 发送通知，再告诉我一次。");
        JSONObject data=Reminders.plans(c);int id=100;
        for(Iterator<String> it=data.keys();it.hasNext();){
            JSONObject x=data.getJSONObject(it.next());
            if(p.body.equals(x.optString("text"))&&Math.abs(x.optLong("t")-p.when)<60000&&p.daily==x.optBoolean("daily"))return say("这条已经记下了。");
        }
        while(data.has(""+id))id++;
        if(id>=164)return say("提醒已经满了。先清理一条吧。");
        data.put(""+id,new JSONObject().put("text",p.body).put("t",p.when).put("daily",p.daily).put("created",System.currentTimeMillis()));
        Reminders.schedule(c,id,p.when);
        try{Reminders.save(c,data);}catch(Exception e){c.getSystemService(AlarmManager.class).cancel(Reminders.token(c,id));throw e;}
        m.prefs.edit().putInt("lastAlarm35",id).apply();
        return say("嗯，"+time(p.when,p.daily)+" 提醒你"+p.body+"。");
    }
    static Answer agenda(PetMind m,String day)throws Exception{
        Calendar begin=Calendar.getInstance();begin.add(Calendar.DAY_OF_MONTH,day.equals("明天")?1:day.equals("后天")?2:0);
        begin.set(Calendar.HOUR_OF_DAY,0);begin.set(Calendar.MINUTE,0);begin.set(Calendar.SECOND,0);begin.set(Calendar.MILLISECOND,0);
        Calendar end=(Calendar)begin.clone();end.add(Calendar.DATE,1);
        JSONObject data=Reminders.plans(m.context);List<String> lines=new ArrayList<>();
        for(Iterator<String> it=data.keys();it.hasNext();){
            JSONObject row=data.getJSONObject(it.next());long t=row.getLong("t");
            if(row.optBoolean("daily")&&t<begin.getTimeInMillis()){
                Calendar origin=Calendar.getInstance(),local=(Calendar)begin.clone();origin.setTimeInMillis(t);
                local.set(Calendar.HOUR_OF_DAY,origin.get(Calendar.HOUR_OF_DAY));local.set(Calendar.MINUTE,origin.get(Calendar.MINUTE));t=local.getTimeInMillis();
            }
            if(t>=Math.max(System.currentTimeMillis(),begin.getTimeInMillis())&&t<end.getTimeInMillis())
                lines.add(new SimpleDateFormat("HH:mm",Locale.CHINA).format(new Date(t))+"  "+row.getString("text"));
        }
        Collections.sort(lines);return say(lines.isEmpty()?day+"没有要提醒你的事。":day+"记了这些。\n"+String.join("\n",lines));
    }
    static Answer tryLocal(PetMind m,String input)throws Exception{
        Roles.Role role=Roles.current(m.context);
        String s=role.stripCall(input.trim()).replaceFirst("[。！!？?]+$","").trim();
        if(Reunion.cancellation(s))return Reunion.reply(m,role,s,m.reunionClock.getAsLong());
        if(Presence.declined(s)&&!s.contains("提醒")&&!s.matches(".*(记住|记下|忘记|清除|删除).*")){
            Answer quiet=QuietTime.respond(m,s);
            return quiet!=null?quiet:Presence.command(m,s);
        }
        Answer change=m.entrance.change(m,role,s,input);if(change!=null)return change;
        Answer managed=m.facts.command(m,s,input);if(managed!=null)return managed;
        Answer boundaryRequest=QuietTime.respond(m,s);if(boundaryRequest!=null)return boundaryRequest;
        String detail=role.fact(s);
        if(!detail.isEmpty()){
            if(s.contains("可爱")&&android.os.SystemClock.elapsedRealtime()>=m.play.settleUntil)
                return m.play.answer(role.skin,"hello",detail,android.os.SystemClock.elapsedRealtime());
            return say(detail);
        }
        Answer entrance=m.entrance.reply(m,role,s);if(entrance!=null)return entrance;
        if(s.matches("^(今天|明天|后天)(我)?(有|还有)(哪些|什么)(安排|日程|提醒)(吗)?$"))return agenda(m,s.substring(0,2));
        if(s.matches("^(谢谢|多谢|感谢).*提醒.*"))return say("嗯，你记得就好。");
        if(ActionBook.simple(s).matches("whattimeisit(now)?|tellmethetime"))s="现在几点了";
        Answer clock=DeviceFacts.reply(m,s,Calendar.getInstance());
        if(clock!=null){m.care.deviceTurn=true;return clock;}
        String boundary=Unobservable.reply(m,s);
        if(boundary!=null)return new Answer(boundary,7,6);
        Answer adjustment=followUp(m,s);if(adjustment!=null)return adjustment;
        if(s.contains("提醒")&&(Grounding.direct(s)||s.matches("(?s).*(资料里|文件里|对话里|截图里|之前说过|之前聊过).*")))return null;
        if(!s.matches("^(请|麻烦)?(你)?(帮我|替我)?(记住|记下|记一下).*")&&s.contains("提醒"))return reminders(m,s);
        if(s.matches("^(请)?(不要|别|不用|不必)(帮我)?记.*"))return say("好，我没把它加进记忆。");
        if(role.allowed[Roles.EAT]){
            Answer meal=Roles.meal(m,s);if(meal!=null)return meal;
        }
        Answer greeting=Reunion.reply(m,role,s,m.reunionClock.getAsLong());if(greeting!=null)return greeting;
        Answer custom=CarePreferences.respond(m,role,s,input);if(custom!=null)return custom;
        Answer performance=m.play.accept(m,s,false);if(performance!=null)return performance;
        if(Lang.ja(m.context)){
            Answer ja=JapanesePlay.reply(m,role,s,Calendar.getInstance());
            if(ja!=null)return ja;
        }
        Answer personal=Presence.command(m,s);if(personal!=null)return personal;
        Answer recall=Recall.answer(m,s.replaceFirst("^(?:不对|改一下|说错了)[，, ]+",""),input);
        if(recall!=null){m.facts.handled=true;return recall;}
        if(s.matches("^(?:我|你)?(?:发过|发了|传过|收过|存了|保存了|有|上传过|给你发过)?(?:哪些|什么|多少|几个)文件$|^(?:列出|查看|看看)(?:所有|全部)?文件(?:列表|目录)?$")){
            JSONArray files=m.files();JSONObject old=Notebook.all(m);
            int count=files.length()+old.length();StringBuilder answer=new StringBuilder("这里有 "+count+" 份文件。");
            for(int i=files.length()-1;i>=0&&answer.length()<3500;i--)answer.append("\n").append(files.getJSONObject(i).getString("name"));
            for(Iterator<String> it=old.keys();it.hasNext()&&answer.length()<3500;)answer.append("\n").append(it.next());
            if(answer.length()>=3500)answer.append("\n更多文件可以在「文件」里看。");
            return say(answer.toString());
        }
        if(Grounding.direct(s)||s.matches("(?s).*(文档|文件|截图|附件|笔记里|资料里|资料中|之前聊|上次聊|说过|告诉过你).*"))return null;
        if(m.ready()&&s.contains("记得")&&!s.matches(".*(我喜欢什么|我叫什么|我的名字|记了什么).*"))return null;
        if(s.matches(".*(记得|记了什么|记住了什么|我的记忆|备忘录|我说过|我喜欢什么|我叫什么|查记忆|我告诉过你).*")){
            m.facts.handled=true;
            JSONArray a=memory(m);
            if(a.length()==0)return say("我还没记下什么。你可以说「记住……」。");
            int best=0;String found="";StringBuilder list=new StringBuilder();
            String query=s.replaceAll("你还|你记得|记得|我说过|我告诉过你|是什么|什么|吗|呢|我|的","").trim();
            for(int i=a.length()-1;i>=0;i--){
                String fact=a.getString(i);int score=0;
                for(int k=0;k<query.length();k++)if(fact.indexOf(query.charAt(k))>=0)score++;
                if(score>best){found=fact;best=score;}
                if(i>=a.length()-5)list.append("· ").append(fact).append("\n");
            }
            if(best<Math.min(2,query.length())&&!query.isEmpty()&&!s.matches(".*(记了什么|记住了什么|我的记忆|备忘录|查记忆).*"))return say("这件事，我还不记得。");
            return say(best>0?"我记得，你说过「"+found+"」。":"我最近记下了这些。\n"+list.toString().trim());
        }

        if(!m.ready()&&s.matches(".*(坐下|坐一会|抱抱|抱起.{0,4}机器人|抱着.{0,4}机器人|挥手).*")){
            int act=DialogueRules.action(s,"",0);if(act==0)return say("好。");
            if(act==12&&!role.allowed[12])return say(Conversation.say(role,"noCompanion","我这里没有小机器人。"));
            return new Answer(act==10?"嗯，陪你坐一会儿。":act==12?"它也在这里。":act==14?"嗯。靠近一点。":"嗯，我在。",act);
        }
        if(!m.ready()&&role.skin.spec.optBoolean("legacyGreeting")&&s.matches("你好|在吗|早安|晚安|我回来了|我好累|抱一下|陪陪我"))return new Answer("我在。",DialogueRules.action(s,"",0));
        return null;
    }
}
