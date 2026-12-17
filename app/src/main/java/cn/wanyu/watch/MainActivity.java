package cn.wanyu.watch;

import android.app.*;
import android.os.*;
import android.content.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.net.Uri;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.*;
import org.json.*;
import static cn.wanyu.watch.Plan.*;

public final class MainActivity extends Face {
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Vault vault;
    private JSONObject current=new JSONObject();
    private final ArrayList<String[]> turns=new ArrayList<>();
    private boolean demo,dead;
    private Live running;
    private TextToSpeech tts;
    private boolean ttsReady,foreground;
    private EditText editor;
    private static final int SPEECH=51,ART_SPEECH=52,ASSIST_SPEECH=53;
    private final Assistant assistant=new Assistant(this);
    private Drawing latest;
    private PictureView zoomPicture;
    private static final String EXAMPLE="白天也能看见月亮吗？";
    private static final String SAMPLE="能。白天月亮也可能在地平线上方，只要它足够亮，我们就能看见。\n\n晴朗的上午或傍晚，可以在远离太阳的那一侧找找月亮。";
    private static final String DEMO_MSG="这是本地输入测试。已收到你的文字，没有发送到网络。连接 ChatGPT 后，这里会显示真实回答。";
    private int devicePort,browserPort;
    private String ticket="";
    interface Job<T>{T run(Live op)throws Exception;}
    interface Done<T>{void accept(T value)throws Exception;}
    interface Failed{void accept(Exception x);}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);initFace();page(null);time();brand("腕语");note("正在准备…");
        run(op->Vault.get(this),v->{vault=v;current=v.current();launch(getIntent());},x->{
            page(null);title("安全存储不可用");note("请解锁手表后重开应用。如仍失败，请清除应用数据并重新登录。");alt("本地体验",this::tryDemo);
        });
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if(vault!=null&&running==null)launch(intent);
    }
    private void launch(Intent intent){
        try{handleEntry(intent);}catch(android.os.BadParcelableException|ClassCastException invalid){
            setIntent(new Intent());home();
        }
    }
    private void handleEntry(Intent intent){
        // Only preview shared text. An external app cannot authorize a command or a model request.
        if(Intent.ACTION_SEND.equals(intent.getAction())){
            String value="";
            try{
                if("text/plain".equals(intent.getType())){
                    CharSequence in=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
                    if(in!=null&&in.length()<=1200)value=in.toString();
                }
            }catch(RuntimeException ignored){}
            setIntent(new Intent());assistant.received(value);return;
        }
        if(Intent.ACTION_ASSIST.equals(intent.getAction())){
            setIntent(new Intent());assistant.hub();return;
        }
        int dp=intent.getIntExtra("watchPort",0),bp=intent.getIntExtra("browserPort",0);
        String t=intent.getStringExtra("ticket");
        if(dp>=1024&&dp<65536&&bp>=1024&&bp<65536&&t!=null&&t.matches("[0-9a-f]{40}")){
            devicePort=dp;browserPort=bp;ticket=t;intent.removeExtra("ticket");
            chooseLogin();
        }else if(Intent.ACTION_MAIN.equals(intent.getAction())&&assistant.resumeSteps()){
            // A launcher shortcut can bring the user back after handing a step to another app.
        }else if(assistant.startHere())assistant.hub();else home();
    }
    private void later(Runnable r){runOnUiThread(()->{if(!dead)r.run();});}
    <T> void run(Job<T> job,Done<T> done,Failed fail){
        if(running!=null)return;
        Live op=new Live();running=op;
        worker.execute(()->{
            try{
                T result=job.run(op);
                later(()->{
                    if(running!=op)return;
                    running=null;awake(false);
                    try{if(vault!=null)current=vault.current();done.accept(result);}
                    catch(Exception x){fail.accept(x);}
                });
            }catch(Exception x){later(()->{
                if(running!=op)return;
                running=null;awake(false);
                try{if(vault!=null)current=vault.current();}catch(Exception ignored){}
                fail.accept(x);
            });}
        });
    }
    void cancel(){if(running!=null){running.cancel();running=null;}awake(false);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void stopVoice(){if(tts!=null)tts.stop();}
    @Override void page(Runnable back){
        zoomPicture=null;stopVoice();
        if(editor!=null){
            ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(editor.getWindowToken(),0);
            editor=null;
        }
        super.page(back);
    }
    private void reset(){turns.clear();latest=null;assistant.clear();stopVoice();}
    private void tryDemo(){reset();demo=true;home();}
    boolean online(){return vault!=null&&!demo&&granted(current);}
    void plan(String text,Done<java.util.List<Command>> done,Failed fail){
        if(!online()){guide();return;}
        run(op->op.suggest(vault.current(),text,p->vault.store(p,false)),done,fail);
    }
    void home(){
        page(null);stack.setPadding(0,u(13),0,u(7));time();brand(demo?"本地体验":"腕语");
        if(!demo&&!granted(current)){
            main("手表助手",assistant::hub);
            LinearLayout entries=row(166,43,5);
            little(entries,"连接账号",78,0,false,this::guide);
            little(entries,"本地体验",78,5,false,this::tryDemo);
            label(current.has("access_token")?"待授权":"尚未登录",11.5f,SOFT,98,4);
            if(current.has("client_id"))link("账号管理",this::accounts);
            return;
        }
        LinearLayout bar=row(184,64,7);
        symbol(bar,TYPE,"键盘输入",46,0,false,()->compose(""));
        symbol(bar,MIC,"语音提问",64,7,true,this::voice);
        symbol(bar,MENU,"更多选项",46,7,false,this::menu);
        LinearLayout r=row(164,43,5);
        if(!demo)little(r,turns.isEmpty()?"手表助手":"助手",turns.isEmpty()?79:58,0,true,assistant::hub);
        if(turns.isEmpty()&&!demo){
            little(r,"画图",58,5,false,this::studio).setContentDescription("开始画图");
        }else{
            if(demo)little(r,"画图",58,0,true,this::studio);
            little(r,turns.isEmpty()?"阅读示例":"上次回答",80,5,false,()->{
                if(turns.isEmpty())turns.add(new String[]{EXAMPLE,SAMPLE});
                answer(turns.size()-1);
            });
        }
    }

    private void reading(){
        page(this::menu);edgeDepth=12;
        label("表圈速度",16,TEXT,112,2).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        String[] names={"慢速","标准","快速"};
        for(int i=0;i<names.length;i++){
            final int index=i;
            boolean active=i==speed;
            TextView t=action((active?"✓  ":"")+names[i],active?DIM:PANEL,active?MINT:TEXT,122,40,5,()->{
                setSpeed(index);reading();
            });
            t.setSelected(active);
        }
        label("转动实体表圈或轻扫触控表圈，试试滚动速度。也可以上下滑动屏幕。",13.5f,SOFT,146,24);
        link("返回",this::menu);
    }
    private void menu(){
        page(this::home);time();title(demo?"本地体验":"更多");
        if(!turns.isEmpty()){
            alt("本轮对话",this::history);
            alt("新对话",()->{
                page(this::menu);time();title("新对话");note("这会清除手表里的本轮问答。");
                main("清除并开始",()->{reset();home();});alt("取消",this::menu);
            });
        }
        alt("手表助手",assistant::hub);
        alt("画图",this::studio);
        alt("我的画作",()->album(0));
        alt("表圈速度",this::reading);
        if(demo){
            main("退出体验",()->{demo=false;reset();home();});
            note("问答为本地示例。手表助手会在你确认后调用真实应用。系统语音服务可能联网。");
        }else{
            alt("选择模型",this::models);alt("账号管理",this::accounts);alt("管理用量",this::usage);
            note("仅在内存保留最近六轮问答。进程结束即清空。");
        }
        link("回到首页",this::home);
    }
    void guide(){
        page(this::home);time();title("连接账号");
        note("在电脑打开腕语助手\n连接手表后选择登录");
        alt("查看步骤",()->{
            page(this::guide);title("用电脑登录");
            paragraph("1. 电脑和手表连同一 Wi-Fi，打开无线调试。\n\n2. 用腕语助手配对并安装，选择用 ChatGPT 登录。\n\n3. 核对两边的四位字符，确认后在电脑浏览器授权。\n\n4. 登录后关闭调试。手表可自行联网。");
            link("返回",this::guide);
        });
        if(vault!=null)alt("已存账号",this::accounts);
        link("返回",this::home);
    }
    private String who(JSONObject p,int i){
        String name=p.optString("email","");
        if(name.isEmpty())name=p.has("sub")?"已验证账号":"待完成授权";
        return "连接 "+(i+1)+" · "+name;
    }
    private void chooseLogin(){
        if(ticket.isEmpty()){guide();return;}
        try{
            JSONArray a=vault.all();
            if(a.length()==0){confirmLogin(new JSONObject(),-1);return;}
            page(this::home);title("选择登录账号");note("电脑核对码 "+match());
            for(int i=0;i<a.length();i++){
                final int ix=i;JSONObject p=a.getJSONObject(i);
                alt(who(p,i),()->confirmLogin(p,ix));
            }
            alt("添加其他账号",()->confirmLogin(new JSONObject(),-1));
            link("取消",this::home);
        }catch(Exception x){error(x,this::home);}
    }
    private String match(){return ticket.substring(0,4).toUpperCase(Locale.ROOT);}
    private void confirmLogin(JSONObject profile,int index){
        page(index<0?this::home:this::chooseLogin);
        label("电脑核对码",13,SOFT,110,5);
        label(match(),28,MINT,128,0).setLetterSpacing(.12f);
        note("与电脑一致再继续");
        TextView login=action("Continue with ChatGPT",0xFFFFFFFF,0xFF121212,162,45,8,()->connect(profile));
        login.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,12.3f*unit);
        alt("取消",this::home);
        if(index>=0)note(who(profile,index));
        note("请求使用你的 ChatGPT 套餐。不读取原有聊天记录。");
    }
    private void connect(JSONObject profile){
        String code=ticket;ticket="";
        Runnable exit=()->{cancel();home();};
        page(exit);awake(true);time();title("连接中");
        TextView status=note("正在连接电脑…");
        alt("取消",exit);
        run(op->op.login(devicePort,browserPort,code,vault.host(),profile,
                profile.has("access_token")&&!granted(profile),a->vault.store(a,false),a->vault.store(a,true),
                s->later(()->{if(op==running)status.setText(s);})),a->{
            demo=false;reset();
            if(!granted(a)){
                page(this::home);title("还差一步");note("已登录，尚未获准使用套餐。请在电脑助手中重新授权，或检查账号资格。");
                alt("回到首页",this::home);return;
            }
            if(!vault.welcomed()){
                page(this::home);title("已连接");note("问答将使用你的 ChatGPT 套餐，可在 ChatGPT 设置中管理用量。");
                main("知道了",()->{try{vault.welcome();}catch(Exception ignored){}home();});
                link("管理用量",this::usage);
            }else home();
        },x->error(x,this::home));
    }
    private void accounts(){
        page(this::home);time();title("账号管理");
        if(vault==null){note("存储不可用");return;}
        try{
            JSONArray a=vault.all();
            if(a.length()==0)note("还没有连接账号");
            for(int i=0;i<a.length();i++){
                JSONObject p=a.getJSONObject(i);
                boolean active=p.optString("client_id").equals(current.optString("client_id"));
                String title=who(p,i)+"\n"+(active?"当前 · ":"")+(granted(p)?"已授权":p.has("access_token")?"未开通用量":"未登录");
                action(title,active?DIM:PANEL,active?MINT:TEXT,148,45,7,()->profile(p));
            }
            alt("连接账号",this::guide);link("回到首页",this::home);
        }catch(Exception x){error(x,this::home);}
    }
    private void profile(JSONObject p){
        page(this::accounts);title("ChatGPT");
        note(p.optString("email","账号连接"));
        if(granted(p)){
            if(!p.optString("client_id").equals(current.optString("client_id"))){
                main("切换到此账号",()->{
                    try{vault.store(p,true);current=vault.current();reset();demo=false;home();}
                    catch(Exception x){error(x,this::home);}
                });
            }
            note("使用 ChatGPT 套餐");alt("管理用量",this::usage);
        }
        alt("重新登录",this::guide);
        if(p.has("access_token"))action("退出此账号",PANEL,ORANGE,140,44,6,()->logout(p));
        link("返回",this::accounts);
    }
    private void logout(JSONObject p){
        page(this::accounts);title("退出账号？");note("清除此连接的登录凭据和当前对话。");
        main("确认退出",()->{
            page(()->{});title("正在退出");note("正在撤销授权…");
            run(op->{
                boolean ok=op.signOut(p);clearTokens(p);vault.store(p,false);return ok;
            },ok->{reset();if(ok)home();else{
                page(this::home);title("已本地退出");note("未能确认远程撤销，请在 ChatGPT 设置中断开此应用。");alt("知道了",this::home);
            }},x->error(x,this::home));
        });
        alt("取消",this::accounts);
    }
    private void usage(){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(USAGE)));}
        catch(Exception x){
            page(this::home);time();title("管理用量");note("请在手机或电脑打开 ChatGPT，在「设置」的「用量」里查看本应用。");
            label("chatgpt.com/settings/usage",11.8f,MINT,148,8);alt("返回",this::home);
        }
    }
    private void models(){
        Runnable exit=()->{cancel();menu();};
        page(exit);time();title("可用模型");note("正在读取账号列表…");alt("取消",exit);
        run(op->op.models(op.fresh(vault.current(),p->vault.store(p,false))),list->{
            page(this::menu);time();title("选择模型");note("使用 ChatGPT 套餐");
            for(int i=0;i<list.length();i++){
                JSONObject m=list.getJSONObject(i);String name=m.getString("name"),slug=m.getString("slug");
                boolean selected=current.optString("model","").isEmpty()?i==0:slug.equals(current.optString("model"));
                action((selected?"✓  ":"")+name,selected?DIM:PANEL,selected?MINT:TEXT,150,45,7,()->{
                    try{current.put("model",slug).put("name",name);vault.store(current,true);home();}
                    catch(Exception x){error(x,this::home);}
                });
            }
            link("管理用量",this::usage);
        },x->error(x,this::home));
    }
    private void error(Exception x,Runnable back){
        page(back);time();title("未能完成");note(message(x));
        if(x instanceof Problem&&(((Problem)x).status==429||((Problem)x).code.contains("usage_limit")))
            main("管理用量",this::usage);
        alt("返回",back);
    }

    private void voice(){voice(false);}
    void assistVoice(){voice(ASSIST_SPEECH);}
    private void voice(boolean paint){voice(paint?ART_SPEECH:SPEECH);}
    private void voice(int mode){
        boolean paint=mode==ART_SPEECH;
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"zh-CN");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT,paint?"想画什么？":mode==ASSIST_SPEECH?"说出手表指令":"想问什么？");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
        try{startActivityForResult(i,mode);}
        catch(Exception x){toast("系统语音不可用，请使用键盘");compose("",mode);}
    }
    @Override public void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if((request!=SPEECH&&request!=ART_SPEECH&&request!=ASSIST_SPEECH)||result==RESULT_CANCELED)return;
        boolean paint=request==ART_SPEECH;
        ArrayList<String> choices=data==null?null:data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if(result==RESULT_OK&&choices!=null&&!choices.isEmpty()&&choices.get(0)!=null&&!choices.get(0).trim().isEmpty()){
            String q=choices.get(0).trim();
            if(request==ASSIST_SPEECH)assistant.route(q,true);else if(paint)draft(q,ArtRequest.isIcon(q));else confirm(q);
        }else {toast("没有听清，请打字或重试");compose("",request);}
    }
    private void confirm(String question){
        if(!demo&&assistant.route(question,false))return;
        if(!demo&&ArtRequest.detect(question)){draft(question,ArtRequest.isIcon(question));return;}
        page(this::home);time();title(demo?"本地输入测试":"确认问题");
        paragraph(question);main(demo?"试试效果":"发送",()->send(question));
        alt("修改文字",()->compose(question));alt("重新说",this::voice);link("取消",this::home);
    }
    private void compose(String value){compose(value,false);}
    void assistantEdit(String value){compose(value,ASSIST_SPEECH);}
    private void compose(String value,boolean paint){compose(value,paint?ART_SPEECH:SPEECH);}
    private void compose(String value,int mode){
        boolean paint=mode==ART_SPEECH,command=mode==ASSIST_SPEECH;
        Runnable exit=command?assistant::hub:paint?this::studio:this::home;
        page(exit);time();label(command?"输入指令":paint?"描述画面":demo?"本地输入测试":"输入问题",15,MINT,140,3);
        EditText e=style(new EditText(this),15,TEXT,false);editor=e;
        e.setHintTextColor(SOFT);e.setHint(command?"例如，查看电量":paint?"想画什么？":"点此打字");
        e.setMinLines(1);e.setMaxLines(4);e.setGravity(Gravity.CENTER);e.setMinHeight(u(47));
        e.setBackground(solid(PANEL,u(16)));e.setPadding(u(10),u(8),u(10),u(8));
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1200)});e.setText(value);e.setSelection(e.length());
        add(e,151,-1,10);
        Runnable submit=()->{
            String s=e.getText().toString().trim();
            if(s.isEmpty())toast(command?"先输入指令":paint?"先描述画面":"先输入问题");
            else if(command)assistant.route(s,true);else if(paint)draft(s,ArtRequest.isIcon(s));else send(s);
        };
        main(command?"预览指令":paint?"下一步":demo?"试试效果":"发送",submit);
        e.setOnEditorActionListener((v,action,key)->{
            if(action==EditorInfo.IME_ACTION_DONE||action==EditorInfo.IME_ACTION_SEND){
                String s=e.getText().toString().trim();
                if(!s.isEmpty()){if(command)assistant.route(s,true);else if(paint)draft(s,ArtRequest.isIcon(s));else confirm(s);}return true;
            }return false;
        });
        link("取消",exit);
        e.requestFocus();
        e.postDelayed(()->{if(e==editor&&!dead)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(e,InputMethodManager.SHOW_IMPLICIT);},250);
    }
    private void send(String q){
        if(!demo&&assistant.route(q,false))return;
        if(!demo&&ArtRequest.detect(q)){draft(q,ArtRequest.isIcon(q));return;}
        sendText(q);
    }
    void sendText(String q){sendText(q,null);}
    // Shared text and status reports never borrow chat history or enter subsequent prompts.
    void sendText(String q,Runnable isolatedBack){
        if(running!=null)return;
        if(q.length()>1200){toast("问题最多 1200 字");return;}
        if(demo){put(q,DEMO_MSG);return;}
        if(!granted(current)){guide();return;}
        ArrayList<String[]> history=isolatedBack==null?new ArrayList<>(turns):new ArrayList<>();
        Runnable stop=()->{cancel();if(isolatedBack==null)confirm(q);else isolatedBack.run();};
        page(stop);awake(true);
        label("腕语",15,MINT,100,4);
        TextView answer=paragraph("正在思考…");
        alt("停止回答",stop);
        run(op->op.ask(vault.current(),history,q,p->vault.store(p,false),text->later(()->{
            if(op==running)answer.setText(text);
        })),s->{
            // Keep the reader's place if they already scrolled a streaming answer.
            int offset=scroller.getScrollY()-answer.getTop();
            if(isolatedBack==null)put(q,s,scroller.getScrollY()>0?offset:null);
            else standalone(s,isolatedBack,scroller.getScrollY());
        },x->{
            page(this::home);time();title("未完成");note(message(x));
            if(x instanceof Problem&&(((Problem)x).status==429||((Problem)x).code.contains("usage_limit")))main("管理用量",this::usage);
            if(x instanceof Problem&&(((Problem)x).status==401||!granted(current)))main("登录账号",this::guide);
            if(isolatedBack==null)alt("查看原问题",()->confirm(q));else alt("返回",isolatedBack);
            link("回到首页",this::home);
        });
    }
    private void standalone(String text,Runnable back,int scroll){
        page(back);label("腕语 · GPT",14,MINT,110,4);paragraph(text);
        Runnable here=()->standalone(text,back,0);
        alt("朗读或停止",()->read(text));
        alt("交给手表",()->assistant.fromAnswer(text,here));
        alt("分享回答",()->assistant.share(text,here));link("返回",back);
        ScrollView target=scroller;
        if(scroll>0)target.post(()->{if(target==scroller)target.scrollTo(0,scroll);});
    }
    private void put(String q,String a){put(q,a,null);}
    private void put(String q,String a,Integer readingOffset){
        turns.add(new String[]{q,a});if(turns.size()>6)turns.remove(0);
        answer(turns.size()-1,readingOffset);
    }
    private void answer(int i){answer(i,null);}
    private void answer(int i,Integer readingOffset){
        if(i<0||i>=turns.size()){home();return;}
        String[] pair=turns.get(i);
        page(this::home);
        label(demo?"本地示例":"腕语  ·  "+(i+1),13,MINT,108,4);
        TextView question=label(pair[0],12.5f,SOFT,135,5);
        question.setMaxLines(2);question.setEllipsize(TextUtils.TruncateAt.END);
        question.setOnClickListener(v->{question.setMaxLines(Integer.MAX_VALUE);question.setEllipsize(null);});
        TextView body=paragraph(pair[1]);
        if(readingOffset!=null){
            ScrollView target=scroller;
            target.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
                @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                    v.removeOnLayoutChangeListener(this);
                    if(scroller==target)target.scrollTo(0,Math.max(0,body.getTop()+readingOffset));
                }
            });
        }
        LinearLayout actions=row(176,53,10);
        symbol(actions,TYPE,"打字追问",46,0,false,()->compose(""));
        symbol(actions,MIC,"语音追问",52,8,true,this::voice);
        symbol(actions,VOICE,"朗读或停止朗读",46,8,false,()->read(pair[1]));
        LinearLayout captions=row(172,-1,3);
        for(String name:new String[]{"打字","追问","朗读"}){
            TextView caption=style(new TextView(this),12,SOFT,false);caption.setText(name);
            caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            captions.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        }
        if(turns.size()>1)alt("本轮对话",this::history);
        if(!demo){
            alt("交给手表",()->assistant.fromAnswer(pair[1],()->answer(i)));
            alt("转为画图",()->draft(pair[0],ArtRequest.isIcon(pair[0])));
            label("使用 ChatGPT 套餐",11.8f,SOFT,145,9);
        }
        alt("分享回答",()->assistant.share(pair[1],()->answer(i)));
        link("回到首页",this::home);
    }
    private void history(){
        page(this::home);time();title("本轮对话");
        for(int i=turns.size()-1;i>=0;i--){
            final int n=i;TextView t=alt(turns.get(i)[0],()->answer(n));
            t.setMaxLines(2);t.setEllipsize(TextUtils.TruncateAt.END);
        }
        link("回到首页",this::home);
    }
    TextView little(LinearLayout row,String label,int w,int gap,boolean selected,Runnable fn){
        TextView t=style(new TextView(this),w<=68?13.5f:13,TEXT,true);t.setText(label);
        t.setTextColor(selected?MINT:TEXT);clickable(t,selected?DIM:PANEL,fn);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(u(w),-1);
        params.leftMargin=u(gap);row.addView(t,params);return t;
    }
    private void studio(){
        page(this::home);
        label(demo?"画图体验":"画图",18,TEXT,128,4).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        if(demo){
            note("本地示例 · 可以保存");
            main("海边落日",()->sample(false));
            alt("小狐狸图标",()->sample(true));
            note("登录后，才能根据描述绘制新图。");
        }else{
            label("使用 ChatGPT 套餐",12,MINT,152,3);
            main("说出画面",()->voice(true));
            alt("打字描述",()->compose("",true));
        }
        if(latest!=null)alt("上次作品",()->showArt(latest,this::studio));
        alt("我的画作",()->album(0));
        if(!demo){
            alt("试一个描述",()->draft("山顶有一座红色小屋，身后是雪山，天空飘着粉色晚霞",false));
            note("手表绘制彩色插画或透明图标。适合简洁画面，不能生成写实照片。");
            link("管理用量",this::usage);
        }
        link("回到首页",this::home);
    }
    private void draft(String q,boolean icon){
        if(q.trim().isEmpty()||q.length()>1200){toast("描述请控制在 1 至 1200 字");return;}
        if(demo){studio();return;}
        page(this::studio);
        label("选择画法",14,TEXT,126,2);
        TextView prompt=label(q,12.8f,SOFT,144,4);prompt.setMaxLines(2);prompt.setLineSpacing(0,1f);
        prompt.setEllipsize(TextUtils.TruncateAt.END);prompt.setOnClickListener(v->{
            prompt.setMaxLines(Integer.MAX_VALUE);prompt.setEllipsize(null);
        });
        LinearLayout r=row(162,40,6);
        little(r,"插画",66,0,!icon,()->draft(q,false));
        little(r,"透明图标",85,5,icon,()->draft(q,true));
        action("开始画图",MINT,INK,141,42,6,()->paint(new ArtRequest(q,icon)));
        label("使用 ChatGPT 套餐",12,MINT,150,7);
        alt("修改描述",()->compose(q,true));
        alt("只发文字提问",()->sendText(q));
        link("取消",this::home);
    }
    private void paint(ArtRequest req){
        if(!granted(current)){guide();return;}
        if(running!=null)return;
        Runnable back=()->draft(req.prompt,req.icon);
        Runnable stop=()->{cancel();back.run();};
        page(stop);awake(true);
        label(req.icon?"透明图标":"彩色插画",15,TEXT,125,6);
        ProgressBar progress=new ProgressBar(this);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(MINT));
        add(progress,36,36,10);
        TextView activity=label("正在构思画面…",14,SOFT,146,8);
        alt("取消绘制",stop);
        run(op->{
            int[] stage={0};
            String vector=op.draw(vault.current(),req,p->vault.store(p,false),raw->{
                int received=raw.length()>1200?2:1;
                if(received!=stage[0]){
                    stage[0]=received;
                    later(()->{if(running==op)activity.setText(received==1?"正在设计图形…":"正在排列图层…");});
                }
            });
            op.check();
            later(()->{if(running==op)activity.setText("正在手表上绘制…");});
            return Drawing.render(vector,req);
        },result->{latest=result;showArt(result,this::studio);},x->{
            page(back);title("没有完成绘图");note(message(x));
            if(x instanceof Problem){
                Problem p=(Problem)x;
                if(p.status==429||p.code.contains("usage_limit"))main("管理用量",this::usage);
                if(p.status==401||!granted(current))main("连接账号",this::guide);
            }
            alt("修改描述",()->compose(req.prompt,true));
            link("返回",back);
        });
    }
    private void sample(boolean icon){
        if(running!=null)return;
        page(this::studio);title("载入示例");
        run(op->{
            int res=icon?R.raw.fox:R.raw.coast;
            return Drawing.render(Live.read(getResources().openRawResource(res),18000),new ArtRequest("本地示例",icon));
        },d->{latest=d;showArt(d,this::studio);},x->error(x,this::studio));
    }
    private void showArt(Drawing d,Runnable back){
        if(d==null){studio();return;}
        page(back);edgeDepth=18;stack.setPadding(0,u(11),0,u(26));
        TextView heading=label(d.title,12.5f,MINT,102,1);heading.setMaxLines(1);heading.setEllipsize(TextUtils.TruncateAt.END);
        PictureView v=new PictureView(this,d,false);
        int side=zoom>1.16f?96:105;
        v.setOnClickListener(t->fullPicture(d,back));add(v,side,side,4);
        if(d.saved==null)action("保存 PNG",MINT,INK,122,40,5,()->save(d,back));
        else{
            label("已保存 PNG",14,MINT,148,9);
            note(d.saved.startsWith("private:")?"手表应用内":"Pictures/WanYu");
            if(WatchBridge.shareable(d.saved))alt("分享 PNG",()->assistant.sharePng(d.saved,()->showArt(d,back)));
        }
        label("点图放大 · 表圈或双指缩放",12,SOFT,155,8);
        label("1024 × 1024",12,SOFT,138,4);
        if(d.request!=null&&d.request.icon)note("棋盘格表示透明区域");
        if(d.request!=null&&!demo){
            alt("换个画法",()->draft(d.request.prompt,!d.request.icon));
            alt("改描述重画",()->compose(d.request.prompt,true));
        }
        if(d.request!=null)alt("我的画作",()->album(0));
        alt("返回",back);link("回到首页",this::home);
    }
    private void fullPicture(Drawing d,Runnable back){
        page(()->showArt(d,back));root.removeAllViews();
        zoomPicture=new PictureView(this,d,true);
        root.addView(zoomPicture,new FrameLayout.LayoutParams(-1,-1));
        immersive(true);
    }
    @Override float backEdge(){return zoomPicture==null?super.backEdge():12;}
    @Override public boolean onKeyDown(int key,KeyEvent event){
        if(zoomPicture!=null&&(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN)){
            zoomPicture.turn(key==KeyEvent.KEYCODE_DPAD_UP?-1:1);return true;
        }
        return super.onKeyDown(key,event);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(zoomPicture!=null){
            float delta=Bezel.steps(e);
            if(delta!=0){zoomPicture.turn(delta);return true;}
        }
        return super.dispatchGenericMotionEvent(e);
    }
    private void save(Drawing d,Runnable back){
        if(running!=null||d.saved!=null)return;
        page(()->{});time();title("正在保存");note("PNG · 1024 × 1024");
        run(op->Pictures.save(getApplicationContext(),d),id->{
            page(()->showArt(d,back));time();title("已保存 PNG");
            note(id.startsWith("private:")?"系统图库不可用，已存入腕语应用目录。":"已保存到手表\nPictures/WanYu");
            main("查看画作",()->album(0));
            if(WatchBridge.shareable(id))alt("分享 PNG",()->assistant.sharePng(id,()->showArt(d,back)));
            alt("返回画图",this::studio);
        },x->error(x,()->showArt(d,back)));
    }
    private void album(int from){
        page(this::studio);title("我的画作");
        JSONArray list=Pictures.recent(this);
        if(list.length()==0)note("暂无图片。绘制后点「保存 PNG」即可在这里找到。");
        else {
            label("最近保存 · "+list.length()+" 张",12,SOFT,145,4);
            for(int i=from;i<Math.min(list.length(),from+8);i++){
                JSONObject item=list.optJSONObject(i);if(item==null)continue;
                String title=item.optString("title","我的画作");
                String file=item.optString("name","");
                if(file.length()>=21)title+="\n"+file.substring(10,12)+"/"+file.substring(12,14)+"  "+file.substring(15,17)+":"+file.substring(17,19);
                TextView button=alt(title,()->{
                    if(running!=null)return;
                    Runnable b=()->album(from);page(()->{cancel();b.run();});title("读取中");
                    run(op->Pictures.load(this,item),d->showArt(d,b),x->error(x,b));
                });
                button.setMaxLines(2);button.setEllipsize(TextUtils.TruncateAt.END);
            }
            if(from+8<list.length())alt("下一页",()->album(from+8));
            if(from>0)alt("上一页",()->album(from-8));
        }
        link("返回画图",this::studio);link("回到首页",this::home);
    }
    private void read(String text){
        if(tts!=null&&tts.isSpeaking()){tts.stop();return;}
        if(tts==null){
            FrameLayout source=root;
            tts=new TextToSpeech(this,status->new Handler(Looper.getMainLooper()).post(()->{
                if(dead||tts==null)return;
                ttsReady=status==TextToSpeech.SUCCESS&&tts.setLanguage(Locale.SIMPLIFIED_CHINESE)>=0;
                if(source==root&&foreground&&root.getVisibility()==View.VISIBLE)read(text);
            }));return;
        }
        if(!ttsReady){toast("系统没有可用的中文朗读引擎");return;}
        int max=TextToSpeech.getMaxSpeechInputLength()-2;
        for(int i=0;i<text.length();){
            int end=Math.min(i+max,text.length());
            if(end<text.length()&&Character.isHighSurrogate(text.charAt(end-1)))end--;
            if(tts.speak(text.substring(i,end),i==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,null,"part"+i)==TextToSpeech.ERROR){
                toast("无法朗读，请检查系统语音设置");break;
            }
            i=end;
        }
    }
    @Override void quietMode(boolean quiet){
        super.quietMode(quiet);
        if(quiet)stopVoice();
    }
    @Override protected void onResume(){super.onResume();foreground=true;updatePower();}
    @Override protected void onPause(){foreground=false;stopVoice();super.onPause();}
    @Override protected void onDestroy(){dead=true;cancel();if(tts!=null)tts.shutdown();super.onDestroy();}
}
