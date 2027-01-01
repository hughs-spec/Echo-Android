package io.github.hughsspec.echo;

import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.*;
import android.util.Xml;
import com.googlecode.tesseract.android.TessBaseAPI;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

// Always read the encrypted Echo copy, never a path given by the sender.
// Bounded derived text is encrypted with the same device key as the journal.
final class FileText {
    static final int LIMIT=1500000;
    static File cache(Context c,String id)throws Exception{
        return new File(c.getCacheDir(),"find37-"+MemoryFile.path(c,id).getName());
    }
    static void drop(Context c,String id)throws Exception{cache(c,id).delete();}
    static boolean warmed;
    static void warm(PetMind m){
        if(warmed)return;
        warmed=true;
        Attachments.io.execute(()->{
            try{
                JSONArray files=m.files();
                for(int i=files.length()-1;i>=0;i--){
                    JSONObject f=files.getJSONObject(i);
                    if(!cache(m.context,f.getString("id")).isFile())prepare(m,f);
                }
            }catch(Exception ignored){}
        });
    }
    static void prepare(PetMind m,JSONObject file){
        try{load(m,file);}catch(Exception|LinkageError|OutOfMemoryError ignored){}
    }
    static synchronized JSONObject load(PetMind m,JSONObject file)throws Exception{
        String id=file.getString("id");File cache=cache(m.context,id);
        File original=MemoryFile.path(m.context,id);
        if(!original.isFile())throw new FileNotFoundException();
        if(cache.isFile()&&cache.length()<=14000000)try{
            JSONObject obj=m.open(new String(java.nio.file.Files.readAllBytes(cache.toPath()),"UTF-8"));
            if(id.equals(obj.optString("id")))return obj;
        }catch(Exception stale){cache.delete();}
        JSONObject obj=new JSONObject().put("id",id);
        extract(m.context,file,obj);
        if(!original.isFile())throw new FileNotFoundException();
        try{
            byte[] encrypted=m.seal(obj).getBytes("UTF-8");
            try(FileOutputStream out=new FileOutputStream(cache)){out.write(encrypted);}
        }catch(Exception e){cache.delete();}
        if(!original.isFile()){cache.delete();throw new FileNotFoundException();}
        return obj;
    }
    static void extract(Context c,JSONObject f,JSONObject out)throws Exception{
        String name=f.getString("name").toLowerCase(Locale.ROOT);
        String mime=f.optString("mime").toLowerCase(Locale.ROOT);
        StringBuilder body=new StringBuilder();
        if(mime.startsWith("image/")||name.matches(".*\\.(jpe?g|webp|png|bmp|heic|gif)$")){
            Bitmap b=Attachments.decode(c,f);
            if(b!=null)try{body.append(ocr(c,b));}finally{b.recycle();}
            out.put("ocr",true);
        }else if(name.endsWith(".pdf")||mime.equals("application/pdf")){
            try(ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(MemoryFile.uri(f.getString("id")),"r");
                PdfRenderer pdf=new PdfRenderer(fd)){
                int scans=0;
                for(int p=0;p<pdf.getPageCount();p++){
                    if(body.length()>=LIMIT||p>=300||Thread.currentThread().isInterrupted()){out.put("partial",true);break;}
                    try(PdfRenderer.Page page=pdf.openPage(p)){
                        int size=body.length();
                        if(Build.VERSION.SDK_INT>=35)try{pageText(page,body);}catch(RuntimeException ignored){}
                        if(body.length()==size){
                            if(++scans>20){out.put("partial",true);if(Build.VERSION.SDK_INT<35)break;continue;}
                            float zoom=1800f/Math.max(1,Math.max(page.getWidth(),page.getHeight()));
                            Bitmap b=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*zoom)),Math.max(1,Math.round(page.getHeight()*zoom)),Bitmap.Config.ARGB_8888);
                            try{
                                b.eraseColor(Color.WHITE);page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                body.append(ocr(c,b));out.put("ocr",true);
                            }finally{b.recycle();}
                        }
                        body.append('\n');
                    }catch(Exception e){out.put("partial",true);}
                }
            }
        }else if(name.matches(".*\\.(docx|xlsx|pptx|odt|odp|ods)$")){
            try(InputStream in=MemoryFile.read(c,f)){office(in,body,out);}
        }else if(mime.startsWith("text/")||mime.matches("application/(json|xml|javascript|x-ndjson)")||
            name.matches(".*\\.(txt|log|md|markdown|html?|csv|tsv|jsonl?|xml|yaml|yml|rtf|ics|vcf|srt|vtt|js|java|py|kt|ts|sql|css|ini|conf|toml)$")){
            try(BufferedInputStream in=new BufferedInputStream(MemoryFile.read(c,f))){
                in.mark(8200);byte[] head=new byte[8192];int n=Math.max(0,in.read(head));in.reset();
                Charset charset=StandardCharsets.UTF_8;
                if(n>=2&&((head[0]==-1&&head[1]==-2)||(head[0]==-2&&head[1]==-1)))charset=StandardCharsets.UTF_16;
                else if(charset.newDecoder().decode(java.nio.ByteBuffer.wrap(head,0,n),java.nio.CharBuffer.allocate(n+1),false).isError())
                    charset=Charset.forName("GB18030");
                Reader r=new InputStreamReader(in,charset);char[] b=new char[8192];int count;
                while(body.length()<=LIMIT&&(count=r.read(b))>0)body.append(b,0,count);
            }
        }
        if(body.length()>LIMIT){body.setLength(LIMIT);out.put("partial",true);}
        out.put("text",body.toString().trim());
    }
    static void pageText(PdfRenderer.Page page,StringBuilder b){
        if(Build.VERSION.SDK_INT<35 || android.os.ext.SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S)<13)return;
        for(android.graphics.pdf.content.PdfPageTextContent part:page.getTextContents()){
            if(b.length()>LIMIT)break;
            String text=part.getText();if(text!=null&&!text.trim().isEmpty())b.append(text).append('\n');
        }
    }
    static void office(InputStream input,StringBuilder out,JSONObject info)throws Exception{
        try(ZipInputStream zip=new ZipInputStream(input)){
            ZipEntry e;int total=0,count=0;byte[] buf=new byte[16384];
            List<String> strings=new ArrayList<>();
            while((e=zip.getNextEntry())!=null){
                String file=e.getName();
                if(++count>2500||out.length()>LIMIT){info.put("partial",true);return;}
                boolean selected=file.matches("word/(document|header[0-9]+|footer[0-9]+|footnotes)\\.xml|ppt/slides/slide[0-9]+\\.xml|xl/(sharedStrings|worksheets/sheet[0-9]+)\\.xml|content\\.xml");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();int n;
                while((n=zip.read(buf))!=-1){
                    if((total+=n)>48*1024*1024){info.put("partial",true);return;}
                    if(selected){
                        if(bytes.size()+n>12000000){info.put("partial",true);return;}
                        bytes.write(buf,0,n);
                    }
                }
                if(!selected)continue;
                XmlPullParser p=Xml.newPullParser();p.setInput(new ByteArrayInputStream(bytes.toByteArray()),null);
                boolean shared=false;String field="";StringBuilder si=null;
                for(int t=p.nextToken();t!=XmlPullParser.END_DOCUMENT;t=p.nextToken()){
                    if(t==XmlPullParser.DOCDECL)throw new IOException();
                    if(out.length()>LIMIT){info.put("partial",true);return;}
                    if(t==XmlPullParser.START_TAG){
                        field=p.getName();
                        if(field.equals("c"))shared="s".equals(p.getAttributeValue(null,"t"));
                        if(field.equals("si"))si=new StringBuilder();
                    }else if(t==XmlPullParser.TEXT||t==XmlPullParser.CDSECT||t==XmlPullParser.ENTITY_REF){
                        String text=p.getText();if(text==null)continue;
                        if(si!=null)si.append(text);
                        if(field.equals("v")&&shared){
                            try{text=strings.get(Integer.parseInt(text));}catch(RuntimeException bad){info.put("partial",true);}
                        }
                        if(field.equals("t")||field.equals("v")||file.equals("content.xml"))out.append(text);
                    }else if(t==XmlPullParser.END_TAG){
                        if(p.getName().equals("si")&&si!=null){strings.add(si.toString());si=null;}
                        if(p.getName().matches("p|row|si|br"))out.append('\n');
                        if(p.getName().equals("c"))out.append('\t');
                        field="";
                    }
                }
                out.append('\n');
            }
        }
    }
    static String ocr(Context c,Bitmap source)throws Exception{
        File parent=new File(c.getNoBackupFilesDir(),"ocr37"),dir=new File(parent,"tessdata");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
        for(String lang:new String[]{"chi_sim","eng"}){
            String name=lang+".traineddata";File target=new File(dir,name);
            if(!target.isFile()){
                File tmp=new File(dir,name+".part");
                try(InputStream in=c.getAssets().open("tessdata/"+name);OutputStream o=new FileOutputStream(tmp)){
                    byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)o.write(buffer,0,n);
                }
                if(!tmp.renameTo(target))throw new IOException();
            }
        }
        TessBaseAPI t=new TessBaseAPI();
        try{
            if(!t.init(parent.getAbsolutePath()+File.separator,"chi_sim+eng",TessBaseAPI.OEM_LSTM_ONLY))throw new IOException();
            t.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT);t.setImage(source);
            String s=t.getUTF8Text();
            return s==null?"":s.replaceAll("(?<=[一-龥]) +(?=[一-龥])","").trim();
        }finally{t.recycle();}
    }
}
