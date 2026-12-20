package dev.edgeflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import replica.ColorOsTheme;

/** Displays the recognizer's measurements. Only the elapsed-time bar interpolates between samples. */
final class TrialMeter extends LinearLayout {
    private final Line distance,time;
    private long origin,limit;
    private boolean live;
    private Bundle lastResult;
    private final Runnable tick=this::updateTime;

    TrialMeter(Context c){
        super(c);setOrientation(VERTICAL);
        distance=new Line(c);time=new Line(c);
        addView(distance);addView(time);
    }
    void reset(SharedPreferences p){
        lastResult=null;stop();
        float shortDp=p.getFloat("trigger_dp",39.43f),longDp=p.getFloat("long_trigger_dp",87.43f);
        boolean enabled=HandleSettings.hasLongGestures(p);
        showDistance(0,shortDp,enabled?Math.max(shortDp+1/getResources().getDisplayMetrics().density,longDp):Float.MAX_VALUE);
        limit=p.getBoolean("long_immediate",false)?0:p.getInt("long_delay_ms",300);
        showTime(0,enabled);
    }
    void preview(SharedPreferences p,String key,float value){
        if(live)return;
        if("long_delay_ms".equals(key)){
            limit=Math.round(value);
            showTime(lastResult==null?0:lastResult.getLong("elapsed"),true);
        }else{
            float shortDp="trigger_dp".equals(key)?value:p.getFloat("trigger_dp",39.43f);
            float longDp="long_trigger_dp".equals(key)?value:p.getFloat("long_trigger_dp",87.43f);
            showDistance(lastResult==null?0:lastResult.getFloat("distance"),shortDp,
                    HandleSettings.hasLongGestures(p)?Math.max(shortDp+1/getResources().getDisplayMetrics().density,longDp):Float.MAX_VALUE);
        }
    }
    void finishPreview(SharedPreferences p){
        if(lastResult!=null)sample(lastResult,false);else reset(p);
    }
    void sample(Bundle data,boolean moving){
        stop();lastResult=moving?null:data;
        float longDp=data.getFloat("long_distance",Float.MAX_VALUE);
        showDistance(data.getFloat("distance"),data.getFloat("short_distance"),longDp);
        long elapsed=data.getLong("elapsed");
        limit=data.getLong("duration");
        live=moving&&longDp!=Float.MAX_VALUE&&limit>0&&elapsed<limit;
        if(live){
            origin=data.getLong("sample_time",SystemClock.uptimeMillis())-elapsed;
            updateTime();
        }else showTime(elapsed,longDp!=Float.MAX_VALUE);
    }
    private void showDistance(float current,float shortDp,float longDp){
        boolean longer=longDp!=Float.MAX_VALUE;
        float max=Math.max(1,longer?longDp:shortDp);
        String label="滑动 "+Math.round(current)+" dp　短滑 "+Math.round(shortDp)+" dp"+(longer?" · 长滑 "+Math.round(longDp)+" dp":"");
        distance.show(label,current/max,longer?shortDp/max:0);
    }
    private void showTime(long elapsed,boolean enabled){
        time.setVisibility(enabled?VISIBLE:GONE);
        if(enabled){
            if(limit>0)time.show("按住 "+elapsed+" / "+limit+" ms",(float)elapsed/limit,0);
            else time.show("到达长滑距离即可，无需按住",0,0);
        }
    }
    private void updateTime(){
        if(!live)return;
        long elapsed=Math.max(0,SystemClock.uptimeMillis()-origin);
        showTime(Math.min(limit,elapsed),true);
        if(elapsed<limit)postDelayed(tick,Math.min(33,limit-elapsed));else live=false;
    }
    void stop(){live=false;removeCallbacks(tick);}
    @Override protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}

    private static final class Line extends TextView {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private final int track,fill,mark;
        private float fraction,marker;
        Line(Context c){
            super(c);
            d=getResources().getDisplayMetrics().density;
            setIncludeFontPadding(false);setTypeface(ColorOsTheme.typeface(c,400));setFontFeatureSettings("tnum");
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,ColorOsTheme.summarySize(c));
            setTextColor(ColorOsTheme.secondary(c));setPadding(0,Math.round(10*d),0,Math.round(12*d));
            track=ColorOsTheme.controls(c);fill=ColorOsTheme.accent(c);mark=ColorOsTheme.secondary(c);
        }
        void show(String label,float value,float threshold){
            if(!label.contentEquals(getText()))setText(label);
            fraction=Math.min(1,Math.max(0,value));marker=threshold;invalidate();
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float y=getHeight()-4*d,w=getWidth();
            paint.setColor(track);c.drawRoundRect(0,y-2*d,w,y+2*d,2*d,2*d,paint);
            if(fraction>0){paint.setColor(fill);c.drawRoundRect(0,y-2*d,w*fraction,y+2*d,2*d,2*d,paint);}
            if(marker>0&&marker<1){
                paint.setColor(mark);c.drawRoundRect(w*marker-d,y-4*d,w*marker+d,y+4*d,d,d,paint);
            }
        }
    }
}
