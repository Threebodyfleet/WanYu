package cn.wanyu.watch;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.os.Looper;
import android.content.Intent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={36,37},qualifiers="zh-rCN-w219dp-h219dp-round-watch-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DialTest {
    MainActivity a;
    private org.robolectric.android.controller.ActivityController<MainActivity> controller;
    @org.junit.After public void closeScreen(){
        if(controller!=null)controller.pause().stop().destroy();
    }
    void waitUI(){
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(110,TimeUnit.MILLISECONDS);
    }
    View find(View v,String s){
        if(v instanceof TextView&&((TextView)v).getText().toString().equals(s))return v;
        if(s.equals(v.getContentDescription()))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View r=find(((ViewGroup)v).getChildAt(i),s);if(r!=null)return r;
        }
        return null;
    }
    void hit(String s){View v=find(a.root,s);assertNotNull("missing "+s,v);v.performClick();waitUI();}
    File snapshot(String name){
        File dir=new File(System.getProperty("wanyu.snapshots","work/robo"));
        if(android.os.Build.VERSION.SDK_INT==37)dir=new File(dir,"api37");
        dir.mkdirs();return new File(dir,name+".png");
    }
    void shot(String name)throws Exception{
        waitUI();
        int width=Math.round(200*a.unit),height=width;
        a.root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        a.root.layout(0,0,width,height);
        Bitmap img=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(img);Path clip=new Path();clip.addCircle(width*.5f,height*.5f,width*.5f,Path.Direction.CW);c.clipPath(clip);
        a.root.draw(c);
        try(FileOutputStream f=new FileOutputStream(snapshot(name))){img.compress(Bitmap.CompressFormat.PNG,100,f);}
        System.out.println(name+" unit="+a.unit+" height="+a.stack.getHeight()+" screen="+a.root.getWidth()+"x"+a.root.getHeight());
    }
    void start()throws Exception{
        controller=Robolectric.buildActivity(MainActivity.class).setup();
        a=controller.get();
        Shadows.shadowOf(a.getSystemService(android.os.BatteryManager.class)).setIntProperty(
            android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY,82);
        org.robolectric.shadows.ShadowStatFs.registerStats(a.getFilesDir(),16000000,4000000,3600000);
        for(int i=0;i<60&&find(a.root,"本地体验")==null;i++){Thread.sleep(20);waitUI();}
    }
    Intent pending(){return Shadows.shadowOf(a).getNextStartedActivity();}
    void command(String text)throws Exception{
        hit("打字");
        Field field=MainActivity.class.getDeclaredField("editor");field.setAccessible(true);
        ((EditText)field.get(a)).setText(text);hit("预览指令");
    }
    void online()throws Exception{
        Field ac=MainActivity.class.getDeclaredField("current");ac.setAccessible(true);
        ac.set(a,new JSONObject().put("access_token","dummy").put("scope",Plan.GRANT));
        a.onNewIntent(new Intent());waitUI();
    }
    @Test public void watchHubAndTimer()throws Exception{
        start();hit("手表助手");shot("assistant");
        fit("说指令");fit("打字");fit("全部应用");fit("快捷操作");
        hit("快捷操作");shot("shortcuts");hit("蓝牙");assertNull(pending());
        hit("取消");command("三分半倒计时");shot("timer");
        assertNotNull(find(a.root,"计时 3分钟30秒"));assertNull(pending());
        View old=find(a.root,"提交给时钟");hit("提交给时钟");old.performClick();
        Intent sent=pending();
        assertEquals(android.provider.AlarmClock.ACTION_SET_TIMER,sent.getAction());
        assertEquals(210,sent.getIntExtra(android.provider.AlarmClock.EXTRA_LENGTH,-1));
        assertFalse(sent.getBooleanExtra(android.provider.AlarmClock.EXTRA_SKIP_UI,true));
        assertNull(pending());
        assertNotNull(find(a.root,"已请求"));
    }
    @Test public void clockShortcutsOnlyShowTheClock()throws Exception{
        start();hit("手表助手");hit("快捷操作");hit("闹钟");
        assertNull(find(a.root,"发送媒体按键"));assertNull(pending());hit("打开时钟");
        assertEquals(android.provider.AlarmClock.ACTION_SHOW_ALARMS,pending().getAction());
        hit("返回助手");hit("快捷操作");hit("计时器");assertNull(pending());hit("打开时钟");
        assertEquals(android.provider.AlarmClock.ACTION_SHOW_TIMERS,pending().getAction());assertNull(pending());
    }
    @Test public void externalInputRequiresChoice()throws Exception{
        start();
        a.onNewIntent(new Intent(Intent.ACTION_ASSIST).putExtra(Intent.EXTRA_TEXT,"计时五分钟"));waitUI();
        assertNotNull(find(a.root,"说指令"));assertNull(pending());
        a.onNewIntent(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"给12345发短信：到家了"));waitUI();
        assertNotNull(find(a.root,"收到分享"));assertNull(pending());
        assertNull(find(a.root,"去写短信"));hit("编辑为指令");assertNull(pending());
        hit("预览指令");assertNotNull(find(a.root,"短信草稿"));assertNull(pending());
        hit("去写短信");Intent message=pending();assertEquals(Intent.ACTION_SENDTO,message.getAction());
        assertEquals("smsto:12345",message.getDataString());assertEquals("到家了",message.getStringExtra("sms_body"));
        assertNull(pending());
        a.onNewIntent(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"A".repeat(1300)));
        assertNotNull(find(a.root,"未收到文字"));
    }
    @Test public void assistantStartupAndStatus()throws Exception{
        start();hit("手表助手");hit("手表状态");shot("watchstatus");hit("刷新状态");a.back();
        hit("按键与启动");hit("启动时进助手");a.onNewIntent(new Intent(Intent.ACTION_MAIN));waitUI();
        assertNotNull(find(a.root,"说指令"));assertNull(pending());
        hit("按键与启动");hit("改为腕语首页");a.onNewIntent(new Intent(Intent.ACTION_MAIN));waitUI();
        assertNotNull(find(a.root,"连接账号"));
    }
    @Test public void multipleActionsNeverAutoRun()throws Exception{
        start();hit("手表助手");command("打开蓝牙设置，然后计时25分钟");
        assertNotNull(find(a.root,"分步操作"));shot("steps");assertNull(pending());
        hit("1 · 蓝牙设置");assertNull(pending());hit("打开设置");
        assertEquals(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS,pending().getAction());
        assertNull(pending());hit("查看第 2 步");assertNull(pending());hit("取消");assertNull(pending());
        a.onNewIntent(new Intent(Intent.ACTION_MAIN));waitUI();assertNotNull(find(a.root,"分步操作"));assertNull(pending());
        hit("1 · 蓝牙设置\n已请求");assertNull(find(a.root,"打开设置"));assertNull(pending());
    }
    @Test public void localVoiceAndKeyboardRouteBeforeGPT()throws Exception{
        start();online();
        Intent dictation=new Intent().putStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS,
            new java.util.ArrayList<>(java.util.List.of("设置一个五分钟的计时器")));
        a.onActivityResult(51,android.app.Activity.RESULT_OK,dictation);waitUI();
        assertNotNull(find(a.root,"提交给时钟"));assertNull(pending());hit("取消");
        hit("键盘输入");
        Field field=MainActivity.class.getDeclaredField("editor");field.setAccessible(true);
        ((EditText)field.get(a)).setText("拨打12345");hit("发送");
        assertNull(pending());hit("去拨号盘");
        Intent dial=pending();assertEquals(Intent.ACTION_DIAL,dial.getAction());assertEquals("tel:12345",dial.getDataString());
        hit("返回助手");command("我想专心复习半小时，怎么安排？");hit("让 GPT 规划");
        assertNotNull(find(a.root,"发送并规划"));shot("planning");hit("取消");assertNull(pending());
    }
    @Test public void savedShortcuts()throws Exception{
        start();hit("手表助手");command("打开勿扰设置，然后计时25分钟");hit("存为常用指令");
        assertNull(pending());hit("确认收藏");shot("favorites");assertNull(pending());
        hit("打开勿扰设置，然后计时25分钟");hit("查看步骤");assertNotNull(find(a.root,"分步操作"));assertNull(pending());
        hit("结束");hit("常用指令");hit("打开勿扰设置，然后计时25分钟");hit("移除收藏");
        assertNotNull(find(a.root,"还没有保存的指令"));
        a.back();command("五分钟后提醒我拿书");assertNull(find(a.root,"存为常用指令"));assertNull(pending());
    }
    @Test public void sharingAndStatusStayUserControlled()throws Exception{
        start();online();hit("手表助手");hit("手表状态");hit("请 GPT 给建议");
        assertNotNull(find(a.root,"分享状态"));assertNotNull(find(a.root,"发送给 GPT"));
        assertNull(pending());hit("取消");a.back();
        a.onNewIntent(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"一段分享的文字"));
        waitUI();assertNotNull(find(a.root,"请 GPT 总结"));assertNull(pending());a.back();
        assertFalse(WatchBridge.shareable("private:WanYu_01.png"));
        assertFalse(WatchBridge.shareable("content://other/external/images/media/123"));
        assertFalse(WatchBridge.shareable("content://media/external/images/media/1?file=else"));
        Intent chooser=WatchBridge.sharePng("content://media/external/images/media/123");
        Intent image=chooser.getParcelableExtra(Intent.EXTRA_INTENT,Intent.class);
        assertEquals("image/png",image.getType());assertEquals(Intent.ACTION_SEND,image.getAction());
        assertTrue((image.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);
        assertFalse((image.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=0);
        assertEquals("content://media/external/images/media/123",image.getClipData().getItemAt(0).getUri().toString());
    }
    @Test public void typedHandoffs()throws Exception{
        java.time.ZonedDateTime now=java.time.ZonedDateTime.parse("2026-12-17T21:30:00+08:00[Asia/Shanghai]");
        Intent alarm=WatchBridge.intent(Command.local("明早七点半的闹钟",now).get(0));
        assertEquals(android.provider.AlarmClock.ACTION_SET_ALARM,alarm.getAction());
        assertEquals(7,alarm.getIntExtra(android.provider.AlarmClock.EXTRA_HOUR,-1));
        assertEquals(30,alarm.getIntExtra(android.provider.AlarmClock.EXTRA_MINUTES,-1));
        Intent calendar=WatchBridge.intent(Command.local("新建日程明天上午九点练琴",now).get(0));
        assertEquals(Intent.ACTION_INSERT,calendar.getAction());
        assertEquals(android.provider.CalendarContract.Events.CONTENT_URI,calendar.getData());
        assertEquals("练琴",calendar.getStringExtra(android.provider.CalendarContract.Events.TITLE));
        assertEquals(1800000,calendar.getLongExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME,0)
            -calendar.getLongExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME,0));
        Intent geo=WatchBridge.intent(Command.local("导航到A&B公园",now).get(0));
        assertEquals("geo",geo.getData().getScheme());assertFalse(geo.getDataString().contains("&"));
        assertTrue(WatchBridge.matches("三星健康","Samsung Health"));assertTrue(WatchBridge.matches("闹钟","Alarm"));
        assertFalse(WatchBridge.matches("电话","录音机"));
    }
    @Test public void localSuggestionsFromMockGPT()throws Exception{
        String json="[\"打开勿扰设置\",\"计时25分钟\"]";
        String sse="data: "+new JSONObject().put("type","response.output_text.delta").put("delta",json).toString()
            +"\n\ndata: {\"type\":\"response.completed\"}\n\n";
        Live mock=new Live(){
            @Override java.net.HttpURLConnection open(String url,String body,String token,boolean streaming)throws Exception{
                JSONObject request=new JSONObject(body);
                assertEquals(Command.PROMPT,request.getString("instructions"));
                assertEquals(1,request.getJSONArray("input").length());
                assertEquals("专注学习",request.getJSONArray("input").getJSONObject(0).getString("content"));
                assertFalse(request.getBoolean("store"));assertFalse(body.contains("com.android"));
                return new java.net.HttpURLConnection(new java.net.URL(url)){
                    public void connect(){} public void disconnect(){} public boolean usingProxy(){return false;}
                    public int getResponseCode(){return 200;}
                    public InputStream getInputStream(){return new ByteArrayInputStream(Plan.utf(sse));}
                };
            }
        };
        JSONObject profile=new JSONObject().put("access_token","mock").put("model","test").put("scope",Plan.GRANT)
            .put("expires_at",Plan.now()+3600);
        java.util.List<Command> steps=mock.suggest(profile,"专注学习",p->{});
        assertEquals(2,steps.size());assertEquals(1500,steps.get(1).seconds);
    }
    @Test @Config(qualifiers="zh-rCN-w198dp-h198dp-round-watch-xhdpi",fontScale=1.3f)
    public void smallAssistant()throws Exception{
        start();hit("手表助手");shot("smallassistant");fit("说指令");fit("快捷操作");fit("全部应用");
        hit("快捷操作");shot("smallkeys");fit("计时器");fit("蓝牙");
    }
    @Test public void demo()throws Exception{
        start();shot("start");hit("本地体验");shot("demo");hit("阅读示例");shot("example");
        assertTrue(a.stack.getHeight()>438);
        MotionEvent ev=MotionEvent.obtain(0,0,MotionEvent.ACTION_SCROLL,0,0,0);
        ev.recycle();
        MotionEvent.PointerCoords coords=new MotionEvent.PointerCoords();
        coords.setAxisValue(MotionEvent.AXIS_SCROLL,-1f);
        MotionEvent.PointerProperties pp=new MotionEvent.PointerProperties();pp.id=0;
        ev=MotionEvent.obtain(1,1,MotionEvent.ACTION_SCROLL,1,new MotionEvent.PointerProperties[]{pp},
            new MotionEvent.PointerCoords[]{coords},0,0,1,1,1,0,InputDevice.SOURCE_ROTARY_ENCODER,0);
        a.dispatchGenericMotionEvent(ev);ev.recycle();assertTrue(a.scroller.getScrollY()>0);
        a.scroller.fullScroll(View.FOCUS_DOWN);shot("scroll");
        hit("打字追问");shot("compose");
        Field e=MainActivity.class.getDeclaredField("editor");e.setAccessible(true);
        ((EditText)e.get(a)).setText("测试输入");hit("试试效果");
        assertNotNull(find(a.root,"测试输入"));a.back();hit("更多选项");hit("退出体验");
        hit("连接账号");shot("guide");a.back();
        Intent in=new Intent();in.putExtra("ticket","abcdfaedabcdfaedabcdfaedabcdfaedabcdfaed").putExtra("browserPort",38521).putExtra("watchPort",37412);
        a.onNewIntent(in);shot("login");hit("取消");
        Field ac=MainActivity.class.getDeclaredField("current");ac.setAccessible(true);
        ac.set(a,new JSONObject().put("access_token","dummy").put("scope",Plan.GRANT));
        a.onNewIntent(new Intent());shot("home");
        hit("键盘输入");assertNotNull(find(a.root,"发送"));
        a.back();hit("更多选项");shot("menu");
    }
    void until(String label)throws Exception{
        for(int i=0;i<100&&find(a.root,label)==null;i++){Thread.sleep(25);waitUI();}
        assertNotNull("waiting for "+label,find(a.root,label));
    }
    void saveFile(Bitmap image,String name)throws Exception{
        try(FileOutputStream f=new FileOutputStream(snapshot(name))){Pictures.png(image,f);}
    }
    @Test public void gallery()throws Exception{
        start();hit("本地体验");hit("画图");shot("localstudio");
        hit("海边落日");until("保存 PNG");shot("coastview");
        PictureView p=(PictureView)a.stack.getChildAt(1);
        saveFile(p.bitmap,"sunset");
        assertEquals(1024,p.bitmap.getWidth());
        int pixel=p.bitmap.getPixel(150,145);
        assertEquals(255,Color.alpha(pixel));
        p.performClick();waitUI();shot("coastfull");
        PictureView full=(PictureView)a.root.getChildAt(0);full.turn(3);assertTrue(full.scale>1);
        shot("coastzoom");a.back();
        hit("保存 PNG");until("查看画作");shot("saved");
        hit("查看画作");shot("album");
        assertEquals(1,Pictures.recent(a).length());
        Drawing reloaded=Pictures.load(a,Pictures.recent(a).getJSONObject(0));
        assertEquals(pixel,reloaded.image.getPixel(150,145));
        a.back();hit("小狐狸图标");until("保存 PNG");shot("foxview");
        p=(PictureView)a.stack.getChildAt(1);saveFile(p.bitmap,"fox");
        assertEquals(0,Color.alpha(p.bitmap.getPixel(0,0)));
        assertTrue(Color.alpha(p.bitmap.getPixel(512,512))>200);
        p.performClick();waitUI();shot("foxfull");a.back();
        hit("保存 PNG");until("查看画作");
        assertEquals(2,Pictures.recent(a).length());
    }
    @Test public void noSystemGallery()throws Exception{
        start();
        android.content.ContentProvider media=new android.content.ContentProvider(){
            public boolean onCreate(){return true;}
            public android.net.Uri insert(android.net.Uri u,android.content.ContentValues v){throw new UnsupportedOperationException();}
            public int update(android.net.Uri u,android.content.ContentValues v,String s,String[] p){return 0;}
            public int delete(android.net.Uri u,String s,String[] p){return 0;}
            public android.database.Cursor query(android.net.Uri u,String[] cols,String s,String[] p,String sort){return null;}
            public String getType(android.net.Uri u){return null;}
        };
        android.content.pm.ProviderInfo info=new android.content.pm.ProviderInfo();info.authority="media";
        media.attachInfo(a,info);
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media",media);
        Drawing original=Drawing.render(Live.read(a.getResources().openRawResource(R.raw.coast),18000),new ArtRequest("sea",false));
        assertTrue(Pictures.save(a,original).startsWith("private:"));
        Drawing loaded=Pictures.load(a,Pictures.recent(a).getJSONObject(0));
        assertEquals(1024,loaded.image.getWidth());
        assertEquals(original.image.getPixel(200,340),loaded.image.getPixel(200,340));
    }
    @Test public void publicAlbum()throws Exception{
        start();
        File output=new File(a.getCacheDir(),"mock-gallery.png");
        int[] stages=new int[2];
        android.content.ContentProvider media=new android.content.ContentProvider(){
            public boolean onCreate(){return true;}
            public android.net.Uri insert(android.net.Uri u,android.content.ContentValues v){
                assertEquals("Pictures/WanYu",v.getAsString("relative_path"));
                assertEquals("image/png",v.getAsString("mime_type"));
                assertEquals(1,v.getAsInteger("is_pending").intValue());stages[0]++;
                return android.net.Uri.parse("content://media/external/images/media/77");
            }
            public int update(android.net.Uri u,android.content.ContentValues v,String s,String[] values){
                assertEquals(0,v.getAsInteger("is_pending").intValue());stages[1]++;return 1;
            }
            public int delete(android.net.Uri u,String s,String[] values){return 1;}
            public android.os.ParcelFileDescriptor openFile(android.net.Uri u,String mode)throws FileNotFoundException{
                return android.os.ParcelFileDescriptor.open(output,android.os.ParcelFileDescriptor.parseMode(mode));
            }
            public android.database.Cursor query(android.net.Uri u,String[] cols,String s,String[] p,String sort){return null;}
            public String getType(android.net.Uri u){return "image/png";}
        };
        android.content.pm.ProviderInfo info=new android.content.pm.ProviderInfo();info.authority="media";
        media.attachInfo(a,info);
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media",media);
        Drawing icon=Drawing.render(Live.read(a.getResources().openRawResource(R.raw.fox),18000),new ArtRequest("fox",true));
        assertEquals("content://media/external/images/media/77",Pictures.save(a,icon));
        assertTrue(output.length()>1000);assertEquals(1,stages[0]);assertEquals(1,stages[1]);
        Drawing loaded=Pictures.load(a,Pictures.recent(a).getJSONObject(0));
        assertEquals(1024,loaded.image.getHeight());assertEquals(0,Color.alpha(loaded.image.getPixel(0,0)));
        assertEquals(icon.image.getPixel(512,512),loaded.image.getPixel(512,512));
    }
    @Test public void artEntry()throws Exception{
        start();
        Field ac=MainActivity.class.getDeclaredField("current");ac.setAccessible(true);
        ac.set(a,new JSONObject().put("access_token","dummy").put("scope",Plan.GRANT));
        a.onNewIntent(new Intent());hit("开始画图");shot("studio");
        hit("打字描述");shot("artinput");
        Field e=MainActivity.class.getDeclaredField("editor");e.setAccessible(true);
        ((EditText)e.get(a)).setText("灯塔旁的橘色落日");hit("下一步");shot("draft");
        hit("透明图标");shot("iconchoice");
        a.back();a.back();hit("键盘输入");
        ((EditText)e.get(a)).setText("帮我画一只抱着橘子的小狐狸");hit("发送");
        assertNotNull(find(a.root,"开始画图"));shot("smart");
    }
    @Test public void fromStream()throws Exception{
        String shape="{\"title\":\"星星\",\"background\":\"#003355~#00AAFF\",\"shapes\":[[\"circle\",\"#FA3333\",128,112,88],[\"star\",\"#FFEE00\",128,128,65,30,5,0],[\"stroke\",\"#FFFFFF\",2,\"M 40 40 q 30 15 60 2 t 36 17\"]]}";
        String piece=new JSONObject().put("type","response.output_text.delta").put("delta",shape).toString();
        String data="data: "+piece+"\n\ndata: {\"type\":\"response.completed\"}\n\n";
        Live mock=new Live(){
            @Override java.net.HttpURLConnection open(String url,String body,String token,boolean streaming)throws Exception{
                assertTrue(streaming);assertEquals(Plan.API+"/responses",url);assertEquals("mock",token);
                assertTrue(new JSONObject(body).getString("instructions").contains("vector illustrator"));
                return new java.net.HttpURLConnection(new java.net.URL(url)){
                    public void connect(){} public void disconnect(){} public boolean usingProxy(){return false;}
                    public int getResponseCode(){return 200;}
                    public InputStream getInputStream(){return new ByteArrayInputStream(Plan.utf(data));}
                };
            }
        };
        JSONObject p=new JSONObject().put("access_token","mock").put("model","test").put("scope",Plan.GRANT).put("expires_at",Plan.now()+3600);
        ArtRequest req=new ArtRequest("一颗金色的星星",false);
        String raw=mock.draw(p,req,profile->{},text->{});
        Drawing art=Drawing.render(raw,req);
        assertEquals("星星",art.title);
        assertEquals(Color.rgb(255,238,0),art.image.getPixel(512,512));
        assertEquals(art.image.getPixel(512,512),Drawing.render("~~~json\n"+raw+"\n~~~",req).image.getPixel(512,512));
        for(String bad:new String[]{"ASCII DRAWING","{\"refused\":true}","{\"shapes\":[]}","{\"shapes\":[[\"image\",\"https://example.invalid\"]]}","{\"shapes\":[[\"circle\",\"#ffffff\",4,4,1e60]]}","{\"shapes\":[[\"path\",\"#fff\",\"M 0 0 L 3\"]]}","{\"a\":[[[[[[]]]]]]}"}){
            try{Drawing.render(bad,req);fail("accepted invalid drawing");}catch(Plan.Problem expected){}
        }
    }
    void rotate(int axis,float value){
        MotionEvent.PointerCoords c=new MotionEvent.PointerCoords();c.setAxisValue(axis,value);
        MotionEvent.PointerProperties p=new MotionEvent.PointerProperties();p.id=0;
        MotionEvent event=MotionEvent.obtain(1,1,MotionEvent.ACTION_SCROLL,1,new MotionEvent.PointerProperties[]{p},
            new MotionEvent.PointerCoords[]{c},0,0,1,1,1,0,InputDevice.SOURCE_ROTARY_ENCODER,0);
        try{assertTrue(a.dispatchGenericMotionEvent(event));}finally{event.recycle();}
    }
    @Test public void rotaryAndSettings()throws Exception{
        start();hit("本地体验");hit("更多选项");hit("表圈速度");hit("慢速");assertEquals(0,a.speed);
        assertTrue(find(a.root,"✓  慢速").isSelected());
        a.back();a.back();hit("阅读示例");shot("read");
        rotate(MotionEvent.AXIS_SCROLL,-1);int slow=a.scroller.getScrollY();assertTrue(slow>0);
        a.setSpeed(1);a.scroller.scrollTo(0,0);
        for(int i=0;i<20;i++)rotate(MotionEvent.AXIS_VSCROLL,-.05f);
        int normal=a.scroller.getScrollY();
        assertTrue("slow="+slow+", standard="+normal,normal>slow&&normal<=a.u(33));
        rotate(MotionEvent.AXIS_SCROLL,1);assertTrue(a.scroller.getScrollY()<=1);
        a.setSpeed(2);a.scroller.scrollTo(0,0);rotate(MotionEvent.AXIS_SCROLL,-1);
        assertTrue(a.scroller.getScrollY()>normal);
        assertEquals(2,a.getSharedPreferences("display",0).getInt("speed",-1));
        a.setSpeed(1);
        a.back();hit("更多选项");hit("表圈速度");shot("bezel");
    }
    @Test public void readingPositionAndFontChange()throws Exception{
        start();hit("本地体验");
        String body="在手表上阅读长回答。".repeat(60);
        Method save=MainActivity.class.getDeclaredMethod("put",String.class,String.class,Integer.class);
        save.setAccessible(true);save.invoke(a,"测试问题",body,106);waitUI();
        View text=find(a.root,body);assertNotNull(text);
        assertEquals(106,a.scroller.getScrollY()-text.getTop());
        a.back();hit("键盘输入");
        Field field=MainActivity.class.getDeclaredField("editor");field.setAccessible(true);
        EditText input=(EditText)field.get(a);input.setText("保留草稿");input.setSelection(2);
        android.content.res.Configuration newer=new android.content.res.Configuration(a.getResources().getConfiguration());
        newer.fontScale=1.2f;
        float oldSize=input.getTextSize();
        a.getResources().updateConfiguration(newer,a.getResources().getDisplayMetrics());
        a.onConfigurationChanged(newer);waitUI();
        assertSame(input,field.get(a));assertEquals(2,input.getSelectionStart());
        assertEquals("保留草稿",input.getText().toString());assertTrue(input.getTextSize()>oldSize);
    }
    @Test public void pictureInputs()throws Exception{
        start();hit("本地体验");hit("画图");hit("小狐狸图标");until("保存 PNG");
        a.stack.getChildAt(1).performClick();waitUI();
        PictureView pic=(PictureView)a.root.getChildAt(0);
        rotate(MotionEvent.AXIS_SCROLL,-1f);assertTrue(pic.scale>1);
        rotate(MotionEvent.AXIS_VSCROLL,1f);assertEquals(1,pic.scale,.01);
        pic.magnify(2f,120,120);assertEquals(2,pic.scale,.001);
        assertTrue(pic.dx>0&&pic.dy>0);
        pic.magnify(20f,220,220);assertEquals(3,pic.scale,.001);
        pic.magnify(.01f,150,150);assertEquals(PictureView.FIT,pic.scale,.001);assertEquals(0,pic.dx,.01);
        pic.performClick();assertEquals(1,pic.scale,.01);a.back();waitUI();
        assertNotNull(find(a.root,"保存 PNG"));
    }
    @Test public void statusBarAndKeyboard()throws Exception{
        start();TextClock clock=(TextClock)a.stack.getChildAt(0);
        int status=WindowInsets.Type.statusBars(),ime=WindowInsets.Type.ime();
        WindowInsets bars=new WindowInsets.Builder().setInsetsIgnoringVisibility(status,Insets.of(0,68,0,0))
            .setInsets(status,Insets.of(0,68,0,0)).setVisible(status,true).build();
        a.root.dispatchApplyWindowInsets(bars);
        assertEquals(View.GONE,clock.getVisibility());
        assertTrue(a.stack.getPaddingTop()+a.root.getPaddingTop()>=68);
        int before=a.root.getPaddingTop();
        a.root.dispatchApplyWindowInsets(new WindowInsets.Builder(bars).setVisible(status,false).build());
        assertEquals(before,a.root.getPaddingTop());assertEquals(View.GONE,clock.getVisibility());
        a.immersive(true);assertEquals(0,a.root.getPaddingTop());
        a.immersive(false);assertEquals(before,a.root.getPaddingTop());
        a.root.dispatchApplyWindowInsets(new WindowInsets.Builder().build());
        assertEquals(View.VISIBLE,clock.getVisibility());assertEquals(0,a.root.getPaddingTop());
        hit("本地体验");hit("键盘输入");
        a.root.dispatchApplyWindowInsets(new WindowInsets.Builder().setInsets(ime,Insets.of(0,0,0,164)).setVisible(ime,true).build());
        assertEquals(164,a.root.getPaddingBottom());
        a.root.dispatchApplyWindowInsets(new WindowInsets.Builder().build());assertEquals(0,a.root.getPaddingBottom());
    }
    @Test public void powerState()throws Exception{
        start();hit("本地体验");hit("阅读示例");
        a.quietMode(true);assertEquals(View.INVISIBLE,a.root.getVisibility());
        a.quietMode(false);assertEquals(View.VISIBLE,a.root.getVisibility());
        assertNotNull(find(a.root,"白天也能看见月亮吗？"));
        a.awake(true);int flag=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        assertTrue((a.getWindow().getAttributes().flags&flag)!=0);
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(31,TimeUnit.SECONDS);
        assertEquals(0,a.getWindow().getAttributes().flags&flag);
    }
    void fit(String label){
        View v=find(a.root,label);assertNotNull(label,v);
        int[] xy=new int[2],base=new int[2];v.getLocationInWindow(xy);a.root.getLocationInWindow(base);
        float r=a.root.getWidth()/2f;
        float cx=xy[0]-base[0]+v.getWidth()/2f-r,cy=xy[1]-base[1]+v.getHeight()/2f-r;
        assertTrue(label+" hit area",Math.hypot(cx,cy)+a.u(8)<r);
        if(v instanceof TextView){
            TextView t=(TextView)v;assertNotNull(t.getLayout());
            assertTrue(label+" text cut off",t.getLayout().getHeight()<=t.getHeight()+2);
        }
    }
    void profile(int diameter)throws Exception{
        start();String prefix="watch"+diameter;
        shot(prefix+"entry");assertEquals(diameter,a.root.getWidth());
        fit("连接账号");fit("本地体验");
        hit("本地体验");shot(prefix);
        for(String s:new String[]{"键盘输入","更多选项","语音提问","画图","阅读示例"})fit(s);
        assertTrue(a.stack.getHeight()<=diameter+a.u(3));
        hit("阅读示例");shot(prefix+"read");assertTrue(a.stack.getHeight()>diameter);
        rotate(MotionEvent.AXIS_SCROLL,-.5f);assertTrue(a.scroller.getScrollY()>0);
        a.back();hit("画图");hit("海边落日");until("保存 PNG");shot(prefix+"art");
        fit("保存 PNG");
    }
    @Test @Config(qualifiers="zh-rCN-w198dp-h198dp-round-watch-xhdpi",fontScale=1.3f) public void round396()throws Exception{profile(396);}
    @Test @Config(qualifiers="zh-rCN-w216dp-h216dp-round-watch-xhdpi") public void round432()throws Exception{profile(432);}
    @Test @Config(qualifiers="zh-rCN-w219dp-h219dp-round-watch-xhdpi") public void round438()throws Exception{profile(438);}
    @Test @Config(qualifiers="zh-rCN-w225dp-h225dp-round-watch-xhdpi") public void round450()throws Exception{profile(450);}
    @Test @Config(qualifiers="zh-rCN-w240dp-h240dp-round-watch-xhdpi") public void round480()throws Exception{profile(480);}
    @Test @Config(qualifiers="zh-rCN-w249dp-h249dp-round-watch-xhdpi",fontScale=1.3f) public void round498()throws Exception{profile(498);}
    @Test @Config(fontScale=1.3f) public void largeText()throws Exception{start();shot("large");hit("本地体验");shot("largedemo");hit("画图");shot("largestudio");}
}
