package cn.wanyu.watch;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.math.BigInteger;
import java.util.*;
import org.json.*;

/** OpenAI's public, personal/open-source plan flow. No application secret or API key. */
final class Plan {
    static final String ISSUER = "https://auth.openai.com", API = "https://api.openai.com/v1";
    static final String START = ISSUER+"/api/accounts/authorize", TOKENS = ISSUER+"/api/accounts/oauth/token";
    static final String DYNAMIC = "dynamic_agent_client", GRANT = "chatgpt.tokens.use.direct";
    static final String SCOPES = "openid profile email offline_access resource.invoke "+GRANT;
    static final String USAGE = "https://chatgpt.com/settings/usage";
    static final String APP = "腕语 WanYu";
    static final String PROMPT = "你是腕语，一款圆屏手表上的问答助手。默认用简体中文，用户需要其他语言时遵从。"
        + "先直接回答，再给必要解释。用简短的纯文本和短段落，通常在 120 字以内，复杂问题可以更长。"
        + "不使用 Markdown 表格。当前是文字问答。你看不到手表、其他应用、传感器或实时资料，不知道任何操作是否已完成。涉及操作时，可建议点「交给手表」生成待确认步骤。"
        + "遇到要求生成图片、插画、图标的请求时，提示用户在腕语首页点「画图」或在回答下点「转为画图」，不要用 ASCII 字符画代替。"
        + "用户可能是未成年人，请提供适龄、安全的回答。";
    static final SecureRandom RNG = new SecureRandom();
    static class Problem extends Exception {
        final String code; final int status;
        Problem(String message) { this(message,"",0); }
        Problem(String msg, String code, int status) { super(msg); this.code=code; this.status=status; }
        boolean expired() { return Arrays.asList("invalid_grant","invalid_refresh_token","token_expired",
            "refresh_token_expired","refresh_token_invalidated","refresh_token_reused").contains(code); }
    }
    interface Partial { void update(String text); }
    interface Save { void save(JSONObject account) throws Exception; }
    static byte[] utf(String s){ return s.getBytes(StandardCharsets.UTF_8); }
    static String enc(String s) { return Base64.getUrlEncoder().withoutPadding().encodeToString(utf(s)); }
    static String b64(byte[] data) { return Base64.getUrlEncoder().withoutPadding().encodeToString(data); }
    static byte[] dec(String s) { return Base64.getUrlDecoder().decode(s); }
    static String random() {byte[] b=new byte[32]; RNG.nextBytes(b); return b64(b);}
    static String form(String... kv) throws Exception {
        StringBuilder b=new StringBuilder();
        for(int i=0;i<kv.length;i+=2) {
            if(b.length()>0)b.append('&');
            b.append(kv[i]).append('=').append(URLEncoder.encode(kv[i+1],"UTF-8"));
        }
        return b.toString();
    }
    static String required(JSONObject o,String k) throws Exception {
        Object value=o.opt(k);
        if(!(value instanceof String)||((String)value).isEmpty()) throw new Problem("授权信息不完整，请重新连接。");
        return (String)value;
    }
    static boolean granted(JSONObject account) {
        return account!=null && account.optString("access_token","").length()>0 &&
            Arrays.asList(account.optString("scope","").split("\\s+")).contains(GRANT);
    }
    static long now(){return System.currentTimeMillis()/1000L;}
    static Map<String,String> query(String path) throws Exception {
        if(!path.startsWith("/auth/callback?") || path.length()>16384 || path.indexOf('#')>=0)
            throw new Problem("登录返回地址不匹配。");
        Map<String,String> m=new HashMap<>();
        for(String pair:path.substring(path.indexOf('?')+1).split("&")){
            String[] parts=pair.split("=",2);
            String k=URLDecoder.decode(parts[0],"UTF-8");
            if(m.containsKey(k))throw new Problem("登录参数重复。");
            m.put(k,parts.length==2?URLDecoder.decode(parts[1],"UTF-8"):"");
        }
        return m;
    }
    static final class Attempt {
        final String state=random(),nonce=random(),verifier=random(),redirect,host,previous;
        final boolean requestUsage;
        Attempt(int port,String host,String previous,boolean requestUsage){
            this.redirect="http://127.0.0.1:"+port+"/auth/callback";
            this.host=host; this.previous=previous; this.requestUsage=requestUsage;
        }
        String url() throws Exception {
            String parameters=form("client_id",previous.isEmpty()?DYNAMIC:previous,"ext_agent_host_id",host,
              "response_type","code","redirect_uri",redirect,"scope",SCOPES,"resource",API,
              "state",state,"nonce",nonce,"code_challenge_method","S256",
              "code_challenge",b64(MessageDigest.getInstance("SHA-256").digest(utf(verifier))));
            if(previous.isEmpty())parameters+="&"+form("agent_name_hint",APP);
            else if(requestUsage)parameters+="&prompt=consent";
            return START+"?"+parameters;
        }
        String[] callback(String path) throws Exception {
            Map<String,String> m=query(path);
            if(!state.equals(m.get("state")))throw new Problem("登录校验失败，请在电脑上重新开始。");
            if(m.containsKey("error"))throw new Problem("未完成授权，未修改当前账号。");
            String id=m.containsKey("client_id")?m.get("client_id"):previous;
            String code=m.get("code");
            if(!id.matches("[A-Za-z0-9._~-]{3,256}")||DYNAMIC.equals(id)||
               (!previous.isEmpty()&&!previous.equals(id))||code==null||code.isEmpty())
               throw new Problem("登录返回信息不匹配。");
            return new String[]{id,form("grant_type","authorization_code","client_id",id,"code",code,
                     "code_verifier",verifier,"redirect_uri",redirect,"resource",API)};
        }
    }
    static JSONObject verify(String jwt,JSONObject jwks,String id,String nonce,String subject) throws Exception {
        String[] p=jwt.split("\\.",-1);
        Problem bad=new Problem("账号签名或有效期校验失败。请检查手表时间。");
        if(p.length!=3)throw bad;
        JSONObject head=new JSONObject(new String(dec(p[0]),StandardCharsets.UTF_8));
        if(!"RS256".equals(head.optString("alg"))||head.has("crit"))throw bad;
        String kid=required(head,"kid");
        JSONArray keys=jwks.getJSONArray("keys");
        boolean valid=false;
        for(int i=0;i<keys.length();i++){
            JSONObject k=keys.getJSONObject(i);
            if(!kid.equals(k.optString("kid"))||!"RSA".equals(k.optString("kty"))||
               !"sig".equals(k.optString("use","sig"))||!"RS256".equals(k.optString("alg","RS256")))continue;
            BigInteger n=new BigInteger(1,dec(required(k,"n"))),e=new BigInteger(1,dec(required(k,"e")));
            if(n.bitLength()<2048)throw bad;
            Signature s=Signature.getInstance("SHA256withRSA");
            s.initVerify(KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(n,e)));
            s.update(utf(p[0]+"."+p[1]));
            valid=s.verify(dec(p[2])); if(valid)break;
        }
        if(!valid)throw bad;
        JSONObject c=new JSONObject(new String(dec(p[1]),StandardCharsets.UTF_8));
        boolean aud=id.equals(c.opt("aud"));
        JSONArray a=c.optJSONArray("aud");
        if(a!=null){
            for(int i=0;i<a.length();i++)aud|=id.equals(a.optString(i));
            if(a.length()>1&&!id.equals(c.optString("azp")))throw bad;
        }
        if(!aud||!id.equals(c.optString("azp",id))||!ISSUER.equals(c.optString("iss"))||
           c.optLong("exp",0)<=now()||c.optLong("iat",0)>now()+120||c.optLong("nbf",0)>now()+120||
           (nonce!=null&&!nonce.equals(c.optString("nonce")))||required(c,"sub").isEmpty()||
           (!subject.isEmpty()&&!subject.equals(c.optString("sub"))))throw bad;
        return c;
    }
    static JSONObject merge(JSONObject old,JSONObject tokens,JSONObject identity) throws Exception {
        JSONObject result=new JSONObject(old.toString());
        if(!"Bearer".equalsIgnoreCase(tokens.optString("token_type","Bearer")))throw new Problem("不支持此授权类型。");
        result.put("access_token",required(tokens,"access_token"));
        if(tokens.has("refresh_token"))result.put("refresh_token",required(tokens,"refresh_token"));
        else if(identity!=null)result.remove("refresh_token");
        if(identity!=null){
            result.put("id_token",required(tokens,"id_token")).put("sub",required(identity,"sub"))
                .put("email",identity.optString("email","")).put("issuer",ISSUER);
        }
        if(identity!=null||tokens.has("scope"))result.put("scope",tokens.optString("scope",""));
        long lifetime=tokens.optLong("expires_in",0);
        if(lifetime<=0)throw new Problem("缺少账号有效期，请重新登录。");
        return result.put("expires_at",now()+lifetime);
    }
    static void clearTokens(JSONObject account) {
        for(String k:new String[]{"access_token","refresh_token","id_token","scope","expires_at","model","name"})account.remove(k);
    }
    static Problem problem(int status,JSONObject body){
        JSONObject err=body.optJSONObject("error");
        String code=err!=null?err.optString("code",""):body.optString("error",body.optString("code",""));
        String msg;
        if("subscription_sharing_user_not_eligible".equals(code))msg="此账号或工作区暂不支持共享 ChatGPT 用量。";
        else if(status==429||code.contains("usage_limit_exceeded"))msg="已达用量限制，请在 ChatGPT 设置中查看用量。";
        else if(status==403)msg="此账号、工作区或所在地区暂不支持此请求。";
        else if(status==401)msg="授权不可用。请检查账号并重新登录。";
        else if(status>=500||code.endsWith("_unavailable"))msg="服务暂时不可用，请稍后再试。";
        else if("unsupported_country_region_territory".equals(code))msg="所在地区暂不支持此服务。";
        else if("invalid_grant".equals(code))msg="授权已过期，请重新登录。";
        else if("model_not_found".equals(code)||code.contains("unsupported_capability"))msg="请在设置中重新选择可用模型。";
        else if(status==400)msg="请求未被接受，请检查授权或更换模型。";
        else msg="服务未返回完整回答，请稍后再试。";
        return new Problem(msg,code,status);
    }
    static String message(Exception x){
        if(x instanceof Problem)return x.getMessage();
        if(x instanceof SocketTimeoutException)return "连接超时，请检查手表网络后重试。";
        if(x instanceof javax.net.ssl.SSLException)return "无法建立安全连接，请检查网络和手表时间。";
        if(x instanceof IOException)return "连接中断。请检查手表能否联网。";
        if(x instanceof GeneralSecurityException)return "安全存储或账号验证失败，请重新登录。";
        return "无法处理返回内容，请稍后重试。";
    }
    static JSONArray catalog(JSONObject r) throws Exception {
        JSONArray in=r.getJSONArray("models"),out=new JSONArray();
        for(int i=0;i<in.length();i++) {
            JSONObject item=in.getJSONObject(i);
            if("list".equals(item.optString("visibility"))&&!item.optString("slug","").isEmpty())
                out.put(new JSONObject().put("slug",item.getString("slug")).put("name",item.optString("display_name",item.getString("slug"))));
        }
        if(out.length()==0)throw new Problem("当前账号没有可用的模型。请检查套餐授权。");
        return out;
    }
    static JSONObject body(String model,List<String[]> turns,String q) throws Exception{
        JSONArray in=new JSONArray();
        for(int i=Math.max(0,turns.size()-6);i<turns.size();i++){
            String[] pair=turns.get(i);
            in.put(new JSONObject().put("role","user").put("content",pair[0]));
            in.put(new JSONObject().put("role","assistant").put("content",pair[1]));
        }
        in.put(new JSONObject().put("role","user").put("content",q));
        return new JSONObject().put("model",model).put("input",in).put("stream",true).put("store",false).put("instructions",PROMPT);
    }
    static String finalText(JSONObject r){
        if(r==null)return "";
        JSONArray out=r.optJSONArray("output"); StringBuilder t=new StringBuilder();
        if(out!=null)for(int i=0;i<out.length();i++){
            JSONObject item=out.optJSONObject(i);if(item==null||!"message".equals(item.optString("type")))continue;
            JSONArray parts=item.optJSONArray("content");
            if(parts!=null)for(int j=0;j<parts.length();j++){
                JSONObject a=parts.optJSONObject(j);if(a==null)continue;
                if("output_text".equals(a.optString("type")))t.append(a.optString("text",""));
                if("refusal".equals(a.optString("type")))t.append(a.optString("refusal",""));
            }
        }
        return t.toString();
    }
    static String readEvents(BufferedReader b,Partial cb) throws Exception{
        String line;StringBuilder content=new StringBuilder(),data=new StringBuilder();long last=0;
        while(true){
            line=b.readLine();
            if(line!=null&&!line.isEmpty()){
                if(line.startsWith("data:")){
                    if(data.length()>0)data.append('\n');
                    data.append(line.substring(5).trim());
                    if(data.length()>2000000)throw new Problem("回复数据太大，请缩短问题。");
                }
                continue;
            }
            if(data.length()>0){
                String raw=data.toString();data.setLength(0);
                if("[DONE]".equals(raw))break;
                JSONObject e=new JSONObject(raw);
                String type=e.optString("type","");
                if(type.equals("response.output_text.delta")||type.equals("response.refusal.delta")){
                    content.append(e.optString("delta",""));
                    if(content.length()>16000)throw new Problem("回答过长，请分段提问。");
                    long stamp=System.nanoTime();
                    if(last==0||stamp-last>100000000L){cb.update(content.toString());last=stamp;}
                }else if(type.equals("response.completed")){
                    String full=finalText(e.optJSONObject("response"));
                    String result=(full.isEmpty()?content.toString():full).trim();
                    if(result.isEmpty())throw new Problem("没有收到文字回答，请换个问法。");
                    if(result.length()>16000)throw new Problem("回答过长，请分段提问。");
                    return result;
                }else if(type.equals("response.failed")||type.equals("error")){
                    JSONObject r=e.optJSONObject("response");throw problem(0,r==null?e:r);
                }else if(type.equals("response.incomplete"))throw new Problem("回答未完成，请稍后重试。");
            }
            if(line==null)break;
        }
        throw new Problem("回答中断，未计入本轮对话。");
    }
}
