package cn.wanyu.watch;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Fit all four corners on a round screen, or inspect details with the bezel. */
final class PictureView extends View {
    static final float FIT=0.698f;
    final Bitmap bitmap;
    final boolean inspect;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    float scale,dx,dy,x0,y0,lastX,lastY;
    boolean moved,multi;
    private final ScaleGestureDetector pinch;
    private final Paint tiles=new Paint();
    PictureView(Context context,Drawing art,boolean inspect){
        super(context);bitmap=art.image;this.inspect=inspect;scale=1;
        setContentDescription(art.title+(inspect?"，轻点切换大小，表圈或双指缩放":"，点按放大"));
        pinch=inspect?new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector gesture){
                magnify(gesture.getScaleFactor(),gesture.getFocusX(),gesture.getFocusY());return true;
            }
        }):null;
        if(inspect)pinch.setQuickScaleEnabled(false);
        if(bitmap.hasAlpha()){
            Bitmap tile=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888);
            tile.eraseColor(0xFF34413E);tile.setPixel(0,0,0xFF424F4B);tile.setPixel(1,1,0xFF424F4B);
            tiles.setFilterBitmap(false);
            tiles.setShader(new BitmapShader(tile,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));
        }
        if(inspect)setOnClickListener(v->{scale=scale<FIT+.02f?1f:FIT;dx=dy=0;invalidate();});
    }
    private float bound(float n){
        float max=Math.max(0,(scale-FIT)*getWidth()/2);
        return Math.max(-max,Math.min(max,n));
    }
    void turn(float steps){
        magnify((float)Math.pow(1.17,Math.max(-4,Math.min(4,steps))),getWidth()/2f,getHeight()/2f);
    }
    void magnify(float factor,float x,float y){
        if(!Float.isFinite(factor)||factor<=0)return;
        float next=Math.min(3f,Math.max(FIT,scale*factor)),ratio=next/scale;
        scale=next;
        dx=bound(dx*ratio+(x-getWidth()/2f)*(1-ratio));
        dy=bound(dy*ratio+(y-getHeight()/2f)*(1-ratio));
        postInvalidateOnAnimation();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(tiles.getShader()!=null){
            Matrix matrix=new Matrix();matrix.setScale(w/18f,w/18f);tiles.getShader().setLocalMatrix(matrix);
        }
    }
    @Override protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();float r=.5f*scale*Math.min(w,h);
        RectF bounds=new RectF(w*.5f+dx-r,h*.5f+dy-r,w*.5f+dx+r,h*.5f+dy+r);
        c.save();c.clipRect(bounds);
        if(tiles.getShader()!=null)c.drawRect(bounds,tiles);
        paint.setColor(Color.WHITE);c.drawBitmap(bitmap,null,bounds,paint);c.restore();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!inspect)return super.onTouchEvent(e);
        pinch.onTouchEvent(e);
        float x=e.getX(),y=e.getY();
        if(e.getPointerCount()>1){multi=true;return true;}
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){lastX=x0=x;lastY=y0=y;moved=false;multi=false;}
        else if(multi)return true;
        else if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
            if(Math.abs(x-x0)+Math.abs(y-y0)>getWidth()*.024f)moved=true;
            if(moved){dx=bound(dx+x-lastX);dy=bound(dy+y-lastY);invalidate();}
            lastX=x;lastY=y;
        }else if(e.getActionMasked()==MotionEvent.ACTION_UP&&!moved)performClick();
        return true;
    }
}
