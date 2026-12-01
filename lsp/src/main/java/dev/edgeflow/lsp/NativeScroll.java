package dev.edgeflow.lsp;

import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.UserHandle;
import android.os.UserManager;
import android.view.Display;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** One vertical wheel event, restricted by the dispatcher to the foreground application's UID. */
final class NativeScroll {
    private static final float WHEEL_UNITS=3f;
    private final Object manager;
    private final Method inject, setDisplay, bounds;
    private final Field display, user, topInfo, configuration, windowConfiguration;

    private NativeScroll(Object manager)throws ReflectiveOperationException{
        this.manager=manager;
        inject=manager.getClass().getMethod("injectInputEvent",InputEvent.class,int.class,int.class);
        if(inject.getReturnType()!=boolean.class)throw new NoSuchMethodException("Targeted input API unavailable");
        setDisplay=InputEvent.class.getMethod("setDisplayId",int.class);
        Class<?> task=ActivityManager.RunningTaskInfo.class;
        display=task.getField("displayId");user=task.getField("userId");
        topInfo=task.getField("topActivityInfo");configuration=task.getField("configuration");
        windowConfiguration=Configuration.class.getField("windowConfiguration");
        bounds=windowConfiguration.getType().getMethod("getBounds");
    }

    static NativeScroll resolve(Context context,Object manager){
        if(context.checkSelfPermission("android.permission.INJECT_EVENTS")!=PackageManager.PERMISSION_GRANTED)return null;
        try{return new NativeScroll(manager);}
        catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){return null;}
    }

    private static ActivityManager.RunningTaskInfo foreground(Context context,String expected){
        List<ActivityManager.RunningTaskInfo> tasks=context.getSystemService(ActivityManager.class).getRunningTasks(1);
        if(tasks.isEmpty())return null;
        ActivityManager.RunningTaskInfo task=tasks.get(0);
        if(task.taskId<=0||task.topActivity==null)return null;
        String key=task.taskId+":"+task.topActivity.flattenToString();
        return key.equals(expected)?task:null;
    }

    boolean send(Context context,String expected,boolean down,float[] anchor){
        MotionEvent event=null;
        try{
            ActivityManager.RunningTaskInfo task=foreground(context,expected);
            if(task==null||user.getInt(task)!=0||display.getInt(task)!=Display.DEFAULT_DISPLAY)return false;
            ActivityInfo info=(ActivityInfo)topInfo.get(task);
            if(info==null||info.applicationInfo==null||!task.topActivity.getPackageName().equals(info.packageName))return false;
            int uid=info.applicationInfo.uid;
            if(uid<=0||!UserHandle.getUserHandleForUid(uid).equals(android.os.Process.myUserHandle()))return false;

            WindowMetrics metrics=context.getSystemService(WindowManager.class).getMaximumWindowMetrics();
            Rect area=new Rect(metrics.getBounds());
            area.inset(metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()));
            Rect taskBounds=(Rect)bounds.invoke(windowConfiguration.get(configuration.get(task)));
            if(taskBounds==null||!area.intersect(taskBounds))return false;
            float x=anchor==null?area.exactCenterX():anchor[2];
            float y=anchor==null?area.exactCenterY():anchor[3];
            if(!Float.isFinite(x)||!Float.isFinite(y)||x<area.left||x>=area.right||y<area.top||y>=area.bottom)return false;
            if(!context.getSystemService(PowerManager.class).isInteractive()||context.getSystemService(KeyguardManager.class).isKeyguardLocked()
                    ||!context.getSystemService(UserManager.class).isUserUnlocked()||foreground(context,expected)==null)return false;

            MotionEvent.PointerProperties pointer=new MotionEvent.PointerProperties();
            pointer.id=0;pointer.toolType=MotionEvent.TOOL_TYPE_MOUSE;
            MotionEvent.PointerCoords coords=new MotionEvent.PointerCoords();
            coords.x=x;coords.y=y;coords.size=1;
            coords.setAxisValue(MotionEvent.AXIS_VSCROLL,down?-WHEEL_UNITS:WHEEL_UNITS);
            long now=SystemClock.uptimeMillis();
            event=MotionEvent.obtain(now,now,MotionEvent.ACTION_SCROLL,1,new MotionEvent.PointerProperties[]{pointer},
                    new MotionEvent.PointerCoords[]{coords},0,0,1f,1f,0,0,InputDevice.SOURCE_MOUSE,0);
            setDisplay.invoke(event,Display.DEFAULT_DISPLAY);
            // ASYNC keeps SystemUI's input looper free. The target UID is enforced during routing.
            return Boolean.TRUE.equals(inject.invoke(manager,event,0,uid));
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            android.util.Log.w("CHOScroll","Foreground scroll unavailable",failure);
            return false;
        }finally{if(event!=null)event.recycle();}
    }
}
