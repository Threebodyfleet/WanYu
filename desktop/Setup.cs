using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Diagnostics;
using System.Threading.Tasks;
using System.Windows.Forms;
using System.IO;
using System.Runtime.InteropServices;

namespace WanYu {
    static class Theme {
        public static Color Ink=Color.FromArgb(13,39,34),Muted=Color.FromArgb(79,100,96),Mint=Color.FromArgb(173,245,213),Dark=Color.FromArgb(9,31,27);
        public static Font Font(float size,bool bold=false){return new Font("Microsoft YaHei UI",size,bold?FontStyle.Bold:FontStyle.Regular,GraphicsUnit.Pixel);}
        public static GraphicsPath Capsule(float x,float y,float w,float h,float radius) {
            GraphicsPath p=new GraphicsPath();float d=radius*2;
            p.AddArc(x,y,d,d,180,90);p.AddArc(x+w-d,y,d,d,270,90);
            p.AddArc(x+w-d,y+h-d,d,d,0,90);p.AddArc(x,y+h-d,d,d,90,90);p.CloseFigure();return p;
        }
        public static void Pill(Graphics g,Color c,float x,float y,float w,float h,float r){
            using(var p=Capsule(x,y,w,h,r))using(var b=new SolidBrush(c))g.FillPath(b,p);
        }
        public static void Text(Graphics g,string text,float size,Color c,float x,float y,float w,float h,bool bold=false,bool center=false){
            using(var f=Font(size,bold))using(var b=new SolidBrush(c))
            using(var fmt=new StringFormat{LineAlignment=StringAlignment.Center,Alignment=center?StringAlignment.Center:StringAlignment.Near})
                g.DrawString(text,f,b,new RectangleF(x,y,w,h),fmt);
        }
        public static void Mark(Graphics g,float x,float y,float d){
            var saved=g.Save();g.TranslateTransform(x,y);g.ScaleTransform(d/108f,d/108f);
            using(var b=new SolidBrush(Color.FromArgb(14,41,36)))g.FillEllipse(b,0,0,108,108);
            using(var b=new SolidBrush(Mint)){
                g.FillEllipse(b,16,19,76,66);
                g.FillPolygon(b,new[]{new PointF(31,71),new PointF(27,93),new PointF(53,81)});
            }
            using(var p=new Pen(Ink,6.5f)){
                p.StartCap=LineCap.Round;p.EndCap=LineCap.Round;
                float[] heights={3,10,17,8,3};
                for(int i=0;i<5;i++)g.DrawLine(p,33+10.5f*i,52-heights[i],33+10.5f*i,52+heights[i]);
            }
            g.Restore(saved);
        }
        public static void Dial(Graphics g,float x,float y,float d,int mode){
            var save=g.Save();g.TranslateTransform(x,y);g.ScaleTransform(d/200f,d/200f);
            g.SmoothingMode=SmoothingMode.AntiAlias;
            using(var b=new LinearGradientBrush(new Rectangle(-12,-12,224,224),Color.FromArgb(118,154,147),Color.FromArgb(27,46,42),55f))g.FillEllipse(b,-13,-13,226,226);
            using(var b=new SolidBrush(Color.FromArgb(28,44,41)))g.FillEllipse(b,-11,-11,222,222);
            using(var p=new Pen(Color.FromArgb(92,118,112),0.92f)){
                for(int i=0;i<60;i++){
                    double t=i*Math.PI/30;float dx=(float)Math.Cos(t),dy=(float)Math.Sin(t),edge=(i%5==0)?108:106;
                    g.DrawLine(p,100+102*dx,100+102*dy,100+edge*dx,100+edge*dy);
                }
            }
            g.FillEllipse(Brushes.Black,0,0,200,200);
            Color gray=Color.FromArgb(182,199,195),panel=Color.FromArgb(32,40,39);
            Text(g,"10:08",11.8f,gray,0,12,200,16,false,true);
            if(mode==2) {
                Text(g,"电脑核对码",13,gray,0,35,200,19,false,true);
                Text(g,"A 7 C 2",26,Mint,0,55,200,35,true,true);
                Text(g,"与电脑一致再继续",12.5f,gray,0,94,200,17,false,true);
                Pill(g,Color.White,20,120,160,39,19);
                Text(g,"Continue with ChatGPT",11,Ink,20,120,160,39,true,true);
            }else{
                Mark(g,62,33,27); Text(g,"腕语",19,Color.White,92,32,68,28,true);
                if(mode==1){
                    Text(g,"尚未连接 ChatGPT",12,gray,0,63,200,16,false,true);
                    Pill(g,Mint,28,85,144,44,22);Text(g,"连接账号",14,Ink,28,85,144,44,true,true);
                    Pill(g,panel,40,134,120,42,21);Text(g,"本地体验",14,Color.White,40,134,120,42,false,true);
                }else{
                    Pill(g,panel,15,77,46,46,23);Pill(g,panel,139,77,46,46,23);Pill(g,Mint,68,68,64,64,32);
                    using(var p=new Pen(Color.White,1.8f)){
                        using(var border=Capsule(26,91,24,18,4))g.DrawPath(p,border);
                        g.DrawLine(p,33,104,43,104);
                        for(int j=0;j<2;j++)for(int i=0;i<5;i++)g.FillEllipse(Brushes.White,29+4*i,95+4*j,2,2);
                        for(int j=-1;j<=1;j++)g.FillEllipse(Brushes.White,160+8*j,98,4,4);
                    }
                    Pill(g,Ink,93.5f,82,13,22,6.5f);
                    using(var p=new Pen(Ink,3f)){
                        p.StartCap=p.EndCap=LineCap.Round;g.DrawArc(p,88,85,24,24,0,180);
                        g.DrawLine(p,100,109,100,116);g.DrawLine(p,95,116,105,116);
                    }
                    Pill(g,Color.FromArgb(36,38,52),42,138,116,43,21);
                    Pill(g,Color.FromArgb(65,58,112),69,149,23,20,4);
                    g.FillEllipse(Brushes.PeachPuff,80,152,6,6);
                    g.FillPolygon(Brushes.LightSteelBlue,new[]{new PointF(69,164),new PointF(76,155),new PointF(88,169),new PointF(71,169)});
                    g.FillPolygon(Brushes.Aquamarine,new[]{new PointF(75,169),new PointF(85,160),new PointF(92,164),new PointF(91,169)});
                    Text(g,"画图",14,Color.White,96,138,42,43,true,true);
                }
            }
            g.Restore(save);
        }
    }
    sealed class Primary : Button {
        public Primary(){FlatStyle=FlatStyle.Flat;FlatAppearance.BorderSize=0;Cursor=Cursors.Hand;TabStop=true;UseVisualStyleBackColor=false;}
        protected override void OnPaint(PaintEventArgs e){
            Graphics g=e.Graphics;g.SmoothingMode=SmoothingMode.AntiAlias;g.Clear(Parent.BackColor);
            Color fill=!Enabled?Color.FromArgb(94,118,111):(ClientRectangle.Contains(PointToClient(Cursor.Position))?Color.FromArgb(25,80,64):Theme.Dark);
            Theme.Pill(g,fill,0,0,Width,Height,12);Theme.Text(g,Text,16,Color.White,0,0,Width,Height,true,true);
            if(Focused&&ShowFocusCues)ControlPaint.DrawFocusRectangle(g,new Rectangle(8,5,Width-16,Height-10),Color.White,fill);
        }
    }
    sealed class Setup : Form {
        readonly Installer installer=new Installer();
        Bridge bridge;
        Primary primary;
        Label status;
        Button back,skip;
        CheckBox terms;
        TextBox address,pin;
        string paired="",connected="";
        int stage;
        bool busy,finished;
        const int LeftEdge=327;
        [DllImport("user32.dll",CharSet=CharSet.Unicode)]
        static extern IntPtr SendMessage(IntPtr hwnd,int msg,IntPtr wParam,string text);
        public Setup(){
            Text="腕语 1.2  ·  Galaxy Watch 安装助手";ClientSize=new Size(824,590);
            Icon=Icon.ExtractAssociatedIcon(Application.ExecutablePath);
            FormBorderStyle=FormBorderStyle.FixedSingle;MaximizeBox=false;StartPosition=FormStartPosition.CenterScreen;
            AutoScaleMode=AutoScaleMode.None;DoubleBuffered=true;BackColor=Color.FromArgb(249,251,250);
            Font=Theme.Font(14);Render(0);
        }
        Label LabelAt(string text,int x,int y,int w,int h,float size,Color color,bool bold=false){
            var label=new Label{Text=text,Location=new Point(x,y),Size=new Size(w,h),Font=Theme.Font(size,bold),
                ForeColor=color,TextAlign=ContentAlignment.MiddleLeft,UseMnemonic=false,BackColor=BackColor};
            Controls.Add(label);return label;
        }
        Button Link(string text,int x,int y,int w,Action act){
            var b=new Button{Text=text,Location=new Point(x,y),Size=new Size(w,32),FlatStyle=FlatStyle.Flat,ForeColor=Color.FromArgb(22,105,83),
                BackColor=BackColor,Cursor=Cursors.Hand,TextAlign=ContentAlignment.MiddleLeft,Font=Theme.Font(13.5f,true),TabStop=true};
            b.FlatAppearance.BorderSize=0;b.FlatAppearance.MouseOverBackColor=Color.FromArgb(233,244,240);
            b.Click+=(sender,e)=>act();Controls.Add(b);return b;
        }
        TextBox Box(int x,int y,int w,string prompt,bool secret=false){
            var p=new Panel{Location=new Point(x,y),Size=new Size(w,46),BackColor=Color.White};
            p.Paint+=(sender,e)=>{using(var pen=new Pen(Color.FromArgb(171,193,186)))e.Graphics.DrawRectangle(pen,0,0,p.Width-1,p.Height-1);};
            var field=new TextBox{Location=new Point(11,10),Size=new Size(w-22,32),Font=Theme.Font(17),BorderStyle=BorderStyle.None,
                ForeColor=Theme.Ink,UseSystemPasswordChar=secret,MaxLength=secret?6:30};
            p.Controls.Add(field);Controls.Add(p);SendMessage(field.Handle,0x1501,(IntPtr)1,prompt);return field;
        }
        void OpenPage(string url){try{Process.Start(new ProcessStartInfo(url){UseShellExecute=true});}catch{Report("请在浏览器打开 "+url,true);}}
        protected override void OnPaint(PaintEventArgs e){
            base.OnPaint(e);Graphics g=e.Graphics;
            g.SmoothingMode=SmoothingMode.AntiAlias;
            using(var b=new SolidBrush(Theme.Dark))g.FillRectangle(b,0,0,286,Height);
            Theme.Mark(g,21,21,42);Theme.Text(g,"腕语",21,Color.White,68,21,90,41,true);
            Theme.Text(g,"GALAXY WATCH   /   ONE UI 8+",11.4f,Theme.Mint,29,70,230,20,true);
            Theme.Dial(g,45,124,196,finished?0:(stage==2?1:0));
            string[] leftTitles={"打开无线调试","用连接端口安装","用浏览器授权","完成设置"};
            string[] tips={
                "在「设置 → 关于手表 → 软件信息」中，连续点 5 次软件版本。\n\n在开发者选项打开 ADB 调试和无线调试，再点「配对新设备」。",
                "回到「无线调试」主页，找到 IP 地址和端口。\n\n这里的端口通常与配对页面不同。请以手表当前显示为准。",
                "点击右侧按钮，核对助手和表上的四位字符，再在手表确认。\n\n账号密码只在官方登录页输入。助手不会要求 API Key。",
                "关闭手表的无线调试和 ADB 调试。之后可以断开电脑。\n\n打开腕语，轻点麦克风或键盘提问，转动表圈阅读。"};
            int ix=finished?3:stage;
            Theme.Text(g,leftTitles[ix],18,Theme.Mint,25,364,240,28,true);
            using(var f=Theme.Font(14))using(var b=new SolidBrush(Color.FromArgb(215,231,224)))
                g.DrawString(tips[ix],f,b,new RectangleF(26,406,236,154));
            for(int i=0;i<3;i++){
                int x=LeftEdge+i*157;
                Theme.Pill(g,i<=stage?Color.FromArgb(39,127,99):Color.FromArgb(218,228,224),x,32,146,4,2);
                Theme.Text(g,new[]{"01   配对","02   安装","03   登录"}[i],13f,i<=stage?Theme.Ink:Theme.Muted,x,44,145,28,i==stage);
            }
        }
        internal void Render(int n){
            stage=n;SuspendLayout();AcceptButton=null;
            while(Controls.Count>0)Controls[0].Dispose();
            address=pin=null;back=skip=null;terms=null;
            string[] heading={"与手表配对","安装腕语","连接 ChatGPT","腕语已就绪"};
            string[] desc={
                "电脑和手表连接同一 Wi-Fi。请填写手表「配对新设备」页面显示的信息，并保持该页面打开。",
                "填写手表「无线调试」主页上的地址和端口。从 1.0 或 1.1 升级请点「安装到手表」，保留原有登录。",
                "使用现有账号和可用的套餐额度。登录需要手表能直接访问 OpenAI，且账号及所在地区支持此功能。",
                "已完成授权。现在关闭手表的调试开关，即可在手表上独立发起新对话。"};
            int s=finished?3:n;
            LabelAt(heading[s],LeftEdge,89,460,43,28,Theme.Ink,true);
            LabelAt(desc[s],LeftEdge,142,454,62,15,Theme.Muted);
            if(n<2){
                LabelAt(n==0?"配对地址和端口":"连接地址和端口",LeftEdge,218,300,27,14,Theme.Ink,true);
                address=Box(LeftEdge,252,n==0?293:458,n==0?"192.168.1.8:37123":"192.168.1.8:40151");
                if(n==0){
                    LabelAt("六位配对码",638,218,148,27,14,Theme.Ink,true);
                    pin=Box(638,252,147,"配对码",true);
                }else if(connected!="")address.Text=connected;
                else if(paired!=""){address.Text=paired.Split(':')[0]+":";address.SelectionStart=address.Text.Length;}
                terms=new CheckBox{Text="同意使用 Google Android SDK 平台工具",Location=new Point(LeftEdge,312),Size=new Size(335,30),
                    Font=Theme.Font(13.5f),ForeColor=Theme.Ink,Checked=n==1&&paired!=""};
                Controls.Add(terms);Link("工具及条款 ↗",665,312,119,()=>OpenPage(Installer.Terms));
                LabelAt("首次使用会从 Google 下载并校验约 8 MB 的 ADB 工具。",LeftEdge,344,458,24,12.5f,Theme.Muted);
            }else{
                LabelAt(finished?"接下来可以试试":"登录前请注意",LeftEdge,222,446,30,16,Theme.Ink,true);
                LabelAt(finished?"说一句「为什么白天也能看见月亮？」\n确认文字后发送，再用表圈向下翻阅。":
                    "•  使用 ChatGPT 套餐，不同步原有聊天记录。\n•  不提供地区访问服务。中国大陆暂不在支持名单内。\n•  也可在表上选择「本地体验」，无需授权。",LeftEdge,254,464,86,14,Theme.Muted);
                Link("管理 ChatGPT 用量 ↗",LeftEdge-4,338,199,()=>OpenPage("https://chatgpt.com/settings/usage"));
                Link("支持的地区 ↗",545,338,150,()=>OpenPage("https://help.openai.com/en/articles/7947663"));
            }
            primary=new Primary{Location=new Point(LeftEdge,384),Size=new Size(458,52),
                Text=new[]{"配对手表","安装到手表","Continue with ChatGPT","断开并完成"}[s]};
            primary.Click+=async(sender,e)=>await Go();Controls.Add(primary);AcceptButton=primary;
            status=LabelAt("",LeftEdge,443,459,63,14,Theme.Muted);
            if(n==0)skip=Link("已配对，直接安装 →",LeftEdge-4,526,220,()=>Render(1));
            if(n==1){
                back=Link("← 重新配对",LeftEdge-4,526,145,()=>Render(0));
                skip=Link("腕语已安装，仅登录 →",585,526,204,async()=>await Go(true));
            }
            if(n==2&&!finished){
                back=Link("← 返回安装",LeftEdge-4,526,145,()=>Render(1));
                skip=Link("完成安装，断开连接",600,526,188,()=>Close());
            }
            ResumeLayout();Invalidate();if(address!=null)ActiveControl=address;
        }
        void Report(string text,bool error=false){
            if(IsDisposed||Disposing||!IsHandleCreated)return;
            if(InvokeRequired){try{BeginInvoke((Action)(()=>Report(text,error)));}catch(InvalidOperationException){}return;}
            status.ForeColor=error?Color.FromArgb(166,57,42):Color.FromArgb(12,109,81);
            status.Text=text;
        }
        void Busy(bool value){
            busy=value;primary.Enabled=!value;
            foreach(Control c in new Control[]{address,pin,back,skip,terms})if(c!=null)c.Enabled=!value;
        }
        async Task Go(bool loginOnly=false){
            if(busy)return;
            if(finished){Close();return;}
            Busy(true);
            try{
                Action<string> update=t=>Report(t);
                if(stage<2){
                    if(!terms.Checked)throw new Exception("请先查看并确认平台工具条款。");
                    string target=Installer.Address(address.Text);
                    string digits=stage==0?pin.Text.Trim():"";
                    if(stage==0&&digits.Length!=6)throw new Exception("请填写手表显示的六位配对码。");
                    if(stage==1&&target==paired)throw new Exception("请使用无线调试主页端口。刚才的端口仅用于配对。");
                    int step=stage;
                    Report("正在准备调试工具…");
                    await Task.Run(()=>{
                        installer.Prepare(update);
                        if(step==0){update("正在与手表配对…");installer.Pair(target,digits);}
                        else{
                            update("正在连接并确认设备类型…");installer.Connect(target);
                            if(!loginOnly){update("正在安装腕语，请保持手表亮屏…");installer.Install(target);}
                        }
                    });
                    if(IsDisposed)return;
                    if(step==0){paired=target;Render(1);Report("配对成功。请返回无线调试主页，填写连接端口。");}
                    else{connected=target;Render(2);Report(loginOnly?"已连接手表。":"腕语 1.2 已安装。手表已登录时，点下方「完成安装，断开连接」即可。");}
                }else{
                    Report("正在准备本机登录窗口…");
                    using(Bridge b=new Bridge()){
                        bridge=b;
                        string outcome=await Task.Run(()=>installer.SignIn(connected,b,update));
                        if(IsDisposed)return;
                        if(outcome=="OK"){finished=true;Render(2);Report("授权成功。请以手表显示的模型和可用用量为准。");}
                        else if(outcome=="SCOPE")Report("已登录，但账号未授权使用套餐。请检查授权选项和资格。",true);
                        else Report("授权未完成，请查看手表提示。",true);
                    }
                }
            }catch(Exception x){
                Report(x.Message,true);
            }finally{
                bridge=null;
                if(!IsDisposed)Busy(false);
            }
        }
        protected override void OnFormClosing(FormClosingEventArgs e){
            if(bridge!=null)bridge.Dispose();
            if(connected!="")installer.Disconnect(connected);
            base.OnFormClosing(e);
        }
    }
    static class Program {
        [STAThread] static void Main(){
            Application.EnableVisualStyles();Application.SetCompatibleTextRenderingDefault(false);
            Application.Run(new Setup());
        }
    }
}
