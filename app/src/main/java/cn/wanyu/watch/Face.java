package cn.wanyu.watch;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.os.Build;
import android.content.res.Configuration;
import android.hardware.display.DisplayManager;
import android.os.PowerManager;
import android.view.*;
import android.widget.*;
import android.util.TypedValue;
import android.window.OnBackInvokedDispatcher;

/** All dimensions are relative to the dial. Extra-large system type can scroll. */
abstract class Face extends Activity {
    static final int MINT=0xFFADF5D5,INK=0xFF07271F,TEXT=0xFFF3F7F6,SOFT=0xFFB3C5C2,
        PANEL=0xFF202827,DIM=0xFF11392F,ORANGE=0xFFFFB6A2,ICE=0xFFA2D7FF;
    static final int MIC=1,TYPE=2,MENU=3,VOICE=4,ARROW=5,STOP=6,CHAT=7;
    FrameLayout root;
    ScrollView scroller;
    LinearLayout stack;
    Runnable goBack;
    float unit,zoom,edgeDepth;
    private final Bezel bezel=new Bezel();
    private float scrollFactor;
    int speed;
    private boolean immersive,wide;
    private TextClock localTime;
    private int statusTop,displayTop,bottom,keyboard;
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable dim=()->getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    private final DisplayManager.DisplayListener power=new DisplayManager.DisplayListener(){
        public void onDisplayAdded(int id){}
        public void onDisplayRemoved(int id){}
        public void onDisplayChanged(int id){updatePower();}
    };
    @Override protected void onStart(){
        super.onStart();
        getSystemService(DisplayManager.class).registerDisplayListener(power,ui);
        updatePower();
    }
    @Override protected void onStop(){
        getSystemService(DisplayManager.class).unregisterDisplayListener(power);
        awake(false);super.onStop();
    }
    @Override protected void onDestroy(){ui.removeCallbacks(dim);super.onDestroy();}
    void updatePower(){
        if(root==null)return;
        Display d=root.getDisplay();
        if(d==null)d=getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        if(d==null)return;
        int state=d.getState();
        boolean quiet=state==Display.STATE_DOZE||state==Display.STATE_DOZE_SUSPEND||
            state==Display.STATE_OFF||!getSystemService(PowerManager.class).isInteractive();
        quietMode(quiet);
    }
    void quietMode(boolean quiet){
        if(root!=null)root.setVisibility(quiet?View.INVISIBLE:View.VISIBLE);
    }
    void setSpeed(int next){
        speed=Math.max(0,Math.min(2,next));
        getSharedPreferences("display",MODE_PRIVATE).edit().putInt("speed",speed).apply();
        bezel.reset();
    }
    void initFace(){
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setDecorFitsSystemWindows(false);
        speed=getSharedPreferences("display",MODE_PRIVATE).getInt("speed",1);
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher()
            .registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
    }
    void back(){if(goBack!=null)goBack.run();else finish();}
    @Override public void onBackPressed(){back();}
    int u(float v){return Math.round(v*unit);}
    private void metrics(){
        Rect size=getWindowManager().getCurrentWindowMetrics().getBounds();
        int diameter=Math.min(size.width(),size.height());
        if(diameter<=0)diameter=getResources().getDisplayMetrics().widthPixels;
        unit=diameter/200f;
        wide=diameter/getResources().getDisplayMetrics().density>=225;
        zoom=Math.max(.96f,Math.min(1.32f,getResources().getConfiguration().fontScale));
        scrollFactor=ViewConfiguration.get(this).getScaledVerticalScrollFactor();
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        if(root==null)return;
        float old=unit,oldZoom=zoom;
        metrics();
        if(old>0&&(unit!=old||zoom!=oldZoom)){
            resize(root,unit/old,zoom/oldZoom);
            applyInsets();
            root.requestLayout();
        }
    }
    // Resize the existing hierarchy so changing the watch type size keeps the draft and scroll state.
    private void resize(View view,float scale,float textScale){
        ViewGroup.LayoutParams lp=view.getLayoutParams();
        if(lp!=null&&scale!=1f){
            if(lp.width>0)lp.width=Math.round(lp.width*scale);
            if(lp.height>0)lp.height=Math.round(lp.height*scale);
            if(lp instanceof ViewGroup.MarginLayoutParams){
                ViewGroup.MarginLayoutParams m=(ViewGroup.MarginLayoutParams)lp;
                m.topMargin=Math.round(m.topMargin*scale);m.leftMargin=Math.round(m.leftMargin*scale);
            }
            view.setMinimumHeight(Math.round(view.getMinimumHeight()*scale));
            view.setPadding(Math.round(view.getPaddingLeft()*scale),Math.round(view.getPaddingTop()*scale),
                Math.round(view.getPaddingRight()*scale),Math.round(view.getPaddingBottom()*scale));
        }
        if(view instanceof TextView){
            TextView t=(TextView)view;
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX,t.getTextSize()*scale*(t==localTime?1f:textScale));
        }else if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)resize(group.getChildAt(i),scale,textScale);
        }
    }
    private void applyInsets(){
        if(localTime!=null)localTime.setVisibility(statusTop>0?View.GONE:View.VISIBLE);
        int top=immersive?0:Math.max(displayTop,statusTop);
        // Stack already has a round-screen top margin. Avoid adding it twice.
        int extra=Math.max(0,top+u(2)-stack.getPaddingTop());
        root.setPadding(0,extra,0,immersive?0:Math.max(bottom,keyboard));
    }
    void immersive(boolean full){
        immersive=full;
        WindowInsetsController controller=getWindow().getInsetsController();
        if(controller!=null){
            if(full)controller.hide(WindowInsets.Type.statusBars());
            else controller.show(WindowInsets.Type.statusBars());
        }
        applyInsets();
    }
    void page(Runnable back){
        goBack=back;edgeDepth=37;bezel.reset();localTime=null;
        metrics();
        root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        scroller=new ScrollView(this);
        scroller.setVerticalScrollBarEnabled(false);scroller.setClipToPadding(false);
        scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
        stack=new LinearLayout(this);stack.setOrientation(LinearLayout.VERTICAL);
        stack.setGravity(Gravity.CENTER_HORIZONTAL);stack.setPadding(0,u(13),0,u(24));
        scroller.addView(stack,new FrameLayout.LayoutParams(-1,-2));
        root.addView(scroller,new FrameLayout.LayoutParams(-1,-1));
        View arc=new View(this){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            final Paint edge=new Paint();
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
                edge.setShader(new LinearGradient(0,0,0,u(edgeDepth),
                    new int[]{Color.BLACK,Color.BLACK,Color.TRANSPARENT},new float[]{0f,0.36f,1f},Shader.TileMode.CLAMP));
            }
            private void fade(Canvas c,int distance){
                edge.setAlpha(Math.min(255,(int)(255f*distance/u(22))));
                c.drawRect(0,0,getWidth(),u(edgeDepth),edge);
            }
            @Override protected void onDraw(Canvas c){
                int range=stack.getHeight()-scroller.getHeight();
                if(range<=u(5))return;
                if(scroller.getScrollY()>0)fade(c,scroller.getScrollY());
                if(scroller.getScrollY()<range){
                    c.save();c.translate(0,getHeight());c.scale(1,-1);
                    fade(c,range-scroller.getScrollY());c.restore();
                }
                float inset=u(3.3f);RectF bounds=new RectF(inset,inset,getWidth()-inset,getHeight()-inset);
                float span=Math.max(8,54f*scroller.getHeight()/stack.getHeight());
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(u(2.2f));paint.setColor(PANEL);c.drawArc(bounds,-27,54,false,paint);
                paint.setColor(MINT);
                c.drawArc(bounds,-27+(54-span)*scroller.getScrollY()/(float)range,span,false,paint);
            }
        };
        arc.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(arc,new FrameLayout.LayoutParams(-1,-1));
        scroller.setOnScrollChangeListener((view,x,y,oldX,oldY)->arc.invalidate());
        stack.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->arc.invalidate());
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(v!=root)return insets;
            statusTop=insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top;
            displayTop=insets.getInsets(WindowInsets.Type.displayCutout()).top;
            bottom=insets.getInsets(WindowInsets.Type.navigationBars()|WindowInsets.Type.displayCutout()).bottom;
            keyboard=insets.getInsets(WindowInsets.Type.ime()).bottom;
            applyInsets();
            return insets;
        });
        setContentView(root);
        if(immersive)immersive(false);else applyInsets();
        updatePower();
        root.requestApplyInsets();
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        awake(false);
    }
    void awake(boolean on){
        ui.removeCallbacks(dim);
        if(on){
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            ui.postDelayed(dim,30000);
        }else dim.run();
    }
    float backEdge(){return 30;}
    private float downX,downY;
    private boolean trackingBack;
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            downX=event.getX();downY=event.getY();trackingBack=unit>0&&downX<u(backEdge());
        }else if(action==MotionEvent.ACTION_CANCEL||event.getPointerCount()>1)trackingBack=false;
        if(trackingBack){
            float dx=event.getX()-downX,dy=Math.abs(event.getY()-downY);
            if(dy>u(24)||dx < -u(8))trackingBack=false;
            else if(action==MotionEvent.ACTION_UP&&dx>u(58)&&dx>dy*2){
                trackingBack=false;
                MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();back();return true;
            }
        }
        return super.dispatchTouchEvent(event);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(scroller!=null&&e.getActionMasked()==MotionEvent.ACTION_SCROLL){
            float v=Bezel.steps(e);
            if(v!=0){
                int dy=bezel.pixels(v,scrollFactor,unit,speed);
                if(dy!=0)scroller.scrollBy(0,dy);
                return true;
            }
        }
        return super.dispatchGenericMotionEvent(e);
    }
    @Override public boolean onKeyDown(int key,KeyEvent event){
        if(scroller!=null&&!(getCurrentFocus() instanceof EditText)&&(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN)){
            scroller.smoothScrollBy(0,(key==KeyEvent.KEYCODE_DPAD_UP?-1:1)*u(32));return true;
        }
        return super.onKeyDown(key,event);
    }
    void add(View v,float width,float height,float gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width<0?-2:u(width),height<0?-2:u(height));
        lp.topMargin=u(gap);lp.gravity=Gravity.CENTER_HORIZONTAL;stack.addView(v,lp);
    }
    <T extends TextView> T style(T v,float size,int color,boolean medium){
        v.setTextColor(color);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,size*unit*zoom);
        v.setIncludeFontPadding(false);v.setGravity(Gravity.CENTER);
        v.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        v.setLineSpacing(u(1.6f),1.03f);return v;
    }
    TextView label(String text,float size,int color,float width,float gap){
        TextView t=style(new TextView(this),size,color,false);
        t.setText(text); add(t,width,-1,gap);return t;
    }
    TextView title(String s){
        TextView t=label(s,17,TEXT,128,3);t.setTypeface(Typeface.DEFAULT_BOLD);return t;
    }
    TextView note(String s){return label(s,13.5f,SOFT,148,6);}
    TextView paragraph(String s){
        TextView t=label(s,wide?14:15,TEXT,wide?160:150,7);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);t.setLineSpacing(u(3.2f),1.03f);return t;
    }
    void time(){
        TextClock t=style(new TextClock(this),12,SOFT,true);t.setFormat12Hour("h:mm");t.setFormat24Hour("HH:mm");
        localTime=t;t.setTextSize(TypedValue.COMPLEX_UNIT_PX,12*unit);
        t.setLetterSpacing(0.04f);add(t,86,16,0);applyInsets();
    }
    LinearLayout row(float width,float height,float top){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER);r.setOrientation(LinearLayout.HORIZONTAL);
        add(r,width,height,top);return r;
    }
    void brand(String name){
        LinearLayout r=row(140,30,3);
        ImageView m=new ImageView(this);m.setImageResource(R.drawable.mark);
        r.addView(m,u(27),u(27));
        TextView t=style(new TextView(this),name.length()>3?16:20,TEXT,true);
        t.setTypeface(Typeface.DEFAULT_BOLD);t.setText(name);t.setPadding(u(5),0,0,0);
        r.addView(t);
    }
    static GradientDrawable solid(int color,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
    }
    void clickable(View v,int bg,Runnable task){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x50FFFFFF),solid(bg,u(50)),null));
        FrameLayout screen=root;
        v.setClickable(true);v.setFocusable(true);
        v.setOnClickListener(x->{
            if(root==screen&&screen.getVisibility()==View.VISIBLE&&!isFinishing())task.run();
        });
    }
    TextView action(String text,int bg,int fg,int width,int h,int gap,Runnable task){
        TextView t=style(new TextView(this),14,fg,true);t.setText(text);
        t.setMinHeight(Math.max(u(h),Math.round(44*getResources().getDisplayMetrics().density)));
        t.setPadding(u(7),u(6),u(7),u(6));clickable(t,bg,task);add(t,width,-1,gap);return t;
    }
    TextView main(String text,Runnable task){return action(text,MINT,INK,144,44,9,task);}
    TextView alt(String text,Runnable task){return action(text,PANEL,TEXT,140,43,6,task);}
    void link(String text,Runnable task){action(text,Color.BLACK,ICE,136,40,4,task);}
    void symbol(LinearLayout row,int which,String label,int dia,int gap,boolean bright,Runnable run){
        View icon=new View(this){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                float d=getWidth()/48f;c.scale(d,d);
                p.setColor(bright?INK:TEXT);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
                p.setStrokeWidth(2.2f);p.setStyle(Paint.Style.STROKE);
                if(which==MIC){
                    p.setStyle(Paint.Style.FILL);c.drawRoundRect(19,10.5f,29,27,6,6,p);
                    p.setStyle(Paint.Style.STROKE);c.drawArc(15,13,33,31,0,180,false,p);
                    c.drawLine(24,31,24,36,p);c.drawLine(20.5f,36,27.5f,36,p);
                }else if(which==TYPE){
                    c.drawRoundRect(11.5f,15,36.5f,33,4,4,p);c.drawLine(19.5f,28.3f,28.5f,28.3f,p);
                    for(int i=0;i<5;i++){c.drawPoint(16+4*i,20,p);c.drawPoint(16+4*i,24,p);}
                }else if(which==MENU){
                    p.setStyle(Paint.Style.FILL);for(int i=-1;i<=1;i++)c.drawCircle(24+8*i,24,2.35f,p);
                }else if(which==ARROW){
                    c.drawLine(24,34,24,14,p);c.drawLine(14,24,24,14,p);c.drawLine(34,24,24,14,p);
                }else if(which==CHAT){
                    c.drawRoundRect(12,13,36,31,7,7,p);c.drawLine(21,31,16,35,p);c.drawLine(18,22,30,22,p);
                }else if(which==VOICE){
                    for(int i=-2;i<=2;i++){float h=11-3.8f*Math.abs(i);c.drawLine(24+5*i,24-h,24+5*i,24+h,p);}
                }else{p.setStyle(Paint.Style.FILL);c.drawRoundRect(16,16,32,32,3,3,p);}
            }
        };
        icon.setContentDescription(label);clickable(icon,bright?MINT:PANEL,run);
        dia=Math.max(dia,Math.min(50,Math.round(48*getResources().getDisplayMetrics().density/unit)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(u(dia),u(dia));p.leftMargin=u(gap);row.addView(icon,p);
    }
}
