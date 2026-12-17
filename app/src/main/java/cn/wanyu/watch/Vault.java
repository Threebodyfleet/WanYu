package cn.wanyu.watch;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

/** The complete account set is a single encrypted, atomically replaced record. */
final class Vault {
    private static final String ALIAS="cn.wanyu.watch.v1";
    private final AtomicFile file;
    private final SecretKey key;
    private JSONObject state;
    static synchronized Vault get(Context c) throws Exception{
        if(instance==null)instance=new Vault(c.getApplicationContext());
        return instance;
    }
    private static Vault instance;
    private Vault(Context c) throws Exception{
        file=new AtomicFile(new File(c.getNoBackupFilesDir(),"accounts.v1"));
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                  .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build());
            gen.generateKey();
        }
        key=(SecretKey)ks.getKey(ALIAS,null);
        if(file.getBaseFile().exists()){
            byte[] raw=file.readFully();Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Arrays.copyOf(raw,12)));
            state=new JSONObject(new String(cipher.doFinal(raw,12,raw.length-12),StandardCharsets.UTF_8));
        }else{
            write(new JSONObject().put("host","urn:uuid:"+UUID.randomUUID()).put("accounts",new JSONArray()));
        }
    }
    private void write(JSONObject next)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key);
        byte[] data=cipher.doFinal(Plan.utf(next.toString()));
        FileOutputStream out=file.startWrite();
        try{out.write(cipher.getIV());out.write(data);file.finishWrite(out);}
        catch(Exception e){file.failWrite(out);throw e;}
        state=next;
    }
    synchronized String host(){return state.optString("host");}
    synchronized boolean welcomed(){return state.optBoolean("welcome");}
    synchronized void welcome()throws Exception{write(new JSONObject(state.toString()).put("welcome",true));}
    synchronized JSONArray all()throws Exception{return new JSONArray(state.getJSONArray("accounts").toString());}
    synchronized JSONObject current()throws Exception{
        JSONArray a=all();
        for(int i=0;i<a.length();i++)if(a.getJSONObject(i).optString("client_id").equals(state.optString("current","")))return a.getJSONObject(i);
        return new JSONObject();
    }
    synchronized void store(JSONObject a,boolean activate) throws Exception{
        String id=Plan.required(a,"client_id");
        JSONObject next=new JSONObject(state.toString());JSONArray list=next.getJSONArray("accounts");
        int index=0;
        for(;index<list.length();index++)if(id.equals(list.getJSONObject(index).optString("client_id")))break;
        if(index<list.length()){
            String old=list.getJSONObject(index).optString("sub","");
            if(!old.isEmpty()&&!old.equals(a.optString("sub","")))throw new Plan.Problem("账号身份不匹配。");
        }
        list.put(index,new JSONObject(a.toString()));
        if(activate)next.put("current",id);
        write(next);
    }
}
