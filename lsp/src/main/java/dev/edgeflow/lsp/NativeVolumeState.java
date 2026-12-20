package dev.edgeflow.lsp;

import android.os.*;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;

/** Observe the compact volume panel and correlate its outside notifications with the active CHO handle. */
final class NativeVolumeState {
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static final IdentityHashMap<Object,ResultReceiver> listeners=new IdentityHashMap<>();
    private static Method showing,dismissing,interactor;
    private static java.lang.reflect.Field expanded;
    private static Object view;
    private static boolean available;
    private static long serial,contactTime=-1;
    private static boolean pending,keep,coordinated;
    private static Runnable deferredNative;
    private static final Runnable expire=()->finishContact(false);
    static void install(ModuleEntry module,ClassLoader loader)throws ReflectiveOperationException{
        Class<?> type=Class.forName("com.oplus.systemui.volume.view.OplusVolumeDialogView",false,loader);
        Class<?> impl=Class.forName("com.oplus.systemui.volume.OplusVolumeDialogImpl",false,loader);
        showing=type.getMethod("isSliderShowing");dismissing=type.getMethod("isDismissing");interactor=type.getMethod("getVolumeInteractor");expanded=impl.getField("mExpanded");
        Method setter=null;for(Method method:type.getDeclaredMethods())if(method.getName().equals("setSliderState")&&method.getParameterCount()==1){setter=method;break;}
        if(setter==null)throw new NoSuchMethodException("ColorOS volume slider state");
        module.hook(setter).intercept(chain->{Object result=chain.proceed();observe(chain.getThisObject());return result;});
        module.hook(type.getMethod("expandPanel")).intercept(chain->{Object result=chain.proceed();observe(chain.getThisObject());return result;});
        available=true;
        if(!BackendIdentity.verifiedFirmware(android.os.Build.FINGERPRINT))return;
        Class<?> compact=Class.forName("com.oplus.systemui.volume.view.OplusVolumeDialogView$CustomDialog",false,loader);
        Method dialog=type.getMethod("getVolumeDialog");
        module.hook(compact.getMethod("onTouchEvent",android.view.MotionEvent.class)).intercept(chain->{
            android.view.MotionEvent event=(android.view.MotionEvent)chain.getArg(0);
            android.app.Dialog source=(android.app.Dialog)chain.getThisObject();
            if(event.getActionMasked()!=android.view.MotionEvent.ACTION_OUTSIDE||listeners.isEmpty()
                    ||!isCompact(source,dialog))return chain.proceed();
            long stamp=event.getEventTime();
            if(stamp==contactTime&&!pending&&!keep)return chain.proceed();
            Runnable close=()->{if(isCompact(source,dialog))source.onBackPressed();};
            if(stamp==contactTime)outside(stamp,close);
            else main.postDelayed(()->outside(stamp,close),24); // Input monitor and window queues can arrive in either order.
            return true;
        });
        coordinated=true;
    }
    private static boolean isCompact(android.app.Dialog source,Method dialog){
        try{return view!=null&&source.isShowing()&&dialog.invoke(view)==source
                    &&Boolean.TRUE.equals(showing.invoke(view))&&!Boolean.TRUE.equals(dismissing.invoke(view))
                    &&!expanded.getBoolean(interactor.invoke(view));}
        catch(ReflectiveOperationException|RuntimeException unavailable){return false;}
    }
    private static void outside(long stamp,Runnable close){
        if(stamp!=contactTime||(!pending&&!keep)){close.run();return;}
        if(pending)deferredNative=close;
    }
    static boolean supportsContinuity(){return coordinated;}
    static boolean tracksOutside(){return coordinated&&!listeners.isEmpty();}
    static void beginContact(long time,boolean volumePossible){
        if(!coordinated||listeners.isEmpty())return;
        finishContact(false);
        contactTime=time;pending=volumePossible;keep=false;
        sendContact();
        if(pending)main.postDelayed(expire,3000);
    }
    static void finishContact(boolean adjusted){
        if(!pending)return;
        pending=false;keep=adjusted;main.removeCallbacks(expire);
        Runnable close=deferredNative;deferredNative=null;
        sendContact();
        if(!keep&&close!=null)close.run();
    }
    private static void sendContact(){
        Bundle data=new Bundle();data.putLong("volume_contact",contactTime);
        data.putBoolean("pending",pending);data.putBoolean("keep",keep);
        for(ResultReceiver receiver:listeners.values())receiver.send(0,data);
    }
    private static void observe(Object source){main.post(()->{view=source;serial++;Bundle state=snapshot();for(ResultReceiver receiver:listeners.values())receiver.send(0,state);});}
    private static Bundle snapshot(){
        Bundle data=new Bundle();data.putBoolean("available",available);data.putBoolean("coordinated_outside",coordinated);data.putLong("sequence",serial);data.putLong("time",SystemClock.uptimeMillis());
        if(view!=null)try{data.putBoolean("showing",(Boolean)showing.invoke(view));data.putBoolean("dismissing",(Boolean)dismissing.invoke(view));data.putBoolean("expanded",expanded.getBoolean(interactor.invoke(view)));}
        catch(ReflectiveOperationException|RuntimeException failure){data.putBoolean("available",false);}
        return data;
    }
    static void watch(Object owner,ResultReceiver callback,java.util.function.BooleanSupplier active){main.post(()->{if(!active.getAsBoolean())return;if(callback==null)listeners.remove(owner);else{listeners.put(owner,callback);callback.send(0,snapshot());}});}
    static void remove(Object owner){main.post(()->listeners.remove(owner));}
    private NativeVolumeState(){}
}
