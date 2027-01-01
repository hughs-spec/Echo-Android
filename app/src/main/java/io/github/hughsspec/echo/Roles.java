package io.github.hughsspec.echo;
import android.content.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;

// One shared set of semantic action slots. Profiles explicitly opt into each
// motion. A missing or disabled clip cannot silently inherit another skin's art.
final class Roles {
    static final int STAND=16,EAT=17,DIZZY=18;
    static final class Role {
        final String name,style,persona;
        final JSONObject facts,journey,art,dialogue;
        final List<String> names;
        final Pattern call;
        final int id;
        final int[] mapped,ambient,sleepy;
        final JSONObject sheet;
        final boolean[] allowed;
        final DragMotion.Clip dizzy;
        final int pace;
        final ActionBook.Skin skin;
        Role(JSONObject spec,JSONArray names)throws Exception{
            name=spec.getString("name");style=spec.getString("style");id=spec.getInt("id");
            facts=spec.optJSONObject("facts");
            journey=spec.optJSONObject("journey");
            art=spec.has("art")?spec.getJSONObject("art"):new JSONObject();
            dialogue=spec.has("dialogue")?spec.getJSONObject("dialogue"):new JSONObject();
            this.names=Collections.unmodifiableList(CastNames.list(name,spec.optJSONArray("aliases")));
            call=CastNames.call(this.names);
            persona=spec.optString("persona","你是"+name+"。依照自己的经历回答，不知道的事坦率说不知道。");sheet=spec.getJSONObject("sheet");
            mapped=new int[names.length()];allowed=new boolean[mapped.length];
            for(int i:indices(names,spec.getJSONArray("allow")))allowed[i]=true;
            if(!allowed[0])throw new IOException();
            boolean bound=!sheet.optString("binding").isEmpty();
            skin=new ActionBook.Skin(spec.getString("skin"),sheet.has("base")&&Cels.available(sheet.optString("base")),bound);pace=skin.pace;
            if(!Cels.available(sheet.optString("wall"))&&!(bound&&skin.spec.optBoolean("boneWall")))allowed[13]=false;
            JSONObject substitutes=spec.getJSONObject("replace");
            for(int i=0;i<mapped.length;i++){
                int target=allowed[i]?i:index(names,substitutes.optString(names.getString(i),"idle"));
                mapped[i]=allowed[target]?target:0;
            }
            ambient=indices(names,spec.getJSONArray("ambient"));sleepy=indices(names,spec.getJSONArray("sleepy"));
            dizzy=allowed.length>DIZZY&&allowed[DIZZY]?new DragMotion.Clip(ActionBook.library.getJSONObject("clips").getJSONObject(skin.spec.getString("clip")),names,skin.rig==null&&sheet.has("binding")?null:allowed):null;
            if(ambient.length==0||sleepy.length==0)throw new IOException();
        }
        int resolve(int act){return act<0||act>=mapped.length?0:mapped[act];}
        // Only strip a configured form of address at the beginning. A name
        // by itself remains a greeting, and a possessive is part of the query.
        boolean called(String s){return call!=null&&call.matcher(s).matches();}
        boolean asksIdentity(String s){
            return call!=null&&s.matches("(?i)(?:你是谁|你叫什么(?:名字)?|你是哪个|你是哪位|你名字叫什么|你的名字是什么|who ?are ?you|what['’]?s ?your ?name)[呀啊呢嘛吗]*");
        }
        String stripCall(String input){
            return CastNames.strip(call,input);
        }
        // Only direct character questions use this local data. No transcript
        // search or public lookup is needed to talk about the pet's own lore.
        String fact(String question){
            if(facts==null||question.length()>32)return "";
            String q=question.replaceFirst("[呢呀啊嘛哦吗]+$","");
            String key;
            if(q.matches("你(?:的)?(?:来自哪(?:里|儿|部作品|个作品|个游戏|部动漫)|是哪个(?:游戏|动漫|作品)的|是什么角色|出自哪(?:里|部作品|个游戏|部动漫)|出处是什么|原型是谁|原型是什么|有什么来历)"))key="origin";
            else if(q.matches("你(?:最)?(?:擅长什么|会什么|有什么特长|的特长是什么|会什么乐器)"))key="skills";
            else if(q.matches("你(?:有尾巴|有没有尾巴|的尾巴呢|尾巴在哪|的尾巴在哪|长尾巴)"))key="tail";
            else if(q.matches("你(?:的梦想是什么|的理想是什么|有什么梦想|想成为什么样的偶像)"))key="dream";
            else if(q.matches("你(?:在哪(?:儿|里|所学校)?(?:上学|读书)|是哪个学校的|的学校叫什么)"))key="school";
            else if(q.matches("你(?:在什么乐队|在哪个乐队|在乐队里负责什么|弹什么|的乐队叫什么|弹什么乐器)"))key="band";
            else if(q.matches("你(?:最)?(?:喜欢吃什么|爱吃什么)"))key="favourite";
            else if(q.matches("你(?:真|好|很|太|最)?可爱(?:了|啦)?"))key="praise";
            else return "";
            return facts.optString(key);
        }
        boolean tall(){return sheet.optString("body",fish()?"compact":"tall").equals("tall");}
        boolean fish(){return allowed[EAT];}
        String mealLine(String key,String fallback){
            JSONObject lines=dialogue.optJSONObject("meal");
            return lines==null?fallback:lines.optString(key,fallback);
        }
        String file(int act){return sheet.optString(act==13?"wall":act==14?"reach":act==15?"yawn":"eat");}
    }
    static Role[] all;
    static int defaultRole=ChatPortrait.DEFAULT;
    static int index(JSONArray names,String name)throws Exception{
        for(int i=0;i<names.length();i++)if(name.equals(names.getString(i)))return i;
        throw new IOException("Unknown action");
    }
    static int[] indices(JSONArray names,JSONArray seq)throws Exception{
        int[] out=new int[seq.length()];for(int i=0;i<out.length;i++)out[i]=index(names,seq.getString(i));return out;
    }
    static JSONObject souvenirs=new JSONObject();
    static synchronized Role[] all(Context c){
        if(all!=null)return all;
        try(InputStream in=c.getAssets().open("roles.json");ByteArrayOutputStream b=new ByteArrayOutputStream()){
            byte[] buf=new byte[2048];int n;while((n=in.read(buf))!=-1)b.write(buf,0,n);
            JSONObject root=new JSONObject(new String(b.toByteArray(),StandardCharsets.UTF_8));
            ActionBook.load(c);
            if(root.has("souvenirs"))souvenirs=root.getJSONObject("souvenirs");
            JSONArray specs=root.getJSONArray("roles"),names=ActionBook.slots;
            Role[] roles=new Role[specs.length()];
            HashSet<Integer> used=new HashSet<>();
            for(int i=0;i<roles.length;i++){
                roles[i]=new Role(specs.getJSONObject(i),names);
                if(roles[i].id==ChatPortrait.PERSONAL||!used.add(roles[i].id))throw new IOException("Role id");
            }
            defaultRole=root.optInt("defaultRole",ChatPortrait.DEFAULT);
            if(!used.contains(defaultRole))throw new IOException("Missing default role");
            CastNames.catalog=new CastNames(roles);
            return all=roles;
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    static Role current(Context c){
        Role[] list=all(c);for(Role r:list)if(r.id==ChatPortrait.mode(c))return r;
        for(Role r:list)if(r.id==defaultRole)return r;
        return list[0];
    }
    static void choose(Context c,Role next){
        choose(PetMind.get(c),next);
    }
    static void choose(PetMind m,Role next){
        Context c=m.context;if(m.busy||m.testing)return;
        if(next.id==ChatPortrait.mode(c)){
            if(!m.prefs.contains(ChatPortrait.MODE))ChatPortrait.select(c,next.id);
            return;
        }
        RoleSpeech.stop();
        m.resetReading();m.home.reset();m.entrance.reset();m.facts.reset();m.play.reset();m.care.reset();m.conversation.reset();
        Presence.lastLine="";Presence.touch="";Presence.pose=0;Presence.rail=false;
        m.prefs.edit().putInt(ChatPortrait.MODE,next.id).remove(Presence.PLAN).apply();
    }
    static boolean fed(Context c){return PetMind.get(c).full()>60;}
    static LocalActions.Answer meal(PetMind m,String s){
        Role r=current(m.context);
        if(!r.allowed[EAT])return null;
        if(s.matches("^(?:开饭|吃饭|干饭|吃大米饭|来吃饭|来干饭|吃米饭|给你饭|给你一碗饭|喂饭|喂你|喂你吃饭|投喂|给你(?:一碗|一大碗)?(?:白|大)?米饭|给你吃(?:白|大)?米饭|给你一碗白饭|给你白饭|喂你(?:吃)?(?:白|大)?米饭)(?:啦|咯|吧|了|呀|喽|哟|哦|啊)?$")){
            if(fed(m.context))return new LocalActions.Answer(r.mealLine("full","已经吃饱了，谢谢你。"),3);
            m.prefs.edit().putLong("pet_meal",System.currentTimeMillis()).apply();
            return new LocalActions.Answer(r.mealLine("eating","我开动啦。"),EAT);
        }
        if(s.matches("^(你)?(是不是)?(饿了|饿不饿|吃饱了|想吃什么|肚子饿)(吗|嘛|呀)?$"))
            return new LocalActions.Answer(fed(m.context)?r.mealLine("satisfied","吃饱了。"):r.mealLine("hungry","想吃一碗米饭。"),7);
        if(s.matches("^(不要|别|不许)(再)?(讨饭|要饭|要米饭)(了)?$")){
            m.prefs.edit().putLong("noRice36",System.currentTimeMillis()+14400000).apply();
            return new LocalActions.Answer(r.mealLine("quiet","好，我不会再要了。"),6);
        }
        return null;
    }
}
