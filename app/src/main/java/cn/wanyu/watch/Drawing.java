package cn.wanyu.watch;

import android.graphics.*;
import org.json.*;
import java.util.*;
import java.util.regex.*;

/** Small, data-only vector renderer. No SVG/XML engine, web view, resource lookups or script evaluation. */
final class Drawing {
    static final int SIZE=1024;
    final Bitmap image;
    final String title;
    final ArtRequest request;
    String saved;
    Drawing(Bitmap image,String title,ArtRequest request){
        this.image=image;this.title=title;this.request=request;
    }
    static Plan.Problem invalid(){return new Plan.Problem("没有收到完整的绘图数据。请简化描述后再试。","art_format",0);}
    static void require(boolean yes)throws Plan.Problem {if(!yes)throw invalid();}
    static Drawing render(String raw,ArtRequest request) throws Plan.Problem{
        require(raw!=null && raw.length()<=16000 && raw.length()>1);
        int start=raw.indexOf('{'),end=raw.lastIndexOf('}');
        require(start>=0 && end>start);
        String source=raw.substring(start,end+1);
        int depth=0;boolean quoted=false;
        for(int i=0;i<source.length();i++){
            char c=source.charAt(i);
            if(quoted&&c=='\\'){i++;continue;}
            if(c=='"'){quoted=!quoted;continue;}
            if(quoted)continue;
            if(c=='{'||c=='[')require(++depth<=6);
            if(c=='}'||c==']')require(--depth>=0);
            if(c=='/'||c=='\'')throw invalid();
        }
        require(!quoted&&depth==0);
        Bitmap image=null;
        try{
            JSONObject art=new JSONObject(source);
            if(art.optBoolean("refused",false))throw new Plan.Problem("无法按这个描述绘制。请更换主题。","art_declined",0);
            JSONArray shapes=art.getJSONArray("shapes");require(shapes.length()>0&&shapes.length()<=128);
            image=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(image);
            canvas.scale(SIZE/256f,SIZE/256f);
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            String bg=art.optString("background","#F2F5F0");
            if(!request.icon && !"transparent".equalsIgnoreCase(bg)){
                tint(paint,bg,0,256);canvas.drawRect(0,0,256,256,paint);
            }
            int good=0;
            for(int i=0;i<shapes.length();i++){
                JSONArray layer=shapes.optJSONArray(i);
                if(layer==null)continue;
                try{
                    drawLayer(canvas,paint,layer);good++;
                }catch(JSONException|Plan.Problem|IllegalArgumentException ignored){
                    // A malformed accent can be omitted, never let it replace the whole design.
                }
            }
            require(good>0&&good*10>=shapes.length()*9);
            int zero=image.getPixel(0,0),diff=0;
            for(int x=5;x<SIZE;x+=13)for(int y=7;y<SIZE;y+=13){
                int px=image.getPixel(x,y);
                if(px!=zero && Color.alpha(px)>16)diff++;
            }
            require(diff>8);
            String title=art.optString("title","").replaceAll("[\\p{Cc}\\p{Cf}]","").trim();
            if(title.length()>28||title.isEmpty())title=request.icon?"我的图标":"我的插画";
            return new Drawing(image,title,request);
        }catch(Plan.Problem x){
            if(image!=null)image.recycle();
            throw x;
        }catch(Exception x){
            if(image!=null)image.recycle();
            throw invalid();
        }
    }
    static int color(String s)throws Exception{
        s=s.trim();if(s.startsWith("#"))s=s.substring(1);
        if(s.length()==3)s=""+s.charAt(0)+s.charAt(0)+s.charAt(1)+s.charAt(1)+s.charAt(2)+s.charAt(2);
        require(s.length()==6||s.length()==8);
        long value=Long.parseLong(s,16);
        return s.length()==8?(int)((value>>>8)|((value&255)<<24)):(int)(value|0xFF000000L);
    }
    static void tint(Paint p,String spec,float top,float bottom)throws Exception {
        String[] colors=spec.split("~",-1);require(colors.length>=1&&colors.length<=3);
        p.setShader(null);
        if(colors.length==1)p.setColor(color(colors[0]));
        else{
            int[] stops=new int[colors.length];
            for(int i=0;i<colors.length;i++)stops[i]=color(colors[i]);
            p.setColor(Color.WHITE);
            p.setShader(new LinearGradient(0,top,0,Math.max(top+0.1f,bottom),stops,null,Shader.TileMode.CLAMP));
        }
    }
    static float n(JSONArray a,int index)throws Exception{
        float x=(float)a.getDouble(index);require(Float.isFinite(x)&&Math.abs(x)<=1024);return x;
    }
    static float pos(JSONArray a,int index)throws Exception{
        float x=n(a,index);require(x>0&&x<=768);return x;
    }
    static void drawLayer(Canvas c,Paint paint,JSONArray a)throws Exception {
        String type=a.getString(0).toLowerCase(Locale.ROOT);
        String color=a.getString(1);
        require(a.length()<=260&&color.length()<=40);
        float width=0;
        Path p=new Path();
        if(type.equals("path")||type.equals("stroke")){
            if(type.equals("stroke")){width=pos(a,2);require(width<=80);}
            path(p,a.getString(width==0?2:3));
        }else if(type.equals("poly")||type.equals("polygon")||type.equals("line")){
            if(type.equals("line")){
                width=pos(a,2);require(width<=80);
                if(a.length()==4){path(p,a.getString(3));}
                else points(p,a,3,false);
            }else points(p,a,2,true);
        }else{
            float x=n(a,2),y=n(a,3);
            switch(type){
                case "circle":p.addCircle(x,y,pos(a,4),Path.Direction.CW);break;
                case "ellipse":
                    float rx=pos(a,4),ry=pos(a,5);
                    p.addOval(x-rx,y-ry,x+rx,y+ry,Path.Direction.CW);
                    if(a.length()>6){Matrix m=new Matrix();m.setRotate(n(a,6),x,y);p.transform(m);}
                    break;
                case "rect":
                    float w=pos(a,4),h=pos(a,5),rad=a.length()>6?Math.max(0,n(a,6)):0;
                    p.addRoundRect(x,y,x+w,y+h,rad,rad,Path.Direction.CW);break;
                case "star":
                    float outer=pos(a,4),inner=pos(a,5);
                    int count=a.length()>6?(int)n(a,6):5;require(count>=3&&count<=32);
                    double rot=Math.toRadians(a.length()>7?n(a,7):0)-Math.PI/2;
                    for(int i=0;i<count*2;i++){
                        float r=i%2==0?outer:inner;
                        double angle=rot+i*Math.PI/count;
                        float u=x+(float)Math.cos(angle)*r,v=y+(float)Math.sin(angle)*r;
                        if(i==0)p.moveTo(u,v);else p.lineTo(u,v);
                    }
                    p.close();break;
                default:throw invalid();
            }
        }
        RectF bounds=new RectF();p.computeBounds(bounds,true);
        require(bounds.right>=0&&bounds.bottom>=0&&bounds.top<=256&&bounds.left<=256);
        require(bounds.width()>0||bounds.height()>0);
        paint.setStyle(width>0?Paint.Style.STROKE:Paint.Style.FILL);
        paint.setStrokeWidth(width);
        tint(paint,color,bounds.top,bounds.bottom);
        c.drawPath(p,paint);
    }
    static void points(Path path,JSONArray a,int start,boolean close)throws Exception{
        require((a.length()-start)%2==0&&a.length()-start>=(close?6:4));
        path.moveTo(n(a,start),n(a,start+1));
        for(int i=start+2;i<a.length();i+=2)path.lineTo(n(a,i),n(a,i+1));
        if(close)path.close();
    }

    private static final Pattern TOKEN=Pattern.compile("[a-zA-Z]|[-+]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[Ee][-+]?[0-9]+)?");
    static void path(Path p,String d)throws Exception{
        require(d.length()<=4000&&!d.isEmpty());
        Matcher m=TOKEN.matcher(d);
        ArrayList<String> list=new ArrayList<>();int last=0;
        while(m.find()){
            require(d.substring(last,m.start()).matches("[,\\s]*")&&list.size()<960);
            list.add(m.group());last=m.end();
        }
        require(last>0&&d.substring(last).matches("[,\\s]*")&&list.get(0).equalsIgnoreCase("M"));
        int k=0;char cmd=0,prev=0;float x=0,y=0,sx=0,sy=0,cx=0,cy=0;int segments=0;
        while(k<list.size()){
            require(++segments<=190);
            char ch=list.get(k).charAt(0);
            if(Character.isLetter(ch)){cmd=ch;k++;}
            char op=Character.toUpperCase(cmd);
            if(op=='Z'){
                p.close();x=sx;y=sy;cmd=0;prev=op;continue;
            }
            int count;
            switch(op){
                case 'H':case 'V':count=1;break;
                case 'M':case 'L':case 'T':count=2;break;
                case 'Q':case 'S':count=4;break;
                case 'C':count=6;break;
                default:throw invalid();
            }
            require(k+count<=list.size());
            float[] v=new float[count];boolean rel=Character.isLowerCase(cmd);
            for(int j=0;j<count;j++){
                v[j]=Float.parseFloat(list.get(k++));
                if(rel)v[j]+=(op=='V'||j%2==1)?y:x;
                require(Float.isFinite(v[j])&&Math.abs(v[j])<=1024);
            }
            float ex=op=='V'?x:v[Math.max(0,count-2)],ey=op=='H'?y:v[count-1];
            switch(op){
                case 'M':p.moveTo(ex,ey);sx=ex;sy=ey;cmd=rel?'l':'L';break;
                case 'L':case 'H':case 'V':p.lineTo(ex,ey);break;
                case 'Q':cx=v[0];cy=v[1];p.quadTo(cx,cy,ex,ey);break;
                case 'T':
                    boolean q=prev=='Q'||prev=='T';cx=q?2*x-cx:x;cy=q?2*y-cy:y;
                    require(Math.abs(cx)<=1024&&Math.abs(cy)<=1024);p.quadTo(cx,cy,ex,ey);break;
                case 'C':cx=v[2];cy=v[3];p.cubicTo(v[0],v[1],cx,cy,ex,ey);break;
                case 'S':boolean s=prev=='S'||prev=='C';p.cubicTo(s?2*x-cx:x,s?2*y-cy:y,v[0],v[1],ex,ey);cx=v[0];cy=v[1];break;
            }
            x=ex;y=ey;prev=op;
        }
    }
}
