package io.github.hughsspec.echo;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Resolve explicit titles using local metadata before ranking or opening any body. */
final class DocumentScope {
    private static final Pattern SUFFIX=Pattern.compile(
        "\\.(?:txt|md|markdown|rst|adoc|tex|log|html?|csv|tsv|jsonl?|xml|yaml|yml|rtf|ics|vcf|srt|vtt|js|java|py|kt|ts|sql|css|ini|conf|toml|"
        +"pdf|docx?|xlsx?|pptx?|odt|odp|ods|jpe?g|webp|png|bmp|heic|gif|bin|zip|rar|7z|apk|dat|epub|wav|mp3|mp4|m4a)"
        +"(?![a-z0-9_]|\\.[a-z0-9])",Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE=Pattern.compile("[《「“【\"'`]([^》」”】\"'`\\n]{1,240})[》」”】\"'`]");
    // text/* attachments can use custom suffixes. Resolve these against the
    // directory too, without interpreting ordinary domains as documents.
    private static final Pattern EXT=Pattern.compile("\\.[a-z0-9][a-z0-9_+-]{0,23}(?![a-z0-9_]|\\.[a-z0-9])");
    private static final Pattern EXCLUDE=Pattern.compile(
        "除了|除去|除外|以外|之外|排除|忽略|跳过|不算|不含|不包括|不包含|不要|不准|不许|不允许|不需要|不用|禁止|"
        +"(?:别|不|勿)(?:再|去|给我|帮我|把|将|用|要|查|读|碰|发|引用|参考|看|传|选|打开|处理|提取|需要|带上|加上|计入|加入|允许|考虑|使用|涉及|结合|分析|比较|访问|采用|提到|分享)|"
        +"\\b(?:except|skip|exclude|excluding|avoid|ignore|not|never|without|don['’]t)\\b");
    private static final Pattern INTRO=Pattern.compile(
        "(?:查找|查看|查阅|读一下|看一下|帮我看|看看|读读|记得|整理|说说|分析|总结|概括|搜索|解释|"
        +"对比|比较|核对|结合|分别|对照|打开|关于|参考|根据|只看|只用|查|读|看|搜|用|叫|文件|附件|资料|文档|笔记|图片|照片|以及|和|与|跟|及|从|把|在|的|是|问|请)$");
    private static final String MISSING="没有找到你点名的资料。可以在「文件」里确认完整文件名。";
    private static final String DUPLICATE="有几份资料同名。请先在「文件」里确认要用哪一份。";
    private static final Pattern WIDEN=Pattern.compile(
        "(?:其他|其它|别的|更多|其余|所有|全部)(?:的)?(?:相关|有关|关联)?(?:的)?(?:文件|资料|材料|文档|笔记|附件|记录|信息|数据)|"
        +"(?:其他|其它|别的|更多|其余)(?:的)?(?:文件|资料|材料|文档|笔记|附件)中?|"
        +"(?:other|additional|all)\\s+(?:related\\s+)?(?:files|documents|notes)\\b");
    private static final Pattern ONLY=Pattern.compile("仅(?:看|读|参考|根据|查|使用|限)|只(?:看|读|参考|根据|查|用|使用)|\\bonly\\b");
    final Set<String> ids=new LinkedHashSet<>();
    String problem="";
    boolean related,chat;
    String subject="";
    private static final Pattern PERSONAL=Pattern.compile("对话|聊天|交互历史|我(?:之前|曾经|刚才|上次|以前|曾|前面)?(?:说过|说的|告诉过|提到过|讲过|聊过|讲的)");
    static boolean excludes(String q){return EXCLUDE.matcher(q.replaceAll("(?:不要|不用|禁止|别)(?:联网|上网|网搜)","")).find();}
    static boolean widens(String q){return WIDEN.matcher(q).find();}
    boolean explicit(){return !ids.isEmpty()||!problem.isEmpty();}
    boolean accepts(String id){return !explicit()||problem.isEmpty()&&(related||ids.contains(id));}
    static String topic(String text){
        if(text.indexOf('.')<0&&text.indexOf('．')<0)return text;
        String words=EXT.matcher(fold(text)).replaceAll(" ");
        return WIDEN.matcher(words).replaceAll(" ").replaceAll("结合|参考|对比|核对|相关|以及|比较|只看|只读"," ");
    }

    private static String fold(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }
    static boolean hasName(String s){return s.indexOf('.')>=0||s.indexOf('．')>=0?SUFFIX.matcher(fold(s)).find():false;}
    private static boolean boundary(String s,int start){
        if(start==0)return true;
        char prev=s.charAt(start-1);
        if(!Character.isLetterOrDigit(prev)&&"._-".indexOf(prev)<0)return true;
        return INTRO.matcher(s.substring(0,start)).find();
    }
    private static void register(Map<String,List<String>> titles,String name,String id){
        String key=fold(name).trim();
        if(!key.isEmpty())titles.computeIfAbsent(key,k->new ArrayList<>()).add(id);
    }
    private void select(List<String> matches){
        if(matches==null)problem=MISSING;
        else if(matches.size()!=1)problem=DUPLICATE;
        else ids.add(matches.get(0));
    }
    void resolve(String text,boolean fileTopic,JSONArray files,JSONObject notes)throws JSONException{
        String q=fold(text);
        if(!fileTopic&&q.indexOf('.')<0)return;
        Map<String,List<String>> names=new LinkedHashMap<>();
        for(int i=0;i<files.length();i++){
            JSONObject file=files.getJSONObject(i);
            register(names,file.getString("name"),file.getString("id"));
        }
        for(Iterator<String> it=notes.keys();it.hasNext();){
            String name=it.next();register(names,name,"note:"+name);
        }
        // Mask quoted titles first. A suffix inside a quoted filename does not
        // count as a second request, e.g. "notes.txt (copy).md".
        Map<String,List<String>> stems=new LinkedHashMap<>();
        Set<String> suffixes=new HashSet<>();
        for(Map.Entry<String,List<String>> e:names.entrySet()){
            String name=e.getKey();int dot=name.lastIndexOf('.');
            if(dot<=0)continue;
            suffixes.add(name.substring(dot));
            stems.computeIfAbsent(name.substring(0,dot),k->new ArrayList<>()).addAll(e.getValue());
        }
        TreeMap<Integer,String> ordered=new TreeMap<>();
        StringBuilder rest=new StringBuilder(q);
        Matcher quoted=TITLE.matcher(q);
        while(quoted.find()){
            String title=quoted.group(1).trim();
            if(!hasName(title)&&!names.containsKey(title)&&!(fileTopic&&
                    (quoted.group().startsWith("《")||stems.containsKey(title)||EXT.matcher(title).find())))continue;
            List<String> exact=names.get(title);
            List<String> matches=exact==null?stems.get(title):exact;
            select(matches);
            if(matches!=null&&matches.size()==1)ordered.put(quoted.start(),matches.get(0));
            for(int j=quoted.start();j<quoted.end();j++)rest.setCharAt(j,' ');
        }
        String remaining=rest.toString();
        Matcher ext=EXT.matcher(remaining);
        while(ext.find()){
            if(!fileTopic&&!suffixes.contains(ext.group())&&!hasName(ext.group()))continue;
            int end=ext.end();
            String winner=null;
            for(String name:names.keySet()){
                int start=end-name.length();
                if(start<0||!remaining.startsWith(name,start)||!boundary(remaining,start))continue;
                if(winner==null||name.length()>winner.length())winner=name;
            }
            select(names.get(winner));
            if(winner!=null&&names.get(winner).size()==1)ordered.put(end-winner.length(),names.get(winner).get(0));
            if(winner!=null)for(int j=end-winner.length();j<end;j++)rest.setCharAt(j,' ');
        }
        ids.clear();ids.addAll(ordered.values());
        if(ids.size()>8)problem="一次最多查八份资料，请分开问我。";
        // A title is data, never a request to widen or change access.
        String instruction=rest.toString().replaceAll("(?:不要|不用|禁止|别)(?:联网|上网|网搜)","");
        if((explicit()||fileTopic)&&EXCLUDE.matcher(instruction).find()){
            problem="这次先不读。请只告诉我可以查看的文件名。";return;
        }
        subject=ReadingThread.subject(instruction);
        chat=explicit()&&PERSONAL.matcher(instruction).find()&&!ONLY.matcher(instruction).find();
        related=explicit()&&WIDEN.matcher(instruction).find()&&!ONLY.matcher(instruction).find();
    }
}
