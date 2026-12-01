package dev.edgeflow.lsp;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.os.UserManager;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import dev.edgeflow.BackendActions;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Fixed owner-user actions; all decisions and arguments are resolved inside SystemUI. */
final class NativeSystemActions {
    private final Context context;
    private final Set<String> services=new HashSet<>();
    private Method rotate, ringer, locate, saver, activityType;
    private Field taskDisplay, taskUser;

    NativeSystemActions(Context context) {
        this.context=context;
        if(!BackendIdentity.PKR110_BUILD.equals(Build.FINGERPRINT))return;
        services.add("assistant");
        if(permission("android.permission.WRITE_SECURE_SETTINGS")){
            services.add("auto_brightness");
            services.add("color_inversion");
            rotate=method("com.android.internal.view.RotationPolicy","setRotationLockAtAngle",Context.class,boolean.class,int.class,String.class);
            if(rotate!=null){services.add("rotate_left");services.add("rotate_right");}
            locate=method("android.location.LocationManager","setLocationEnabledForUser",boolean.class,android.os.UserHandle.class);
            if(locate!=null)services.add("location");
        }
        if(permission("android.permission.MODIFY_AUDIO_SETTINGS")){
            ringer=method("android.media.AudioManager","setRingerModeInternal",int.class);
            if(ringer!=null)services.add("sound_mode");
        }
        if(permission("android.permission.DEVICE_POWER")){
            saver=method("android.os.PowerManager","setPowerSaveModeEnabled",boolean.class);
            if(saver!=null)services.add("battery_saver");
        }
        if(permission("android.permission.REAL_GET_TASKS")&&permission("android.permission.REORDER_TASKS")){
            try{
                Class<?> task=ActivityManager.RunningTaskInfo.class;
                activityType=task.getMethod("getActivityType");
                taskDisplay=task.getField("displayId");taskUser=task.getField("userId");
                services.add("previous_app");
            }catch(ReflectiveOperationException ignored){}
        }
    }

    private Method method(String type,String name,Class<?>... args){
        try{return Class.forName(type,false,context.getClassLoader()).getMethod(name,args);}
        catch(ReflectiveOperationException|LinkageError unavailable){return null;}
    }

    private boolean permission(String p){return context.checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}

    Set<String> available(){
        Set<String> result=new HashSet<>(services);result.addAll(StockTiles.actions());return Set.copyOf(result);
    }

    boolean supports(String id){
        return services.contains(id)||(StockTiles.handles(id)&&StockTiles.actions().contains(id));
    }

    /** Null means the request reached its system entry. The system can display a confirmation. */
    void run(String id,String expectedTask,java.util.function.BooleanSupplier allowed,java.util.function.Consumer<String> done){
        if(!allowed.getAsBoolean()||!NativeInputApi.isInteractiveOwner(context)){done.accept("请在主用户解锁后使用");return;}
        if(StockTiles.handles(id)){StockTiles.request(context,id,allowed,done);return;}
        done.accept(runService(id,expectedTask));
    }

    private String runService(String id,String expectedTask){
        try{
            if(!BackendActions.isSystemControl(id)||!NativeInputApi.isInteractiveOwner(context))return "请在主用户解锁后使用";
            if(!services.contains(id))return "系统入口不可用";
            var resolver=context.getContentResolver();
            UserManager users=context.getSystemService(UserManager.class);
            switch(id){
                case "auto_brightness" -> {
                    if(users.hasUserRestriction(UserManager.DISALLOW_CONFIG_BRIGHTNESS))return "系统限制了亮度设置";
                    int mode=Settings.System.getInt(resolver,Settings.System.SCREEN_BRIGHTNESS_MODE,0);
                    if(!Settings.System.putInt(resolver,Settings.System.SCREEN_BRIGHTNESS_MODE,mode==0?1:0))return "系统未接受亮度设置";
                }
                case "color_inversion" -> {
                    String key=Settings.Secure.ACCESSIBILITY_DISPLAY_INVERSION_ENABLED;
                    int current=Settings.Secure.getInt(resolver,key,0);
                    if(!Settings.Secure.putInt(resolver,key,current==0?1:0))return "系统未接受颜色反转设置";
                }
                case "rotate_right","rotate_left" -> {
                    Display display=context.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
                    if(display==null)return "主显示屏不可用";
                    int angle=(display.getRotation()+("rotate_right".equals(id)?1:3))%4;
                    rotate.invoke(null,context,true,angle,context.getPackageName());
                }
                case "sound_mode" -> {
                    if(users.hasUserRestriction(UserManager.DISALLOW_ADJUST_VOLUME))return "系统限制了声音模式";
                    AudioManager audio=context.getSystemService(AudioManager.class);
                    ringer.invoke(audio,(audio.getRingerMode()+1)%3);
                }
                case "location" -> {
                    if(users.hasUserRestriction(UserManager.DISALLOW_SHARE_LOCATION)||users.hasUserRestriction(UserManager.DISALLOW_CONFIG_LOCATION))return "系统限制了定位设置";
                    LocationManager location=context.getSystemService(LocationManager.class);
                    locate.invoke(location,!location.isLocationEnabled(),Process.myUserHandle());
                }
                case "battery_saver" -> {
                    PowerManager power=context.getSystemService(PowerManager.class);
                    if(!Boolean.TRUE.equals(saver.invoke(power,!power.isPowerSaveMode())))return "当前供电状态下系统未接受省电模式请求";
                }
                case "assistant" -> context.startActivity(new Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                case "previous_app" -> {return previous(expectedTask);}
                default -> {return "系统入口不可用";}
            }
            return null;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            Log.w("CHOSystemActions","System action unavailable: "+id,failure);return "当前系统状态无法执行此动作";
        }
    }

    // This code runs in SystemUI; its permission is checked again immediately before moving the task.
    @android.annotation.SuppressLint("MissingPermission")
    private String previous(String expected) throws ReflectiveOperationException{
        ActivityManager am=context.getSystemService(ActivityManager.class);
        List<ActivityManager.RunningTaskInfo> tasks=am.getRunningTasks(32);
        if(tasks.isEmpty()||!matches(tasks.get(0),expected))return "前台任务已变化";
        var current=tasks.get(0);
        for(var task:tasks){
            if(task.taskId==current.taskId||task.topActivity==null||task.taskId<=0
                    ||taskDisplay.getInt(task)!=Display.DEFAULT_DISPLAY||taskUser.getInt(task)!=0
                    ||!Integer.valueOf(1).equals(activityType.invoke(task))
                    ||task.topActivity.getPackageName().equals(current.topActivity.getPackageName()))continue;
            List<ActivityManager.RunningTaskInfo> latest=am.getRunningTasks(1);
            if(latest.isEmpty()||!matches(latest.get(0),expected)||!NativeInputApi.isInteractiveOwner(context))return "前台任务已变化";
            if(context.checkSelfPermission(android.Manifest.permission.REORDER_TASKS)!=PackageManager.PERMISSION_GRANTED)return "系统未授予任务切换权限";
            am.moveTaskToFront(task.taskId,0);
            return null;
        }
        return "没有可返回的上一个应用";
    }

    private boolean matches(ActivityManager.RunningTaskInfo task,String expected) throws IllegalAccessException{
        return task.topActivity!=null&&taskDisplay.getInt(task)==Display.DEFAULT_DISPLAY&&taskUser.getInt(task)==0
                &&(task.taskId+":"+task.topActivity.flattenToString()).equals(expected);
    }
}
