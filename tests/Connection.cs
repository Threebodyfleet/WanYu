using System;
using System.Diagnostics;
using System.IO;
using System.Net;
using System.Net.Sockets;
using System.Threading.Tasks;
using System.Web;
using System.Security.Cryptography;
namespace WanYu {
    class ConnectionTest {
        static int passed;
        static void Check(bool b,string why){if(!b)throw new Exception(why);passed++;}
        static void Reject(Action a,string why){try{a();}catch{passed++;return;}throw new Exception(why);}
        static string Browse(int port,string path){
            using(var tcp=new TcpClient("127.0.0.1",port)){
                tcp.ReceiveTimeout=10000;
                var s=tcp.GetStream();
                Bridge.Send(s,"GET "+path+" HTTP/1.1\r\nHost: 127.0.0.1:"+port+"\r\nConnection: close\r\n\r\n");
                using(var r=new StreamReader(s))return r.ReadToEnd();
            }
        }
        static void Main(string[] args) {
            Check(Installer.Address(" 192.168.1.5：33444 ")=="192.168.1.5:33444","IP/port");
            Reject(()=>Installer.Address("127.0.0.1:4444"),"not LAN");
            Reject(()=>Installer.Address("192.168.1.4:3333 -s other"),"argument boundary");
            Reject(()=>Installer.Address("10.0.1.3:99999"),"bad port");
            Reject(()=>Installer.Address("192.168.999.2:4255"),"bad octet");
            Reject(()=>Bridge.Validate("https://example.invalid/",8181),"unapproved authorization endpoint");
            using(var b=new Bridge()){
                var info=new ProcessStartInfo("java","-cp \""+args[0]+"\" cn.wanyu.watch.Checks "+b.WatchEnd+" "+b.BrowserPort+" "+b.Ticket);
                info.RedirectStandardInput=true;info.UseShellExecute=false;info.CreateNoWindow=true;
                using(var java=Process.Start(info)){
                    Task request=null;
                    string result=b.Exchange(url=>{
                        Reject(()=>Bridge.Validate(url.Replace("127.0.0.1","127.0.0.2"),b.BrowserPort),"foreign callback");
                        var q=HttpUtility.ParseQueryString(new Uri(url).Query);
                        java.StandardInput.WriteLine(q["nonce"]);
                        java.StandardInput.WriteLine(q["code_challenge"]);java.StandardInput.Flush();
                        request=Task.Run(()=>{
                            Check(Browse(b.BrowserPort,"/auth/callback?state=incorrect").Contains("400 Bad Request"),"state rejected");
                            string body=Browse(b.BrowserPort,"/auth/callback?state="+q["state"]+"&client_id=oaiapp_testing&code=one_time%2Bvalue");
                            Check(body.Contains("200 OK")&&!body.Contains(q["state"])&&!body.Contains("one_time"),"no secrets in page");
                        });
                    },s=>{});
                    Check(request.Wait(3000),"browser completes");
                    Check(result=="OK"&&java.WaitForExit(5000)&&java.ExitCode==0,"mock login");
                }
            }
            Console.WriteLine("PASS "+passed+" bridge and setup checks, including Java to Windows callback");
        }
    }
}
