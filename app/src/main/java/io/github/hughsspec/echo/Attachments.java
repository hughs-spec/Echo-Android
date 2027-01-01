package io.github.hughsspec.echo;
import android.app.*;
import android.content.*;
import android.database.*;
import android.graphics.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.os.*;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

final class Attachments {
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    static final Handler ui=new Handler(Looper.getMainLooper());
    static final int PICK=83;
    static final String OWNER=BuildConfig.APPLICATION_ID;
    static void pick(Main a){
        try{a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),PICK);}
        catch(Exception e){a.toast(Lang.pick(a,"请从相册或文件管理器分享给Echo。","写真やファイルから Echo に共有してください。"));}
    }
    static boolean accepts(Uri u){
        return u!=null&&"content".equals(u.getScheme())&&u.getAuthority()!=null&&!u.getAuthority().contains(OWNER);
    }
    static void add(Set<Uri> out,Uri u){if(accepts(u))out.add(u);}
    static void clip(Set<Uri> out,ClipData d){
        if(d!=null)for(int i=0;i<d.getItemCount()&&i<=20;i++)add(out,d.getItemAt(i).getUri());
    }
    static Set<Uri> items(Intent data){
        Set<Uri> out=new LinkedHashSet<>();
        if(data==null)return out;
        try{
            clip(out,data.getClipData());add(out,data.getData());
            if(Intent.ACTION_SEND.equals(data.getAction()))add(out,(Uri)data.getParcelableExtra(Intent.EXTRA_STREAM));
            if(Intent.ACTION_SEND_MULTIPLE.equals(data.getAction())){
                ArrayList<Uri> many=data.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if(many!=null)for(Uri u:many){add(out,u);if(out.size()>20)break;}
            }
        }catch(RuntimeException invalid){out.clear();}
        return out;
    }
    static void share(Main a,Intent i){
        if(i==null||(!Intent.ACTION_SEND.equals(i.getAction())&&!Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())))return;
        a.setIntent(new Intent(a,Main.class));a.showSettings(false);
        Set<Uri> files=items(i);
        if(files.isEmpty()){
            try{
                CharSequence text=i.getCharSequenceExtra(Intent.EXTRA_TEXT);
                if(text!=null&&text.length()>0&&text.length()<=4000){
                    if(a.home.input.length()!=0){a.toast(Lang.pick(a,"先保留了你正在写的内容，请稍后再分享。","入力中の内容を残しました。あとでもう一度共有してください。"));return;}
                    a.home.input.setText(text.toString());a.home.input.setSelection(text.length());return;
                }
            }catch(RuntimeException ignored){}
            a.toast(Lang.pick(a,"没有可读取的附件","読み込めるファイルがありません"));return;
        }
        if(files.size()>20){a.toast(Lang.pick(a,"一次最多接收 20 项","一度に 20 件までです"));return;}
        new AlertDialog.Builder(a).setTitle(Lang.pick(a,"收进记忆？","記憶に追加しますか？")).setMessage(files.size()+Lang.pick(a," 个附件将加密保存在本机。联网回答时，相关的文字摘录可能发给千问。"," 件を端末内で暗号化して保存します。オンラインでの返事には、関連する抜粋を Qwen に送る場合があります。"))
            .setPositiveButton(Lang.pick(a,"收下","追加"),(d,n)->receive(a,files,null)).setNegativeButton(Lang.pick(a,"取消","キャンセル"),null).show();
    }
    static boolean drag(Main a,DragEvent e){
        if(e.getAction()==DragEvent.ACTION_DRAG_STARTED)return e.getClipDescription()!=null;
        if(e.getAction()==DragEvent.ACTION_DROP){
            Set<Uri> files=new LinkedHashSet<>();clip(files,e.getClipData());if(files.isEmpty())return false;
            DragAndDropPermissions grant=null;try{grant=a.requestDragAndDropPermissions(e);}catch(Exception ignored){}
            a.showSettings(false);receive(a,files,grant);
        }
        return true;
    }
    static void dropPet(FloatPet s,DragEvent e){
        Set<Uri> files=new LinkedHashSet<>();clip(files,e.getClipData());
        if(files.isEmpty()||files.size()>20){s.hint(Lang.pick(s,"请把文件或图片分享到Echo。","ファイルまたは画像を Echo に共有してください。"));return;}
        s.hint(Lang.pick(s,"在收了。","受け取り中…"));
        importAll(s,files,(n,fail)->{if(!s.on||s.hidden)return;
            s.hint(fail==0?Lang.pick(s,"嗯，收好了。","うん、受け取ったよ。"):n==0?Lang.pick(s,"请在分享里选Echo，或者拖到「记忆」里。","Echo に共有するか「記憶」にドロップしてください。"):Lang.pick(s,"收好 ","追加済み ")+n+Lang.pick(s," 个，另有 "," 件、ほか ")+fail+Lang.pick(s," 个没能读取。"," 件を読み込めませんでした。"));});
    }
    static void receive(Main a,Set<Uri> files,DragAndDropPermissions grant){
        if(files.isEmpty()||files.size()>20){
            if(grant!=null)grant.release();a.toast(Lang.pick(a,"请选 1 到 20 个文件。","1 〜 20 件選んでください。"));return;
        }
        a.home.back();a.home.folder(false);a.toast(Lang.pick(a,"正在收下 ","受け取り中 ")+files.size()+Lang.pick(a," 个附件…"," 件…"));
        importAll(a,files,(n,fail)->{
            if(grant!=null)grant.release();
            if(!a.isDestroyed()&&!a.isFinishing()){
                a.home.refresh();a.home.listTop();
                if(fail>0)a.toast(Lang.pick(a,"已收下 ","追加済み ")+n+Lang.pick(a," 个，另有 "," 件、ほか ")+fail+Lang.pick(a," 个无法读取或超过 64 MB。"," 件を読み込めないか、64 MB を超えています。"));
            }
        });
    }
    interface Done {void finish(int success,int errors);}
    static void importAll(Context host,Set<Uri> files,Done done){
        Context c=host.getApplicationContext();PetMind m=PetMind.get(c);
        io.execute(()->{
            ArrayList<JSONObject> completed=new ArrayList<>();
            for(Uri u:files)try{
                if(!accepts(u))continue;
                ContentResolver r=c.getContentResolver();
                String name=null,mime=r.getType(u);
                try(Cursor cursor=r.query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME));
                }catch(Exception ignored){}
                if(name==null||name.trim().isEmpty())name=mime!=null&&mime.startsWith("image/")?Lang.pick(host,"图片","画像"):Lang.pick(host,"文件","ファイル");
                name=Qwen.clip(name.replaceAll("[\\p{Cntrl}\\\\/\\p{Cf}]","_"),150);
                if(mime==null||"application/octet-stream".equals(mime))mime=MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT));
                if(mime==null||!mime.matches("[a-zA-Z0-9._+-]+/[a-zA-Z0-9._+-]+"))mime="application/octet-stream";
                try(InputStream in=r.openInputStream(u)){completed.add(MemoryFile.store(c,name,mime,in));}
            }catch(Exception ignored){}
            ui.post(()->{
                int count=0;
                for(JSONObject o:completed)try{m.addFile(o);count++;io.execute(()->FileText.prepare(m,o));}
                catch(Exception ex){try{MemoryFile.path(c,o.getString("id")).delete();}catch(Exception ignored){}}
                done.finish(count,files.size()-count);
            });
        });
    }
    static boolean picture(JSONObject o){return o.optString("mime").startsWith("image/");}
    static String size(JSONObject o){
        long size=o.optLong("size");
        return size<1024?size+" B":size<1048576?(size+1023)/1024+" KB":String.format(Locale.CHINA,"%.1f MB",size/1048576.0);
    }
    static Bitmap decode(Context c,JSONObject o)throws Exception{
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        try(InputStream in=MemoryFile.read(c,o)){BitmapFactory.decodeStream(in,null,opts);}
        opts.inJustDecodeBounds=false;opts.inSampleSize=1;
        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2048)opts.inSampleSize*=2;
        try(InputStream in=MemoryFile.read(c,o)){return BitmapFactory.decodeStream(in,null,opts);}
    }
    static void show(Main a,JSONObject item){
        try{
            if(item.has("legacy")){Notebook.edit(a,item.getString("legacy"),Notebook.all(PetMind.get(a)).getString(item.getString("legacy")));return;}
            JSONObject o=PetMind.get(a).file(item.optString("file",item.optString("id")));
            boolean image=picture(o);String mime=o.getString("mime");
            AlertDialog.Builder builder=new AlertDialog.Builder(a).setTitle(o.getString("name")).setPositiveButton(Lang.pick(a,"完成","完了"),null);
            if(image){
                ImageView preview=new ImageView(a);preview.setAdjustViewBounds(true);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
                preview.setMaxHeight(a.getResources().getDisplayMetrics().heightPixels*2/3);builder.setView(preview);
                io.execute(()->{try{Bitmap b=decode(a,o);
                    ui.post(()->{if(b!=null)preview.setImageBitmap(b);else a.toast(Lang.pick(a,"无法预览这张图片","この画像をプレビューできません"));});}
                    catch(Exception|OutOfMemoryError e){ui.post(()->a.toast(Lang.pick(a,"图片读取失败","画像を読み込めませんでした")));}});
            }else if(mime.startsWith("text/")||mime.equals("application/json")){
                TextView text=new TextView(a);text.setTextSize(16);text.setTextColor(a.ink);text.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(12));text.setTextIsSelectable(true);
                ScrollView scroll=new ScrollView(a);scroll.addView(text);builder.setView(scroll);
                io.execute(()->{
                    try(InputStreamReader reader=new InputStreamReader(MemoryFile.read(a,o),"UTF-8")){
                        StringBuilder out=new StringBuilder();char[] b=new char[4096];int n;
                        while(out.length()<32768&&(n=reader.read(b))>0)out.append(b,0,n);
                        if(reader.read()!=-1)out.append(Lang.pick(a,"\n…仅预览开头部分","\n…冒頭のみ表示"));
                        ui.post(()->text.setText(out.toString()));
                    }catch(Exception ex){ui.post(()->text.setText(Lang.pick(a,"文件暂时无法读取。","ファイルを読み込めませんでした。")));}
                });
            }else builder.setMessage(Lang.pick(a,"记忆 / 文件    ","記憶 / ファイル    ")+size(o)+Lang.pick(a,"\n\n选择其他应用打开时，该应用可以读取这个文件。","\n\nほかのアプリで開くと、そのアプリからファイルを読み取れるようになります。"));
            builder.setNeutralButton(Lang.pick(a,"用其他应用打开","ほかのアプリで開く"),(d,i)->{
                try{
                    Uri u=MemoryFile.uri(o.optString("id"));
                    Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(u,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    view.setClipData(ClipData.newRawUri(Lang.pick(a,"文件","ファイル"),u));a.startActivity(Intent.createChooser(view,Lang.pick(a,"选择应用打开","アプリを選択")));
                }catch(Exception e){a.toast(Lang.pick(a,"没有找到可以打开这个文件的应用","対応するアプリがありません"));}
            });
            builder.setNegativeButton(Lang.pick(a,"删除","削除"),(d,i)->new AlertDialog.Builder(a).setMessage(Lang.pick(a,"删除本机副本及对应的接收记录？原文件不受影响。","端末内のコピーと受信記録を削除しますか？ 元ファイルは残ります。"))
                .setPositiveButton(Lang.pick(a,"删除","削除"),(x,n)->{
                    try{String id=o.getString("id");PetMind.get(a).removeFile(id);a.revokeUriPermission(MemoryFile.uri(id),Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        MemoryFile.path(a,id).delete();FileText.drop(a,id);a.home.refresh();}catch(Exception ex){a.toast(Lang.pick(a,"未能完成删除","削除できませんでした"));}
                }).setNegativeButton(Lang.pick(a,"保留","残す"),null).show());
            AlertDialog dialog=builder.create();if(a.protectChat.isChecked())dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
        }catch(Exception ex){a.toast(Lang.pick(a,"没有找到这个文件","ファイルが見つかりません"));}
    }
}
