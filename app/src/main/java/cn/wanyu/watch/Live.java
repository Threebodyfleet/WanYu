package cn.wanyu.watch;

import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.*;
import static cn.wanyu.watch.Plan.*;

/** One operation at a time, on a worker thread. Only the watch exchanges the code. */
class Live {
    volatile HttpURLConnection active;
    volatile Socket link;
    volatile boolean stopped;
    void cancel() {
        stopped=true;
        new Thread(()->{
            try {Socket s=link; if(s!=null)s.close();}catch(Exception ignored){}
            HttpURLConnection c=active; if(c!=null)c.disconnect();
        },"cancel-network").start();
    }
    void check() throws Problem { if(stopped)throw new Problem("已取消。"); }
    HttpURLConnection open(String url,String data,String token,boolean streaming) throws Exception{
        URL target=new URL(url);
        if(!"https".equals(target.getProtocol())||(!target.getHost().equals("auth.openai.com")&&!target.getHost().equals("api.openai.com")))
            throw new Problem("无法验证服务地址。");
        HttpURLConnection c=(HttpURLConnection)target.openConnection();
        c.setInstanceFollowRedirects(false); c.setUseCaches(false);
        c.setConnectTimeout(15000); c.setReadTimeout(streaming?90000:25000);
        c.setRequestProperty("Accept",streaming?"text/event-stream":"application/json");
        c.setRequestProperty("User-Agent","WanYu/1.3 (Wear OS)");
        if(token!=null)c.setRequestProperty("Authorization","Bearer "+token);
        if(data!=null) {
            c.setRequestMethod("POST");c.setDoOutput(true);
            c.setRequestProperty("Content-Type",streaming?"application/json":"application/x-www-form-urlencoded");
            byte[] body=utf(data);c.setFixedLengthStreamingMode(body.length);
            try(OutputStream os=c.getOutputStream()){os.write(body);}
        }
        return c;
    }
    static String read(InputStream in,int limit) throws Exception {
        if(in==null)return "";
        try(InputStream is=in; ByteArrayOutputStream buf=new ByteArrayOutputStream()){
            byte[] temp=new byte[4096];int count;
            while((count=is.read(temp))!=-1){
                if(buf.size()+count>limit)throw new Problem("服务响应过大。");
                buf.write(temp,0,count);
            }
            return buf.toString("UTF-8");
        }
    }
    private void status(HttpURLConnection c)throws Exception {
        int n=c.getResponseCode();
        if(n<200||n>299){
            JSONObject error=new JSONObject();
            try{error=new JSONObject(read(c.getErrorStream(),65536));}catch(Exception ignored){}
            throw problem(n,error);
        }
    }
    JSONObject json(String url,String payload,String access) throws Exception{
        check();HttpURLConnection c=open(url,payload,access,false);
        try {
            status(c);
            String body=read(c.getInputStream(),4000000);
            return body.trim().isEmpty()?new JSONObject():new JSONObject(body);
        }finally{c.disconnect();}
    }
    JSONObject login(int devicePort,int browserPort,String ticket,String host,JSONObject old,
                     boolean explicit,Save register,Save finish,Partial tell) throws Exception {
        try(Socket socket=new Socket()){
            link=socket;check();
            socket.connect(new InetSocketAddress("127.0.0.1",devicePort),7000);
            socket.setSoTimeout(320000);
            Attempt attempt=new Attempt(browserPort,host,old.optString("client_id",""),explicit);
            BufferedWriter out=new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(),StandardCharsets.UTF_8));
            BufferedReader in=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8));
            try{
                out.write("WANYU1 "+ticket+"\n"+attempt.url()+"\n");out.flush();
                tell.update("请在电脑浏览器中\n确认 ChatGPT 授权");
                StringBuilder path=new StringBuilder();
                for(int i=0;i<=16384;i++){
                    int ch=in.read();if(ch<0)throw new Problem("连接已结束，请在电脑上重新开始。");
                    if(ch=='\n')break;if(ch!='\r')path.append((char)ch);
                }
                check();
                String[] result=attempt.callback(path.toString());
                tell.update("正在验证账号…");
                JSONObject copy=new JSONObject(old.toString());
                copy.put("client_id",result[0]);
                if(attempt.previous.isEmpty())register.save(copy);
                JSONObject tokens=json(TOKENS,result[1],null);
                JSONObject keys=json(ISSUER+"/.well-known/jwks.json",null,null);
                JSONObject verified=verify(required(tokens,"id_token"),keys,result[0],attempt.nonce,copy.optString("sub",""));
                JSONObject profile=merge(copy,tokens,verified);
                check();finish.save(profile);
                try{out.write(granted(profile)?"OK\n":"SCOPE\n");out.flush();}catch(Exception ignored){}
                return profile;
            }catch(Exception failure){
                try{out.write("FAIL\n");out.flush();}catch(Exception ignored){}
                throw failure;
            }
        }finally{link=null;}
    }
    JSONObject fresh(JSONObject account,Save save) throws Exception{
        if(!granted(account))throw new Problem("请先在电脑上授权使用 ChatGPT 套餐。");
        if(account.optLong("expires_at",0)>now()+75)return account;
        if(account.optString("refresh_token","").isEmpty())throw new Problem("请在电脑上重新登录。");
        try{
            JSONObject tokens=json(TOKENS,form("grant_type","refresh_token","client_id",required(account,"client_id"),
                 "refresh_token",required(account,"refresh_token"),"resource",API),null);
            JSONObject next=merge(account,tokens,null);
            save.save(next);
            if(!granted(next))throw new Problem("当前账号未授权使用 ChatGPT 套餐。");
            return next;
        }catch(Problem x){
            if(x.expired()){
                clearTokens(account);save.save(account);throw new Problem("登录失效，请通过电脑重新授权。");
            }
            throw x;
        }
    }
    boolean signOut(JSONObject a) {
        String r=a.optString("refresh_token","");
        if(r.isEmpty())return true;
        for(int i=0;i<2;i++)try{
            if(i==1)Thread.sleep(1000);
            String url=json(ISSUER+"/.well-known/openid-configuration",null,null).getString("revocation_endpoint");
            if(!url.startsWith(ISSUER+"/"))return false;
            json(url,form("token",r,"token_type_hint","refresh_token","client_id",a.getString("client_id")),null);
            return true;
        }catch(Problem x){if(x.status<500)return false;}catch(Exception ignored){}
        return false;
    }
    JSONArray models(JSONObject a) throws Exception {
        return catalog(json(API+"/models",null,required(a,"access_token")));
    }
    String ask(JSONObject account,List<String[]> history,String question,Save save,Partial cb) throws Exception{
        return request(account,history,question,null,false,save,cb);
    }
    String draw(JSONObject account,ArtRequest art,Save save,Partial cb) throws Exception {
        return request(account,null,null,art,false,save,cb);
    }
    List<Command> suggest(JSONObject account,String goal,Save save) throws Exception{
        String data=request(account,java.util.Collections.emptyList(),goal,null,true,save,partial->{});
        check();
        return Command.suggestions(data,java.time.ZonedDateTime.now());
    }
    private String request(JSONObject account,List<String[]> history,String question,ArtRequest art,boolean planning,Save save,Partial cb) throws Exception {
        JSONObject a=fresh(account,save);
        if(a.optString("model","").isEmpty()){
            JSONObject choice=models(a).getJSONObject(0);
            a.put("model",choice.getString("slug")).put("name",choice.getString("name"));
            save.save(a);
        }
        check();
        String model=required(a,"model");
        JSONObject payload=art==null?body(model,history,question):art.body(model);
        if(planning)payload.put("instructions",Command.PROMPT);
        String body=payload.toString();
        HttpURLConnection c=open(API+"/responses",body,required(a,"access_token"),true);
        active=c;
        try{
            check();status(c);
            try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
                return readEvents(in,text->{if(!stopped)cb.update(text);});
            }
        }finally{active=null;c.disconnect();}
    }
}
