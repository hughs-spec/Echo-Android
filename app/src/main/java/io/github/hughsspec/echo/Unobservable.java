package io.github.hughsspec.echo;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** A present-tense perception claim is different from recalling a conversation. */
final class Unobservable {
    static final Pattern SIGNAL=Pattern.compile("照片|图片|截图|相片|彩票|双色球|大乐透|福彩|体彩|开奖|想|口袋|兜|背包|我(?:的)?(?:包|手|桌)|身后|身边|旁边|面前|窗外|门外|门口|家外|房间里|名字|叫什么|叫啥");
    static final Pattern PET=Pattern.compile("(邻居|朋友|同学|同事|哥哥|姐姐|弟弟|妹妹)(?:的)?(?:家)?(?:养的|的)?(?:那只|小)?(猫|狗|兔子|鹦鹉)(?:咪|狗)?(?:叫(?:什么|啥)(?:名字)?|的名字是(?:什么|啥))[啊呀呢嘛吗]*$");

    static String reply(PetMind m,String q){
        String s=q.replaceAll("[\\s。！!？?~～]+","");
        if(!SIGNAL.matcher(s).find())return null;
        if(s.isEmpty()||Grounding.direct(s)||s.matches(".*(?:提醒|闹钟|仅保存|记住|记下|忘掉|删除|记得|还记|你说过|我说过|说过的|告诉过|提到过|聊过|记忆|记录里|以前的|之前的|根据|假如|假设|如果|写个故事|编故事).*"))return null;
        Roles.Role role=Roles.current(m.context);
        // Explicitly missing input is the only photo case handled here.
        if(s.matches(".*(?:没|没有|还没|从未|未)(?:有)?(?:发|传|上传|给你看)(?:给你|过|给你看)?的?(?:那张|这张)?(?:照片|相片|图片|截图).*(?:谁|什么|哪|多少|几[个人只]|看得到|能看见).*"))
            return Conversation.say(role,"missingImage","我还没见过那张图。");
        if(s.matches(".*(?:照片|相片|图里|图中|图片|截图|附件|视频|文档|资料|文件|笔记|日记|对话|历史|小说|歌词|翻译|举例|是什么意思).*"))return null;
        if(s.matches(".*(?:下期|下一期|明天|明晚|后天|未来|预测|预知|还没开).*")
                &&s.matches(".*(?:彩票|双色球|大乐透|福彩|体彩|开奖).*")
                &&s.matches(".*(?:号码|数字|开什么|开多少|中奖号).*")
                &&!s.matches(".*(?:概率|规则|怎么买|原理|为什么|什么时候|哪天).*"))
            return Conversation.say(role,"futureDraw","没开奖之前，我不知道号码。");
        if(s.matches(".*(?:我|他|她)(?:刚才|刚刚|现在|此刻|心里|脑子里|闭着眼|闭眼|到底|正在|在){0,5}想(?:的是什么|什么|啥|的是谁|的是哪一个|的数字是几)[呀啊呢嘛吗吧]*$"))
            return Conversation.say(role,"thoughts","我听不见心里的声音。你愿意说，我就听。");
        // Restrict this to actual requests for perception. Plain statements,
        // hypothetical situations and time or schedule questions must pass on.
        if(s.matches(".*(?:我(?:的)?(?:口袋|兜|背包|包|手|手心|身后|身边|旁边|面前|桌上|桌子上)|窗外|门外|门口|我家外面|房间里)(?:里|面|头|边|的|现在|还|正|装|放|拿|藏|站|坐|住|着|了|都|有|没有|是|下|在){0,9}(?:什么|啥|谁|几[个只位名]|多少[个只位人]|有没有|是不是|下雨|下雪|晴天|刮风)(?:东西|人|呢|啊|吗|嘛|呀|了|下雨|下雪|在下雨|在下雪|刮风|小猫|小狗)*$")
                &&s.matches(".*(?:看看|看一下|知道|猜|什么|啥|谁|几[个只位名]|多少|有没有|是不是|吗|嘛).*"))
            return Conversation.say(role,"outside","我看不到你那边。说给我听，好吗？");
        Matcher pet=PET.matcher(s);
        if(pet.find()){
            // An existing, explicit name belongs to the ordinary memory route.
            if(knownPet(m,pet.group(1),pet.group(2)))return null;
            return Conversation.say(role,"unknownPet","我还不知道它叫什么。");
        }
        return null;
    }

    static boolean knownPet(PetMind m,String owner,String animal){
        try{
            Pattern relation=Pattern.compile(owner+".{0,9}"+animal+".{0,6}(?:叫|名字是|取名)(?!什么|啥|哪)[\\p{L}]{1,12}");
            JSONArray facts=LocalActions.memory(m);
            for(int i=facts.length()-1;i>=0;i--)if(relation.matcher(facts.optString(i)).find())return true;
            JSONArray rows=LocalPrivacy.forRequest(m,m.recent());
            for(int i=rows.length()-1;i>=0;i--){
                JSONObject row=rows.getJSONObject(i);
                if(row.optBoolean("private")||row.has("file")||row.optString("a").isEmpty())continue;
                String line=row.optString("q");
                if(!line.startsWith("仅保存")&&!line.matches(".*(?:记住|删除|忘掉|改成|[？?]).*")&&relation.matcher(line).find())return true;
            }
        }catch(Exception ignored){return true;}
        return false;
    }
}
