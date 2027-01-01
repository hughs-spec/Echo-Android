package io.github.hughsspec.echo;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.text.*;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;
import org.json.*;
final class Notebook {
    static final String DATA="notebook33";
    static final int LIMIT=262144;
    static JSONObject all(PetMind m)throws Exception{
        return m.prefs.contains(DATA)?m.open(m.prefs.getString(DATA,"")):new JSONObject();
    }
    static void save(PetMind m,JSONObject notes)throws Exception{
        if(notes.length()>12||notes.toString().getBytes("UTF-8").length>1048576)throw new IOException();
        if(!m.prefs.edit().putString(DATA,m.seal(notes)).commit())throw new IOException();
        m.libraryRevision++;
    }
    static String lookup(PetMind m,String question)throws Exception{
        JSONObject notes=all(m);StringBuilder out=new StringBuilder();
        String query=question.toLowerCase(Locale.ROOT).replaceAll("[\\s，。？?]+","");
        Set<String> keys=new LinkedHashSet<>();
        for(int i=0;i<query.length()&&i<90;i++)keys.add(query.substring(i,Math.min(i+2,query.length())));
        for(Iterator<String> it=notes.keys();it.hasNext();){
            String name=it.next(),content=notes.getString(name);
            String best="";int high=-1;
            for(int i=0;i<content.length();i+=360){
                String part=content.substring(i,Math.min(content.length(),i+480)),low=part.toLowerCase(Locale.ROOT);
                int score=0;for(String k:keys)if(low.contains(k))score+=k.length();
                if(score>high){high=score;best=part;}
            }
            if(high>1||question.contains(name)||question.matches("(?s).*(资料|文档|总结|概括|整理|摘要|笔记).*"))
                out.append("《").append(name).append("》\n").append(best).append("\n");
            if(out.length()>3120)break;
        }
        return Qwen.clip(out.toString(),3200);
    }
    static void edit(Main a,String original,String body){
        PetMind m=PetMind.get(a);
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(a.dp(18),0,a.dp(18),0);
        EditText name=new EditText(a),content=new EditText(a);
        name.setHint("资料名");name.setSingleLine(true);name.setText(original);
        content.setHint("粘贴文字、表格、Markdown 或 JSON");content.setMinLines(4);content.setMaxLines(9);content.setText(body);
        for(EditText e:new EditText[]{name,content}){e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);box.addView(e);}
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle("本机加密保存").setView(box).setNegativeButton("取消",null).setPositiveButton("保存",null);
        if(!original.isEmpty())b.setNeutralButton("删除",(d,i)->new AlertDialog.Builder(a).setMessage("删除这份资料？本机对话里的摘录会保留。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(v,j)->{try{JSONObject data=all(m);data.remove(original);save(m,data);a.home.refresh();}catch(Exception ex){a.toast("未能删除");}}).show());
        AlertDialog d=b.create();if(a.protectChat.isChecked())d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.show();d.getButton(-1).setOnClickListener(v->{
            String k=name.getText().toString().trim(),s=content.getText().toString().trim();
            try{
                JSONObject data=all(m);
                if(k.isEmpty()||k.length()>40||s.isEmpty()||s.getBytes("UTF-8").length>LIMIT){a.toast("请填 1–40 字的标题和 256 KB 以内的内容");return;}
                if(!original.equals(k)&&data.has(k)){a.toast("同名资料已存在");return;}
                if(!original.isEmpty())data.remove(original);save(m,data.put(k,s));d.dismiss();a.home.refresh();a.toast("已保存在本机。对我说「查资料」加关键词。");
            }catch(Exception ex){a.toast("保存失败，最多 12 份、合计 1 MB");}
        });
    }
}
