package dev.edgeflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import java.util.Locale;

/** Observes the real handle's recognizer. A contact captured here never reaches the executor. */
final class GestureTrial {
    private static GestureTrial active;
    private final Context context;
    private final TextView result,summary,details,toggle,syncLabel;
    private final TrialMeter meter;
    private final SharedPreferences settings;
    private final android.os.IBinder owner=new android.os.Binder();
    final String application;
    private float startX,startY;
    private boolean expanded,hit,edge,tracking,previewing;
    private long generation,connection,waitingSince,requestedAt;

    GestureTrial(Context c,String application,TextView result,TextView summary,TrialMeter meter,
                 TextView details,TextView toggle,TextView syncLabel){
        context=c;this.application=application;this.result=result;this.summary=summary;
        this.meter=meter;this.details=details;this.toggle=toggle;this.syncLabel=syncLabel;
        settings=AppPrefs.get(context);
        toggle.setOnClickListener(v->{expanded=!expanded;showDetails();});
        status("等待手势",hint());
    }
    private String hint(){return application==null?"从屏幕两侧的色条向内滑动，仅预览操作":"使用此应用的手势配置，仅预览操作";}
    private void showDetails(){
        details.setVisibility(expanded?View.VISIBLE:View.GONE);
        toggle.setText(expanded?"收起判定数据":"判定数据");
    }
    static GestureTrial current(){return active;}
    void activate(){if(active!=this){active=this;sync(RuntimeBackend.status());}}
    void previewThreshold(String key,float value){
        if(tracking)return;
        previewing=true;meter.preview(settings,key,value);
    }
    void finishThreshold(){
        if(!previewing)return;
        previewing=false;meter.finishPreview(settings);
    }
    void edited(){
        previewing=false;waitingSince=SystemClock.uptimeMillis();
        syncLabel.setText("已保存，正在同步");
        if(generation==0)status("暂时无法试划",RuntimeBackend.status().message());
        else status("等待手势",hint());
    }
    boolean pending(){
        long now=SystemClock.uptimeMillis();
        return generation==0&&requestedAt!=0&&now-requestedAt<1500||waitingSince!=0&&now-waitingSince<3000;
    }
    void sync(RuntimeBackend.Status backend){
        if(active!=this)return;
        if(waitingSince!=0){
            String target=GestureConfigProvider.pendingRevision();
            if(backend.ready()&&target!=null&&target.equals(backend.raw().getString("source_revision"))){
                waitingSince=0;syncLabel.setText("已同步");
            }else if(SystemClock.uptimeMillis()-waitingSince>=3000)label(syncLabel,"已保存，等待连接");
        }
        if(!backend.active()||!backend.ready()){
            if(generation!=0||requestedAt!=0){
                generation=requestedAt=0;connection++;
            }
            if(!"暂时无法试划".contentEquals(result.getText())||!backend.message().contentEquals(summary.getText()))
                status("暂时无法试划",backend.message());
            return;
        }
        if(generation!=0&&generation==backend.raw().getLong("trial_generation"))return;
        long now=SystemClock.uptimeMillis();
        if(requestedAt!=0&&now-requestedAt<750)return;
        generation=0;requestedAt=now;status("正在连接试划",hint());
        long request=++connection;
        RuntimeBackend.trial(context,owner,application,true,data->{if(request==connection)remote(data);});
    }
    void deactivate(){
        meter.stop();tracking=previewing=false;generation=requestedAt=0;connection++;
        if(active==this){active=null;RuntimeBackend.trial(context,owner,application,false,b->{});}
    }
    private void remote(Bundle data){
        if(active!=this)return;
        String event=data.getString("trial_event","");
        long ticket=data.getLong("trial_generation");
        if(event.equals("ready")){
            if(ticket!=0&&generation!=ticket){generation=ticket;status("等待手势",hint());}
            return;
        }
        if(event.isEmpty()){status("试划尚未连接","请检查「权限与运行」");return;}
        if(generation==0||ticket!=generation)return;
        switch(event){
            case "begin"->begin(data.getString("handle"));
            case "cancel"->cancel();
            case "progress"->{if(tracking)progress(data);}
            case "result"->{if(tracking)showResult(data);}
        }
    }
    private static String direction(Bundle data){
        return switch(data.getString("direction","straight")){case "up"->"上斜";case "down"->"下斜";default->"直滑";};
    }
    private static void label(TextView text,String next){if(!next.contentEquals(text.getText()))text.setText(next);}
    private void progress(Bundle data){
        boolean longer=data.getBoolean("long_reached");
        String name=GestureMapping.handleTitle(data.getString("handle"))+" · "+direction(data);
        label(result,name);
        String next=longer?(data.getLong("elapsed")>=data.getLong("duration")?"已达到长滑条件":"已达到长滑距离，继续按住")
                :data.getBoolean("short_ready")?"已达到短滑条件":"向内滑动，观察下方距离";
        label(summary,next);meter.sample(data,true);
    }
    private void showResult(Bundle data){
        tracking=false;hit=true;meter.sample(data,false);
        int kind=data.getInt("kind");
        String reason=data.getString("reason","");
        String source=data.getString("source","全局");
        String origin=source.equals("全局")?(application==null?"全局":"继承全局"):"应用覆盖";
        String action=data.getString("action","none");
        result.setText(kind==0?"未触发":(kind==2?"长滑":"短滑")+" · "+("none".equals(action)?"未设置操作":ActionExecutor.title(context,action)));
        summary.setText(GestureMapping.handleTitle(data.getString("handle"))+" · "+direction(data)
                +(kind==0?"":" · "+origin)+(reason.isEmpty()?"":"\n"+reason));
        String distances=String.format(Locale.getDefault(),"滑动距离　%.0f dp\n短滑阈值　%.0f dp",data.getFloat("distance"),data.getFloat("short_distance"));
        if(data.getFloat("long_distance")==Float.MAX_VALUE)distances+="\n长滑　已关闭";
        else distances+=String.format(Locale.getDefault(),"\n长滑阈值　%.0f dp / %d ms",data.getFloat("long_distance"),data.getLong("duration"));
        details.setText(distances+String.format(Locale.getDefault(),"\n按住时间　%d ms\n角度　%.0f°",data.getLong("elapsed"),data.getFloat("angle"))
                +(kind==0?"":"\n配置来源　"+source));
        toggle.setVisibility(View.VISIBLE);showDetails();
    }
    private void status(String text,String note){
        tracking=false;label(result,text);label(summary,note);
        if(!previewing)meter.reset(settings);
        toggle.setVisibility(View.INVISIBLE);details.setVisibility(View.GONE);
    }
    void begin(String handle){
        if(active!=this||handle==null)return;
        hit=true;status(GestureMapping.handleTitle(handle)+" · 待判定","向内滑动，观察下方距离");tracking=true;
    }
    void cancel(){if(active==this)status("已取消",hint());}
    void applicationTouch(MotionEvent e){
        if(active!=this)return;
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            startX=e.getRawX();startY=e.getRawY();hit=false;
            // Horizontal edits in the middle of this page are not failed edge gestures.
            float edgeBand=context.getResources().getDisplayMetrics().density*24;
            edge=Math.min(startX,result.getRootView().getWidth()-startX)<edgeBand;
        }
        if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN)edge=false;
        if(action==MotionEvent.ACTION_UP&&edge&&generation!=0&&!hit&&!tracking){
            float dx=Math.abs(e.getRawX()-startX),dy=Math.abs(e.getRawY()-startY);
            if(dx>dy&&dx>android.view.ViewConfiguration.get(context).getScaledTouchSlop())
                status("起点未命中触钮","请从屏幕边缘的色条内起手");
        }
    }
    void show(String handle,GestureRecognizer gesture,int kind,long now){
        if(active!=this)return;
        boolean longer=kind==2;String direction=gesture.directionName(longer);
        String key=GestureHandleConfig.actionKey(handle,direction,longer);
        Bundle b=new Bundle();b.putInt("kind",kind);b.putString("handle",handle);b.putString("direction",direction);
        b.putString("action",GestureMapping.resolve(settings,application,handle,direction,longer));
        b.putString("source",application!=null&&settings.contains(GestureMapping.scoped(application,key))?application:"全局");
        b.putString("reason",gesture.diagnostic(kind,now));
        float density=context.getResources().getDisplayMetrics().density;
        b.putFloat("distance",gesture.distance()/density);b.putFloat("short_distance",gesture.shortThreshold()/density);
        b.putFloat("long_distance",gesture.longThreshold()==Float.MAX_VALUE?Float.MAX_VALUE:gesture.longThreshold()/density);
        b.putLong("duration",gesture.durationThreshold());b.putLong("elapsed",gesture.elapsed(now));b.putFloat("angle",gesture.angle());
        showResult(b);
    }
}
