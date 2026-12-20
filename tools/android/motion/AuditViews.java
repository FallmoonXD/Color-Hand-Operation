package replica;
import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.util.*;
import java.io.*;
import java.lang.reflect.*;
import org.json.*;
import dev.edgeflow.MainActivity;

/** Renders production settings views with synthetic fixture preferences. No system settings are changed. */
public final class AuditViews extends MainActivity {
    Activity host;
    Context cho;
    private void init(Activity anchor,int dp,boolean dark,float font)throws Exception{
        host=anchor;
        Configuration config=new Configuration(anchor.getResources().getConfiguration());
        config.fontScale=font;
        config.screenWidthDp=dp;config.screenHeightDp=dp>=640?360:785;
        config.orientation=dp>=640?Configuration.ORIENTATION_LANDSCAPE:Configuration.ORIENTATION_PORTRAIT;
        config.uiMode=(config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) |
            (dark?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
        Context other=anchor.createPackageContext("dev.edgeflow",0).createConfigurationContext(config);
        cho=new android.view.ContextThemeWrapper(other,other.getResources().getIdentifier(
            dark?"AppThemeDark":"AppTheme","style","dev.edgeflow"));
        attachBaseContext(cho);
        SharedPreferences test=host.getSharedPreferences("trial",0);
        test.edit().putBoolean("enabled",true).putInt("schema",2)
            .putString("action_right_straight_long","sidebar")
            .putFloat("trigger_dp",40).putFloat("long_trigger_dp",90)
            .putString("app_override/org.example.mail/action_left_straight_short","none")
            .putString("app_override/org.example.mail/action_left_up_long","quick_tools")
            .putString("action_left_up_short","volume_up")
            .putString("action_left_down_short","volume_down").apply();
        set("prefs",test);
        set("fg",ColorOsTheme.text(this)); set("secondary",ColorOsTheme.secondary(this));
        set("card",ColorOsTheme.card(this));set("bg",ColorOsTheme.background(this));
    }
    public SharedPreferences getSharedPreferences(String name,int mode){return host.getSharedPreferences("trial",0);}
    public void sendBroadcast(Intent ignored) { }
    public Context getApplicationContext(){return host.getApplicationContext();}
    public Object getSystemService(String name){return host.getSystemService(name);}
    public Window getWindow(){return host.getWindow();}
    public Resources.Theme getTheme(){return cho.getTheme();}
    private void set(String name,Object obj)throws Exception{
        Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);f.set(this,obj);
    }
    private static int flags(int size){return View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY);}
    private static JSONArray issues=new JSONArray();
    private static int labels;
    private static void inspect(View v,String sample)throws Exception{
        if(v.getVisibility()!=View.VISIBLE)return;
        if(v instanceof TextView t && t.getLayout()!=null && t.getText().length()>0){
            labels++;
            if(sample.startsWith("home-")&&t.getTag() instanceof String){
                android.graphics.drawable.Drawable arrow=t.getCompoundDrawables()[0];
                if(arrow==null||t.getCompoundPaddingLeft()<=t.getPaddingLeft())throw new AssertionError("Missing action arrow");
                Rect bounds=arrow.getBounds();
                Bitmap glyph=Bitmap.createBitmap(bounds.width(),bounds.height(),Bitmap.Config.ARGB_8888);
                arrow.draw(new Canvas(glyph));boolean ink=false;
                for(int x=0;x<bounds.width()&&!ink;x++)for(int y=0;y<bounds.height();y++)
                    if(Color.alpha(glyph.getPixel(x,y))>32){ink=true;break;}
                glyph.recycle();if(!ink)throw new AssertionError("Blank action arrow");
            }
            android.text.Layout l=t.getLayout();
            int n=l.getLineCount();
            float limit=t.getHeight()-t.getCompoundPaddingTop()-t.getCompoundPaddingBottom();
            int truncated=0;boolean tooWide=false;
            for(int i=0;i<n;i++){
                truncated+=l.getEllipsisCount(i);
                if(l.getLineMax(i)>l.getWidth()+1)tooWide=true;
            }
            if(l.getHeight()>limit+1 || truncated>0 || tooWide){
                JSONObject data=new JSONObject();
                data.put("case",sample).put("text",t.getText().toString()).put("lines",n)
                    .put("textPX",l.getHeight()).put("boxPX",limit).put("tooWide",tooWide)
                    .put("ellipsis",truncated);
                issues.put(data);
            }
        }
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)inspect(g.getChildAt(i),sample);
    }
    private static int themeColor(Context c,boolean night,String name)throws Exception{
        Configuration config=new Configuration(c.getResources().getConfiguration());
        config.uiMode=(config.uiMode&~Configuration.UI_MODE_NIGHT_MASK)|(night?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
        Context from=c.createPackageContext("com.android.settings",0).createConfigurationContext(config);
        Resources r=from.getResources();Resources.Theme theme=r.newTheme();
        theme.applyStyle(r.getIdentifier(night?"AppBaseDarkTheme":"AppBaseTheme","style","com.android.settings"),true);
        TypedValue tv=new TypedValue();
        if(!theme.resolveAttribute(r.getIdentifier(name,"attr","com.android.settings"),tv,true))return 0;
        if(tv.type>=28&&tv.type<=31)return tv.data;
        return r.getColorStateList(tv.resourceId,theme).getDefaultColor();
    }
    private static String hex(int v){return String.format("#%08X",v);}
    private static JSONObject checkSwitch(AuditViews c,boolean dark)throws Exception{
        ColorSwitch sw=new ColorSwitch(c);sw.setChecked(false);sw.jumpDrawablesToCurrentState();
        float d=c.getResources().getDisplayMetrics().density;
        int w=Math.round(48*d),h=Math.round(44*d);sw.measure(flags(w),flags(h));sw.layout(0,0,w,h);
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(b);
        canvas.drawColor(ColorOsTheme.card(c));sw.draw(canvas);
        int until=themeColor(c,dark,"couiColorControls");
        Bitmap nativeSample=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
        Canvas sn=new Canvas(nativeSample);sn.drawColor(ColorOsTheme.card(c));sn.drawColor(until);
        return ColorOsTheme.describe(c).put("controls",hex(until)).put("controlOnCard",hex(nativeSample.getPixel(0,0))).put("choOff",hex(b.getPixel(Math.round(w*.7f),h/2)));
    }
    private static void write(Activity host,String file,Bitmap bmp)throws Exception{
        try(FileOutputStream f=host.openFileOutput(file+".png",0)){bmp.compress(Bitmap.CompressFormat.PNG,100,f);}
    }
    private void renderPage(String method,boolean night,float font,int dp)throws Exception{
        String sample=method+"-"+(night?"dark":"light")+"-"+dp+"-"+Math.round(font*100);
        String title=switch(method){case "appGestures"->"邮件";case "trialPage","trialRange","trialAngle"->"手势试划";case "panels"->"面板与工具";case "gestureSettings"->"手势设置";case "angleSettings"->"手势角度";case "animationOptions"->"快速工具动画";case "toolsSettings"->"快速工具";case "advanced"->"高级设置";case "animationExit"->"快速工具动画";case "home"->"Color Hand Operation";case "side"->"右侧触钮";case "rangeEditor"->"触钮范围";case "keyboardSettings"->"键盘快捷方式";case "navigationSettings"->"虚拟导航键";case "touchpadSettings"->"虚拟触控板";case "launcherSettings"->"快速启动";case "taskSettings"->"任务切换器";case "widgetSettings"->"小组件面板";default->"动画设置";};
        ColorSettingsScaffold sc=new ColorSettingsScaffold(this,title,method.equals("home"),()->{});
        set("scaffold",sc);set("content",sc.content);set("scroller",sc.scroll);
        set("screen",method.startsWith("trial")?"trial":method);
        set("trial",null);set("overridePackage","org.example.mail");
        if(method.startsWith("trial")){
            set("trialEditor",method.equals("trialRange")?"range_right":method.equals("trialAngle")?"angle":"gestures");
            Method fn=MainActivity.class.getDeclaredMethod("trialPage");fn.setAccessible(true);fn.invoke(this);
        }else if(method.equals("animationOptions") || method.equals("animationExit")){
            set("motionEntering",method.equals("animationOptions"));
            Method fn=MainActivity.class.getDeclaredMethod("animationOptions",ToolAnimation.class);
            fn.setAccessible(true);fn.invoke(this,ToolAnimation.QUICK_TOOLS);
        }else if(method.equals("side")||method.equals("rangeEditor")){
            Method fn=MainActivity.class.getDeclaredMethod(method,String.class);
            fn.setAccessible(true);fn.invoke(this,"right");
        }else{
            Method fn=MainActivity.class.getDeclaredMethod(method);fn.setAccessible(true);fn.invoke(this);
        }
        float d=getResources().getDisplayMetrics().density;
        int w=Math.round(dp*d),h=Math.round((dp>=640?360:785)*d);
        sc.root.measure(flags(w),flags(h));sc.root.layout(0,0,w,h);
        if(method.startsWith("trial")&&dp>=640){
            if(sc.page.getOrientation()!=LinearLayout.HORIZONTAL||sc.page.getChildCount()!=2)
                throw new AssertionError("Missing dual pane trial");
            View meter=sc.page.getChildAt(0);
            if(meter.getWidth()<w*.4||meter.getRight()>sc.scroll.getLeft())throw new AssertionError("Overlapping trial panes");
        }else if(method.startsWith("trial")&&dp>=338&&font<=1.3f){
            View card=sc.root.getChildAt(sc.root.getChildCount()-1);
            Rect first=new Rect();sc.content.getChildAt(0).getDrawingRect(first);
            sc.root.offsetDescendantRectToMyCoords(sc.content.getChildAt(0),first);
            if(first.top<card.getBottom())throw new AssertionError("Pinned header occludes controls in "+sample+" "+first.top+" < "+card.getBottom());
        }
        inspect(sc.root,sample);
        if(method.equals("trialPage")&&dp==360&&font==1){
            Field trial=MainActivity.class.getDeclaredField("trial");trial.setAccessible(true);
            dev.edgeflow.lsp.TrialProbe.exercise(trial.get(this),stage->{
                try{
                    sc.root.measure(flags(w),flags(h));sc.root.layout(0,0,w,h);
                    inspect(sc.root,stage+"-"+sample);
                    Bitmap state=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                    sc.root.draw(new Canvas(state));write(host,stage+(night?"-dark":"-light")+"-360-100",state);state.recycle();
                }catch(Exception fail){throw new AssertionError(fail);}
            });
        }
        if((method.startsWith("animation") && !method.equals("animationTools")&&(font==2f&&dp==360||font==1.5f&&dp==320&&night))
              ||(method.equals("home")&&(dp==320&&night&&font==2f||dp==360&&font==1))
              ||(method.startsWith("trial")&&(dp==360||dp==740)&&font==1)
              ||(method.equals("appGestures")&&dp==360&&font==1)
              ||(method.equals("gestureSettings")&&night&&dp==360&&font==1.3f)
              ||(method.equals("panels") && dp==360 && font==1)){
            Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            sc.root.draw(new Canvas(b));write(host,sample,b);b.recycle();
            if(method.startsWith("animation")&&font>=1.5f){
                Bitmap card=Bitmap.createBitmap(w,Math.round(166*d),Bitmap.Config.ARGB_8888);
                Canvas canvas=new Canvas(card);canvas.drawColor(ColorOsTheme.background(this));
                canvas.translate(0,card.getHeight()-sc.content.getHeight());sc.content.draw(canvas);write(host,sample+"-end",card);card.recycle();
            }
        }
    }
    private void inspectControls(boolean dark,float font,int dp)throws Exception{
        float d=getResources().getDisplayMetrics().density;
        int width=Math.round((dp-32)*d);
        String mode=(dark?"dark":"light")+"-"+dp+"-"+Math.round(100*font);
        String[] query={"未处理"};
        SearchField search=new SearchField(this,"搜索操作","快速工具",value->query[0]=value);
        int free=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED);
        search.measure(flags(width),free);search.layout(0,0,width,search.getMeasuredHeight());
        inspect(search,"search-"+mode);
        if(search.input.getCompoundDrawables()[0]==null||search.getChildAt(1).getVisibility()!=View.VISIBLE)
            throw new AssertionError("missing search icon or clear target");
        if(dp==360&&font==1){
            View clear=search.getChildAt(1);
            Bitmap glyph=Bitmap.createBitmap(clear.getWidth(),clear.getHeight(),Bitmap.Config.ARGB_8888);
            clear.draw(new Canvas(glyph));boolean visible=false;
            for(int y=0;y<glyph.getHeight()&&!visible;y++)for(int x=0;x<glyph.getWidth();x++)
                if(Color.alpha(glyph.getPixel(x,y))>32){visible=true;break;}
            glyph.recycle();if(!visible)throw new AssertionError("clear target did not draw its icon");
            Bitmap b=Bitmap.createBitmap(width,search.getMeasuredHeight(),Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(b);canvas.drawColor(ColorOsTheme.background(this));search.draw(canvas);write(host,"search-"+mode,b);b.recycle();
        }
        search.getChildAt(1).performClick();
        if(!query[0].isEmpty()||search.getChildAt(1).getVisibility()!=View.GONE)
            throw new AssertionError("clearing search did not update results");
        ColorPaletteSheet palette=new ColorPaletteSheet(this,0xff147bee,72,(argb,percent)->{throw new AssertionError("unrequested save");});
        Method build=ColorPaletteSheet.class.getDeclaredMethod("build");build.setAccessible(true);build.invoke(palette);
        Field f=ColorPaletteSheet.class.getDeclaredField("body");f.setAccessible(true);
        LinearLayout body=(LinearLayout)f.get(palette);
        int h=Math.round(534*d);
        body.measure(flags(width),flags(h));body.layout(0,0,width,h);
        inspect(body,"palette-"+mode);
        ViewGroup controls=(ViewGroup)((ViewGroup)body.getChildAt(0)).getChildAt(0);
        ColorPhaseTabs tabs=(ColorPhaseTabs)controls.getChildAt(0);
        ColorPalettePicker picker=(ColorPalettePicker)controls.getChildAt(1);
        Field gridMode=ColorPalettePicker.class.getDeclaredField("gridMode");gridMode.setAccessible(true);
        for(int i:new int[]{1,0}){
            tabs.getChildAt(i).performClick();
            if(gridMode.getBoolean(picker)!=(i==0))throw new AssertionError("tab out of sync with picker");
            if(dp==360&&font==1){
                Bitmap b=Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888);
                Canvas canvas=new Canvas(b);canvas.drawColor(ColorOsTheme.card(this));body.draw(canvas);
                write(host,(i==0?"grid-":"ring-")+mode,b);b.recycle();
            }
        }
    }
    private static void playerTests(Activity host)throws Exception{
        FrameLayout root=new FrameLayout(host);
        host.setContentView(root);
        View target=new View(host);
        root.addView(target,new FrameLayout.LayoutParams(300,420));
        ToolMotionPlayer player=new ToolMotionPlayer(target,true,440,false,target::setAlpha);
        Field pending=ToolMotionPlayer.class.getDeclaredField("pendingLayout"),running=ToolMotionPlayer.class.getDeclaredField("animator");
        pending.setAccessible(true);running.setAccessible(true);
        int[] ends={0,0};
        player.prepare();player.play(ToolAnimation.Style.VOLUME,true,()->ends[0]++);
        if(pending.get(player)==null)throw new AssertionError("zero-size window lost its entrance");
        player.play(ToolAnimation.Style.VOLUME,false,()->ends[1]++);
        target.layout(0,0,300,420);
        if(pending.get(player)!=null||running.get(player)!=null||ends[0]!=0||ends[1]!=1||target.getAlpha()!=0)throw new AssertionError("cancelled entrance replayed");
        target.layout(0,0,0,0);player.prepare();
        player.play(ToolAnimation.Style.VOLUME,true,()->ends[0]++);
        player.play(ToolAnimation.Style.EXPANDED_VOLUME,true,()->ends[0]++);
        target.layout(0,0,0,50);if(running.get(player)!=null)throw new AssertionError("premature animate");
        target.layout(0,0,300,420);
        android.animation.ValueAnimator animator=(android.animation.ValueAnimator)running.get(player);
        if(animator==null || animator.getDuration()!=ColorMotion.MULTI_VOLUME_IN_MS || pending.get(player)!=null)throw new AssertionError("lost layout");
        target.layout(0,0,320,420);if(running.get(player)!=animator)throw new AssertionError("played twice");
        animator.end();if(ends[0]!=1||ends[1]!=1)throw new AssertionError("callbacks");
        root.removeView(target);
    }
    public static String audit(Activity host)throws Exception{
        if(!"dev.edgeflow.motiontest".equals(host.getPackageName()))throw new IllegalStateException("Fixture required");
        playerTests(host);
        int pixels=MaterialProbe.run(host);
        JSONObject res=new JSONObject();
        int count=0;
        for(boolean night:new boolean[]{false,true}){
            for(float size:new float[]{1f,1.3f,1.5f,1.7f,2f}){
                AuditViews wide=new AuditViews();wide.init(host,740,night,size);
                for(String route:new String[]{"trialPage","trialRange","trialAngle"}){wide.renderPage(route,night,size,740);count++;}
                for(int width:new int[]{360,320}){
                    AuditViews c=new AuditViews();c.init(host,width,night,size);
                    c.inspectControls(night,size,width);
                    if(size==1&&width==360)res.put(night?"dark":"light",checkSwitch(c,night));
                    for(String name:new String[]{"panels","advanced","animationOptions","gestureSettings","angleSettings","toolsSettings","animationTools","animationExit","side","rangeEditor","keyboardSettings","navigationSettings","touchpadSettings","launcherSettings","taskSettings","widgetSettings","home","appGestures","trialPage","trialAngle","trialRange"}){
                        c.renderPage(name,night,size,width);count++;
                    }
                }
            }
        }
        res.put("navigationShadowPixels",pixels);
        res.put("material","PASS isolated hardware buffers, crop, transforms, frame replacement and detach");
        res.put("layoutPlayback","PASS ignore zero width, exit before first layout, replace entry, single start and single completion").put("pages",count).put("labels",labels).put("issues",issues);
        try(FileOutputStream f=host.openFileOutput("metrics.json",0)){f.write(res.toString(1).getBytes("UTF-8"));}
        return count+" configurations total, "+labels+" labels, "+issues.length()+" candidate overflows";
    }
}
