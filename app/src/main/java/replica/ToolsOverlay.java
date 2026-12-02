package replica;
import android.app.Dialog;import android.content.*;import android.view.*;

/** The accessibility panel receives Back while the underlying activity stays resumed. */
public final class ToolsOverlay {
 private static ToolsOverlay current;private Dialog dialog;private ToolsPanel panel;private ColorMotion motion;
 private boolean closing,removed;private final Context context;
 private Runnable afterClose,nextPanel;
 private final ComponentCallbacks configuration=new ComponentCallbacks(){
  public void onConfigurationChanged(android.content.res.Configuration c){if(!closing&&!removed){android.graphics.Bitmap retained=MaterialBackdrop.frames.get(panel);float[] anchor=panel.anchor();remove();ToolsOverlay next=new ToolsOverlay(context,retained,anchor);if(!next.removed)current=next;}}
  public void onLowMemory(){}
 };
 public static void show(Context c){show(c,NativeState.gesture(c));}
 /** Service teardown removes its windows immediately, including an active exit animation. */
 public static void dismissAll(){if(current!=null)current.remove();}
 public static boolean isShowing(){return current!=null&&!current.closing&&!current.removed&&current.dialog!=null&&current.dialog.isShowing();}
 public static void show(Context c,float[] anchor){if(current!=null){android.util.Log.i("ReplicaTools","show ignored closing="+current.closing+" removed="+current.removed);return;}ToolsOverlay next=new ToolsOverlay(c,null,anchor.clone());if(!next.removed)current=next;}
 private ToolsOverlay(Context c){this(c,null,null);}
 private ToolsOverlay(Context c,android.graphics.Bitmap retained,float[] anchor){context=c;
  try{
   dialog=new PanelOverlayDialog(c,this::back,()->{if(panel==null||!panel.hasChildDialogs())close();});
   dialog.setOnDismissListener(d->remove());Window w=dialog.getWindow();
   panel=new ToolsPanel(c,w,this::close,retained,anchor);motion=ColorMotion.forTool(w,ToolAnimation.QUICK_TOOLS,panel.anchor());WindowManager.LayoutParams attributes=w.getAttributes();attributes.setTitle(context.getString(dev.edgeflow.R.string.app_name)+" 快速工具");w.setAttributes(attributes);
   w.getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){remove();}});
   dialog.show();panel.position();
   c.registerComponentCallbacks(configuration);motion.enter();android.util.Log.i("ReplicaTools","accessibility overlay shown; no activity launch");
  }catch(Exception e){android.util.Log.e("ReplicaTools","Unable to show tools",e);remove();}
 }
 private void close(){
  if(closing||removed)return;
  closing=true;android.util.Log.i("ReplicaTools","close requested");
  if(motion!=null)motion.exit(this::finishClose);else finishClose();
 }
 public static boolean hasWindow(){return current!=null&&!current.removed;}
 public static boolean closeBeforeNext(Runnable next){
  ToolsOverlay owner=current;
  if(owner==null||owner.removed)return false;
  owner.nextPanel=next;owner.close();return true;
 }
 private void finishClose(){
  if(removed)return;
  Runnable action=afterClose,next=nextPanel;
  remove();
  if(action!=null)action.run();
  if(next!=null)next.run();
 }
 private void back(){if(!closing&&!removed&&(panel==null||!panel.dismissChild()))close();}
 public static boolean handleBack(){if(current==null)return false;current.back();return true;}
 static void closeThen(Runnable action){ToolsOverlay owner=current;if(owner!=null&&!owner.closing&&!owner.removed){owner.afterClose=action;owner.close();}}
 private void remove(){if(removed)return;removed=true;afterClose=nextPanel=null;android.util.Log.i("ReplicaTools","removed");context.unregisterComponentCallbacks(configuration);if(motion!=null)motion.cancel();if(panel!=null)panel.closeResources();if(dialog!=null)try{dialog.dismiss();}catch(Exception ignored){}if(current==this)current=null;}
}
