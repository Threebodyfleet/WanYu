using System;
using System.Drawing;
using System.Drawing.Imaging;
using System.Drawing.Drawing2D;
using System.IO;
using System.Windows.Forms;
namespace WanYu {
    class RenderTest {
        [STAThread] static void Main(string[] args){
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            using(var bitmap=new Bitmap(64,64)){
                using(var g=Graphics.FromImage(bitmap)){g.SmoothingMode=SmoothingMode.AntiAlias;Theme.Mark(g,0,0,64);}
                using(var icon=Icon.FromHandle(bitmap.GetHicon()))using(var stream=File.Create(args[0]))icon.Save(stream);
            }
            using(var setup=new Setup()){
                setup.ShowInTaskbar=false;setup.Opacity=0;setup.StartPosition=FormStartPosition.Manual;
                setup.Location=new Point(-4000,-4000);setup.Show();
                for(int i=0;i<3;i++){
                    setup.Render(i);Application.DoEvents();
                    using(var image=new Bitmap(setup.Width,setup.Height)){
                        setup.DrawToBitmap(image,new Rectangle(0,0,setup.Width,setup.Height));
                        image.Save(Path.Combine(args[1],"step"+i+".png"),ImageFormat.Png);
                    }
                }
            }
        }
    }
}
