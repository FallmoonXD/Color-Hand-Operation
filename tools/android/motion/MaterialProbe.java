package replica;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.hardware.HardwareBuffer;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Instrument only this process. Generated colors replace capture, no root or private surface reads. */
final class MaterialProbe {
    private static Field field(Class<?> c,String name)throws Exception{
        Field f=c.getDeclaredField(name);f.setAccessible(true);return f;
    }
    private static Object get(Object target,String name)throws Exception{
        return field(target.getClass(),name).get(target);
    }
    private static Object call(Object target,String name)throws Exception{
        Method m=target.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(target);
    }
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void draw(NativeMaterial material){
        RenderNode node=new RenderNode("CHO fixture frame");
        node.setPosition(0,0,300,400);
        Canvas canvas=node.beginRecording();
        try{material.draw(canvas,new ColorDrawable(Color.GRAY));}
        finally{node.endRecording();node.discardDisplayList();}
    }
    private static int shadowPixels(Activity host)throws Exception{
        Class<?> type=Class.forName("dev.edgeflow.NavigationOverlay$Rail");
        var ctor=type.getDeclaredConstructor(Context.class,int.class);ctor.setAccessible(true);
        int compared=0;
        for(int count:new int[]{3,5,6}){
            var rail=(android.widget.LinearLayout)ctor.newInstance(host,count);
            int side=PanelStyle.dp(host,6),grip=PanelStyle.dp(host,3),gap=PanelStyle.dp(host,7);
            int key=PanelStyle.dp(host,count==3?40:count==5?58:76),top=PanelStyle.dp(host,32);
            int height=2*grip+top+gap+key*(count-1);
            rail.setPadding(0,grip,0,grip);
            for(int i=0;i<count;i++){
                var lp=new android.widget.LinearLayout.LayoutParams(-1,i==0?top:key);
                lp.topMargin=i==1?gap:0;rail.addView(new View(host),lp);
            }
            rail.measure(View.MeasureSpec.makeMeasureSpec(key,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
            rail.layout(0,0,key,height);
            Bitmap alpha=(Bitmap)get(rail,"shadowBitmap");
            check(alpha.getConfig()==Bitmap.Config.ALPHA_8&&alpha.getByteCount()<key*height*1.05,"uncompressed shadow");
            Bitmap a=Bitmap.createBitmap(key,height,Bitmap.Config.ARGB_8888);
            Bitmap b=Bitmap.createBitmap(key,height,Bitmap.Config.ARGB_8888);
            Canvas reference=new Canvas(a);
            reference.translate(0,PanelStyle.dp(host,1));
            Paint shadow=new Paint(Paint.ANTI_ALIAS_FLAG);
            shadow.setColor(0x44000000);
            shadow.setMaskFilter(new BlurMaskFilter(PanelStyle.dp(host,2),BlurMaskFilter.Blur.OUTER));
            for(int i=0;i<count;i++){
                View v=rail.getChildAt(i);
                Rect s=new Rect(v.getLeft(),v.getTop(),v.getRight(),v.getBottom());
                s.inset(side,i==0?grip:side);
                float radius=Math.min(s.width(),s.height())*.5f;
                reference.drawRoundRect(s.left,s.top,s.right,s.bottom,radius,radius,shadow);
            }
            rail.draw(new Canvas(b));
            int changed=0,max=0,sourceCoverage=0,outputCoverage=0;
            int[] expected=new int[key],actual=new int[key];
            for(int y=0;y<height;y++){
                a.getPixels(expected,0,key,0,y,key,1);
                b.getPixels(actual,0,key,0,y,key,1);
                for(int x=0;x<key;x++){
                    if(expected[x]!=actual[x])changed++;
                    int left=Color.alpha(expected[x]),right=Color.alpha(actual[x]);
                    max=Math.max(max,Math.abs(left-right));sourceCoverage+=left;outputCoverage+=right;
                }
            }
            check(changed==0&&sourceCoverage>0,"shadow differs, count="+count+" changed="+changed
                    +" maxDelta="+max+" sums="+sourceCoverage+"/"+outputCoverage);

            int id=alpha.getGenerationId();
            rail.forceLayout();rail.layout(0,0,key,height);
            check(get(rail,"shadowBitmap")==alpha&&id==alpha.getGenerationId(),"unchanged geometry repainted the shadow");
            compared+=key*height;a.recycle();b.recycle();
        }
        return compared;
    }
    static int run(Activity host)throws Exception{
        check("dev.edgeflow.motiontest".equals(host.getPackageName()),"fixture required");
        // Disable the bridge in this isolated class loader, including any background startup.
        NativeBlurPolicy policy=(NativeBlurPolicy)field(NativeBlur.class,"policy").get(null);
        policy.unsupported();
        Context context=host.createPackageContext("dev.edgeflow",0);
        View v=new View(host);host.setContentView(v);v.layout(70,90,370,490);
        ColorOsSurface surface=new ColorOsSurface(context,24,2);
        surface.setBounds(0,0,300,400);surface.attach(v);
        NativeMaterial m=(NativeMaterial)get(surface,"nativeMaterial");
        check(get(m,"shader")==null&&NativeBlur.active==0,"unsupported material opened a client");
        field(NativeMaterial.class,"blurAllowed").setBoolean(m,true);
        call(m,"ensureShader");
        check(get(m,"shader")!=null&&!(boolean)get(m,"failed"),"original shader did not compile");
        check((boolean)call(m,"readGeometry"),"initial crop");
        Rect anchor=new Rect((Rect)get(m,"anchor")),crop=new Rect((Rect)get(m,"capture"));
        check(!crop.isEmpty()&&crop.contains(anchor),"invalid crop");
        field(NativeMaterial.class,"active").setBoolean(m,true);
        field(NativeMaterial.class,"requested").setBoolean(m,true);
        Method accept=NativeMaterial.class.getDeclaredMethod("accept",HardwareBuffer.class,int.class,Rect.class,float.class,int.class);
        accept.setAccessible(true);
        int generation=(int)get(m,"generation");
        Bitmap source=Bitmap.createBitmap(100,128,Bitmap.Config.ARGB_8888);source.eraseColor(0xff487ab4);
        Bitmap frame=source.copy(Bitmap.Config.HARDWARE,false);
        source.recycle();
        try{
            HardwareBuffer stale=frame.getHardwareBuffer();
            accept.invoke(m,stale,generation-1,crop,.25f,0);
            check(stale.isClosed()&&get(m,"pending")==null,"stale frame escaped");
            accept.invoke(m,frame.getHardwareBuffer(),generation,crop,.25f,0);
            Object first=get(m,"pending");
            accept.invoke(m,frame.getHardwareBuffer(),generation,crop,.25f,0);
            check(((Bitmap)get(first,"bitmap")).isRecycled(),"queue retained an obsolete frame");
            call(m,"deliverLatest");
            draw(m);
            check(!(boolean)get(m,"mappingDirty")&&get(m,"input")!=null&&!(boolean)get(m,"failed"),"frame did not bind");
            Matrix original=new Matrix((Matrix)get(m,"matrix"));
            for(int n=0;n<20;n++){
                check(!(boolean)call(m,"readGeometry")&&!(boolean)get(m,"mappingDirty"),"stationary transform invalidated");
                draw(m);
            }
            v.setPivotX(120);v.setPivotY(150);v.setScaleX(.72f);v.setScaleY(.81f);v.setTranslationX(4);v.setTranslationY(18);
            check(!(boolean)call(m,"readGeometry")&&anchor.equals(get(m,"anchor"))&&crop.equals(get(m,"capture")),"animation changed crop");
            check((boolean)get(m,"mappingDirty"),"transform not noticed");
            draw(m);
            check(!original.equals(get(m,"matrix"))&&!(boolean)get(m,"mappingDirty"),"inverse matrix not updated");
            v.layout(70,90,420,490);
            check((boolean)call(m,"readGeometry"),"resize did not update crop");
            accept.invoke(m,frame.getHardwareBuffer(),generation,crop,.25f,0);
            m.onViewDetachedFromWindow(v);
            check(get(m,"frame")==null&&get(m,"pending")==null&&get(m,"input")==null
                    &&!(boolean)get(m,"deliveryPosted")&&NativeBlur.active==0,"detached surface retained a frame");
            accept.invoke(m,frame.getHardwareBuffer(),generation,crop,.25f,0);
            check(get(m,"pending")==null&&!NativeBlur.online,"detached callback revived material");
        }finally{
            m.onViewDetachedFromWindow(v);frame.recycle();
        }
        return shadowPixels(host);
    }
}
