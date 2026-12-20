package dev.edgeflow.lsp;

import android.content.Context;
import android.os.Handler;
import android.os.ResultReceiver;
import android.view.MotionEvent;
import dev.edgeflow.ToolHostContract;

/** Window lifetime follows the enabled backend, rather than one display-sized input monitor. */
final class ToolRuntime {
    private final Context context;private final Handler main;
    private final java.util.function.BooleanSupplier allowed;
    private ToolHostConnection connection;
    private boolean gliding;
    ToolRuntime(Context context,Handler main,java.util.function.BooleanSupplier allowed){this.context=context;this.main=main;this.allowed=allowed;}
    void prepare(){
        if(!allowed.getAsBoolean())return;
        if(connection==null||connection.isClosed()){connection=new ToolHostConnection(context,main,null,null,null,allowed);connection.start();}
    }
    void show(String action,float[] anchor,ResultReceiver completion,boolean duringContact){
        gliding=duringContact&&ToolHostContract.followsGesture(action);
        if(connection==null||connection.isClosed()){connection=new ToolHostConnection(context,main,action,anchor,completion,allowed);connection.start();}
        else connection.show(action,anchor,completion);
    }
    void motion(int action,float x,float y){
        if(!gliding)return;
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)gliding=false;
        if(connection!=null)connection.motion(action,x,y);
    }
    void cancelGlide(){motion(MotionEvent.ACTION_CANCEL,0,0);}
    void geometryChanging(){cancelGlide();if(connection!=null)connection.geometryChanging();}
    void geometryReady(){if(connection!=null&&!connection.isClosed())connection.geometryReady();}
    void close(){gliding=false;if(connection!=null){connection.close();connection=null;}}
}
