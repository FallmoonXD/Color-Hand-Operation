package dev.edgeflow.lsp;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.*;
import android.view.KeyEvent;
import dev.edgeflow.ToolHostContract;

/** Only the app hosting this lease may request the listed navigation actions. */
final class ToolControls extends Binder {
    private final Context context;
    private final int hostUid;
    private final java.util.function.BooleanSupplier active;
    private final SystemScene scene;
    private final NativeInputApi input;
    private final ToolWindowLease lease;
    private final java.util.concurrent.atomic.AtomicLong sequence=new java.util.concurrent.atomic.AtomicLong();
    private volatile long touching;
    private volatile boolean disposed;
    private final Runnable physical=this::cancelTouch;
    ToolControls(Context context,int hostUid,java.util.function.BooleanSupplier active,ToolWindowLease lease)throws ReflectiveOperationException{
        this.context=context;this.hostUid=hostUid;this.active=active;this.lease=lease;scene=new SystemScene(context);input=new NativeInputApi(context);TouchObservation.listen(physical);
    }
    @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
        if(code!=ToolHostContract.GLOBAL_ACTION&&code!=ToolHostContract.FOREGROUND&&code!=ToolHostContract.TOUCH&&code!=ToolHostContract.CANCEL_TOUCH&&code!=ToolHostContract.VOLUME_OBSERVE&&code!=ToolHostContract.SCROLL&&code!=ToolHostContract.SHOW_IME_PICKER&&code!=ToolHostContract.ENTER_ONE_HANDED&&code!=ToolHostContract.RUN_SYSTEM_CONTROL&&code!=ToolHostContract.SCREENSHOT_FOR_TASK)return super.onTransact(code,data,reply,flags);
        if(Binder.getCallingUid()!=hostUid)throw new SecurityException("Tool lease owner only");
        data.enforceInterface(ToolHostContract.CONTROL_DESCRIPTOR);
        if(code==ToolHostContract.VOLUME_OBSERVE){ResultReceiver callback=data.readTypedObject(ResultReceiver.CREATOR);data.enforceNoDataAvail();NativeVolumeState.watch(this,callback,()->!disposed);if(reply!=null)reply.writeNoException();return true;}
        if(code==ToolHostContract.CANCEL_TOUCH){data.enforceNoDataAvail();cancelTouch();if(reply!=null)reply.writeNoException();return true;}
        if(code==ToolHostContract.TOUCH){
            float[] points=data.createFloatArray();long duration=data.readLong();int count=data.readInt();ResultReceiver callback=data.readTypedObject(ResultReceiver.CREATOR);data.enforceNoDataAvail();
            if(callback==null)throw new IllegalArgumentException("Missing touch completion");
            long caller=Binder.clearCallingIdentity();
            try{
                if(points==null||points.length!=4||duration<1||duration>1000||count<1||count>2||!usable()||TouchObservation.touching())throw new IllegalStateException("Touch input is busy or stopped");
                long id=sequence.incrementAndGet(),base=SystemClock.uptimeMillis();touching=id;TouchObservation.remember(base,duration,count);
                ResultReceiver relay=new ResultReceiver(new Handler(Looper.getMainLooper())){protected void onReceiveResult(int code,Bundle state){if(touching==id)touching=0;callback.send(code,state);}};
                Parcel flatten=Parcel.obtain();try{relay.writeToParcel(flatten,0);flatten.setDataPosition(0);relay=ResultReceiver.CREATOR.createFromParcel(flatten);}finally{flatten.recycle();}
                int rotation=context.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(0).getRotation();
                lease.touch(id,points,duration,count,base,scene.focus().key(),rotation,relay);
            }
            catch(RemoteException|RuntimeException failure){cancelTouch();Bundle result=new Bundle();result.putBoolean("completed",false);callback.send(0,result);}
            finally{Binder.restoreCallingIdentity(caller);}return true;
        }
        if(reply==null)return false;
        int action=code==ToolHostContract.GLOBAL_ACTION?data.readInt():0;
        boolean down=code==ToolHostContract.SCROLL&&data.readBoolean();
        String expected=(code==ToolHostContract.SCROLL||code==ToolHostContract.SCREENSHOT_FOR_TASK)?data.readString():null;
        String controlId=code==ToolHostContract.RUN_SYSTEM_CONTROL?data.readString():null;
        String controlFocus=code==ToolHostContract.RUN_SYSTEM_CONTROL?data.readString():null;
        data.enforceNoDataAvail();
        long identity=Binder.clearCallingIdentity();
        try {
            boolean usable=usable();
            if(code==ToolHostContract.FOREGROUND){
                SystemScene.Focus focus=usable?scene.focus():null;
                reply.writeNoException();reply.writeString(focus==null?"":focus.pkg());reply.writeString(focus==null?"":focus.key());
                return true;
            }
            if(code==ToolHostContract.SCREENSHOT_FOR_TASK){
                boolean sent=usable&&expected!=null&&!expected.isEmpty()&&expected.equals(scene.focus().key())
                        &&syncInputWindows()&&usable()&&expected.equals(scene.focus().key())
                        &&input.trySystemKey(KeyEvent.KEYCODE_SYSRQ);
                reply.writeNoException();reply.writeInt(sent?1:0);return true;
            }
            if(code==ToolHostContract.RUN_SYSTEM_CONTROL){
                if(!dev.edgeflow.BackendActions.isSystemControl(controlId))throw new IllegalArgumentException("Unknown system control");
                if(usable&&!input.systemActions.supports(controlId))return false;
                String origin=controlFocus==null||controlFocus.isEmpty()?scene.focus().key():controlFocus;
                if(usable)new Handler(Looper.getMainLooper()).post(()->{
                    if(!usable()||origin.isEmpty())return;
                    if(!origin.equals(scene.focus().key())){
                        android.widget.Toast.makeText(context,"前台窗口已变化，操作已取消",android.widget.Toast.LENGTH_SHORT).show();return;
                    }
                    input.systemActions.run(controlId,controlFocus,()->usable()&&origin.equals(scene.focus().key()),refusal->{
                        if(refusal!=null&&usable())android.widget.Toast.makeText(context,refusal,android.widget.Toast.LENGTH_SHORT).show();
                    });
                });
                reply.writeNoException();return true;
            }
            if(code==ToolHostContract.ENTER_ONE_HANDED){
                if(usable&&input.oneHanded==null)return false;
                boolean sent=usable&&input.oneHanded!=null&&input.oneHanded.enter(context)==null;
                reply.writeNoException();reply.writeInt(sent?1:0);return true;
            }
            if(code==ToolHostContract.SHOW_IME_PICKER){
                if(usable&&input.imePicker==null)return false; // Let the host use its existing public picker API.
                boolean sent=usable&&input.imePicker!=null&&input.imePicker.show(context);
                reply.writeNoException();reply.writeInt(sent?1:0);return true;
            }
            if(code==ToolHostContract.SCROLL){
                boolean sent=usable&&input.scroll!=null&&syncInputWindows()&&usable()&&input.scroll.send(context,expected,down,null);
                reply.writeNoException();reply.writeInt(sent?1:0);return true;
            }
            boolean accepted=false;
            if(usable)accepted=switch(action){
                case 1->input.key(4);case 2->input.key(3);case 3->input.key(187);
                case 4->MappedActions.execute(context,input,"notifications");case 5->MappedActions.execute(context,input,"quick_settings");
                case android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_POWER_DIALOG->MappedActions.execute(context,input,dev.edgeflow.BackendActions.POWER_MENU);
                case android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN->input.splitScreen!=null&&input.splitScreen.enter(context,scene.focus().key())==null;
                case ToolHostContract.ENTER_FULLSCREEN_MAGNIFICATION->input.magnification!=null&&input.magnification.enter(context)==null;
                case android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN->input.trySystemKey(KeyEvent.KEYCODE_SLEEP);
                case android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT->input.trySystemKey(KeyEvent.KEYCODE_SYSRQ);
                default->false;
            };
            reply.writeNoException();reply.writeInt(accepted?1:0);return true;
        }catch(ReflectiveOperationException|RuntimeException failure){reply.writeException(new IllegalStateException("Tool control unavailable",failure));return true;}
        finally{Binder.restoreCallingIdentity(identity);}
    }
    /** Called on a Binder worker, after the app has dismissed its window. */
    private boolean syncInputWindows(){
        try{
            Object wm=Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null);
            Class.forName("android.view.IWindowManager").getMethod("syncInputTransactions",boolean.class).invoke(wm,false);
            return true;
        }catch(ClassNotFoundException|NoSuchMethodException unsupported){
            return true; // Older firmware retains the app-side exit delay and foreground checks.
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            android.util.Log.w("CHOTools","Input window synchronization unavailable",failure);return false;
        }
    }
    private boolean usable(){return !disposed&&active.getAsBoolean()&&context.getSystemService(PowerManager.class).isInteractive()&&!context.getSystemService(KeyguardManager.class).isKeyguardLocked();}
    void cancelTouch(){long id=touching;if(id==0)return;touching=0;try{lease.cancelTouch(id);}catch(RemoteException|RuntimeException failure){android.util.Log.w("CHOTouch","Touch cancellation unavailable",failure);}}
    void dispose(){disposed=true;NativeVolumeState.remove(this);TouchObservation.unlisten(physical);cancelTouch();}
}
