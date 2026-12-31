// WebHub by svvagga, MIT. Build against CEF 158.0.6, Windows x64.
// The unmodified CEF bootstrap executable owns the broker and target services.
#include "include/cef_app.h"
#include "include/cef_client.h"
#include "include/cef_sandbox_win.h"
#include "include/cef_scheme.h"
#include "include/cef_version.h"
#include "include/wrapper/cef_stream_resource_handler.h"
#include "include/wrapper/cef_message_router.h"
#include <tlhelp32.h>
#include <shellapi.h>
#include <filesystem>
#include <vector>
#include <map>
#include <deque>
#include <mutex>
#include <thread>
#include <condition_variable>
#include <algorithm>
#include <cmath>

using namespace std;
namespace fs=std::filesystem;
using Browser=CefRefPtr<CefBrowser>;
using Frame=CefRefPtr<CefFrame>;
using Msg=CefRefPtr<CefProcessMessage>;
using Bytes=vector<unsigned char>;
struct Header { int op,id,size; };
static_assert(sizeof(Header)==12);
static HANDLE input,output;
static fs::path home;
static bool ready=false, stopping=false;
static int live=0;
static mutex lockOut;
static condition_variable changed;
static deque<Bytes> pending;
static size_t buffered=0;
[[noreturn]] static void fail(int code){ExitProcess(code);}
static void writer(){
 for(;;){
  Bytes p;
  {unique_lock lk(lockOut);changed.wait(lk,[]{return !pending.empty();});
   p=move(pending.front());pending.pop_front();buffered-=p.size();}
  DWORD n=0;
  if(!WriteFile(output,p.data(),DWORD(p.size()),&n,nullptr)||n!=p.size())fail(21);
 }
}
// Little-endian, length-delimited. No paths, ports, credentials or command lines.
// The pipe carries pixels and control responses. Never strand a heartbeat behind video.
static void enqueue(Bytes&& p,bool priority=false){
 lock_guard lk(lockOut);
 if(buffered>160*1024*1024)fail(23);
 buffered+=p.size();
 if(priority)pending.push_front(move(p));else pending.push_back(move(p));
 changed.notify_one();
}
static void emit(int op,int id,const void* ptr=nullptr,size_t len=0){
 if(len>262144)fail(22);
 Header h{op,id,int(len)};
 Bytes p(12+len);memcpy(p.data(),&h,12);
 if(len)memcpy(&p[12],ptr,len);
 enqueue(move(p),op==15);
}
static void str(int op,int id,const string& s){if(s.size()<=131072)emit(op,id,s.data(),s.size());}
static void num(int op,int id,int v){emit(op,id,&v,4);}
static bool checkedRenderer(DWORD pid){
 HANDLE snap=CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS,0);
 if(snap==INVALID_HANDLE_VALUE)return false;
 PROCESSENTRY32W e{sizeof(e)};bool child=false;
 for(BOOL ok=Process32FirstW(snap,&e);ok;ok=Process32NextW(snap,&e))
  if(e.th32ProcessID==pid && e.th32ParentProcessID==GetCurrentProcessId() && !_wcsicmp(e.szExeFile,L"webhub.exe"))child=true;
 CloseHandle(snap);
 if(!child)return false;
 HANDLE p=OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION,FALSE,pid),token=nullptr;
 if(!p)return false;
 DWORD size=0,rid=0xFFFF;BOOL job=FALSE,restricted=FALSE;
 BYTE buf[256]{};
 if(OpenProcessToken(p,TOKEN_QUERY,&token)){
  if(GetTokenInformation(token,TokenIntegrityLevel,buf,sizeof(buf),&size)){
   auto sid=reinterpret_cast<TOKEN_MANDATORY_LABEL*>(buf)->Label.Sid;
   rid=*GetSidSubAuthority(sid,*GetSidSubAuthorityCount(sid)-1);
  }
  restricted=IsTokenRestricted(token);
  CloseHandle(token);
 }
 IsProcessInJob(p,nullptr,&job);
 CloseHandle(p);
 if(!restricted||!job||rid>SECURITY_MANDATORY_LOW_RID)return false;
 str(14,0,to_string(pid)+" "+to_string(rid)+" restricted job");
 return true;
}
class Assets final:public CefSchemeHandlerFactory {
 CefRefPtr<CefResourceHandler> Create(Browser,Frame,const CefString&,CefRefPtr<CefRequest> request) override{
  auto url=request->GetURL().ToString();
  if(!url.starts_with("mod://webhub/"))return nullptr;
  auto path=url.substr(13);path=path.substr(0,path.find_first_of("?#"));
  static const map<string,string> files={{"main.html","text/html"},{"about.html","text/html"},{"player.html","text/html"},{"io.html","text/html"},{"blacklisted.html","text/html"},{"jquery.js","text/javascript"},{"wdlib.js","text/javascript"},{"side.png","image/png"},{"front.png","image/png"}};
  auto it=files.find(path);if(it==files.end())return nullptr;
  auto f=CefStreamReader::CreateForFile((home/"html"/path).wstring());
  if(!f)return nullptr;
  return new CefStreamResourceHandler(it->second,f);
 }
 IMPLEMENT_REFCOUNTING(Assets);
};
class Application final:public CefApp,public CefRenderProcessHandler {
 CefRefPtr<CefMessageRouterRendererSide> router;
 CefRefPtr<CefRenderProcessHandler> GetRenderProcessHandler() override{return this;}
 void OnRegisterCustomSchemes(CefRawPtr<CefSchemeRegistrar> r) override{
  r->AddCustomScheme("mod",CEF_SCHEME_OPTION_STANDARD|CEF_SCHEME_OPTION_SECURE|CEF_SCHEME_OPTION_CORS_ENABLED|CEF_SCHEME_OPTION_FETCH_ENABLED);
 }
 void OnBeforeCommandLineProcessing(const CefString& type,CefRefPtr<CefCommandLine> cmd) override{
  if(type.empty()){
   cmd->AppendSwitchWithValue("autoplay-policy","no-user-gesture-required");
   cmd->AppendSwitch("disable-background-networking");
   cmd->AppendSwitch("disable-smooth-scrolling");
  }
 }
 void OnWebKitInitialized() override{router=CefMessageRouterRendererSide::Create(CefMessageRouterConfig());}
 void OnContextCreated(Browser b,Frame f,CefRefPtr<CefV8Context> c) override{
  if(f->IsMain()){
   auto m=CefProcessMessage::Create("webhub.renderer");
   m->GetArgumentList()->SetInt(0,GetCurrentProcessId());
   f->SendProcessMessage(PID_BROWSER,m);
  }
  router->OnContextCreated(b,f,c);
 }
 void OnContextReleased(Browser b,Frame f,CefRefPtr<CefV8Context> c) override{router->OnContextReleased(b,f,c);}
 bool OnProcessMessageReceived(Browser b,Frame f,CefProcessId src,Msg m) override{return router->OnProcessMessageReceived(b,f,src,m);}
 IMPLEMENT_REFCOUNTING(Application);
};
using Router=CefMessageRouterBrowserSide;
class View;
static map<int,CefRefPtr<View>> views;
class View final:public CefClient,public CefLifeSpanHandler,public CefRenderHandler,public CefDisplayHandler,
 public CefLoadHandler,public CefRequestHandler,public CefAudioHandler,public Router::Handler,public CefContextMenuHandler {
 public:
 int id,w=800,h=450,buttons=0,channels=0;
 float scale=1;
 bool spatial;
 bool inFlight=false,missed=false,refreshAll=true;
 int sentW=0,sentH=0;
 Browser browser;
 CefRefPtr<Router> router;
 View(int i,bool a):id(i),spatial(a){router=Router::Create(CefMessageRouterConfig());router->AddHandler(this,false);}
 CefRefPtr<CefLifeSpanHandler> GetLifeSpanHandler() override{return this;}
 CefRefPtr<CefRenderHandler> GetRenderHandler() override{return this;}
 CefRefPtr<CefDisplayHandler> GetDisplayHandler() override{return this;}
 CefRefPtr<CefLoadHandler> GetLoadHandler() override{return this;}
 CefRefPtr<CefRequestHandler> GetRequestHandler() override{return this;}
 CefRefPtr<CefAudioHandler> GetAudioHandler() override{return spatial?this:nullptr;}
 CefRefPtr<CefContextMenuHandler> GetContextMenuHandler() override{return this;}
 void OnBeforeContextMenu(Browser,Frame,CefRefPtr<CefContextMenuParams>,CefRefPtr<CefMenuModel> m) override{m->Clear();}
 void OnAfterCreated(Browser b) override{browser=b;++live;}
 bool OnBeforePopup(Browser,Frame,int,const CefString&,const CefString&,CefLifeSpanHandler::WindowOpenDisposition,bool,const CefPopupFeatures&,CefWindowInfo&,CefRefPtr<CefClient>&,CefBrowserSettings&,CefRefPtr<CefDictionaryValue>&,bool*) override{return true;}
 void OnBeforeClose(Browser b) override{
  router->OnBeforeClose(b);router->RemoveHandler(this);browser=nullptr;views.erase(id);--live;
 }
 bool OnBeforeBrowse(Browser b,Frame f,CefRefPtr<CefRequest> r,bool,bool) override{
  router->OnBeforeBrowse(b,f);
  auto u=r->GetURL().ToString();
  return !(u=="about:blank"||(id>0&&(u.starts_with("https://")||u.starts_with("http://")||u.starts_with("mod://webhub/"))));
 }
 bool OnProcessMessageReceived(Browser b,Frame f,CefProcessId src,Msg m) override{
  if(src==PID_RENDERER&&m->GetName()=="webhub.renderer"){
   if(!checkedRenderer(m->GetArgumentList()->GetInt(0)))fail(41);
   if(!ready&&id==0){ready=true;num(0,0,158);browser->GetHost()->CloseBrowser(true);}
   return true;
  }
  return router->OnProcessMessageReceived(b,f,src,m);
 }
 bool OnQuery(Browser,Frame f,int64_t,const CefString& request,bool,CefRefPtr<Router::Callback> cb) override{
  if(!id||!f->IsMain()||request.length()>32768)return false;
  auto q=request.ToString();
  if(!q.starts_with("WebHub_"))return false;
  if((q=="WebHub_OpenSettings"||q=="WebHub_OpenBrowser") && f->GetURL()!="mod://webhub/main.html")return false;
  str(6,id,q);cb->Success("");return true;
 }
 void GetViewRect(Browser,CefRect& r) override{r=CefRect(0,0,w,h);}
 bool GetScreenInfo(Browser,CefScreenInfo& s) override{s.device_scale_factor=scale;s.rect=s.available_rect=CefRect(0,0,w,h);return true;}
 // One outstanding image per surface. If a paint is superseded, request a
 // complete new image on acknowledgement, never base a patch on missing pixels.
 void OnPaint(Browser,PaintElementType kind,const RectList& dirty,const void* pixels,int x,int y) override{
  if(!id||kind!=PET_VIEW||!pixels||x<1||y<1||x>4096||y>4096)return;
  if(inFlight){missed=true;return;}
  int l=0,t=0,r=x,b=y;
  if(!refreshAll && x==sentW && y==sentH && !dirty.empty()){
   l=x;t=y;r=0;b=0;
   for(const auto& rect:dirty){
    if(rect.x<0||rect.y<0||rect.width<=0||rect.height<=0||rect.width>x-rect.x||rect.height>y-rect.y){
     l=0;t=0;r=x;b=y;break;
    }
    l=min(l,rect.x);t=min(t,rect.y);r=max(r,rect.x+rect.width);b=max(b,rect.y+rect.height);
   }
  }
  int span=r-l,rows=b-t;
  Header header{17,id,24+span*rows*4};
  int box[]={x,y,l,t,span,rows};
  Bytes packet(12+header.size);
  memcpy(packet.data(),&header,12);memcpy(packet.data()+12,box,24);
  auto src=static_cast<const unsigned char*>(pixels);
  for(int row=0;row<rows;row++)
   memcpy(packet.data()+36+row*span*4,src+4*((t+row)*x+l),span*4);
  inFlight=true;refreshAll=false;sentW=x;sentH=y;
  enqueue(move(packet));
 }
 bool OnCursorChange(Browser,CefCursorHandle,cef_cursor_type_t t,const CefCursorInfo&) override{if(id)num(10,id,t);return true;}
 void OnAddressChange(Browser,Frame f,const CefString& url) override{if(id&&f->IsMain())str(2,id,url.ToString());}
 void OnTitleChange(Browser,const CefString& t) override{if(id&&t.length()<512)str(3,id,t.ToString());}
 void OnLoadingStateChange(Browser,bool l,bool back,bool next) override{if(id)num(4,id,l+2*back+4*next);}
 void OnLoadEnd(Browser,Frame f,int code) override{if(id&&f->IsMain())num(5,id,code);}
 void OnLoadError(Browser,Frame f,ErrorCode e,const CefString&,const CefString&) override{if(id&&f->IsMain())num(11,id,e);}
 void OnFullscreenModeChange(Browser,bool fs) override{if(id)num(7,id,fs);}
 bool OnConsoleMessage(Browser,cef_log_severity_t,const CefString&,const CefString&,int) override{return true;}
 void OnAudioStreamStarted(Browser,const CefAudioParameters& a,int c) override{channels=c;num(8,id,a.sample_rate);}
 void OnAudioStreamPacket(Browser,const float** data,int frames,int64_t) override{
  if(frames<1||frames>65536||channels<1||channels>32)return;
  vector<float> mono(frames);
  for(int j=0;j<channels;++j)for(int i=0;i<frames;++i)mono[i]+=data[j][i]/channels;
  emit(9,id,mono.data(),frames*4);
 }
 void OnAudioStreamStopped(Browser) override{emit(12,id);}
 void OnAudioStreamError(Browser,const CefString&) override{emit(12,id);}
 IMPLEMENT_REFCOUNTING(View);
};
static bool allowed(const string& s){
 return s=="about:blank"||s.starts_with("https://")||s.starts_with("http://")||s.starts_with("mod://webhub/");
}
static void create(int id,const string& url,bool spatial){
 if(views.count(id))fail(32);
 if(views.size()>128||!allowed(url)){if(!id)fail(32);num(16,id,32);return;}
 CefWindowInfo wi;wi.SetAsWindowless(nullptr);
 CefBrowserSettings prefs;prefs.windowless_frame_rate=60;
 CefRequestContextSettings cfg;
 auto ctx=CefRequestContext::CreateContext(cfg,nullptr);
 ctx->RegisterSchemeHandlerFactory("mod","webhub",new Assets);
 CefRefPtr<View> v=new View(id,spatial);
 views[id]=v;
 if(!CefBrowserHost::CreateBrowserSync(wi,v,url,prefs,nullptr,ctx)){
  if(!id)fail(33);
  v->router->RemoveHandler(v.get());views.erase(id);num(16,id,33);
 }
}
static int vk(int key,int scan){
 if(key>=48&&key<=57||key>=65&&key<=90)return key;
 if(key>=290&&key<=313)return VK_F1+key-290;
 switch(key){
  case 256:return VK_ESCAPE;case 257:case 335:return VK_RETURN;
  case 258:return VK_TAB;case 259:return VK_BACK;case 260:return VK_INSERT;
  case 261:return VK_DELETE;case 262:return VK_RIGHT;case 263:return VK_LEFT;
  case 264:return VK_DOWN;case 265:return VK_UP;case 266:return VK_PRIOR;
  case 267:return VK_NEXT;case 268:return VK_HOME;case 269:return VK_END;
  case 340:case 344:return VK_SHIFT;case 341:case 345:return VK_CONTROL;
  case 342:case 346:return VK_MENU;case 32:return VK_SPACE;
  default:return MapVirtualKeyW(scan,MAPVK_VSC_TO_VK);
 }
}
static void command(Header hdr,const Bytes& data){
 int id=hdr.id;
 if(hdr.op==0){stopping=true;return;}
 if(ready && id==0 && hdr.op==23 && data.empty()){num(15,0,158);return;}
 if(!ready||id<=0)fail(34);
 auto text=[&](){return string(data.begin(),data.end());};
 if(hdr.op==1||hdr.op==2){create(id,text(),hdr.op==2);return;}
 auto it=views.find(id);if(it==views.end()||!it->second->browser)return;
 auto v=it->second;auto b=v->browser;auto h=b->GetHost();
 int a[5]{};memcpy(a,data.data(),min(sizeof(a),data.size()));
 switch(hdr.op){
  case 3: h->CloseBrowser(true);break;
  case 4:
   v->w=clamp(a[0],1,4096);v->h=clamp(a[1],1,4096);
   v->scale=clamp(a[2]*.001f,.25f,min(4.f,min(4096.f/v->w,4096.f/v->h)));
   h->SetWindowlessFrameRate(v->w*v->h>=3000000?30:60);
   v->refreshAll=true;h->NotifyScreenInfoChanged();h->WasResized();break;
  case 5: if(allowed(text()))b->GetMainFrame()->LoadURL(text());break;
  // Scripts supplied by WebHub execute in the page's sandboxed V8 context.
  case 6: b->GetMainFrame()->ExecuteJavaScript(text(),"",0);break;
  case 7: h->SetFocus(a[0]!=0);break;
  case 8: v->refreshAll=true;h->WasHidden(a[0]==0);break;
  case 9: h->Invalidate(PET_VIEW);break;
  case 10:b->GoBack();break;
  case 11:b->GoForward();break;
  case 12:b->Reload();break;
  case 13:b->StopLoad();break;
  case 14:h->SetZoomLevel(clamp(a[0]/100.,-10.,10.));break;
  case 15:case 16:case 17:case 18:{
   CefMouseEvent e;e.x=a[0];e.y=a[1];
   int btn=a[2]==1?2:a[2]==2?1:0;
   int mask=EVENTFLAG_LEFT_MOUSE_BUTTON<<btn;
   if(hdr.op==16)v->buttons|=mask;
   if(hdr.op==17)v->buttons&=~mask;
   e.modifiers=v->buttons;
   if(hdr.op==15)h->SendMouseMoveEvent(e,false);
   else if(hdr.op==18)h->SendMouseWheelEvent(e,0,a[2]);
   else h->SendMouseClickEvent(e,static_cast<cef_mouse_button_type_t>(btn),hdr.op==17,1);
   break;
  }
  case 19:case 20:case 21:{
   CefKeyEvent k;k.type=hdr.op==19?KEYEVENT_RAWKEYDOWN:hdr.op==20?KEYEVENT_KEYUP:KEYEVENT_CHAR;
   k.windows_key_code=hdr.op==21?a[0]:vk(a[0],a[1]);
   k.native_key_code=1|((a[1]&511)<<16)|(hdr.op==20?0xc0000000:0);
   k.modifiers=((a[2]&7)<<1);
   if(hdr.op==21)k.character=k.unmodified_character=a[0];
   h->SendKeyEvent(k);
   if(hdr.op==19 && k.windows_key_code==VK_RETURN){k.type=KEYEVENT_CHAR;k.character=13;h->SendKeyEvent(k);}
   break;
  }
  case 22:h->SetAudioMuted(a[0]!=0);break;
  case 24:
   v->inFlight=false;
   if(v->missed){v->missed=false;v->refreshAll=true;h->Invalidate(PET_VIEW);}
   break;
  default:fail(35);
 }
}
static bool readAll(void* b,DWORD n){
 while(n){DWORD got=0;if(!ReadFile(input,b,n,&got,nullptr)||!got)return false;
  n-=got;b=static_cast<char*>(b)+got;}
 return true;
}
extern "C" __declspec(dllexport) int RunWinMain(HINSTANCE instance,LPWSTR,int,void* sandbox,cef_version_info_t* ver){
 if(!sandbox||!ver||ver->size<CEF_VERSION_INFO_SIZE_WITH_SANDBOX_HASH||
    strncmp(ver->sandbox_compat_hash,CEF_SANDBOX_COMPAT_HASH,17)!=0)return 10;
 CefMainArgs args(instance);
 CefRefPtr<Application> app=new Application;
 int rc=CefExecuteProcess(args,app,sandbox);
 if(rc>=0)return rc;
 int argc=0;auto argv=CommandLineToArgvW(GetCommandLineW(),&argc);LocalFree(argv);
 if(argc!=1)return 11;
 input=GetStdHandle(STD_INPUT_HANDLE);output=GetStdHandle(STD_OUTPUT_HANDLE);
 if(GetFileType(input)!=FILE_TYPE_PIPE||GetFileType(output)!=FILE_TYPE_PIPE||
   !SetHandleInformation(input,HANDLE_FLAG_INHERIT,0)||!SetHandleInformation(output,HANDLE_FLAG_INHERIT,0))return 12;
 // Never give browser children the Minecraft pipe handles, even as stdio.
 SetStdHandle(STD_INPUT_HANDLE,nullptr);SetStdHandle(STD_OUTPUT_HANDLE,nullptr);
 wchar_t exe[32768];if(!GetModuleFileNameW(nullptr,exe,32768))return 13;
 home=fs::path(exe).parent_path();
 CefSettings cfg;cfg.no_sandbox=false;cfg.command_line_args_disabled=true;
 cfg.windowless_rendering_enabled=true;cfg.log_severity=LOGSEVERITY_DISABLE;
 cfg.remote_debugging_port=0;cfg.persist_session_cookies=false;
 wchar_t tmp[MAX_PATH];if(!GetTempPathW(MAX_PATH,tmp))return 14;
 auto root=fs::path(tmp)/("webhub-"+to_string(GetCurrentProcessId())+"-"+to_string(GetTickCount64()));
 if(!CreateDirectoryW(root.c_str(),nullptr))return 15;
 CefString(&cfg.root_cache_path)=root.wstring();
 if(!CefInitialize(args,cfg,app,sandbox))return 16;
 thread(writer).detach();
 create(0,"about:blank",false);
 auto until=GetTickCount64()+30000;
 while(!stopping){
  CefDoMessageLoopWork();
  if(!ready&&GetTickCount64()>until)fail(40);
  for(int n=0;n<64&&!stopping;n++){
   DWORD avail=0;if(!PeekNamedPipe(input,nullptr,0,nullptr,&avail,nullptr)){stopping=true;break;}
   if(!avail)break;
   Header hdr;if(!readAll(&hdr,12)||hdr.size<0||hdr.size>1048576)fail(31);
   Bytes data(hdr.size);
   if(!readAll(data.data(),hdr.size))fail(31);
   command(hdr,data);
  }
  Sleep(3);
 }
 auto copy=views;for(auto& it:copy)if(it.second->browser)it.second->browser->GetHost()->CloseBrowser(true);
 copy.clear();
 until=GetTickCount64()+4000;
 while(live&&GetTickCount64()<until){CefDoMessageLoopWork();Sleep(4);}
 if(live)fail(43);
 CefShutdown();
 error_code ec;fs::remove_all(root,ec);
 ExitProcess(0);
}

