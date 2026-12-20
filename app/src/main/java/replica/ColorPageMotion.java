package replica;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/** Installed Settings coui_{open,close}_slide curves, 350ms and 30% under-page travel. */
public final class ColorPageMotion {
    static final int PAGE_MS=350;
    static final PathInterpolator OPEN_IN=new PathInterpolator(.3f,.1f,.3f,1);
    private static final PathInterpolator OPEN_OUT=new PathInterpolator(.3f,.15f,.3f,1);
    private static final PathInterpolator CLOSE_IN=new PathInterpolator(.3f,.26f,.4f,1);
    static final PathInterpolator CLOSE_OUT=new PathInterpolator(.25f,.1f,.3f,1);
    private static final PathInterpolator OPACITY=new PathInterpolator(.33f,0,.67f,1);
    private ValueAnimator animation;
    private FrameLayout host;
    private FrameLayout current,previous;
    private long generation;
    private Runnable completion;
    private final java.util.WeakHashMap<FrameLayout,BlockedPage> blockedPages=new java.util.WeakHashMap<>();
    private static final class BlockedPage {
        final int focusability,accessibility;final boolean focusable;final java.lang.ref.WeakReference<View> blocker;
        BlockedPage(FrameLayout page,View blocker){focusability=page.getDescendantFocusability();accessibility=page.getImportantForAccessibility();focusable=page.isFocusable();this.blocker=new java.lang.ref.WeakReference<>(blocker);}
    }
    private static final class Pose {
        final MotionHandoff x=new MotionHandoff(),alpha=new MotionHandoff(),scale=new MotionHandoff();
        float startX,startAlpha,startScale;
        void begin(float offset,float opacity,float size,boolean inherit){
            x.start(startX=offset,x.velocity(),PAGE_MS,inherit);
            alpha.start(startAlpha=opacity,alpha.velocity(),PAGE_MS,inherit);
            scale.start(startScale=size,scale.velocity(),PAGE_MS,inherit);
        }
        void frame(float t,float endX,float endAlpha,float travel,float fade){
            x.sample(t*PAGE_MS,startX+(endX-startX)*travel,-Float.MAX_VALUE,Float.MAX_VALUE);
            alpha.sample(t*PAGE_MS,startAlpha+(endAlpha-startAlpha)*fade,0,1);
            scale.sample(t*PAGE_MS,startScale+(1-startScale)*t,0,Float.MAX_VALUE);
        }
        void apply(View page,float drag){
            float size=scale.value()*(1-.035f*Math.abs(drag));
            page.setTranslationX(x.value()+Math.max(0,page.getWidth()-Math.abs(x.value()))*.12f*drag);
            page.setAlpha(alpha.value());page.setScaleX(size);page.setScaleY(size);
        }
    }
    private Pose incoming=new Pose(),outgoing=new Pose();
    private int pendingDirection;
    private float backProgress;
    public void show(FrameLayout host,FrameLayout next,int direction){
        FrameLayout old=current;
        boolean active=previous!=null,reverse=active&&direction==-pendingDirection;
        float oldX=old==null?0:old.getTranslationX(),oldAlpha=old==null?1:old.getAlpha(),oldScale=old==null?1:old.getScaleX();
        float width=host.getWidth(),rtl=next.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?-1:1;
        float sign=direction<0&&oldX!=0&&(!active||pendingDirection>0)?Math.signum(oldX):rtl;
        float offset=reverse?previous.getTranslationX():direction>0?width*sign:-.3f*width*sign;
        float opacity=reverse?previous.getAlpha():direction>0?1:.5f;
        float size=reverse?previous.getScaleX():1;
        cancel();restoreInteraction(next);this.host=host;current=next;
        if(old==null||old==next||direction==0||!ValueAnimator.areAnimatorsEnabled()){
            host.removeAllViews();reset(next);host.addView(next,new FrameLayout.LayoutParams(-1,-1));return;
        }
        // A return may rebuild the underlying page. Its presentation belongs to the
        // navigation position, even when the new view tree has a different identity.
        Pose swap=incoming;incoming=outgoing;outgoing=swap;
        incoming.begin(offset,opacity,size,reverse);
        outgoing.begin(oldX,oldAlpha,oldScale,active);
        pendingDirection=direction;previous=old;blockInteraction(old);
        host.addView(next,new FrameLayout.LayoutParams(-1,-1));if(direction<0)old.bringToFront();
        incoming.apply(next,0);outgoing.apply(old,0);
        final long token=++generation;
        next.post(()->{
            if(token!=generation)return;
            float distance=host.getWidth()*sign;
            if(width==0&&!reverse)incoming.begin(direction>0?distance:-.3f*distance,opacity,size,false);
            animation=ValueAnimator.ofFloat(0,1);animation.setDuration(PAGE_MS);animation.setInterpolator(input->input);
            animation.addUpdateListener(a->{
                if(token!=generation)return;
                float t=(float)a.getAnimatedValue(),fade=OPACITY.getInterpolation(t);
                boolean push=direction>0;
                incoming.frame(t,0,1,(push?OPEN_IN:CLOSE_IN).getInterpolation(t),fade);
                outgoing.frame(t,push?-.3f*distance:distance,push?.5f:1,(push?OPEN_OUT:CLOSE_OUT).getInterpolation(t),fade);
                incoming.apply(next,backProgress);outgoing.apply(old,0);
            });
            animation.addListener(new AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(Animator a){
                    if(token!=generation||animation!=a)return;
                    host.removeView(old);previous=null;animation=null;pendingDirection=0;
                    reset(next);if(backProgress!=0)applyBack();
                    Runnable action=completion;completion=null;if(action!=null)action.run();
                }
            });
            animation.start();
        });
    }
    /** Runs after the current page transition settles; a new request replaces the old one.
     * Cancellation or subsequent navigation discards the pending action. */
    public void whenSettled(Runnable action){completion=null;if(previous==null){if(action!=null)action.run();}else completion=action;}
    public void progress(float progress,int edge){
        if(current==null)return;
        backProgress=Math.max(0,Math.min(1,progress))*(edge==0?1:-1);
        current.setPivotX(current.getWidth()/2f);current.setPivotY(current.getHeight()/2f);
        applyBack();
    }
    private void applyBack(){
        if(previous!=null)incoming.apply(current,backProgress);
        else{
            float size=1-.035f*Math.abs(backProgress);
            current.setScaleX(size);current.setScaleY(size);current.setTranslationX(current.getWidth()*.12f*backProgress);
        }
    }
    // Android returns the predictive displacement to zero before reporting a cancellation.
    public void cancelBack(){backProgress=0;if(current!=null)applyBack();}
    public void cancel(){
        generation++;completion=null;backProgress=0;pendingDirection=0;
        if(animation!=null){animation.cancel();animation=null;}
        if(previous!=null&&host!=null)host.removeView(previous);
        previous=null;if(current!=null){current.animate().cancel();reset(current);}
    }
    private void blockInteraction(FrameLayout page){
        restoreInteraction(page);
        View blocker=new View(page.getContext());blockedPages.put(page,new BlockedPage(page,blocker));
        // Keep enabled/checked drawable states intact while the old page is still visible.
        page.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        page.clearFocus();page.setFocusable(false);
        page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        blocker.setClickable(true);blocker.setFocusable(false);
        blocker.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        blocker.setOnTouchListener((view,event)->true);
        blocker.setOnGenericMotionListener((view,event)->true);
        page.addView(blocker,new FrameLayout.LayoutParams(-1,-1));
    }
    private void restoreInteraction(FrameLayout page){
        BlockedPage saved=blockedPages.remove(page);if(saved==null)return;
        View blocker=saved.blocker.get();if(blocker!=null)page.removeView(blocker);
        page.setDescendantFocusability(saved.focusability);page.setFocusable(saved.focusable);page.setImportantForAccessibility(saved.accessibility);
    }
    private static void reset(View v){v.setTranslationX(0);v.setTranslationY(0);v.setScaleX(1);v.setScaleY(1);v.setAlpha(1);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
    public void clear(){cancel();blockedPages.clear();current=null;host=null;}
}
