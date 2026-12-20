package dev.edgeflow;
import android.content.*;import java.util.*;import org.json.*;
public final class AppPrefs {
 public static final String QUICK_TOOLS_ACTION_ACCENT="quick_tools_action_accent";
 public static SharedPreferences get(Context c){return c.getSharedPreferences("edgeflow",0);}
 public static final String FACTORY_TOOL_ORDER="factory_tool_order";
 public static synchronized void defaults(Context c){
  SharedPreferences prefs=get(c);
  if(!prefs.getAll().isEmpty()){
   if(!prefs.contains("schema"))prefs.edit().putInt("schema",1).apply();
   HandleSettings.ensureSafeArea(c,prefs);
   return;
  }
  writeFactoryDefaults(c,true);
 }
 static synchronized void resetGestures(Context c){
  writeFactoryDefaults(c,get(c).getBoolean(FACTORY_TOOL_ORDER,false));
 }
 private static void writeFactoryDefaults(Context c,boolean factoryToolOrder){
  FactoryHandleDefaults factory=HandleDisplayArea.factoryDefaults(c);
  SharedPreferences prefs=get(c);
  SharedPreferences.Editor e=prefs.edit();
  // Panel preferences share this file with gesture settings. Reset only gesture-owned keys.
  for(String key:prefs.getAll().keySet()){
   if(GestureSnapshot.included(key)||ActionTarget.isKey(key)||key.matches("(extra2?_)?handles_linked"))
    e.remove(key);
  }
  if(!prefs.contains("touchpad_speed"))e.putFloat("touchpad_speed",1.7f);
  if(!prefs.contains("navigation_button_size_dp"))e.putFloat("navigation_button_size_dp",58f);
  e.putInt("schema",GestureHandleConfig.FACTORY_SCHEMA).putInt(HandleSettings.VERSION_KEY,HandleSettings.VERSION)
   .putBoolean(FACTORY_TOOL_ORDER,factoryToolOrder).putBoolean("enabled",false).putInt("handle_pair_count",1)
   .putBoolean("left_enabled",true).putBoolean("right_enabled",true)
   .putInt("handle_color",0xffffffff).putInt("handle_opacity",0)
   .putFloat("trigger_dp",factory.shortDistanceDp).putFloat("long_trigger_dp",factory.longDistanceDp)
   .putInt("long_delay_ms",300).putBoolean("quick_action_short",false).putBoolean("quick_action_long",true)
   .putBoolean("quick_vibration",true).putBoolean("vibration",true).putInt("vibration_strength",0)
   .putBoolean("hide_keyboard",false).putBoolean("hide_home",false).putBoolean("hide_notifications",false);
  float[][] angles={{75,25,45,75},{75,20,30,75}};
  for(int kind=0;kind<angles.length;kind++)
   for(int index=0;index<angles[kind].length;index++)e.putFloat(GestureAngles.key(kind==1,index),angles[kind][index]);
  for(String id:GestureHandleConfig.IDS){
   HandleSettings.Geometry g=factory.geometry(id);
   e.putBoolean(HandleSettings.linkedKey(id),true).putBoolean(id+"_long_enabled",false)
    .putFloat(id+"_handle_width_dp",g.width).putFloat(id+"_handle_start_fraction",g.start).putFloat(id+"_handle_end_fraction",g.end);
   for(String direction:new String[]{"straight","up","down"})for(boolean longer:new boolean[]{false,true})
    e.putString(GestureHandleConfig.actionKey(id,direction,longer),GestureHandleConfig.defaultAction(id,direction,longer));
  }
  e.apply();
 }
 public static String action(Context c,String side,String direction,boolean hold){return GestureMapping.resolve(get(c),null,side,direction,hold);}
 static Set<String> excludedApps(SharedPreferences prefs){
  Set<String> packages=new HashSet<>(prefs.getStringSet("disabled_apps",Collections.emptySet()));
  for(String pkg:prefs.getString("excluded_packages","").split("[\\s,;]+"))
   if(!pkg.isEmpty())packages.add(pkg);
  return packages;
 }
 static void saveExcludedApps(SharedPreferences prefs,Set<String> packages)throws JSONException{
  Map<String,Object> updated=new HashMap<>(prefs.getAll());
  updated.remove("excluded_packages");
  updated.put("disabled_apps",packages);
  GestureSnapshot.validate(updated);
  prefs.edit().remove("excluded_packages").putStringSet("disabled_apps",packages).apply();
 }
 public static int handleColor(SharedPreferences p,String id){return p.getInt(id+"_color",p.getInt("handle_color",0xff188dff));}
 /** Older stores used a floating fraction; current UI and archives use integer percent. */
 private static int opacityPercent(Object value) {
  return GestureAppearance.opacityPercent(value);
 }
 public static int handleOpacity(SharedPreferences prefs) { return opacityPercent(prefs.getAll().get("handle_opacity")); }
 public static int visibleHandleColor(SharedPreferences p,String id){
  return GestureAppearance.visibleColor(p.getAll(),id);
 }
 private static boolean isHandleColor(String key){return key.equals("handle_color")||key.matches("(extra2?_)?(left|right)_color");}
 public static JSONObject export(Context c)throws Exception{JSONObject o=new JSONObject();for(Map.Entry<String,?> e:get(c).getAll().entrySet()){Object v=e.getValue();if(e.getKey().equals("handle_opacity"))v=opacityPercent(v);o.put(e.getKey(),v instanceof Set?new JSONArray((Set<?>)v):v);}return o;}
 /** Validate every field before writing any preference. Imported JSON never controls storage types. */
 public static JSONObject validate(JSONObject input)throws Exception{
  JSONObject out=new JSONObject();Set<String> booleans=new HashSet<>(Arrays.asList("enabled","left_enabled","right_enabled","vibration","haptics","quick_vibration","custom_vibration","long_immediate","hide_landscape","hide_keyboard","hide_when_keyboard","landscape_enabled","navigation_vertical","hide_home","hide_notifications","quick_action_short","quick_action_long","extra_left_enabled","extra_right_enabled","extra2_left_enabled","extra2_right_enabled",QUICK_TOOLS_ACTION_ACCENT,FACTORY_TOOL_ORDER));
  for(Iterator<String> it=input.keys();it.hasNext();){String key=it.next();Object value=input.get(key);
   if(key.startsWith("tool_motion/")){
    if(!replica.ToolAnimation.valid(key,value))throw new JSONException("无效的工具动画："+key);
    out.put(key,value);continue;
   }
   if(booleans.contains(key)||key.matches("(extra2?_)?(left|right)_long_enabled")||key.matches("(extra2?_)?handles_linked")){if(!(value instanceof Boolean))throw new JSONException(key+" 必须为布尔值");out.put(key,value);continue;}
   if(ActionTarget.isKey(key)){out.put(key,ActionTarget.validate(key,value));continue;}
   if(GestureMapping.isKey(key)){
    if(!(value instanceof String))throw new JSONException(key+" 必须为动作名称");String action=(String)value;boolean known=Arrays.asList(ActionExecutor.IDS).contains(action);
    if(action.startsWith("launcher_shortcut:"))known=ShortcutEntry.valid(action);
    if(action.startsWith("app:"))known=ComponentName.unflattenFromString(action.substring(4))!=null;
    if(action.startsWith("folder:"))known=LauncherLayout.isFolderAction(action);
    if(action.startsWith("shortcut:")){Intent.parseUri(action.substring(9),Intent.URI_INTENT_SCHEME);known=true;}
    if(!known)throw new JSONException("未知动作："+action);out.put(key,action);continue;
   }
   if(key.equals("navigation_actions")){if(!(value instanceof String))throw new JSONException("navigation_actions 必须为字符串");out.put(key,NavigationConfig.validate((String)value));continue;}
   if(key.equals("disabled_apps")){if(!(value instanceof JSONArray))throw new JSONException("disabled_apps 必须为数组");JSONArray list=(JSONArray)value;HashSet<String> seen=new HashSet<>();JSONArray clean=new JSONArray();for(int i=0;i<list.length();i++){Object item=list.get(i);if(!(item instanceof String)||!((String)item).matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))throw new JSONException("无效的停用应用包名");if(seen.add((String)item))clean.put(item);}out.put(key,clean);continue;}
   if(key.equals("excluded_packages")){if(!(value instanceof String))throw new JSONException("excluded_packages 必须为字符串");out.put(key,value);continue;}
   double min,max;boolean integer=false;
   if(key.equals("schema")){min=1;max=GestureHandleConfig.FACTORY_SCHEMA;integer=true;}
   else if(key.equals(HandleSettings.VERSION_KEY)){min=1;max=HandleSettings.VERSION;integer=true;}
   else if(key.equals("handle_pair_count")){min=1;max=3;integer=true;}
   else if(key.equals("long_delay_ms")){min=0;max=1000;integer=true;}
   else if(key.equals("handle_opacity")){
    if (!(value instanceof Number)) throw new JSONException("handle_opacity 必须为数字");
    double raw=((Number)value).doubleValue();
    if (!Double.isFinite(raw)||raw<0||raw>100) throw new JSONException("handle_opacity 超出范围");
    out.put(key,opacityPercent(value));continue;
   }
   else if(isHandleColor(key)){min=Integer.MIN_VALUE;max=Integer.MAX_VALUE;integer=true;}
   else if(key.equals("vibration_strength")){min=0;max=255;integer=true;}
   else if(key.equals("vibration_duration_ms")){min=0;max=30;integer=true;}
   else if(key.equals("touchpad_speed")){min=.5;max=3;}
   else if(key.equals("navigation_button_size_dp")){min=40;max=76;}
   else if(key.equals("trigger_dp")){min=15;max=100;}
   else if(key.equals("long_trigger_dp")){min=40;max=180;}
   else if(key.equals("direction_angle_degrees")){min=15;max=60;}
   else if(GestureAngles.isKey(key)){min=key.contains("_outer_")?75:5;max=key.contains("_outer_")?85:70;}
   else if(key.matches("((extra2?_)?(left|right)_)?handle_width_dp")||key.matches("(extra2?_)?(left|right)_landscape_handle_width_dp")){min=2;max=30;}
   else if(key.matches("((extra2?_)?(left|right)_)?handle_start_fraction")){min=0;max=.95;}
   else if(key.matches("((extra2?_)?(left|right)_)?handle_end_fraction")){min=.05;max=1;}
   else if(key.equals("handle_center_fraction")){min=0;max=1;}
   else if(key.equals("handle_height_fraction")){min=.05;max=1;}
   else throw new JSONException("未知配置项："+key);
   if(!(value instanceof Number))throw new JSONException(key+" 必须为数字");double n=((Number)value).doubleValue();if(!Double.isFinite(n)||n<min||n>max||(integer&&n!=Math.rint(n)))throw new JSONException(key+" 超出范围");out.put(key,integer?(Object)(int)n:(Object)(float)n);
  }
  return out;
 }
 static void writePrepared(Context c,JSONObject prepared)throws Exception{
  if(!write(c,prepared,true))throw new java.io.IOException("配置保存失败");
 }
 public static synchronized void importPrefs(Context c,JSONObject o)throws Exception{
  JSONObject valid=validate(o),old=export(c),prepared=prepare(c,old,valid,false);
  try{if(!write(c,prepared,true))throw new java.io.IOException("配置保存失败");}catch(Exception error){try{if(!write(c,old,true))error.addSuppressed(new java.io.IOException("旧配置恢复失败"));}catch(Exception recovery){error.addSuppressed(recovery);}throw error;}
 }
 private static Map<String,Object> fields(JSONObject o)throws JSONException{Map<String,Object> values=new HashMap<>();for(Iterator<String> keys=o.keys();keys.hasNext();){String key=keys.next();values.put(key,o.get(key));}return values;}
 static JSONObject prepare(Context c,JSONObject old,JSONObject incoming,boolean replace)throws Exception{
  Map<String,Object> existing=fields(old),values=fields(incoming);GestureHandleConfig.Area portrait=HandleSettings.needsReference(existing,values,replace)?HandleDisplayArea.read(c).portrait:null;
  Map<String,Object> prepared;try{prepared=HandleSettings.prepareImport(existing,values,replace,portrait);}catch(IllegalArgumentException bad){throw new JSONException(bad.getMessage());}
  prepared.entrySet().removeIf(entry->entry.getKey().startsWith("tool_motion/")&&"default".equals(entry.getValue()));
  prepared.putIfAbsent("schema",1);
  if(((Number)prepared.get("schema")).intValue()>=GestureHandleConfig.FACTORY_SCHEMA){
   prepared.putIfAbsent("enabled",false);
   for(String id:GestureHandleConfig.IDS)prepared.putIfAbsent(id+"_long_enabled",false);
  }
  JSONObject result=new JSONObject();for(Map.Entry<String,Object> entry:prepared.entrySet())result.put(entry.getKey(),entry.getValue());
  if(result.optDouble("long_trigger_dp",87.43)<result.optDouble("trigger_dp",39.43))throw new JSONException("长滑距离不能小于短滑距离");
  GestureSnapshot.validate(prepared);
  return result;
 }
 private static boolean write(Context c,JSONObject o,boolean clear)throws Exception{SharedPreferences.Editor e=get(c).edit();if(clear)e.clear();Iterator<String> keys=o.keys();while(keys.hasNext()){String k=keys.next();Object v=o.get(k);if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);else if(v instanceof String)e.putString(k,(String)v);else if(v instanceof Number){if(k.equals("long_delay_ms")||k.equals("handle_pair_count")||k.equals(HandleSettings.VERSION_KEY)||k.equals("schema")||k.equals("handle_opacity")||k.equals("vibration_strength")||k.equals("vibration_duration_ms")||isHandleColor(k))e.putInt(k,((Number)v).intValue());else e.putFloat(k,((Number)v).floatValue());}else if(v instanceof JSONArray){HashSet<String> set=new HashSet<>();JSONArray a=(JSONArray)v;for(int i=0;i<a.length();i++)set.add(a.getString(i));e.putStringSet(k,set);}}return e.commit();}
 /** Validate both sections first and restore both on an I/O failure. */
 public static synchronized void importConfiguration(Context c,JSONObject o,java.util.List<replica.ToolsConfig.Item> tools)throws Exception{
  importConfiguration(c,o,tools,false);
 }
 public static synchronized void importConfiguration(Context c,JSONObject o,java.util.List<replica.ToolsConfig.Item> tools,boolean replace)throws Exception{
  JSONObject valid=validate(o),old=export(c);ArrayList<replica.ToolsConfig.Item> previous=replica.ToolsConfig.load(c);
  JSONObject prepared=prepare(c,old,valid,replace);
  try{replica.ToolsConfig.save(c,tools);writePrepared(c,prepared);}
  catch(Exception error){try{replica.ToolsConfig.save(c,previous);if(!write(c,old,true))error.addSuppressed(new java.io.IOException("旧配置恢复失败"));}catch(Exception recovery){error.addSuppressed(recovery);}throw error;}
 }
 private AppPrefs(){}
}
