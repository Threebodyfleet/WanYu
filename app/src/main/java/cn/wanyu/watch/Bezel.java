package cn.wanyu.watch;

import android.view.MotionEvent;

/** A digital bezel sends small fractional deltas. Never round each event up to a detent. */
final class Bezel {
    private float remainder,last;
    static float steps(MotionEvent event){
        if(event.getActionMasked()!=MotionEvent.ACTION_SCROLL)return 0;
        float v=event.getAxisValue(MotionEvent.AXIS_SCROLL);
        if(v==0)v=event.getAxisValue(MotionEvent.AXIS_VSCROLL);
        return Float.isFinite(v)?Math.max(-4f,Math.min(4f,-v)):0;
    }
    void reset(){remainder=last=0;}
    int pixels(float steps,float systemFactor,float unit,int speed){
        float factor=Math.max(18*unit,Math.min(32*unit,systemFactor));
        factor*=speed==0?.6f:speed==2?1.55f:1f;
        float delta=Math.max(-72*unit,Math.min(72*unit,steps*factor));
        if(last*delta<0)remainder=0;
        last=delta;
        delta+=remainder;
        int px=Math.round(delta);
        remainder=delta-px;
        return px;
    }
}
