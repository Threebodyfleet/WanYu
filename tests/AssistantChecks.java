package cn.wanyu.watch;

import java.time.*;
import java.util.*;
import static cn.wanyu.watch.Command.Kind.*;

/** Local command recognition and untrusted suggestion boundaries. No Android dependency. */
public final class AssistantChecks {
    static final ZonedDateTime now=ZonedDateTime.parse("2026-12-17T21:30:00+08:00[Asia/Shanghai]");
    static int count;
    static void check(boolean ok,String text){
        if(!ok)throw new AssertionError(text);
        count++;
    }
    static Command expect(String text,Command.Kind kind)throws Exception{
        List<Command> items=Command.local(text,now);
        check(items.size()==1&&items.get(0).kind==kind,text);return items.get(0);
    }
    static void reject(String text,boolean model)throws Exception{
        try{
            List<Command> steps=model?Command.suggestions(text,now):Command.local(text,now);
            check(steps.isEmpty(),text);
        }catch(Plan.Problem rejected){count++;}
    }
    public static void main(String[] args)throws Exception{
        for(String text:new String[]{"倒计时3分30秒","帮我计时三分半","三分半倒计时","倒计时一个三分半","三分半以后提醒我喝水","三分三十秒后提醒我喝水"})
            check(expect(text,TIMER).seconds==210,text);
        check(expect("一个半小时后提醒我休息",TIMER).seconds==5400,"1.5h");
        check(expect("请给我设一个半小时的计时器",TIMER).seconds==5400,"1.5 hours");
        check(expect("设置一个25分钟的计时器",TIMER).seconds==1500,"25 minutes");
        check(expect("定时10秒",TIMER).seconds==10,"10s");
        check(expect("半小时后提醒我喝水",TIMER).target.equals("喝水"),"timer label");
        for(String text:new String[]{"明早七点半的闹钟","设一个明天早上7:30的闹钟","七点半叫我起床","闹钟07：30","设置闹钟：07:30","明天上午七点三十分提醒我上学"}){
            Command c=expect(text,ALARM);
            check(c.time.getDayOfMonth()==18&&c.time.getHour()==7&&c.time.getMinute()==30,text);
        }
        check(expect("晚上十点一刻的闹钟",ALARM).time.getHour()==22,"pm");
        check(expect("添加日程明天下午三点读书",EVENT).target.equals("读书"),"calendar title");
        check(expect("创建日程后天中午十二点吃饭",EVENT).time.getDayOfMonth()==19,"date");
        for(String text:new String[]{"明晚十点的闹钟","今天上午七点的闹钟","每天七点的闹钟","六点六十分叫我","25:10的闹钟","倒计时0秒","倒计时-10分钟","倒计时100小时","倒计时两天","打开蓝牙有什么用","打开蓝牙然后帮我想想","不要打开音乐","怎样设置闹钟","为什么白天能看见月亮","帮我画一幅画","发消息给朋友","拨打*123#","打开https://example.invalid"})reject(text,false);
        check(expect("打开蓝牙设置",SETTING).target.equals("蓝牙"),"bt");
        check(expect("关闭 Wi-Fi",SETTING).target.equals("Wi-Fi"),"wifi");
        expect("打开勿扰模式",SETTING);expect("打开应用列表",APPS);
        expect("手表还有多少电",STATUS);expect("现在几点了",STATUS);expect("今天星期几",STATUS);
        expect("暂停音乐",MEDIA);expect("继续播放",MEDIA);expect("上一首",MEDIA);expect("调小音量",MEDIA);
        check(expect("启动三星健康",APP).target.equals("三星健康"),"app");
        check(expect("导航到人民公园",MAP).target.equals("人民公园"),"map");
        check(expect("拨打12345",DIAL).target.equals("12345"),"dial only");
        check(expect("给12345发短信：快到了，然后见",SMS).note.equals("快到了，然后见"),"sms body");
        Command sms=expect("请给１２３４５发短信：今晚 7:30 见！",SMS);
        check(sms.target.equals("12345")&&sms.note.equals("今晚 7:30 见！"),"preserve punctuation");
        check(Command.appShortcut("三星健康").equals("打开三星健康"),"remember app label");
        check(Command.appShortcut("电话").isEmpty()&&Command.appShortcut("天气然后计时一分钟").isEmpty(),"ambiguous app label");
        List<Command> local=Command.local("打开蓝牙设置，然后计时五分钟，再打开天气",now);
        check(local.size()==3&&local.get(1).seconds==300,"local multi step");
        for(String raw:new String[]{"[]","{}","[true]","[\"打开微信\",\"执行代码\"]","[\"拨打12345\"]","[\"发短信给12345 好\"]",
            "[\"打开设置然后打开电话\"]","[\"打开任意://应用\"]","[\"媒体音量调大\"]","[\"打开天气\",\"上一首\",\"下一首\",\"打开天气\",\"打开音乐\"]",
            "json\n[\"查看电量\"]","[[]]","[\"打开设置\",{}]","[\"查看电量\"] garbage"})reject(raw,true);
        check(Command.suggestions("[\"打开勿扰设置\",\"计时25分钟\"]",now).size()==2,"cloud plan");
        for(String text:new String[]{"明早七点半叫我","地图搜索人民公园","给12345发短信到家了","五分钟后提醒我拿书","拨打12345","调高音量"}){
            check(Command.shortcut(Command.local(text,now)).isEmpty(),"sensitive shortcut");
        }
        String saved=Command.shortcut(local);
        check(Command.local(saved,now).size()==3,"replay");
        System.out.println("PASS "+count+" assistant checks");
    }
}
