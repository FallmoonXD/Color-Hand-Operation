package dev.edgeflow.lsp;

import android.os.*;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.function.Consumer;
import dev.edgeflow.GestureHandleConfig;

/** Exercise both ends of the production trial channel in the test UID. Never installs a hook. */
public final class TrialProbe {
    private static Field field(Object target,String name)throws Exception{
        Field member=target.getClass().getDeclaredField(name);member.setAccessible(true);return member;
    }
    private static TextView label(Object trial,String name)throws Exception{
        return (TextView)field(trial,name).get(trial);
    }
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void exercise(Object trial,Consumer<String> capture)throws Exception{
        Field active=field(trial,"active");
        require(active.get(null)==null,"real observer must not be active");
        Method remote=trial.getClass().getDeclaredMethod("remote",Bundle.class);remote.setAccessible(true);
        TrialChannel channel=new TrialChannel(new Handler(Looper.getMainLooper()));
        Binder token=new Binder();
        int[] replies={0};
        ResultReceiver receiver=new ResultReceiver(null){
            @Override protected void onReceiveResult(int code,Bundle data){
                if("progress".equals(data.getString("trial_event"))){
                    require(!data.containsKey("action")&&!data.containsKey("source"),"intermediate payload contains action data");
                }
                Parcel wire=Parcel.obtain();
                try{
                    wire.writeBundle(data);wire.setDataPosition(0);
                    remote.invoke(trial,wire.readBundle());
                    replies[0]++;
                }catch(Exception failure){throw new AssertionError(failure);}
                finally{wire.recycle();}
            }
        };
        var focus=new SystemScene.Focus("42:fixture/trial","dev.edgeflow",true);
        var outside=new SystemScene.Focus("43:fixture/home","dev.edgeflow",false);
        active.set(null,trial);
        try{
            try{channel.start(token,null,receiver,outside);throw new AssertionError("registered outside trial");}
            catch(IllegalArgumentException expected){}
            channel.start(token,null,receiver,focus);
            require(channel.active(focus)&&channel.owner()==token,"not registered");
            var result=label(trial,"result");var details=label(trial,"details");var more=label(trial,"toggle");
            var profile=new GestureProfile(Map.of("schema",2,"enabled",true,"right_enabled",true,
                    "trigger_dp",40,"long_trigger_dp",90,"long_delay_ms",300,"quick_action_long",false,
                    "action_right_straight_short","back","action_right_straight_long","quick_tools"),false);
            var session=new MappedGestureSession(profile,GestureHandleConfig.safeArea(1080,2300,0,0,0,0),3,20,key->true);
            long now=SystemClock.uptimeMillis()-120;
            require(session.begin(0,1060,1050,now,"",focus.key(),true,true),"missed edge");
            channel.event(token,"begin","right");
            session.move(0,1,752,1050,now+120,focus.key(),true);
            require(session.wantsClaim(now+120),"no claim at long distance");session.claim();
            channel.sample(token,session.progress(now+120),true,now+120,3);
            require(label(trial,"summary").getText().toString().contains("继续按住"),"missing hold prompt");
            capture.accept("progress");
            require(session.poll(now+320)==null,"monitoring changed nonquick eligibility");
            channel.sample(token,session.endTrial(0,752,1050,now+320,focus.key(),true),false,now+320,3);
            require("长滑 · 快速工具".contentEquals(result.getText()),"wrong long action "+result.getText());
            more.performClick();
            require(details.getText().toString().contains("103 dp")&&details.getText().toString().contains("320 ms"),"unit conversion");
            capture.accept("decision");
            more.performClick();
            var meter=(android.view.ViewGroup)field(trial,"meter").get(trial);
            TextView distance=(TextView)meter.getChildAt(0),time=(TextView)meter.getChildAt(1);
            String oldDistance=distance.getText().toString(),oldTime=time.getText().toString();
            Method preview=trial.getClass().getDeclaredMethod("previewThreshold",String.class,float.class);
            Method finish=trial.getClass().getDeclaredMethod("finishThreshold");
            preview.setAccessible(true);finish.setAccessible(true);
            preview.invoke(trial,"trigger_dp",55f);
            require(distance.getText().toString().contains("短滑 55 dp"),"distance draft not visible");
            preview.invoke(trial,"long_delay_ms",650f);
            require(time.getText().toString().contains("650 ms"),"time draft not visible");
            finish.invoke(trial);
            require(oldDistance.contentEquals(distance.getText())&&oldTime.contentEquals(time.getText()),"discard changed trial data");
            require(session.begin(0,1060,1050,now,"",focus.key(),true,true),"second edge");
            channel.event(token,"begin","right");
            channel.sample(token,session.endTrial(0,1050,1050,now+42,focus.key(),true),false,now+42,3);
            require("未触发".contentEquals(result.getText())&&label(trial,"summary").getText().toString().contains("未达到短滑距离"),"missing miss reason");
            capture.accept("miss");
            channel.event(token,"begin","right");channel.event(token,"cancel",null);
            require("已取消".contentEquals(result.getText()),"cancellation lost");
            int old=replies[0];long stale=channel.generation();
            require(!channel.active(outside),"leaked observer");
            channel.event(token,"begin","right");require(replies[0]==old,"late event delivered");
            channel.start(new Binder(),null,receiver,focus);
            Bundle message=new Bundle();message.putLong("trial_generation",stale);message.putString("trial_event","begin");
            message.putString("handle","right");remote.invoke(trial,message);
            require("等待手势".contentEquals(result.getText()),"old generation updated new observer");
            Method sync=trial.getClass().getDeclaredMethod("sync",dev.edgeflow.RuntimeBackend.Status.class);
            sync.setAccessible(true);
            preview.invoke(trial,"trigger_dp",74f);
            for(int check=0;check<3;check++){
                var offline=new dev.edgeflow.RuntimeBackend.Status(false,false,false,false,false,"","offline-"+check,new Bundle());
                sync.invoke(trial,offline);
                require(distance.getText().toString().contains("短滑 74 dp"),"status refresh overwrote the drag");
            }
            finish.invoke(trial);
            require(distance.getText().toString().contains("短滑 40 dp"),"cancel missed the stored threshold");
        }finally{channel.clear();active.set(null,null);}
    }
}
