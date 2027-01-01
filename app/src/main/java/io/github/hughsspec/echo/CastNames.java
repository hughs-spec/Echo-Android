package io.github.hughsspec.echo;

import java.util.*;
import java.util.regex.*;
import org.json.*;

// Addressing someone, discussing them, and asking them to change places
// are three distinct intents. All names are quoted literals from the catalog.
final class CastNames {
    static final String GAP="[，,。！!？?、：:~～\\s　]";
    static final String GREET="(?:(?:嗨|你好|嘿|喂|hello|hi)"+GAP+"*)?";
    static final String DIRECT="(?:现在|今天|早安|晚安|开饭|吃饭|你好|在吗|陪我|帮我|看看|给我|请|你|告诉我|仅保存|记住|查一下|换成|切换到|我|几点|能不能|为什么|联网|搜一下|打|别|停|摸|来|给|有点|好累)";
    static final Pattern SWITCH=Pattern.compile("^(?:麻烦你|请你|请|帮我)?(?:把(?:桌宠|角色|伙伴))?(?:切换为|切换成|切换到|换成|换回到|换回|换到)(?:角色)?\\s*(.{1,32}?)(?:吧|啦)?[。！!]*$",Pattern.CASE_INSENSITIVE);
    final LinkedHashMap<String,Roles.Role> names=new LinkedHashMap<>();
    final Map<String,String> phonetic=new LinkedHashMap<>();
    final Pattern publicPrefix,topic,anyName;
    static volatile CastNames catalog=new CastNames(new Roles.Role[0]);

    static ArrayList<String> list(String name,JSONArray aliases){
        ArrayList<String> out=new ArrayList<>();out.add(name);
        if(aliases!=null)for(int i=0;i<aliases.length();i++){
            String a=aliases.optString(i).trim();if(!a.isEmpty()&&!out.contains(a))out.add(a);
        }
        return out;
    }
    static String choices(Collection<String> raw){
        ArrayList<String> labels=new ArrayList<>(raw);
        Collections.sort(labels,(a,b)->Integer.compare(b.length(),a.length()));
        StringBuilder b=new StringBuilder();
        for(String s:labels){if(b.length()>0)b.append('|');b.append(Pattern.quote(s));}
        return "(?:"+b+")";
    }
    static Pattern call(Collection<String> names){
        return Pattern.compile("^"+GREET+choices(names)+"(?![a-z0-9_]|的|是谁|是什么|是不是|在哪|来自|祈祷|祷|求|愿|福|喜欢|叫做)(?:呀|啊)?"+GAP+"*",Pattern.CASE_INSENSITIVE);
    }
    static String strip(Pattern p,String s){
        Matcher prefix=p.matcher(s);
        int start=0;
        while(start<s.length()&&prefix.region(start,s.length()).lookingAt()){
            int end=prefix.end();if(end>=s.length()||end<=start)break;
            start=end;
        }
        return s.substring(start);
    }
    CastNames(Roles.Role[] roles){
        for(Roles.Role r:roles){
            for(String name:r.names){
                String k=name.toLowerCase(Locale.ROOT);
                Roles.Role old=names.put(k,r);
                if(old!=null&&old!=r||k.equals("echo"))throw new IllegalArgumentException("Ambiguous role alias");
            }
            JSONArray variants=r.dialogue.optJSONArray("voiceAliases");
            if(variants!=null)for(int i=0;i<variants.length();i++){
                String alt=variants.optString(i).trim();
                if(!alt.isEmpty())phonetic.put(alt,r.name);
            }
        }
        ArrayList<String> all=new ArrayList<>(names.keySet());all.add("echo");
        String joined=choices(all);
        anyName=call(all);
        publicPrefix=Pattern.compile("^"+GREET+joined+"(?:呀|啊)?(?:"+GAP+"+|(?="+DIRECT+"))",Pattern.CASE_INSENSITIVE);
        topic=Pattern.compile(joined+"(?:是谁|喜欢|的|为什么|是什么)",Pattern.CASE_INSENSITIVE);
    }
    static String stripAny(String s){return strip(catalog.anyName,s);}
    static String query(String s){return catalog.publicPrefix.matcher(s).replaceFirst("");}
    static boolean about(String s){return catalog.topic.matcher(s).find();}
    static Roles.Role addressed(String s){
        for(Roles.Role other:Roles.all){
            Matcher m=other.call.matcher(s);
            if(m.lookingAt()&&m.end()<s.length()&&
                (s.substring(0,m.end()).matches(".*"+GAP+"$")||s.substring(m.end()).matches("(?:打|敲|揍|戳|去找|换成|给我|记住|忘掉|帮我).*")))return other;
        }
        return null;
    }
    static Roles.Role target(String s){
        if(s.length()>60)return null;
        Matcher m=SWITCH.matcher(s);
        return m.matches()?catalog.names.get(m.group(1).trim().toLowerCase(Locale.ROOT)):null;
    }
    static final Pattern SPEECH_PREFIX=Pattern.compile("^(?:请)?(?:切换到|切换成|换成|换回|换到)$");
    static final Pattern SPEECH_SUFFIX=Pattern.compile("^(?:"+GAP+"|"+DIRECT+")");
    static String heard(String s){
        if(s.length()>80)return s;
        for(Map.Entry<String,String> entry:catalog.phonetic.entrySet()){
            String alt=entry.getKey();
            if(catalog.names.containsKey(alt.toLowerCase(Locale.ROOT)))continue;
            int at=s.indexOf(alt);
            if(at<0)continue;
            String prefix=s.substring(0,at),after=s.substring(at+alt.length());
            if(at==0&&(after.isEmpty()||SPEECH_SUFFIX.matcher(after).find())||SPEECH_PREFIX.matcher(prefix).matches()&&after.matches("吧?[。！!]*"))
                return prefix+entry.getValue()+after;
        }
        return s;
    }
}
