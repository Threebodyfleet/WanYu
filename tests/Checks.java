package cn.wanyu.watch;
import java.io.*;
import java.security.*;
import java.security.interfaces.*;
import java.util.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import static cn.wanyu.watch.Plan.*;

/** Host-side tests. Uses only generated RSA keys, in-memory token fixtures and loopback. */
public final class Checks {
    interface Test {void run()throws Exception;}
    static int passed;
    static void ok(boolean x,String why){if(!x)throw new AssertionError(why);passed++;}
    static void reject(Test t,String why)throws Exception{
        try{t.run();}catch(Problem good){passed++;return;}
        throw new AssertionError(why);
    }
    static final String ID="oaiapp_testing";
    static final String HOST="urn:uuid:5764e96f-b2ac-408c-a1f3-e9b239495221";
    static KeyPair pair;
    static JSONObject keys;
    static void prep()throws Exception{
        KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");gen.initialize(2048);pair=gen.generateKeyPair();
        RSAPublicKey k=(RSAPublicKey)pair.getPublic();
        JSONObject jwk=new JSONObject().put("kty","RSA").put("kid","test").put("use","sig")
            .put("n",b64(k.getModulus().toByteArray())).put("e",b64(k.getPublicExponent().toByteArray()));
        keys=new JSONObject().put("keys",new JSONArray().put(jwk));
    }
    static String sign(String nonce,String iss,String aud,long exp)throws Exception{
        JSONObject c=new JSONObject().put("iss",iss).put("aud",aud).put("sub","fake_user")
        .put("email","test@example.invalid").put("exp",exp).put("iat",now()).put("nonce",nonce);
        String data=enc("{\"alg\":\"RS256\",\"kid\":\"test\"}")+"."+enc(c.toString());
        Signature s=Signature.getInstance("SHA256withRSA");s.initSign(pair.getPrivate());s.update(utf(data));
        return data+"."+b64(s.sign());
    }
    static JSONObject grant(String nonce)throws Exception{
        return new JSONObject().put("scope",SCOPES).put("token_type","Bearer").put("access_token","mock_access")
            .put("refresh_token","mock_refresh").put("expires_in",3600).put("id_token",sign(nonce,ISSUER,ID,now()+120));
    }
    static String events(String data)throws Exception{
        return readEvents(new BufferedReader(new StringReader(data)),chunk->{});
    }
    public static void main(String[] args)throws Exception{
        prep();
        if(args.length>0){fixture(args);return;}
        Attempt a=new Attempt(12345,HOST,"",false);
        String url=a.url();
        ok(url.startsWith(START+"?client_id="+DYNAMIC),"dynamic registration");
        ok(url.contains("code_challenge="+b64(MessageDigest.getInstance("SHA-256").digest(utf(a.verifier)))),"PKCE");
        ok(!url.contains(a.verifier),"verifier secret");
        ok(url.contains("agent_name_hint="),"app name");
        String base="/auth/callback?state="+a.state+"&code=sample";
        String cb=base+"&client_id="+ID;
        String[] result=a.callback(cb);
        ok(result[0].equals(ID)&&result[1].contains(a.verifier),"code exchange");
        reject(()->a.callback(base),"missing issued id");
        reject(()->a.callback(cb.replace(a.state,"other")),"bad state");
        reject(()->a.callback(cb+"&state=second"),"duplicate");
        reject(()->a.callback(cb+"&error=access_denied"),"cancel");
        reject(()->a.callback(cb.replace(ID,DYNAMIC)),"invalid dynamic");
        Attempt known=new Attempt(24567,HOST,ID,false);
        ok(!known.url().contains("agent_name_hint")&&!known.url().contains("prompt="),"no repeat consent");
        ok(known.callback(base.replace(a.state,known.state))[0].equals(ID),"saved client");
        reject(()->known.callback(cb.replace(a.state,known.state).replace(ID,"other_client")),"wrong client");
        JSONObject tokens=grant(a.nonce);String jwt=tokens.getString("id_token");
        JSONObject claims=verify(jwt,keys,ID,a.nonce,"");
        ok("fake_user".equals(claims.get("sub")),"verified ID");
        reject(()->verify(jwt,keys,ID,a.nonce,"wrong_sub"),"wrong identity");
        reject(()->verify(jwt,keys,ID,known.nonce,""),"bad nonce");
        reject(()->verify(jwt,keys,"bad_aud",a.nonce,""),"bad audience");
        reject(()->verify(sign(a.nonce,ISSUER,ID,now()-1),keys,ID,a.nonce,""),"expiry");
        reject(()->verify(sign(a.nonce,"https://example.invalid",ID,now()+400),keys,ID,a.nonce,""),"issuer");
        String forged=jwt.substring(0,jwt.lastIndexOf('.')+1)+b64(new byte[256]);
        reject(()->verify(forged,keys,ID,a.nonce,""),"bad signature");
        JSONObject account=merge(new JSONObject().put("client_id",ID),tokens,claims);
        ok(granted(account),"plan");
        ok(!granted(merge(new JSONObject(),tokens.put("scope","openid"),claims)),"no permission");
        account.put("expires_at",now()-1);
        Live refresh=new Live(){
            JSONObject json(String url,String body,String access)throws Exception{
                ok(url.equals(TOKENS)&&body.contains("grant_type=refresh_token")&&!body.contains("scope="),"refresh endpoint");
                return new JSONObject().put("access_token","next").put("refresh_token","next_refresh").put("expires_in",3600);
            }
        };
        JSONObject next=refresh.fresh(account,p->ok(p.getString("refresh_token").equals("next_refresh"),"atomic renewal"));
        ok(granted(next)&&next.getString("access_token").equals("next"),"preserve granted scopes");
        Live bad=new Live(){
            JSONObject json(String url,String body,String access)throws Exception{
                throw new Problem("invalid","invalid_grant",400);
            }
        };
        reject(()->bad.fresh(account,p->{}),"revoked");
        ok(!granted(account)&&!account.has("refresh_token")&&account.getString("client_id").equals(ID),"clear dead tokens");
        JSONArray models=catalog(new JSONObject("{\"models\":[{\"visibility\":\"hide\",\"slug\":\"invisible\"},{\"visibility\":\"list\",\"slug\":\"first\"},{\"visibility\":\"list\",\"slug\":\"second\"}]}"));
        ok(models.length()==2&&models.getJSONObject(0).getString("slug").equals("first"),"visible models");
        List<String[]> turns=new ArrayList<>();
        for(int i=0;i<9;i++)turns.add(new String[]{"q"+i,"a"+i});
        JSONObject body=body("first",turns,"你好");
        ok(body.getJSONArray("input").length()==13&&!body.getBoolean("store")&&body.getBoolean("stream"),"history limit");
        ok(body.getJSONArray("input").getJSONObject(0).getString("content").equals("q3"),"oldest skipped");
        String delta="event: response.output_text.delta\r\ndata: {\"type\":\"response.output_text.delta\",\"delta\":\"你好\"}\r\n\r\n";
        ok("你好".equals(events(delta+"data: {\"type\":\"response.completed\"}\n\n")),"stream");
        ok("字".equals(events("data: {\"type\":\"response.completed\",\"response\":{\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"字\"}]}]}}\n")),"final event");
        reject(()->events(delta+"data: [DONE]\n\n"),"incomplete");
        reject(()->events(delta),"dropped connection");
        reject(()->events(delta+"data: {\"type\":\"response.incomplete\"}\n\n"),"incomplete event");
        try{
            events(delta+"data: {\"type\":\"response.failed\",\"response\":{\"error\":{\"code\":\"subscription_sharing_usage_limit_exceeded\"}}}\n\n");
            throw new AssertionError("quota");
        }catch(Problem x){ok(x.getMessage().contains("用量"),"usage");}
        ok(problem(403,new JSONObject()).getMessage().contains("地区"),"region");
        ok(problem(503,new JSONObject()).getMessage().contains("稍后"),"temporary");
        for(String s:new String[]{"画一只戴帽子的猫","能不能帮我画一张海报","生成一张樱花的图","请给我设计一个图标","画个头像","生图 月亮","draw a ship","generate an image of a toy"})ok(ArtRequest.detect(s),"detect "+s);
        for(String s:new String[]{"我该怎么画一只猫","你喜欢哪位画家","请解释画质","给我讲个故事","生成一篇作文","请用字符画","不要画图","画面太暗怎么办"})ok(!ArtRequest.detect(s),"text "+s);
        ok(ArtRequest.isIcon("透明底狐狸图标"),"icon");
        JSONObject illustration=new ArtRequest("海边落日",false).body("first");
        ok(illustration.getString("instructions").contains("Full-bleed")&&!illustration.has("tools"),"vector only");
        ok(!illustration.getBoolean("store")&&illustration.getBoolean("stream")&&illustration.getJSONArray("input").length()==1,"independent request");
        ok(new ArtRequest("图标",true).body("first").getString("instructions").contains("Transparent standalone"),"alpha instruction");
        ok(ArtRequest.detect("画一只猫，画面不要有文字"),"art with constraints");
        ok(!ArtRequest.detect("怎样生成一张图片"),"how to");
        System.out.println("PASS "+passed+" checks");
    }
    // This mode exchanges real wire messages with the C# loopback helper.
    static void fixture(String[] args)throws Exception{
        int bridge=Integer.parseInt(args[0]),browser=Integer.parseInt(args[1]);
        String ticket=args[2];BufferedReader data=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.US_ASCII));
        Live client=new Live(){
            @Override JSONObject json(String url,String payload,String access)throws Exception{
                if(url.equals(TOKENS)){
                    String nonce=data.readLine(),challenge=data.readLine();
                    Map<String,String> q=query("/auth/callback?"+payload);
                    ok(q.get("code").equals("one_time+value"),"callback code");
                    ok(b64(MessageDigest.getInstance("SHA-256").digest(utf(q.get("code_verifier")))).equals(challenge),"challenge proof");
                    return grant(nonce);
                }
                if(url.equals(ISSUER+"/.well-known/jwks.json"))return keys;
                throw new AssertionError("Unexpected external URL");
            }
        };
        JSONObject result=client.login(bridge,browser,ticket,HOST,new JSONObject(),false,
            a->ok(a.getString("client_id").equals(ID),"client stored"),p->ok(granted(p),"saved"),text->{});
        ok(granted(result),"connected");
    }
}
