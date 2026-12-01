package dev.edgeflow.scrollfixture;

import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.webkit.WebView;
import android.widget.*;
import org.json.JSONObject;
import java.io.FileDescriptor;
import java.io.PrintWriter;

/** Self-contained native list, local webpage, nested list and non-scrolling button. */
public final class ScrollActivity extends Activity {
    private ListView list;
    private ScrollView outer, left, right;
    private WebView web;
    private int wheels, pageKeys, clicks;
    private float units, eventX, eventY;
    private String mode;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        mode=getIntent().getStringExtra("mode");
        if("web".equals(mode)){
            web=new WebView(this);
            web.setVerticalScrollBarEnabled(false);
            web.loadDataWithBaseURL(null,"<meta name='viewport' content='width=device-width,initial-scale=1'><body style='height:12000px;background:linear-gradient(white,lightblue)'>CHO scroll test</body>","text/html","UTF-8",null);
            setContentView(web);
        }else if("nested".equals(mode)){
            outer=new ScrollView(this); LinearLayout column=new LinearLayout(this);column.setOrientation(1);outer.addView(column);
            TextView header=new TextView(this);header.setText("Outside");column.addView(header,-1,dp(80));
            LinearLayout pair=new LinearLayout(this);column.addView(pair,-1,dp(450));
            left=inner("Left");right=inner("Right");
            pair.addView(left,new LinearLayout.LayoutParams(0,-1,1));pair.addView(right,new LinearLayout.LayoutParams(0,-1,1));
            column.addView(new TextView(this),-1,dp(1800));setContentView(outer);
        }else if("static".equals(mode)){
            Button button=new Button(this);button.setText("No scrolling");button.setOnClickListener(v->clicks++);setContentView(button);
        }else{
            list=new ListView(this);list.setDivider(null);
            String[] rows=new String[180];for(int i=0;i<rows.length;i++)rows[i]="Row "+i;
            list.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,rows));
            setContentView(list);
        }
    }
    private ScrollView inner(String name){
        ScrollView scroll=new ScrollView(this);LinearLayout column=new LinearLayout(this);column.setOrientation(1);scroll.addView(column);
        for(int i=0;i<100;i++){TextView t=new TextView(this);t.setText(name+" "+i);column.addView(t,-1,dp(45));}
        return scroll;
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_SCROLL){wheels++;units=e.getAxisValue(MotionEvent.AXIS_VSCROLL);eventX=e.getRawX();eventY=e.getRawY();}
        return super.dispatchGenericMotionEvent(e);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(e.getAction()==KeyEvent.ACTION_DOWN&&(e.getKeyCode()==92||e.getKeyCode()==93))pageKeys++;
        return super.dispatchKeyEvent(e);
    }
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter out,String[] args){
        if(args==null||args.length!=1||!"--scroll-state".equals(args[0])){super.dump(prefix,fd,out,args);return;}
        try{
            int offset=0;
            if(list!=null&&list.getChildCount()>0)offset=list.getFirstVisiblePosition()*list.getChildAt(0).getHeight()-list.getChildAt(0).getTop();
            JSONObject state=new JSONObject().put("mode",mode).put("list",offset).put("web",web==null?0:web.getScrollY())
                .put("left",left==null?0:left.getScrollY()).put("right",right==null?0:right.getScrollY()).put("outer",outer==null?0:outer.getScrollY())
                .put("wheels",wheels).put("page_keys",pageKeys).put("units",units).put("x",eventX).put("y",eventY).put("clicks",clicks);
            out.println("SCROLL_FIXTURE "+state);
        }catch(org.json.JSONException failure){throw new IllegalStateException(failure);}
    }
}
