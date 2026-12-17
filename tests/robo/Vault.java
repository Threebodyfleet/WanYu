package cn.wanyu.watch;
import android.content.Context;
import org.json.*;
// Headless Android runs do not supply a hardware keystore. This is never packaged.
final class Vault {
    private JSONObject saved=new JSONObject();
    static Vault get(Context c){return new Vault();}
    JSONArray all(){return new JSONArray();}
    JSONObject current(){return saved;}
    String host(){return "urn:uuid:5764e96f-b2ac-408c-a1f3-e9b239495221";}
    void store(JSONObject p,boolean a) {if(a)saved=p;}
    boolean welcomed(){return false;}
    void welcome(){}
}
