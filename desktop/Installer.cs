using System;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Net;
using System.Reflection;
using System.Collections.Generic;
using System.Security.Cryptography;
using System.Text.RegularExpressions;
using System.Text;

namespace WanYu {
    sealed class Installer {
        public const string Download="https://dl.google.com/android/repository/platform-tools_r37.0.4-win.zip";
        public const string Terms="https://developer.android.com/tools/releases/platform-tools";
        const string ZipHash="03970B47FA3FA4115287C1ED1A47226BBEE4D7AF467ABF42B31DDCDBAC02722A";
        static readonly string[] Names={"adb.exe","AdbWinApi.dll","AdbWinUsbApi.dll"};
        static readonly string[] Hashes={"850DE62FF164027A78F23F4FF3E38B1C0B697D84B3271E72F27C345AAC02BB5A",
            "440711D973A1BEC0AA50BA6CC9092C6B20FCC9CABBD96774630EF1EAA3F93E9F",
            "FBDD4B8E9646DF7C8BFBEFAE742727FEB0EC23A364C33885DE62DAB86AF902A5"};
        readonly string storage = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"WanYu","platform-tools-37.0.4");
        string tools;
        public static string Address(string input) {
            string s=input.Trim().Replace('：',':');
            if(!Regex.IsMatch(s,@"\A[0-9]{1,3}(\.[0-9]{1,3}){3}:[0-9]{1,5}\z"))
                throw new Exception("请输入手表显示的完整 IPv4 地址和端口，如 192.168.1.8:37123。");
            string[] parts=s.Split(':');int port=int.Parse(parts[1]);
            foreach(string n in parts[0].Split('.'))if(int.Parse(n)>255||n!=int.Parse(n).ToString())throw new Exception("请核对手表 IP 地址。");
            byte[] b=IPAddress.Parse(parts[0]).GetAddressBytes();
            if(port<1||port>65535||!(b[0]==10||(b[0]==192&&b[1]==168)||(b[0]==172&&b[1]>=16&&b[1]<=31)||(b[0]==169&&b[1]==254)))
                throw new Exception("请输入同一局域网下的手表地址和端口。");
            return parts[0]+":"+port;
        }
        static string Digest(string path){
            using(var f=File.OpenRead(path))using(var sha=SHA256.Create())
                return BitConverter.ToString(sha.ComputeHash(f)).Replace("-","");
        }
        static bool Ready(string folder){
            try{
                for(int i=0;i<Names.Length;i++){
                    string path=Path.Combine(folder,Names[i]);
                    if(!File.Exists(path)||Digest(path)!=Hashes[i])return false;
                }
                return true;
            }catch{return false;}
        }
        public void Prepare(Action<string> status){
            if(tools!=null&&Ready(tools))return;
            var options=new List<string>{storage,Path.Combine(AppDomain.CurrentDomain.BaseDirectory,"platform-tools")};
            foreach(string key in new[]{"ANDROID_HOME","ANDROID_SDK_ROOT"}){
                string sdk=Environment.GetEnvironmentVariable(key);
                if(!String.IsNullOrEmpty(sdk))options.Add(Path.Combine(sdk,"platform-tools"));
            }
            foreach(string option in options)if(Ready(option)){tools=option;return;}
            Directory.CreateDirectory(storage);
            string zip=Path.Combine(storage,"tools-"+Guid.NewGuid().ToString("N")+".zip");
            try{
                status("正在从 Google 下载 Android 调试工具，约 8 MB…");
                ServicePointManager.SecurityProtocol=SecurityProtocolType.Tls12;
                using(var client=new WebClient())client.DownloadFile(Download,zip);
                status("正在验证 Google 工具包的 SHA-256 校验值…");
                if(!Digest(zip).Equals(ZipHash))throw new Exception("下载的工具包校验失败，已停止安装。");
                using(var archive=ZipFile.OpenRead(zip)){
                    foreach(string entry in new string[]{"adb.exe","AdbWinApi.dll","AdbWinUsbApi.dll","NOTICE.txt"}){
                        var file=archive.GetEntry("platform-tools/"+entry);
                        if(file==null)throw new Exception("工具包不完整，请重试。");
                        file.ExtractToFile(Path.Combine(storage,entry),true);
                    }
                }
                if(!Ready(storage))throw new Exception("调试工具校验不符，已停止安装。");
                tools=storage;
            }catch(WebException){throw new Exception("未下载到 Google 调试工具。请检查网络，或按说明将 platform-tools 文件夹放到助手旁。");}
            finally{if(File.Exists(zip))File.Delete(zip);}
        }
        string Adb(string arguments,string input=null,int timeout=32000){
            if(tools==null)throw new Exception("请先连接手表。");
            var start=new ProcessStartInfo(Path.Combine(tools,"adb.exe"),arguments);
            start.UseShellExecute=false;start.CreateNoWindow=true;
            start.RedirectStandardOutput=true;start.RedirectStandardError=true;
            start.RedirectStandardInput=true;start.WorkingDirectory=tools;
            start.StandardOutputEncoding=Encoding.UTF8;start.StandardErrorEncoding=Encoding.UTF8;
            using(var p=Process.Start(start)){
                var stdout=p.StandardOutput.ReadToEndAsync();var stderr=p.StandardError.ReadToEndAsync();
                if(input!=null)p.StandardInput.WriteLine(input);
                p.StandardInput.Close();
                if(!p.WaitForExit(timeout)){
                    try{p.Kill();}catch{}
                    throw new Exception("连接超时。请点亮手表，确认 Wi-Fi、调试开关和端口。");
                }
                string all=(stdout.Result+"\n"+stderr.Result).Trim();
                if(p.ExitCode!=0){
                    if(all.Contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE"))throw new Exception("已装版本的签名不同。为保留数据，助手未覆盖旧版。");
                    if(all.Contains("INSTALL_FAILED_USER_RESTRICTED"))throw new Exception("手表限制了安装。请检查设备提示或管理政策。");
                    if(all.Contains("INSTALL_FAILED_OLDER_SDK"))throw new Exception("手表系统版本太低。");
                    if(arguments.StartsWith("pair "))throw new Exception("配对失败。请保持配对码页面打开，重填该页的端口和六位码。");
                    throw new Exception("手表未响应。请检查无线调试连接端口、授权提示和同一 Wi-Fi。");
                }
                return all;
            }
        }
        public void Pair(string address,string code){
            if(!Regex.IsMatch(code,@"\A[0-9]{6}\z"))throw new Exception("请输入手表显示的六位配对码。");
            string result=Adb("pair "+Address(address),code);
            if(result.IndexOf("Successfully paired",StringComparison.OrdinalIgnoreCase)<0)
                throw new Exception("配对未成功。请重新打开手表的「配对新设备」页面。");
        }
        string Select(string address){return "-s "+Address(address)+" ";}
        public void Connect(string address){
            string result=Adb("connect "+Address(address));
            if(result.IndexOf("connected to",StringComparison.OrdinalIgnoreCase)<0)
                throw new Exception("连接失败。请用「无线调试」主页端口，确认已配对且网络未隔离。");
            string features=Adb(Select(address)+"shell pm list features");
            if(!Regex.IsMatch(features,@"(?m)^feature:android\.hardware\.type\.watch\s*$"))
                throw new Exception("所选设备未声明为手表，已停止安装。请核对地址。");
        }
        public static void WriteApk(string path){
            using(var input=Assembly.GetExecutingAssembly().GetManifestResourceStream("WanYu.apk"))
            using(var output=File.Open(path,FileMode.CreateNew,FileAccess.Write,FileShare.None)){
                if(input==null)throw new Exception("安装包丢失，请重新下载助手。");
                input.CopyTo(output);
            }
        }
        public void Install(string address){
            string file=Path.Combine(storage,"WanYu-"+Guid.NewGuid().ToString("N")+".apk");
            Directory.CreateDirectory(storage);
            try{
                WriteApk(file);
                string result=Adb(Select(address)+"install -r \""+file+"\"",null,90000);
                if(!result.Contains("Success"))throw new Exception("安装未完成，请查看手表提示。");
            }finally{if(File.Exists(file))File.Delete(file);}
            Start(address,"");
        }
        void Start(string address,string extras){
            string r=Adb(Select(address)+"shell am start -W -n cn.wanyu.watch/.MainActivity"+extras);
            if(r.Contains("Error:")||r.Contains("Exception"))throw new Exception("无法启动腕语，请点亮手表后重试。");
        }
        public string SignIn(string address,Bridge bridge,Action<string> status){
            int dp;
            string s=Select(address);
            string ret=Adb(s+"reverse --no-rebind tcp:0 tcp:"+bridge.WatchEnd);
            if(!int.TryParse(ret.Split('\n')[0].Trim(),out dp)||dp<1024||dp>65535)
                throw new Exception("登录通道未建立，请断开后重新连接手表。");
            try{
                Start(address," --ei watchPort "+dp+" --ei browserPort "+bridge.BrowserPort+" --es ticket "+bridge.Ticket);
                status("核对码    "+bridge.Match+"     请在表上核对后点 Continue with ChatGPT。");
                return bridge.Exchange(url=>{Process.Start(new ProcessStartInfo(url){UseShellExecute=true});},status);
            }finally{
                try{Adb(s+"reverse --remove tcp:"+dp,null,6000);}catch{}
            }
        }
        public void Disconnect(string address){try{Adb("disconnect "+Address(address),null,5000);}catch{}}
    }
}
