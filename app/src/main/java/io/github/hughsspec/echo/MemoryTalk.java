package io.github.hughsspec.echo;
import android.os.SystemClock;
import org.json.JSONArray;
import java.util.*;
import java.util.regex.*;

// The same local state machine handles text, dictation and the floating pet.
// A selection is bound to the exact snapshot shown to this user, never an index alone.
final class MemoryTalk {
    static final Pattern ADD=Pattern.compile("^(?:记住|记下|记一下|记一笔|记个事|保存笔记|记到备忘录|永久记住|记在长期记忆里|添加(?:一条)?(?:长期)?记忆|新增(?:一条)?(?:长期)?记忆)(?:一下|这件事)?[，,：:\\s]*(.*)$",Pattern.DOTALL);
    static final Pattern CHANGE=Pattern.compile("^(?:把|将|修改|更新|更正|改一下)(?:一下)?(.+?)(?:改成|改为|换成|改到|修正为|更新为|修改为|变成|为)[，,：:\\s]*(.+)$",Pattern.DOTALL);
    static final Pattern DROP=Pattern.compile("^(?:请)?(?:忘掉|忘记|忘了|删掉|删去|删除|移除|别再记着)(?:一下)?[，,：:\\s]*(.+)$");
    static final Pattern DROP_END=Pattern.compile("^(?:把|将)(.+?)(?:忘掉|忘记|删掉|删除|移除|删了)(?:吧|了)?$");
    static final Pattern NUMBER=Pattern.compile("^(?:选|就选|是)?第?"+LocalActions.NUM+"(?:个|条|项)?(?:吧|那个|那条)?$");
    static final Pattern FIELD=Pattern.compile("^((?:我的|我|咱的)?(?:生日|出生日期|家乡|老家|住址|职业|工作地点|学校|公司|邮箱|手机号|电话|星座|家人|宠物|猫咪|小猫|狗狗|小狗|昵称|名字|最喜欢的.{1,9}|[^，。！？：:]{1,12}的名字))(?:是|叫|为|[:：])(.+)$");
    static final Pattern CONFIRM=Pattern.compile("^(?:确认|确定)(?:删掉|删除|忘记|忘掉|清空)(?:这条|这条记忆|长期记忆)?$");
    static final int PICK=1,DELETE=2,CLEAR=3,EDIT=4;
    int phase;
    long deadline;
    boolean handled;
    String original="",target="",value="",version="";
    final ArrayList<String> choices=new ArrayList<>();
    void reset(){phase=0;deadline=0;choices.clear();original=target=value=version="";}
    void start(int kind,PetMind m){
        phase=kind;version=m.prefs.getString(LocalActions.MEMORY,"");
        deadline=SystemClock.elapsedRealtime()+120000;
    }
    LocalActions.Answer say(String s){handled=true;return LocalActions.say(s);}
    static String tidy(String s){
        return s.trim().replaceFirst("^[「『“‘【\"'，,：: ]+","").replaceFirst("[」』”’】\"'，,。！! ]+$","").trim();
    }
    static String clean(String s){
        return tidy(tidy(s).replaceFirst("^(?:从)?(?:我的)?(?:长期)?记忆(?:里面|里的|里|中的|中|的)?[，,:： ]*","")
            .replaceFirst("^(?:关于|有关|刚才说的|我之前说的|我说过的)","")
            .replaceFirst("(?:的)?(?:这件事|那件事|这条记忆|那条记忆|这条|那条|的长期记忆|的记忆|这段记忆|的事)(?:吧|了)?$",""));
    }
    static String key(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[\\s，,。！!？?、：:「」“”]","");}
    static String label(String s){
        if(Recall.NAME.matcher(s).matches())return "称呼";
        if(Recall.PREF.matcher(s).matches())return "喜好";
        Matcher f=FIELD.matcher(s);
        return f.matches()?Recall.personalField(f):"记住的事";
    }
    static boolean nickname(String s){return s.matches("^(?:我的|我)?(?:名字|姓名|昵称|称呼|你对我的称呼|对我的称呼)$");}
    static String replace(String old,String part,String next){
        String n=tidy(next);
        if(CarePreferences.rule(old)!=null&&!CarePreferences.gesture(n).isEmpty()){
            Matcher context=CarePreferences.RULE.matcher(old);
            if(context.matches()){
                String replacement=old.substring(0,context.end(1))+"的时候"+n;
                if(CarePreferences.rule(replacement)!=null)return replacement;
            }
        }
        if(Recall.NAME.matcher(old).matches()&&!Recall.NAME.matcher(n).matches()){
            if(n.startsWith("我的名字是"))n=n.substring(5);
            return "以后叫我"+n;
        }
        if(n.matches("(?s)^(?:我|以后叫我|叫我|不再|以后我|从现在起).*"))return n;
        Matcher f=FIELD.matcher(old);
        if(f.matches()&&(!part.equals(old)||next.length()<old.length())&&
            (part.equals(f.group(1))||part.equals(label(old))||part.equals(f.group(2))||part.equals("我的"+label(old)))){
            if(n.startsWith(f.group(1))||n.startsWith(label(old)))return n;
            return old.substring(0,f.start(2))+n;
        }
        if(old.contains(part)&&!part.isEmpty()&&!part.equals(old)){
            if(n.startsWith(old.substring(0,old.indexOf(part)))&&old.indexOf(part)>0)return n;
            return old.replace(part,n);
        }
        return n;
    }
    // Slots refer to the encrypted array in insertion order, independent of display order.
    // Always recheck the exact snapshot on the main thread after the dialog closes.
    static boolean removeSelected(PetMind m,String version,BitSet slots)throws Exception{
        if(m.busy||m.testing||slots.isEmpty()||version.isEmpty()||
            !version.equals(m.prefs.getString(LocalActions.MEMORY,"")))return false;
        JSONArray rows=LocalActions.memory(m),keep=new JSONArray();
        if(slots.length()>rows.length())return false;
        for(int i=0;i<rows.length();i++)if(!slots.get(i))keep.put(rows.getString(i));
        LocalActions.save(m,keep);
        return true;
    }
    static boolean change(PetMind m,String expected,String next)throws Exception{
        if(m.busy||m.testing)return false;
        JSONArray a=LocalActions.memory(m);int at=-1;
        for(int i=0;i<a.length();i++)if(a.getString(i).equals(expected)){at=i;break;}
        if(at<0)return false;
        if(next==null)a.remove(at);
        else{
            if(next.trim().isEmpty()||next.length()>600)return false;
            for(int i=0;i<a.length();i++)if(i!=at&&Recall.conflict(next,a.getString(i)))return false;
            a.put(at,next);
        }
        LocalActions.save(m,a);return true;
    }
    LocalActions.Answer choose(PetMind m,String selected)throws Exception{
        original=selected;choices.clear();
        if(value.isEmpty()){
            start(DELETE,m);
            return say(Lang.ja(m.context)?"「"+selected+"」を忘れる？ 「削除する」か「キャンセル」と答えてね。":"要忘掉「"+selected+"」吗？说「确认删除」或「取消」。");
        }
        if(value.equals("\u0001")){
            start(EDIT,m);return say("「"+selected+"」要改成什么？说「改成」加新内容。");
        }
        String replacement=replace(selected,target,value);
        reset();
        if(replacement.equals(selected))return say("这条已经是这样了。");
        if(!change(m,selected,replacement))return say("没改动。请检查新内容是否和另一条重复，或试试更短的说法。");
        return say(Lang.ja(m.context)?"「"+replacement+"」に変更したよ。":"改好了。现在记的是「"+replacement+"」。");
    }
    LocalActions.Answer find(PetMind m,String what,String next)throws Exception{
        reset();target=clean(what);value=next;
        if(target.isEmpty()||target.matches("全部|所有|所有的|一切|都"))return say("你想改哪条长期记忆？告诉我具体内容吧。");
        JSONArray rows=LocalActions.memory(m);
        if(rows.length()==0)return say("长期记忆里还没有内容。");
        Matcher index=NUMBER.matcher(target);
        if(target.startsWith("第")&&index.matches()){
            int i=rows.length()-LocalActions.number(index.group(1));
            if(i<0||i>=rows.length())return say("没找到这个编号。可以说「查看长期记忆」。");
            return choose(m,rows.getString(i));
        }
        if(target.matches("上一条|最近一条|刚才那条|刚记的那条|刚刚记住的那条|最新一条"))return choose(m,rows.getString(rows.length()-1));
        String k=key(target);if(k.isEmpty())return say("你指的是哪条记忆？");
        for(int i=rows.length()-1;i>=0;i--){
            String fact=rows.getString(i),full=key(fact);
            if(full.equals(k))return choose(m,fact);
            if(full.contains(k)||key(label(fact)).equals(k)||nickname(target)&&Recall.NAME.matcher(fact).matches()||
                k.startsWith("我的")&&k.length()>2&&full.contains(k.substring(2)))choices.add(fact);
        }
        if(choices.isEmpty()){reset();return say("长期记忆里没找到这条。可以说「查看长期记忆」。");}
        if(choices.size()==1)return choose(m,choices.get(0));
        int count=choices.size();
        if(count>5){reset();return say("有 "+count+" 条都符合。多说几个字，帮我缩小范围吧。");}
        StringBuilder b=new StringBuilder(Lang.pick(m.context,"你指哪条？回复「第几条」或「取消」。","どれかな？ 番号か「キャンセル」で答えてね。"));
        for(int i=0;i<count;i++)b.append("\n").append(i+1).append(" · ").append(Qwen.clip(choices.get(i),64));
        start(PICK,m);return say(b.toString());
    }
    LocalActions.Answer command(PetMind m,String line,String raw)throws Exception{
        String s=Roles.current(m.context).stripCall(line).replaceFirst("(?i)^Echo[，, ]*","")
            .replaceFirst("^(?:请|麻烦)?(?:你)?(?:帮我|替我|给我)?","").trim();
        if(Lang.ja(m.context)){
            if(s.matches("^(?:覚えておいて|覚えて)[、,:： 　].+"))s="记住"+s.replaceFirst("^覚えて(?:おいて)?[、,:： 　]+","");
            else if(s.matches("^(?:長期記憶(?:を見せて|を表示)?|何を覚えてる|何を覚えている)$"))s="查看长期记忆";
            else if(s.matches("^忘れて[、,:： 　].+"))s="忘掉"+s.replaceFirst("^忘れて[、,:： 　]+","");
            else if(s.matches("^.+を忘れて$"))s="忘掉"+s.substring(0,s.length()-4);
            else if(s.matches("^記憶[、,:： 　]+.+を.+に変更$"))s=s.replaceFirst("^記憶[、,:： 　]+(.+?)を(.+)に変更$","把$1改成$2");
            else if(s.equals("長期記憶をすべて削除"))s="清空长期记忆";
            else if(phase!=0){
                if(s.equals("削除する"))s="确认删除";
                if(s.equals("すべて削除する"))s="确认清空长期记忆";
                if(s.matches("キャンセル|やめる|取り消し"))s="取消";
                if(s.matches("[1-5]番"))s=s.substring(0,1);
            }
        }
        boolean question=raw.endsWith("？")||raw.endsWith("?");
        if(phase!=0&&(SystemClock.elapsedRealtime()>deadline||!version.equals(m.prefs.getString(LocalActions.MEMORY,""))))reset();
        if(phase!=0&&s.matches("取消|算了|不要了?|不用了?|先不删|别删了?|不删了?|保留|取消删除|取消修改|不改了?|别改了?|撤销")){
            reset();return say("好，保持原样。");
        }
        if(phase==PICK){
            Matcher number=NUMBER.matcher(s);
            if(number.matches()&&!question){
                int i=LocalActions.number(number.group(1))-1;
                if(i<0||i>=choices.size())return say("没有这个编号，选刚才列出的那几条吧。");
                return choose(m,choices.get(i));
            }
        }
        if(phase==EDIT&&s.matches("(?s)^(?:改为|改成|换成).+")&&!question){
            value=tidy(s.substring(2));if(!value.isEmpty())return choose(m,original);
        }
        if(CONFIRM.matcher(s).matches()){
            if(!question&&phase==DELETE&&!s.contains("清空")){
                String old=original;reset();
                return say(change(m,old,null)?"好，已经从长期记忆里删掉了。":"这条已经变了，没删除。");
            }
            if(!question&&phase==CLEAR&&s.equals("确认清空长期记忆")){
                reset();LocalActions.save(m,new JSONArray());return say("长期记忆已清空，聊天记录和文件还在。");
            }
            reset();return say("没有确认要删的那条，我没改动记忆。");
        }
        reset();
        if(s.matches("^(?:清空|删除全部|删除所有|忘掉全部|忘记所有)(?:的)?长期记忆$")){
            if(question)return say("可以清空长期记忆，聊天记录和文件会保留。");
            int total=LocalActions.memory(m).length();if(total==0)return say("长期记忆已经是空的。");
            start(CLEAR,m);return say(Lang.ja(m.context)?"長期記憶 "+total+" 件を消す？ 「すべて削除する」か「キャンセル」と答えてね。":"要删除全部 "+total+" 条长期记忆吗？请说「确认清空长期记忆」，或说「取消」。");
        }
        if(s.matches("^(?:清空|删除|忘掉|忘记)(?:所有|全部)?(?:记忆|长期记忆)$"))return say("请说「忘掉」加具体内容。要删全部请明确说「清空长期记忆」。");
        if(s.matches("^(?:查看|查一下|看看|列出|显示|打开|查)?(?:我的|你的|全部|所有)?长期记忆(?:有哪些|都有什么|有什么|里有什么|是什么)?$|^(?:都|还)?(?:记住了什么|记住了啥|记了什么|记得我哪些事|记得我什么|记得哪些事)$")){
            JSONArray rows=LocalActions.memory(m);
            if(rows.length()==0)return say("我还没记下什么。可以说「记住，我喜欢海边」。");
            StringBuilder result=new StringBuilder(Lang.ja(m.context)?rows.length()+" 件覚えているよ。":"我记着 "+rows.length()+" 条。");
            for(int n=1;n<=Math.min(5,rows.length());n++)result.append("\n").append(n).append(" · ").append(Qwen.clip(rows.getString(rows.length()-n),80));
            if(rows.length()>5)result.append(Lang.pick(m.context,"\n全部内容在「长期记忆」里。","\n残りは「長期記憶」で見られるよ。"));
            return say(result.toString());
        }
        if(s.matches("^(?:别|不要|不用|不必|别再|不许)(?:忘记|忘掉|删除|删掉|清空|修改|改动|记住|记下).*"))return say("好，我没有改动长期记忆。");
        Matcher add=ADD.matcher(s);
        if(add.matches()&&!s.startsWith("记住了什么")){
            String fact=tidy(add.group(1));
            if(question||fact.matches("^(?:了|了吗|吗|了没|什么|了么|了呀)$"))return say("想让我记住什么？直接说「记住」加内容就好。");
            if(fact.isEmpty())return say("你想让我记住什么？");
            if(!Recall.save(m,fact))return say("长期记忆已经满了，可以先删掉不再需要的条目。");
            CarePreferences rule=CarePreferences.rule(fact);
            if(rule!=null){
                if(rule.scene.equals("tea")&&CarePreferences.avoid(m,"tea"))return say("我也记得你不喜欢茶。先安静陪着你，好吗？");
                return say("记住了。到时候我会"+CarePreferences.description(rule.scene)+"。");
            }
            return say("嗯，我记住了。");
        }
        if(s.matches("^(?:删除|删掉|取消|修改|把|将).*提醒.*")&&!s.contains("记忆"))return null;
        Matcher drop=DROP.matcher(s),suffix=DROP_END.matcher(s),edit=CHANGE.matcher(s);
        if(drop.matches()||suffix.matches()||edit.matches()||s.matches("^(?:修改|更新|更正)(?:一下)?(?:长期)?记忆.+")){
            if(question)return say("请明确说要修改或忘掉的记忆，我还没做改动。");
            if(s.matches("^(?:删除|删掉|移除|把|将).*(?:文件|聊天记录|交互历史|附件).*")&&!s.contains("记忆"))return null;
            if(drop.matches())return find(m,drop.group(1),"");
            if(suffix.matches())return find(m,suffix.group(1),"");
            if(edit.matches())return find(m,edit.group(1),tidy(edit.group(2)));
            return find(m,s.replaceFirst("^(?:修改|更新|更正)(?:一下)?",""),"\u0001");
        }
        return null;
    }
}
