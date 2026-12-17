using System;
using System.IO;
using System.Text;
using System.Net;
using System.Net.Sockets;
using System.Threading;
using System.Diagnostics;
using System.Security.Cryptography;
using System.Collections.Specialized;
using System.Text.RegularExpressions;
using System.Web;

namespace WanYu {
    // The browser gets an ordinary loopback callback. Only a one-time authorization
    // code goes back down the paired ADB reverse tunnel. PKCE stays on the watch.
    sealed class Bridge : IDisposable {
        public readonly string Ticket;
        public readonly TcpListener Tunnel, Browser;
        public readonly int WatchEnd, BrowserPort;
        public string Match { get { return Ticket.Substring(0,4).ToUpperInvariant(); } }
        volatile bool closed;
        TcpClient watch;
        static TcpListener Listen() {
            var l = new TcpListener(IPAddress.Loopback,0);
            l.ExclusiveAddressUse = true;
            l.Start(5);
            return l;
        }
        public Bridge(){
            byte[] bytes = new byte[20];
            using(var rng=RandomNumberGenerator.Create()) rng.GetBytes(bytes);
            Ticket=BitConverter.ToString(bytes).Replace("-","").ToLowerInvariant();
            Tunnel=Listen(); Browser=Listen();
            WatchEnd=((IPEndPoint)Tunnel.LocalEndpoint).Port;
            BrowserPort=((IPEndPoint)Browser.LocalEndpoint).Port;
        }
        public static string Line(Stream s,int max) {
            using(var bytes=new MemoryStream()){
                for(int n=0;n<=max;n++){
                    int c=s.ReadByte();
                    if(c<0)throw new EndOfStreamException("手表已断开，请重试。");
                    if(c=='\n')return Encoding.UTF8.GetString(bytes.ToArray()).TrimEnd('\r');
                    bytes.WriteByte((byte)c);
                }
            }
            throw new InvalidDataException("消息超长。");
        }
        public static void Send(Stream s, string content){
            byte[] buf=Encoding.UTF8.GetBytes(content);
            s.Write(buf,0,buf.Length);s.Flush();
        }
        public static string Validate(string url,int port){
            Uri u;
            if(!url.StartsWith("https://auth.openai.com/api/accounts/authorize?",StringComparison.Ordinal) ||
                !Uri.TryCreate(url,UriKind.Absolute,out u) || u.Host!="auth.openai.com" ||
                u.Scheme!="https" || u.Port!=443 || u.Fragment.Length!=0 || u.UserInfo.Length!=0 ||
                !Regex.IsMatch(url,@"\A[A-Za-z0-9./_\-~:+%&?=]+\z"))
                throw new Exception("授权地址无效。");
            NameValueCollection q=HttpUtility.ParseQueryString(u.Query);
            string redirect="http://127.0.0.1:"+port+"/auth/callback";
            if(q["redirect_uri"]!=redirect || q["response_type"]!="code" ||
                q["resource"]!="https://api.openai.com/v1" || q["code_challenge_method"]!="S256" ||
                q["scope"]!="openid profile email offline_access resource.invoke chatgpt.tokens.use.direct" ||
                !Regex.IsMatch(q["client_id"]??"",@"\A[\w.~\-]{3,256}\z") ||
                !Regex.IsMatch(q["ext_agent_host_id"]??"",@"\Aurn:uuid:[0-9a-f-]{36}\z") ||
                (q["client_id"]=="dynamic_agent_client" && q["agent_name_hint"]!="腕语 WanYu"))
                throw new Exception("无法验证登录请求。");
            foreach(string k in new string[]{"state","nonce","code_challenge"})
                if(!Regex.IsMatch(q[k]??"",@"\A[A-Za-z0-9_-]{43}\z"))throw new Exception("授权参数无效。");
            foreach(string k in q.AllKeys) {
                string allowed=" client_id ext_agent_host_id response_type redirect_uri scope resource state nonce code_challenge_method code_challenge agent_name_hint prompt ";
                if(k==null||!allowed.Contains(" "+k+" ")||q.GetValues(k).Length!=1)throw new Exception("未知的授权参数。");
            }
            return q["state"];
        }
        TcpClient Accept(TcpListener source, DateTime deadline) {
            while(!closed&&DateTime.UtcNow<deadline){
                if(source.Pending()){
                    TcpClient client=source.AcceptTcpClient();
                    client.ReceiveTimeout=4000;client.SendTimeout=4000;
                    return client;
                }
                Thread.Sleep(80);
            }
            throw new Exception("等待超时或已取消，请重新开始登录。");
        }
        static void Reply(Stream s, bool ok) {
            string html=ok?
                "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'><title>腕语</title>"+
                "<body style='background:#0b1c19;color:#effaf7;text-align:center;font:17px system-ui,sans-serif;margin:15vh 8%'>"+
                "<div style='color:#adf5d5;font-size:22px'>腕语</div><h1>请查看手表</h1>"+
                "<p>浏览器已返回授权结果。最终状态会显示在手表和安装助手里。</p><p>可以关闭此页。</p></body>":"";
            string headers="HTTP/1.1 "+(ok?"200 OK":"400 Bad Request")+"\r\nContent-Type: text/html; charset=utf-8\r\n"+
                "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'\r\n"+
                "Connection: close\r\nContent-Length: "+Encoding.UTF8.GetByteCount(html)+"\r\n\r\n";
            Send(s,headers+html);
        }
        string Callback(string state,DateTime limit) {
            while(true){
                if(watch.Client.Poll(0,SelectMode.SelectRead)&&watch.Client.Available==0)
                    throw new Exception("手表已取消登录或连接中断。");
                if(!Browser.Pending()){
                    if(closed||DateTime.UtcNow>limit)throw new Exception("等待授权超时，请重新登录。");
                    Thread.Sleep(100);continue;
                }
                using(var req=Accept(Browser,limit)){
                    try{
                        Stream input=req.GetStream();
                        string[] parts=Line(input,16400).Split(' ');
                        string host="";
                        for(int n=0;n<80;n++){
                            string header=Line(input,8192);
                            if(header.Length==0)break;
                            if(header.StartsWith("Host:",StringComparison.OrdinalIgnoreCase))host=header.Substring(5).Trim();
                        }
                        bool good=parts.Length==3&&parts[0]=="GET"&&parts[1].StartsWith("/auth/callback?",StringComparison.Ordinal)
                            &&host=="127.0.0.1:"+BrowserPort && HttpUtility.ParseQueryString(parts[1].Substring(15))["state"]==state;
                        Reply(input,good);
                        if(good)return parts[1];
                    }catch(IOException){}catch(ArgumentException){}
                }
            }
        }
        public string Exchange(Action<string> launch,Action<string> status) {
            var until=DateTime.UtcNow.AddMinutes(4);
            string url="";
            while(true){
                var c=Accept(Tunnel,until);
                try{
                    var s=c.GetStream();
                    if(Line(s,100)=="WANYU1 "+Ticket){url=Line(s,8192);watch=c;break;}
                }catch(IOException){}
                c.Close();
            }
            Tunnel.Stop();
            string state=Validate(url,BrowserPort);
            status("请在浏览器核对 auth.openai.com，登录并选择是否允许使用 ChatGPT 套餐。");
            launch(url);
            string path=Callback(state,DateTime.UtcNow.AddMinutes(5));
            status("手表正在验证账号，请等手表显示结果后再关闭调试。");
            var stream=watch.GetStream();watch.ReceiveTimeout=95000;
            Send(stream,path+"\n");
            return Line(stream,12);
        }
        public void Dispose(){
            closed=true;Tunnel.Stop();Browser.Stop();
            if(watch!=null)watch.Close();
        }
    }
}
