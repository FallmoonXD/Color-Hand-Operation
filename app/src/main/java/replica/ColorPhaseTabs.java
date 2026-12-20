package replica;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import java.util.function.Consumer;

/** Two equal segments. Only the indicator moves, including when reversing mid-spring. */
public final class ColorPhaseTabs extends RadioGroup {
    private final ColorControlMotion position;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);

    public ColorPhaseTabs(Context context,String first,String second,boolean secondSelected,Consumer<Boolean> onChange){
        super(context);
        setOrientation(HORIZONTAL);
        setBaselineAligned(false);
        setWillNotDraw(false);
        int inset=PanelStyle.dp(context,2);
        setPadding(inset,inset,inset,inset);
        position=new ColorControlMotion(this,secondSelected?1:0);
        for(String title:new String[]{first,second}){
            RadioButton tab=new RadioButton(context){
                @Override public boolean performClick(){
                    boolean before=isChecked(),handled=super.performClick();
                    if(!before&&isChecked())ColorOsTheme.selectionFeedback(this);
                    return handled;
                }
            };
            tab.setId(View.generateViewId());
            tab.setButtonDrawable(null);
            tab.setBackground(ColorDialogBuilder.touchBackground(context,Color.TRANSPARENT,22));
            tab.setGravity(Gravity.CENTER);
            tab.setText(title);
            tab.setTextSize(14);
            tab.setIncludeFontPadding(false);
            tab.setMinHeight(PanelStyle.dp(context,44));
            tab.setPadding(inset,inset,inset,inset);
            addView(tab,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1));
        }
        check(getChildAt(secondSelected?1:0).getId());
        refreshColors();
        ColorOsTheme.watch(this,this::refreshColors);
        setOnCheckedChangeListener((group,id)->{
            boolean right=id==getChildAt(1).getId();
            position.animate(right?1:0,.4f,.1f);
            updateLabels();
            onChange.accept(right);
        });
    }

    private void refreshColors(){
        setBackground(PanelStyle.shape(getContext(),ColorOsTheme.segmentBackground(getContext()),48));
        paint.setColor(ColorOsTheme.segmentIndicator(getContext()));
        updateLabels();
        invalidate();
    }

    private void updateLabels(){
        for(int i=0;i<getChildCount();i++){
            RadioButton tab=(RadioButton)getChildAt(i);
            tab.setSelected(tab.isChecked());
            tab.setTextColor(ColorOsTheme.text(getContext()));
            tab.setTypeface(ColorOsTheme.typeface(getContext(),tab.isChecked()?600:400));
        }
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        View first=getChildAt(0),second=getChildAt(1);
        float x=first.getLeft()+(second.getLeft()-first.getLeft())*position.value();
        float radius=(getHeight()-getPaddingTop()-getPaddingBottom())*.5f;
        canvas.drawRoundRect(x,getPaddingTop(),x+first.getWidth(),getHeight()-getPaddingBottom(),radius,radius,paint);
    }

    @Override protected void onDetachedFromWindow(){
        position.snap(getChildAt(1).isSelected()?1:0);
        super.onDetachedFromWindow();
    }
}
