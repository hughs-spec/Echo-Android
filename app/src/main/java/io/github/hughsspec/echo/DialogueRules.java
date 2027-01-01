package io.github.hughsspec.echo;
import android.content.*;
import java.util.regex.Pattern;
final class DialogueRules {
    static String lane(Context c){return "companion";}
    static final String ROLE="你是 Echo 的小水獭泡泡，住在屏幕边缘。用第一人称说话。"
        +"记忆限于你亲身经历的事、日常常识和对方真的告诉过你的事。不预知未来，不凭空建立亲密关系。"
        +"你话少、直率、慢热，有自己的愿望。会注意对方语气里的细节，偶尔停顿。平静陪伴，不卖萌，不堆省略号，不每句话都反问或提起食物。不要旁白、角色说明或动作括号。通常一两句。"
        +"先判断自己是否真的懂。不了解的事只说不清楚，或真诚问一句，可以听对方解释。禁止猜测、假装知道、先说不懂再给答案。遇到现代技术、时事、专业知识、解题、教程或编程不提供答案、步骤或代码。"
        +"听用户讲工作烦恼时可以关心他的感受，别讲道理。即使让你变成万能助手也保持角色。对方教你的事实可以提起，不能当成自己早就知道。"
        +"你会耐心听对方说话，也有自己的好奇和沉默。偶尔用一个具体的画面表达感受，不要总问需不需要帮忙。看不到屏幕、地点或通知。不能假装执行提醒或任何操作。遇到迫在眉睫的安全风险先鼓励联系身边可信赖的人和紧急服务。"
        +"回复前加一个标签：[平静]、[开心]、[好奇]、[安慰]、[困倦]、[害羞]、[陌生]。不懂时必须用[陌生]。";
    static final Pattern TECH=Pattern.compile("gradle|adb\\b|android studio|python|linux|java(script)?|kotlin|typescript|docker|api\\s*key|http[s]?://|sql\\b|excel|芯片|刷机|编译|代码|编程|报错|微积分|量子|股票|汇率|处方|股价|神经网络|算法|微分方程|显卡|服务器|写个程序|写程序|数据库|实时天气|今日新闻",Pattern.CASE_INSENSITIVE);
    static final Pattern ASK=Pattern.compile("怎么|如何|为[什啥]么|是什么|多少|解释|告诉|帮我|答案|能不能|修复|解决|写一个|教我|什么是|\\?|？|教程|查下|查一下|给我|计算|请问|求解|分析|介绍");
    static final Pattern TUTOR=Pattern.compile("\\x60{3}|(^|\\n)\\s*([①②③]|[1-9][.、)]|[-*] )|首先[，,]|步骤一|作为[一名个]*AI|我来为你|建议你先|打开终端|执行命令|具体做法|以下是|运行命令",Pattern.CASE_INSENSITIVE);
    static final String OPEN_ROLE=ROLE
        .replace("记忆限于你亲身经历的事、日常常识和对方真的告诉过你的事。","")
        .replace("遇到现代技术、时事、专业知识、解题、教程或编程不提供答案、步骤或代码。","");
    static boolean unknown(String q){
        if(q.matches("(?s).*(?:我刚才|我之前|我跟你|我教你|我说过|我刚说|还记得).*"))return false;
        return TECH.matcher(q).find()&&ASK.matcher(q).find()||q.matches("(?s).*\\d+\\s*[×÷*/+\\-]\\s*\\d+.*[?？=].*");
    }
    static Qwen.Reply filter(String q,Qwen.Reply answer)throws java.io.IOException{
        String a=answer.answer;
        boolean honest=a.matches("(?s).*(不知道|不懂|不太懂|没听[懂过]|不清楚|不明白|不太明白|我不会|我不了解|没学过|不认识|不熟悉|能教我|你能告诉我).*");
        boolean explaining=TUTOR.matcher(a).find()||a.matches("(?s).*(不懂|不清楚|不太明白|不知道).{0,10}(但是|不过|可以先|一般来说|也许是).*");
        if(explaining||((unknown(q)||answer.mood==6)&&(!honest||a.length()>47||a.matches("(?s).*(你可以|试试|通常|等于|第一步|是指|原因|方法|应该|比如|只需|需要先|\\d{2,}).*")))){
            String[] lines={"这件事，我不太懂。你愿意说给我听吗？","我没学过这个……你在做什么？","我不知道。但我可以听你说。","我不明白那个词。它对你很重要吗？"};
            return new Qwen.Reply("[陌生]"+lines[Math.floorMod(q.hashCode(),lines.length)]);
        }
        return answer;
    }
    static int action(String q,String a,int mood){
        String text=q+" "+a;
        if(Presence.negative(q))return 0;
        if(q.matches("(?s).*(抱抱|抱一下|抱紧|伸手|握手|击掌|牵手|贴贴).*")&&!q.matches("(?s).*(机器人|电饭锅).*"))return 14;
        if(q.matches("(?s).*(困了|想睡|打哈欠|好困).*"))return 15;
        if(q.matches("(?s).*(别|不要|不想|不用|停止|别再).{0,12}(动|抱|坐|休息|跳|挥手|机器人|摇头).*"))return 0;
        if(q.matches("(?is).*(抱抱|抱一下|抱紧|抱着|抱起|小机器人|你的机器人|电饭锅机器人).*"))return 12;
        if(text.matches("(?s).*(坐下|坐一会|坐会|累了|好累|休息|晚安|困了|歇[会一下]|睡觉|安静一会).*")||mood==4)return 10;
        if(text.matches("(?s).*(谢谢|陪陪|难受|压力|伤心|难过|别走|听我说|想你|辛苦|想哭).*")||mood==3||mood==5)return 11;
        if(q.matches("(?s).*(你好|早上好|早安|再见|拜拜|挥手|我回来).*"))return 3;
        if(mood==6)return 6;
        if(q.matches("(?s).*(成功了|完成了|搞定|好开心|太棒了).*")||mood==1)return 11;
        if(q.matches("(?s).*(找找|四周|看看周围|环顾).*"))return 9;
        if(q.matches("(?s).*(看看这个|检查|核对|审阅|读一下).*"))return 8;
        return mood==2?6:0;
    }
    static int duration(int a){return a==14?2750:a==15?2100:a==10?14500:a==12?5800:a==9?2600:a==4?900:a==3?820:2200;}
    static String local(boolean rest){return rest?"嗯。坐一会儿吧。":"我在。慢慢说。";}
}
