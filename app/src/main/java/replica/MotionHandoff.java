package replica;

/** Last rendered velocity in animator time. Uninterrupted OEM curves pass through unchanged. */
final class MotionHandoff {
    private float origin,initialVelocity,window,previousTime,velocity;
    private float value;

    float velocity(){return velocity;}
    float value(){return value;}
    void start(float from,float speed,float duration,boolean interrupted){
        value=origin=from;
        velocity=initialVelocity=interrupted?speed:0;
        previousTime=0;
        window=interrupted?Math.min(40,duration*.33f):0;
    }
    float sample(float millis,float nativeValue,float min,float max){
        float next=nativeValue;
        if(millis<window){
            // Join the visible tangent to the new trajectory with matching first derivatives
            // at both ends. Less than 11 ms of old velocity contributes to the displacement.
            float left=1-millis/window;
            next+=(origin+initialVelocity*millis-next)*(left*left*(3-2*left));
        }
        next=Math.min(max,Math.max(min,next));
        float dt=millis-previousTime;
        if(dt>0)velocity=dt>96?0:(next-value)/dt;
        else if(dt<0)velocity=0;
        previousTime=millis;
        return value=next;
    }
}
