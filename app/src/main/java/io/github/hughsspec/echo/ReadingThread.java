package io.github.hughsspec.echo;

import android.os.SystemClock;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/**
 * Main-thread, single-use pointer to the last reading. No prompt, answer or
 * document body is cached. Only another successfully journalled reading renews
 * it. Opaque IDs are rechecked against the current library before every use.
 */
final class ReadingThread {
    private static final long TTL=5*60_000L;
    private static final String COUNT="[0-9一二三四五六七八九十两]{1,3}";
    private static final Pattern SINGLE=Pattern.compile("第\\s*("+COUNT+")\\s*(?:份|个(?:文件|附件|文档|资料)|篇(?:文档|资料|文章))");
    private static final Pattern POINT=Pattern.compile("前者|后者|最后一份|另(?:外)?一份|另一篇|剩下那份|前一份|后一份|上一份|下一份|这(?:一)?份|那(?:一)?份|(?:刚才|刚刚|上面|刚看过)(?:的)?[这那]?份");
    private static final Pattern GROUP=Pattern.compile("([这那前后]?)("+COUNT+")份|(?:刚才|上面|刚刚|这|那)(?:的)?(?:几份|些文件|些资料|些附件|几个文件|几个附件|几篇文档)|两者");
    private static final Pattern COMPARE=Pattern.compile("^(?:那|请|再|你|帮我|一起|重新|把它们|将它们|继续|给我|这次|能不能|可以|放在一起|放一起|[，, ])*(?:对照|对比|比较|合起来|综合)(?:一下|看看|下|说说|总结|归纳|呢|吧|吗|它们|它们的区别|[？！。?!. ])*$|^(?:它们|它俩|这俩)(?:有)?(?:什么区别|区别在哪|什么不同|哪里不同|一样吗|哪个更.{1,8})[？。?]*$");
    private static final Pattern IMPLICIT=Pattern.compile("^(?:那|那么|还有|再说说|接着说|接着看|然后|至于|那里面的|那其中的)[，, ]*(?:返程|回程|去程|集合|出发|营业|末班车|首班车|截止|入场|参考|具体|详细|的){0,3}(?:时间|日期|地点|位置|路线|交通|费用|末班车|首班车|返程|回程|预算|条件|要求|票价|地址|截止日期|营业时间)(?:呢|写了什么|怎么说)[？。?]*$");
    private static final Pattern NEW_TOPIC=Pattern.compile("换个话题|换话题|不聊|你呢|你自己|你觉得我|我呢|现在几点|提醒我|记住|忘记|删除|清除|你是谁|你喜欢|你叫什么|你会什么");
    static final String MISSING="刚才的资料没接上。告诉我文件名，我再翻一遍。";
    static final String AMBIGUOUS="我还没分清你指哪份。告诉我想看的文件名吧。";
    // Closed vocabulary only. A bare “那第二份呢” can keep the subject
    // without carrying forward a previous prompt, its private text or a guess.
    private static final String[][] ASPECTS={
        {"价格","多少钱|售价|报价|价钱|费用|票价|总价|价格|花费"},
        {"预算","预算|上限"},{"时间","什么时候|几点|日期|时刻|最晚|时间|截止|出发|末班|日程"},
        {"路线","怎么走|怎么去|路线|路程|返程|回程|交通|坐车"},
        {"地点","地址|地点|在哪里|在哪儿|位置|集合地"},
        {"内容","写了什么|内容|讲了什么|总结|概括|摘要|介绍"},
        {"区别","区别|不同|差异|比较|对比"},{"条件","要求|限制|条件|资格"}
    };
    static String subject(String q){
        for(String[] pair:ASPECTS)if(Pattern.compile(pair[1]).matcher(q).find())return pair[0];
        return "";
    }
    static boolean matchesSubject(String subject,String text){
        for(String[] pair:ASPECTS)if(pair[0].equals(subject))return Pattern.compile(pair[1]).matcher(text).find();
        return false;
    }
    private String subject="";
    private List<String> group=Collections.emptyList();
    private int focused=-1,role=-1,revision;
    private long started;
    private boolean localOnly;
    private String journal="";
    void reset(){
        group=Collections.emptyList();focused=role=-1;started=0;journal="";localOnly=false;subject="";
    }

    static final class Request {
        final List<String> group;
        final Set<String> ids=new LinkedHashSet<>();
        final String previous;
        final boolean localOnly;
        int focused=-1;
        String aspect="";
        boolean implicit;
        String problem="";
        Request(List<String> group,String previous,boolean localOnly){
            this.group=group;this.previous=previous;this.localOnly=localOnly;
        }
        void choose(int index){
            if(index<0||index>=group.size()){problem=AMBIGUOUS;return;}
            ids.add(group.get(index));
            focused=ids.size()==1?index:-1;
        }
        boolean hasOrigin(JSONArray rows){
            return rows.length()>0&&previous.equals(rows.optJSONObject(rows.length()-1).optString("id"));
        }
    }

    Request take(PetMind m,String q){
        try{
            if(DocumentScope.hasName(q)||q.matches("(?s).*[.．][a-zA-Z0-9].*")||q.matches("(?s).*[《「“【\"'‘\u0060].*")||NEW_TOPIC.matcher(q).find())return null;
            Matcher index=SINGLE.matcher(q),point=POINT.matcher(q),all=GROUP.matcher(q);
            boolean numbered=index.find(),pointed=point.find(),grouped=all.find();
            if(q.matches("(?s).*(?:第"+COUNT+"份|这份|那份|另一份|两份)(?:工作|礼物|感情|心意|快乐|工资|爱|饭|米饭|便当|外卖|早餐|午餐|晚餐|合同工|职业|兼职|努力).*")&&!q.matches("(?s).*(?:文件|资料|附件|文档).*"))return null;
            boolean compare=COMPARE.matcher(q).matches();
            String next=subject(q);
            boolean implicit=!next.isEmpty()&&!group.isEmpty()&&IMPLICIT.matcher(q).matches()&&!KnowledgeMode.explicit(q)
                    &&!KnowledgeMode.publicLookup(q)&&!Grounding.asks(q);
            // '我要一份米饭' and '买两份午餐' are not requests for a document.
            if(!numbered&&!pointed&&grouped&&!q.matches("(?s).*(文件|附件|文档|资料|对比|对照|比较|合起来|综合|哪份|区别|差别|分别|两者|这[几两二三四五六七八]份|那[几两二三四五六七八]份).*"))grouped=false;
            if(!numbered&&!pointed&&!grouped&&!implicit&&(!compare||group.isEmpty()))return null;
            if(group.isEmpty()&&!numbered&&pointed&&!q.matches("(?s).*(?:另(?:外)?一份|上一份|下一份|最后一份|前一份|后一份).*"))return null;
            if(group.isEmpty()&&!numbered&&grouped&&!q.matches("(?s).*(?:两份对比|上面|刚才|刚刚).*"))return null;
            Request r=new Request(group,journal,localOnly);
            r.implicit=implicit&&!numbered&&!pointed&&!grouped;
            r.aspect=next.isEmpty()&&!subject.equals("区别")?subject:next;
            long age=SystemClock.elapsedRealtime()-started;
            if(group.isEmpty()||age<0||age>TTL||m.libraryRevision!=revision||Roles.current(m.context).id!=role){
                r.problem=MISSING;return r;
            }
            int n=group.size();
            if(DocumentScope.excludes(q)||KnowledgeMode.explicit(q)||DocumentScope.widens(q)){
                r.problem="这次先不查。请直接说要一起看的文件名。";return r;
            }
            if(numbered){
                do{r.choose(LocalActions.number(index.group(1))-1);}while(index.find());
                if(pointed)r.problem=AMBIGUOUS;
            }else if(pointed){
                String match=point.group();
                if(match.equals("前者")||match.equals("后者"))r.choose(n==2?(match.equals("前者")?0:1):-1);
                else if(match.equals("最后一份"))r.choose(n-1);
                else if(match.startsWith("另")||match.startsWith("剩下"))r.choose(n==2&&focused>=0?1-focused:-1);
                else if("前上后下".contains(match.substring(0,1)))r.choose(focused<0?-1:focused+("前上".contains(match.substring(0,1))?-1:1));
                else r.choose(focused);
                if(point.find())r.problem=AMBIGUOUS;
            }else if(grouped||compare){
                if(grouped&&all.group(2)!=null){
                    int count=LocalActions.number(all.group(2));
                    if(count<1||count>n||count!=n&&!"前".equals(all.group(1))&&!"后".equals(all.group(1)))r.problem=AMBIGUOUS;
                    else{
                        int from="后".equals(all.group(1))?n-count:0;
                        for(int i=0;i<count;i++)r.choose(from+i);
                    }
                }else if((compare&&n<2)||(q.contains("两者")&&n!=2))r.problem=AMBIGUOUS;
                else r.ids.addAll(group);
            }else if(focused>=0)r.choose(focused);
            else r.ids.addAll(group);
            if(r.ids.isEmpty()&&r.problem.isEmpty())r.problem=AMBIGUOUS;
            return r;
        }finally{reset();}
    }

    void remember(PetMind m,Request prior,JSONArray read,String turn,boolean keepOffline,String hint){
        reset();
        if(read==null||read.length()==0||read.length()>8)return;
        if(prior==null||read.length()>1){
            ArrayList<String> ordered=new ArrayList<>();
            for(int i=0;i<read.length();i++)ordered.add(read.optString(i));
            group=Collections.unmodifiableList(ordered);
            focused=read.length()==1?0:-1;
        }else{
            group=prior.group;
            focused=prior.focused;
        }
        started=SystemClock.elapsedRealtime();revision=m.libraryRevision;role=Roles.current(m.context).id;
        journal=turn;localOnly=keepOffline;subject=prior==null?hint:prior.aspect;
    }
}
