package dev.tikflow;
// Ported from TT Extras 1.0.4 (dev.glasstt.extras) with its author's permission.


import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

/** Version-scoped adapters of real outbound entry points. No invented network API.
 * All unrelated operations delegate unchanged; disabling restores owned caches. */
final class GhostMode {
 interface Flags { boolean on(String key); }
 interface Notice { void log(String message); }
 private final ImEventGate transport;
 private final Flags flags;private final Notice notice;
 private final List<GhostReflect.Patch> patches=Collections.synchronizedList(new ArrayList<>());
 private final Map<String,String> status=new java.util.concurrent.ConcurrentHashMap<>();
 private final Map<String,AtomicInteger> blocked=new LinkedHashMap<>();
 private final Map<Object,Boolean> installed=Collections.synchronizedMap(new IdentityHashMap<>());
 private final Set<String> storyIds=Collections.synchronizedSet(new LinkedHashSet<>());
 private volatile boolean closed;private volatile Object activityDelegate;
 GhostMode(Flags f,Notice n){flags=f;notice=n;transport=new ImEventGate(this::enabled,this::hit,n);for(String k:new String[]{"online","stories","read","typing","profiles"})blocked.put(k,new AtomicInteger());}
 boolean enabled(String channel){return !closed&&flags.on("ghost")&&flags.on("ghost_"+channel);}
 private void hit(String key){blocked.get(key).incrementAndGet();}
 private interface Work{void run()throws Throwable;}
 private void attempt(String key,Work work){try{work.run();status.put(key,"точка отправки подключена");}catch(Throwable e){String s=e.getClass().getSimpleName()+": "+e.getMessage();if(!s.equals(status.put(key,s)))notice.log("Ghost "+key+": "+s);}}
 void bootstrap(){
  // Intercept the lazy initializer without constructing TikTok services before Application.onCreate.
  if(closed||!flags.on("ghost"))return;
  attempt("online",()->{
   Object cache=GhostReflect.stat("X.12Qu","LIZIZ");Field value=GhostReflect.field(cache.getClass(),"LLJJIII");
   synchronized(cache){Object current=value.get(cache);Object sentinel=GhostReflect.stat("X.0CPd","LIZ");
    if(current!=sentinel){activityDelegate=current;return;}
    Field initializer=GhostReflect.field(cache.getClass(),"LL");Object original=initializer.get(cache);
    Class<?> fn=GhostReflect.type("kotlin.jvm.functions.Function0");
    Object wrapper=Proxy.newProxyInstance(fn.getClassLoader(),new Class<?>[]{fn},(p,m,a)->{
     Object result=GhostReflect.invoke(m,original,a);if(!m.getName().equals("invoke")||closed)return result;
     activityDelegate=result;Class<?> service=GhostReflect.type("com.ss.android.ugc.aweme.im.activity.status.sdk.api.ActivityStatusService");
     Object adapter=Proxy.newProxyInstance(service.getClassLoader(),new Class<?>[]{service},(p2,method,args)->{
      if(enabled("online")&&method.getName().equals("LIZJ"))attempt("online",this::online);
      Object answer=GhostReflect.invoke(method,result,args);
      if(enabled("online")&&method.getName().equals("LIZIZ"))attempt("online",this::online);
      return answer;
     });
     // The native lazy writes this after initializer returns. Register its ownership for stop.
     synchronized(patches){if(closed)return result;patches.add(new GhostReflect.Patch(cache,value,adapter,result));}return adapter;
    });patch(cache,initializer,wrapper);
   }
  });
 }
 void apply(){
  if(closed||!flags.on("ghost"))return;
  if(enabled("read")||enabled("typing"))try{transport.install();}catch(Throwable e){transport.status="ошибка: "+e.getClass().getSimpleName()+": "+e.getMessage();notice.log("IM outbound: "+e);}
  if(enabled("typing"))attempt("typing",()->lazy(GhostReflect.stat("X.0TL0","LIZIZ"),"com.ss.android.ugc.aweme.im.chatroom.api.typingindicator.ITypingStatusSenderTimer", "typing", "LIZ",false));
  if(enabled("profiles"))attempt("profiles",()->api("com.ss.android.ugc.profile.business.ci.viewer.api.ProfileViewerApiService","com.ss.android.ugc.profile.business.ci.viewer.api.IProfileViewerApi","profiles","reportView"));
  if(enabled("stories"))attempt("stories",()->{api("com.ss.android.ugc.aweme.story.api.StoryApi","com.ss.android.ugc.aweme.story.api.IStoryApi","stories","reportStoryViewed");storyStats();});
  if(enabled("online"))attempt("online",this::online);
  if(enabled("read"))attempt("read",this::read);
 }

 static Object proxy(Class<?> face,Object delegate,java.util.function.BiFunction<Method,Object[],Boolean> suppress,java.util.function.Function<Method,Object> substitute){
  return Proxy.newProxyInstance(face.getClassLoader(),new Class<?>[]{face},(p,m,a)->{
   if(m.getDeclaringClass()==Object.class){switch(m.getName()){case "equals":return p==a[0];case "hashCode":return System.identityHashCode(p);case "toString":return "TikFlow privacy adapter";}}
   if(suppress.apply(m,a))return substitute.apply(m);
   return GhostReflect.invoke(m,delegate,a);
  });
 }
 private void patch(Object owner,Field field,Object value)throws Exception{synchronized(patches){if(closed)throw new IllegalStateException("adapter stopped");patches.add(new GhostReflect.Patch(owner,field,value));installed.put(owner,Boolean.TRUE);}}
 private void lazy(Object lazy,String face,String channel,String method,boolean answer)throws Exception{
  if(installed.containsKey(lazy))return;
  Object original=GhostReflect.call(lazy,"getValue");Class<?> type=GhostReflect.type(face);
  if(original==null||!type.isInstance(original))throw new IllegalStateException("sender unavailable");
  Object value=proxy(type,original,(m,a)->{boolean stop=m.getName().equals(method)&&enabled(channel);if(stop)hit(channel);return stop;},m->answer?Boolean.TRUE:null);
  synchronized(lazy){patch(lazy,GhostReflect.field(lazy.getClass(),"LLJJIII"),value);}
 }
 private void api(String implementation,String face,String channel,String method)throws Exception{
  Object service=GhostReflect.stat(implementation,"LIZIZ");if(installed.containsKey(service))return;
  Field field=GhostReflect.field(service.getClass(),"LIZ");Object original=field.get(service);
  // Resolve the local cancellation publisher before installing. Never return null or a fabricated server success.
  final Object canceled;
  if(channel.equals("profiles"))canceled=GhostReflect.type("X.19ZK").getMethod("LJJJJJ",Iterable.class).invoke(null,Collections.emptyList());
  else canceled=GhostReflect.type("X.19X3").getMethod("LJIILLIIL",Throwable.class).invoke(null,new CancellationException("TikFlow: story view not sent"));
  Object value=proxy(GhostReflect.type(face),original,(m,a)->{boolean stop=m.getName().equals(method)&&enabled(channel);if(stop){if(channel.equals("stories")&&a!=null&&a.length>0)rememberStoryId(a[0]);hit(channel);}return stop;},m->canceled);
  patch(service,field,value);
 }
 private void rememberStoryId(Object id){
  String s=str(id);if(s.isEmpty())return;
  synchronized(storyIds){if(storyIds.size()>=128)storyIds.remove(storyIds.iterator().next());storyIds.add(s);}
 }
 private boolean isStoryId(Object id){
  String s=str(id);return !s.isEmpty()&&storyIds.contains(s);
 }
 private static String str(Object o){return o==null?"":String.valueOf(o).trim();}
 private static boolean hasNonZero(Object o){String s=str(o);return !s.isEmpty()&&!"0".equals(s)&&!"false".equalsIgnoreCase(s);}
 private static boolean containsStory(Object o){String s=str(o).toLowerCase(Locale.US);return s.contains("story");}
 private boolean isStoryStatsMap(Map<?,?> map){
  if(map==null||map.isEmpty())return false;
  if(isStoryId(map.get("item_id"))||isStoryId(map.get("origin_item_id")))return true;
  if("40".equals(str(map.get("aweme_type"))))return true;
  String isStory=str(map.get("is_story"));
  if("1".equals(isStory)||"true".equalsIgnoreCase(isStory))return true;
  if(hasNonZero(map.get("story_type"))||!str(map.get("story_collection_id")).isEmpty())return true;
  return containsStory(map.get("enter_from"))||containsStory(map.get("previous_page"))||containsStory(map.get("item_distribute_source"));
 }
 private static Object cancelledListenableFuture()throws Exception{
  Class<?> lf=GhostReflect.type("com.google.common.util.concurrent.ListenableFuture");
  return Proxy.newProxyInstance(lf.getClassLoader(),new Class<?>[]{lf},(p,m,a)->{
   String n=m.getName();
   if("isCancelled".equals(n)||"isDone".equals(n)||"cancel".equals(n))return Boolean.TRUE;
   if("get".equals(n))throw new CancellationException("TikFlow: story stats not sent");
   if("addListener".equals(n)&&a!=null&&a.length>=2&&a[0] instanceof Runnable&&a[1] instanceof java.util.concurrent.Executor){
    ((java.util.concurrent.Executor)a[1]).execute((Runnable)a[0]);return null;
   }
   if("equals".equals(n))return p==a[0];
   if("hashCode".equals(n))return System.identityHashCode(p);
   if("toString".equals(n))return "TikFlow cancelled ListenableFuture";
   return null;
  });
 }
 private void storyStats()throws Exception{
  Class<?> statsCls=GhostReflect.type("com.ss.android.ugc.aweme.feed.api.AwemeStatsApi");
  if(installed.containsKey(statsCls))return;
  Field field=GhostReflect.field(statsCls,"LIZIZ");
  Object original=field.get(null);if(original==null)return;
  Class<?> face=GhostReflect.type("com.ss.android.ugc.aweme.feed.api.AwemeStatsApi$AwemeStatsService");
  final Object canceledFuture=cancelledListenableFuture();
  Object value=proxy(face,original,(m,a)->{
   if(!enabled("stories")||a==null)return false;
   String n=m.getName();
   boolean stop=false;
   if("awemeStatsReport".equals(n)&&a.length>=1&&a[0] instanceof Map){
    stop=isStoryStatsMap((Map<?,?>)a[0]);
   }else if("awemeFastStatsReport".equals(n)&&a.length>=4){
    stop=Integer.valueOf(40).equals(a[2])||isStoryId(a[0])||isStoryId(a[3]);
   }
   if(stop)hit("stories");
   return stop;
  },m->canceledFuture);
  synchronized(patches){if(closed)throw new IllegalStateException("adapter stopped");patches.add(new GhostReflect.Patch(null,field,value));installed.put(statsCls,Boolean.TRUE);}
 }
 private void online()throws Exception{
  Object service=activityDelegate!=null?activityDelegate:GhostReflect.type("X.12Qu").getMethod("LIZ").invoke(null);
  Object session=GhostReflect.call(service,"LJIIJJI");if(session==null)throw new IllegalStateException("ожидание входа в аккаунт");
  Object reporter=GhostReflect.call(session,"LJ"),gate=GhostReflect.get(reporter,"LIZLLL");
  if(installed.containsKey(gate))return;
  Field field=GhostReflect.field(gate.getClass(),"LIZ");Object original=field.get(gate);
  Object value=proxy(GhostReflect.type("X.1KSn"),original,(m,a)->{boolean stop=m.getName().equals("LIZ")&&enabled("online");if(stop)hit("online");return stop;},m->Boolean.TRUE);
  patch(gate,field,value);
 }
 private void read()throws Exception{
  Object service=GhostReflect.type("X.06WV").getMethod("LIZ").invoke(null);
  Object kind=GhostReflect.stat("X.0Rub","TIKTOK_SOCIAL_IM");
  Object client=GhostReflect.type("com.bytedance.ies.im.core.api.proxy.IIMCoreProxyService").getMethod("LIZJ",GhostReflect.type("X.0Rub")).invoke(service,kind);
  Object sdk=GhostReflect.call(client,"LJIIJ");Object root=GhostReflect.get(sdk,"LIZ");
  Object nativeRoot=GhostReflect.call(root,"LJIIZILJ");Object domain=GhostReflect.call(nativeRoot,"getDomain");
  // LIZLLL is the native use-case API; initialize its lazy, then replace only its interface value.
  GhostReflect.call(domain,"LIZLLL");
  if(!domain.getClass().getName().equals("X.0RgK"))throw new IllegalStateException("неподдерживаемый тип сессии: "+domain.getClass().getName());
  lazy(GhostReflect.get(domain,"LJI"),"X.0RiV","read","LJLL",false);
 }
 String report(){StringBuilder s=new StringBuilder("призрак: ").append(flags.on("ghost")?"включён":"выключен").append("\nотправка IM: ").append(transport.report());for(String k:blocked.keySet())s.append("\n").append(k).append(": ").append(enabled(k)?status.getOrDefault(k,"ожидание подключения"):"выключено").append("; остановлено: ").append(blocked.get(k).get());return s.toString();}
 void close(){closed=true;transport.close();synchronized(patches){for(int i=patches.size()-1;i>=0;i--)try{patches.get(i).restore();}catch(Exception e){notice.log("Ghost restore: "+e);}patches.clear();installed.clear();}activityDelegate=null;}
}
