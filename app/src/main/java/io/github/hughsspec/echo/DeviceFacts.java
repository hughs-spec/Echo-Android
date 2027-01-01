package io.github.hughsspec.echo;
import java.util.*;
import java.text.SimpleDateFormat;
import android.content.*;
import android.os.BatteryManager;

// Read the phone on each turn. Never infer time or battery from a previous reply.
final class DeviceFacts {
    static String format(Calendar d,String pattern){
        SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.CHINA);
        f.setTimeZone(d.getTimeZone());return f.format(d.getTime());
    }
    static LocalActions.Answer reply(PetMind m,String input,Calendar now){
        // Only consume a short salutation or waking-up preamble. Matching a
        // free-form suffix would turn “明天开会，几点？” into the device time.
        String q=CastNames.stripAny(input).replaceAll("[\\s,，。？！!?、　~～]","")
            .replaceFirst("^(?i:(?:echo|你好|您好|早上好|下午好|晚上好|早安|嗨|嘿|喂|在吗|hello|hi)[啊呀哦啦]?){1,3}","")
            .replaceFirst("^我?(?:刚刚|刚才|刚|才)?(?:睡醒|醒来|醒|起床)(?:了呀|了|啦|(?=现在|当前|这会))","")
            .replaceFirst("^(?:麻烦你|麻烦|请问|请)?(?:你|您)?(?:能不能|可不可以|能|可以)?(?:请问|请|还)?(?:帮我|给我|替我)?(?:知道|晓得|告诉我|看一下|看看|看下|查一下|报一下|说一下|说说|问一下|问你一下|能告诉我)?","")
            .replaceFirst("(?:了|的)?[啊吗嘛呀呢啦吧呗么哇哦喽哟哈噢]*$","");
        String tail=Roles.current(m.context).dialogue.optString("clock","。");
        if(q.matches("(?:现在|当前)?(?:手机|平板|设备|我的手机|我的平板)?(?:的)?(?:还剩|剩下|还有)?(?:多少电量|多少电|电量(?:还剩|剩下|还有|是)?多少|电量)")){
            Intent i=m.context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int level=i==null?-1:i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=i==null?0:i.getIntExtra(BatteryManager.EXTRA_SCALE,0);
            int state=i==null?0:i.getIntExtra(BatteryManager.EXTRA_STATUS,0);
            return LocalActions.say(level<0||scale<1?"这次没读到电量。":"现在还有 "+Math.round(level*100f/scale)+"% 的电"+(state==BatteryManager.BATTERY_STATUS_CHARGING?"，正在充电":"")+"。");
        }
        String date="(?:今天|今日|明天|明日|后天|昨天|昨日|前天)";
        String when="(?:几月几[号日]|几号|几日|日期是几号|星期几|周几|礼拜几|哪一天|几月|哪年|哪一年|几几年|什么日子|什么日期|日期|日期和时间|日期时间|几号星期几|几月几[日号]星期几)";
        String time="(?:几时|几点(?:钟|几分|了没|多)?|现在时间|什么时间|多少点|时间|时间是多少|报(?:个|一?下)?时(?:间)?|几点了没有)";
        // A request for minutes only needs a clock context (not a grade).
        if(q.matches("^(?:现在|当前|此刻|这会儿?)(?:是)?几分(?:钟)?(?:了)?(?:(?:能不能|能|可以|请)?(?:说|报|告诉我)(?:一下|下)?(?:完整|准确|具体)(?:的)?时间)?$"))
            return LocalActions.say("现在是 "+format(now,"HH:mm")+tail);
        q=q.replaceFirst("^(?:现在|当前|此刻|这会儿?|当地|本地|手机上|手机|这边)(?:的)?(?!$)","").replaceFirst("^是","");
        if(q.equals("日期")||q.equals("今天的日期"))q="今天几号";
        if(q.matches("^(?:今天|今日)?(?:现在)?(?:是|已经)?"+time+"$")){
            return LocalActions.say("现在是 "+format(now,"HH:mm")+tail);
        }
        if(q.matches("^(?:"+date+"|今年)?(?:的)?(?:日期)?(?:是)?"+when+"$")||q.matches("^(?:今天)?(?:几月几[号日]|几号)(?:现在)?几点$")){
            int days=q.startsWith("前天")?-2:q.startsWith("昨")?-1:q.startsWith("明")?1:q.startsWith("后天")?2:0;
            Calendar d=(Calendar)now.clone();d.add(Calendar.DAY_OF_MONTH,days);
            boolean both=q.endsWith("时间")||q.endsWith("几点");
            String name=new String[]{"前天","昨天","今天","明天","后天"}[days+2];
            return LocalActions.say(name+"是 "+format(d,"yyyy年M月d日，EEEE")+(both&&days==0?"，现在 "+format(now,"HH:mm"):"")+"。");
        }
        return null;
    }
}
