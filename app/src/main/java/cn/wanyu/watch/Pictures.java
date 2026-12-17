package cn.wanyu.watch;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Writes only the pictures the user explicitly saves. No storage permission or account token needed. */
final class Pictures {
    static final String DIR=Environment.DIRECTORY_PICTURES+"/WanYu";
    static final int MAX_RECENT=60;
    static String name(){
        return "WanYu_"+new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(new Date())+".png";
    }
    static File folder(Context c){
        File base=c.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        return new File(base==null?c.getFilesDir():base,"WanYu");
    }
    static void png(Bitmap b,OutputStream os) throws IOException{
        if(os==null)throw new IOException();
        try(BufferedOutputStream out=new BufferedOutputStream(os)){
            if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
            out.flush();
        }
    }
    static String publish(ContentResolver r,Bitmap b,String name)throws Exception{
        ContentValues v=new ContentValues();
        v.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
        v.put(MediaStore.Images.Media.DISPLAY_NAME,name);
        v.put(MediaStore.Images.Media.RELATIVE_PATH,DIR);
        v.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri uri=r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);
        if(uri==null)throw new IOException();
        try{
            png(b,r.openOutputStream(uri,"w"));
            v.clear();v.put(MediaStore.Images.Media.IS_PENDING,0);
            if(r.update(uri,v,null,null)<1)throw new IOException();
            return uri.toString();
        }catch(Exception failure){
            try{r.delete(uri,null,null);}catch(Exception ignored){}
            throw failure;
        }
    }
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("saved_png",Context.MODE_PRIVATE);}
    static JSONArray recent(Context c){
        try{return new JSONArray(prefs(c).getString("list","[]"));}
        catch(Exception ignored){return new JSONArray();}
    }
    static String save(Context c,Drawing art)throws Exception{
        if(art.saved!=null)return art.saved;
        String id;String name=name();
        try{id=publish(c.getContentResolver(),art.image,name);}
        catch(Exception noStore){
            File dir=folder(c);File dest=new File(dir,name);
            try{
                if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
                if(!dest.createNewFile())throw new IOException();
                try{png(art.image,new FileOutputStream(dest));}
                catch(Exception x){dest.delete();throw x;}
                id="private:"+name;
            }catch(Exception x){throw new Plan.Problem("无法保存 PNG，请检查手表的剩余空间。");}
        }
        JSONArray list=recent(c),next=new JSONArray();
        next.put(new JSONObject().put("id",id).put("name",name).put("title",art.title));
        for(int i=0;i<list.length()&&next.length()<MAX_RECENT;i++){
            JSONObject item=list.optJSONObject(i);
            if(item==null)continue;
            if(!id.equals(item.optString("id")))next.put(item);
        }
        prefs(c).edit().putString("list",next.toString()).apply();
        art.saved=id;return id;
    }
    static InputStream open(Context c,String id)throws IOException{
        if(id.matches("private:WanYu_[0-9_]+\\.png"))
            return new FileInputStream(new File(folder(c),id.substring(8)));
        Uri u=Uri.parse(id);
        if(!"content".equals(u.getScheme())||!"media".equals(u.getAuthority()))throw new IOException();
        return c.getContentResolver().openInputStream(u);
    }
    static Drawing load(Context c,JSONObject item)throws Plan.Problem{
        try{
            String id=item.getString("id");
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            try(InputStream in=open(c,id)){BitmapFactory.decodeStream(in,null,options);}
            if(options.outWidth!=Drawing.SIZE||options.outHeight!=Drawing.SIZE)throw new IOException();
            options.inJustDecodeBounds=false;
            Bitmap b;
            try(InputStream in=open(c,id)){b=BitmapFactory.decodeStream(in,null,options);}
            if(b==null)throw new IOException();
            Drawing d=new Drawing(b,item.optString("title","已保存的图片"),null);d.saved=id;
            return d;
        }catch(Exception x){throw new Plan.Problem("这张图已被移动或删除，暂时无法打开。");}
    }
}
