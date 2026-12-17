package cn.wanyu.watch;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.text.format.Formatter;
import android.view.KeyEvent;

import java.text.Collator;
import java.time.ZonedDateTime;
import java.util.*;

/** Public Android entry points only. Nothing here can be invoked by a network response. */
final class WatchBridge {
    static final class Entry {
        final String label;
        final ComponentName component;
        Entry(String name,ComponentName component){this.label=name;this.component=component;}
        String appId(){return component.getPackageName();}
        Intent launcher(){return Intent.makeMainActivity(component).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);}
    }
    static String key(String s){
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\s·_-]+","");
    }
    static boolean matches(String query,String label){
        String q=key(query),name=key(label);
        if(name.equals(q))return true;
        String[][] synonyms={
            {"三星健康","samsunghealth","健康"},{"联系人","通讯录","contacts"},
            {"微信","wechat"},{"高德地图","高德","amap"},{"地图","maps","googlemaps","谷歌地图"},
            {"闹钟","闹铃","alarm","alarms"},{"时钟","clock","三星时钟"},
            {"秒表","stopwatch"},{"计时器","定时器","timer","timers","倒计时"},
            {"手电筒","手电","flashlight","torch"},{"录音","录音机","voicerecorder"},
            {"日历","日程","calendar","三星日历"},{"计算器","calculator"},
            {"相册","图库","gallery"},{"天气","weather"},{"媒体控制器","媒体控制","mediacontrols","mediacontroller"},
            {"找手机","查找手机","查找我的手机","findmyphone"},{"短信","信息","messages"},
            {"音乐","音乐播放器","music","三星音乐","samsungmusic"}
        };
        for(String[] row:synonyms){
            List<String> group=Arrays.asList(row);
            if(group.contains(q)&&group.contains(name))return true;
        }
        return false;
    }
    // Called on a worker thread. Never share the launcher inventory with a model or a server.
    static List<Entry> apps(Context c,String query){
        PackageManager pm=c.getPackageManager();
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<Entry> result=new ArrayList<>();
        Set<ComponentName> seen=new HashSet<>();
        for(ResolveInfo ri:pm.queryIntentActivities(launcher,0)){
            ActivityInfo info=ri.activityInfo;
            if(info==null||!info.enabled||!info.exported||info.packageName.equals(c.getPackageName()))continue;
            if(info.permission!=null&&c.checkSelfPermission(info.permission)!=PackageManager.PERMISSION_GRANTED)continue;
            ComponentName component=new ComponentName(info.packageName,info.name);
            if(!seen.add(component))continue;
            String name=ri.loadLabel(pm).toString().replaceAll("[\\p{Cf}\\p{Cc}]","").trim();
            if(name.length()>60||name.isEmpty())continue;
            if(query.isEmpty()||matches(query,name)||key(name).contains(key(query)))result.add(new Entry(name,component));
        }
        Collator order=Collator.getInstance(Locale.SIMPLIFIED_CHINESE);
        result.sort((a,b)->{
            int priority=Boolean.compare(matches(query,b.label),matches(query,a.label));
            return priority==0?order.compare(a.label,b.label):priority;
        });
        return result;
    }
    static String battery(Context c){
        BatteryManager bm=c.getSystemService(BatteryManager.class);
        if(bm==null)return "电量未知";
        int pct=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return pct<0||pct>100?"电量未知":(bm.isCharging()?"充电中 ":"电量 ")+pct+"%";
    }
    static String storage(Context c){
        StatFs stats=new StatFs(c.getFilesDir().getPath());
        return "可用空间 "+Formatter.formatShortFileSize(c,stats.getAvailableBytes());
    }
    private static String setting(String topic){
        switch(topic){
            case "Wi-Fi":return Settings.ACTION_WIFI_SETTINGS;
            case "蓝牙":return Settings.ACTION_BLUETOOTH_SETTINGS;
            case "声音":return Settings.ACTION_SOUND_SETTINGS;
            case "显示":return Settings.ACTION_DISPLAY_SETTINGS;
            case "通知":return Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS;
            case "位置":return Settings.ACTION_LOCATION_SOURCE_SETTINGS;
            case "电池":return Settings.ACTION_BATTERY_SAVER_SETTINGS;
            case "飞行":return Settings.ACTION_AIRPLANE_MODE_SETTINGS;
            case "日期和时间":return Settings.ACTION_DATE_SETTINGS;
            case "勿扰":return "android.settings.ZEN_MODE_SETTINGS";
            default:return Settings.ACTION_SETTINGS;
        }
    }
    static Intent intent(Command c){
        switch(c.kind){
            case SETTING:return new Intent(setting(c.target));
            case ALARMS:return new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            case TIMERS:return new Intent(AlarmClock.ACTION_SHOW_TIMERS);
            case TIMER:return new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH,c.seconds)
                .putExtra(AlarmClock.EXTRA_MESSAGE,c.target.isEmpty()?"腕语":c.target)
                .putExtra(AlarmClock.EXTRA_SKIP_UI,false);
            case ALARM:return new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR,c.time.getHour()).putExtra(AlarmClock.EXTRA_MINUTES,c.time.getMinute())
                .putExtra(AlarmClock.EXTRA_MESSAGE,c.target).putExtra(AlarmClock.EXTRA_SKIP_UI,false);
            case EVENT:return new Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE,c.target)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,c.time.toInstant().toEpochMilli())
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,c.time.plusMinutes(30).toInstant().toEpochMilli());
            case DIAL:return new Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+Uri.encode(c.target,"+")));
            case SMS:return new Intent(Intent.ACTION_SENDTO,Uri.parse("smsto:"+Uri.encode(c.target,"+")))
                .putExtra("sms_body",c.note).putExtra(Intent.EXTRA_TEXT,c.note);
            case MAP:return new Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q="+Uri.encode(c.target)));
            default:throw new IllegalArgumentException("No external intent for this command");
        }
    }
    static boolean open(Activity a,Intent i){
        try{a.startActivity(i);return true;}
        catch(ActivityNotFoundException|SecurityException|IllegalArgumentException e){return false;}
    }
    static String fallback(Command c){
        switch(c.kind){
            case ALARM:case ALARMS:return "闹钟";
            case TIMER:case TIMERS:return "计时器";
            case EVENT:return "日历";
            case MAP:return "地图";
            case SMS:return "短信";
            case DIAL:return "电话";
            case MEDIA:return "媒体控制器";
            default:return "";
        }
    }
    static String request(Activity a,Command c)throws Plan.Problem{
        c.validateTime(ZonedDateTime.now());
        if(c.kind==Command.Kind.MEDIA)return media(a,c.target);
        if(open(a,intent(c))){
            switch(c.kind){
                case TIMER:case ALARM:return "已提交给时钟，请在系统中核对。";
                case EVENT:return "已打开日历，请检查内容并保存。";
                case DIAL:return "已打开拨号盘，请在电话应用确认。";
                case SMS:return "已打开短信应用，请核对收件人和正文后再发送。";
                case MAP:return "已向地图应用提交搜索，请选择目的地。";
                case SETTING:return "已打开设置，具体选项由系统提供。";
                default:return "已打开系统应用。";
            }
        }
        if(c.kind==Command.Kind.SETTING&&!c.target.equals("系统")&&open(a,new Intent(Settings.ACTION_SETTINGS)))
            return "没有专用入口，已打开系统设置。请手动查找「"+c.target+"」。";
        throw new Plan.Problem("手表没有可接收此请求的入口。可以选择应用后手动操作。");
    }
    private static String media(Context c,String action)throws Plan.Problem{
        AudioManager audio=c.getSystemService(AudioManager.class);
        if(audio==null)throw new Plan.Problem("系统媒体控制不可用。");
        try{
            int key;
            switch(action){
                case "播放音乐":key=KeyEvent.KEYCODE_MEDIA_PLAY;break;
                case "暂停播放":key=KeyEvent.KEYCODE_MEDIA_PAUSE;break;
                case "上一首":key=KeyEvent.KEYCODE_MEDIA_PREVIOUS;break;
                case "下一首":key=KeyEvent.KEYCODE_MEDIA_NEXT;break;
                case "媒体音量加一格":case "媒体音量减一格":
                    if(audio.isVolumeFixed())throw new Plan.Problem("当前设备不支持调节音量。");
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        action.contains("加")?AudioManager.ADJUST_RAISE:AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI);
                    return "已请求调节媒体音量。";
                default:throw new Plan.Problem("不支持这项媒体操作。");
            }
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,key));
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,key));
            return "已发送媒体按键。若无响应，请先打开音乐应用。";
        }catch(SecurityException|IllegalStateException e){
            throw new Plan.Problem("系统限制了媒体操作，请在媒体控制器中调整。");
        }
    }
    static boolean shareable(String saved){
        if(saved==null)return false;
        Uri u=Uri.parse(saved);
        return "content".equals(u.getScheme())&&"media".equals(u.getAuthority())&&
            u.getPath()!=null&&u.getPath().matches("/[^/]+/images/media/[0-9]+")&&
            u.getQuery()==null&&u.getFragment()==null;
    }
    static Intent sharePng(String saved){
        if(!shareable(saved))throw new IllegalArgumentException("Expected an image in MediaStore");
        Uri uri=Uri.parse(saved);
        Intent send=new Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("PNG",uri));
        return Intent.createChooser(send,"分享 PNG");
    }
    static Intent share(Activity a,String text){
        Intent out=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text);
        return Intent.createChooser(out,"分享回答").putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,new ComponentName[]{a.getComponentName()});
    }
}
