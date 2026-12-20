package dev.edgeflow;

import replica.ColorOsTheme;import replica.ColorSwitch;import replica.ColorSlider;import replica.ColorRadioButton;import replica.ColorCheckBox;import replica.ColorDialogBuilder;import replica.ColorSettingsScaffold;import replica.ColorPageMotion;import replica.ColorPopupMenu;
import android.app.*;import android.os.*;import android.content.*;import android.content.pm.*;import android.graphics.Color;import android.net.Uri;import android.provider.Settings;import android.view.*;import android.widget.*;import android.text.*;import org.json.*;import java.io.*;import java.util.*;

/** OHO menu hierarchy with the accepted ColorOS settings palette and native controls. */
public class MainActivity extends Activity {
 private final IBinder lspPreviewOwner=new Binder();
 private final Runnable previewPublish=this::publishGeometry;
 private String previewHandle,draftColorHandle;
 private HandleSettings.Geometry previewDraft;
 private boolean previewBoth,previewScheduled,draftColorBoth;
 private int draftColor,previewSession=-1,paletteGeneration;
 private Bundle publishedRegions,publishedColors;
 private FrameLayout pageHost;private ColorSettingsScaffold scaffold;private final ColorPageMotion pageMotion=new ColorPageMotion();private int transition;private boolean uiActive,previewNavigation;private AutoCloseable themeObserver;private android.window.OnBackInvokedCallback backCallback;
 private HomeControls homeControls;private ColorPopupMenu openMenu;private ActionChooser chooser;private replica.ColorPaletteSheet colorPalette;private final HashMap<String,ColorSwatch> colorSwatches=new HashMap<>();private boolean resumedOnce,themeDirty;
 private String overridePackage,trialPackage,trialEditor;private boolean moreNavActions;private GestureTrial trial;
 private String restoreChoice,openChoice;private Bundle shortcutGroups=new Bundle();private int[] widgetGridDraft;
 private boolean serviceReceiverRegistered;
 private final BroadcastReceiver serviceStateReceiver=new BroadcastReceiver(){
  @Override public void onReceive(Context context,Intent intent){
   if(!uiActive)return;
   if(homeControls!=null)homeControls.refresh(false);
   else if(screen.equals("permissions"))render();
   else refreshGeometryPreview();
   unavailableChecks=0;pollBackend();
  }
 };
 private LinearLayout content;private String screen="home";private int bg,card,fg,secondary;private final ArrayList<String> history=new ArrayList<>();private final HashMap<String,String> searches=new HashMap<>();private String externalGestureKey;private boolean externalSelect;private ScrollView scroller;private String renderedScreen;private String colorHandle="left";private boolean colorBoth,angleMirrored;private final HashMap<String,Integer> scrollPositions=new HashMap<>();private int renderGeneration;private static boolean migrationRunning;private String archiveStatus="";
 private replica.ColorAppPickerPage appDirectory;private final HashMap<String,Integer> appPositions=new HashMap<>();private ShortcutPicker.Session shortcutSession;private android.content.SharedPreferences prefs;private int navigationEditIndex=-1;private String renderedPageData;private final java.util.concurrent.ExecutorService io=java.util.concurrent.Executors.newSingleThreadExecutor();
 private final HashMap<String,Runnable> directionSummaries=new HashMap<>();
 private boolean checkingUpdate,updateFailed;
 private boolean motionEntering=true;
 private final Handler backendHandler=new Handler(Looper.getMainLooper());private boolean backendQuery,activationTried;private int unavailableChecks;private View trialRuntime;private BackendActions.Capabilities actionCapabilities=BackendActions.Capabilities.NONE;private String activationError="";
 private TextView rootStatus,lspStatus,compatibilityStatus;
 private final Runnable backendPoll=()->pollBackend();
 private void pollBackend(){
  if(!uiActive||backendQuery)return;
  backendQuery=true;RuntimeBackend.query(this,state->{backendQuery=false;if(!uiActive||isDestroyed())return;
   if(state.active())activationError="";
   int session=state.active()?state.raw().getInt("session_starts",0):-1;
   if(session!=previewSession){
    previewSession=session;publishedRegions=publishedColors=null;
    if(session>=0)showGeometryPreview(previewHandle,previewBoth,previewDraft);
   }
   BackendActions.Capabilities available=state.actions();
   boolean capabilityChanged=!available.equals(actionCapabilities);
   actionCapabilities=available;
   refreshRuntimeRows();
   if(capabilityChanged){
    if(homeControls!=null)homeControls.updateActions();
    if(chooser!=null&&screen.equals("actions"))chooser.refresh();
    for(Runnable update:directionSummaries.values())update.run();
    if(screen.equals("navigation_action"))navigationResults(navigationEditIndex,searches.getOrDefault(screen,""));
    if(screen.equals("app_gestures"))render();
   }
   if(trial!=null){
    if(trialRuntime!=null)trialRuntime.setVisibility(state.active()&&state.ready()?View.GONE:View.VISIBLE);
    trial.sync(state);
   }
   if(state.ready()&&!state.requested()&&RootAccess.granted()&&!activationTried&&!RuntimeBackend.starting()){
    activationTried=true;RuntimeBackend.enable(this,error->{activationError=error==null?"":error;if(uiActive&&!isDestroyed()){refreshRuntimeRows();pollBackend();}});
   }
   backendHandler.removeCallbacks(backendPoll);
   boolean trialPending=trial!=null&&trial.pending();
   // A running module from the old APK cannot become current by querying it again.
   // Resume, service changes and edits all request a fresh check independently.
   if(state.connected()&&!state.current()&&!trialPending&&!RuntimeBackend.starting())return;
   boolean updating=importedRevision!=null||trialPending;
   boolean live=trial!=null||homeControls!=null||screen.equals("permissions");
   boolean recovering=!state.ready()||!state.active()&&prefs.getBoolean("enabled",true);
   unavailableChecks=recovering?Math.min(6,unavailableChecks+1):0;
   if(updating||live||recovering||RuntimeBackend.starting()){
    long delay=updating?450:RuntimeBackend.starting()||recovering&&unavailableChecks<=4?1500:trial!=null?3000:8000;
    backendHandler.postDelayed(backendPoll,delay);
   }
  });
 }
 private String lspSummary(){return !activationError.isEmpty()?activationError:RuntimeBackend.starting()?"正在启动":RuntimeBackend.status().message();}
 private String runtimeSummary(){return "Root "+RootAccess.summary()+" · LSPosed "+lspSummary()+(RuntimeBackend.status().limited()?" · 部分动作受限":"");}
 private static void updateLabel(TextView label,String value){if(!value.contentEquals(label.getText()))label.setText(value);}
 private void refreshRuntimeRows(){
  if(homeControls!=null)homeControls.refreshStatus();
  if(rootStatus!=null)updateLabel(rootStatus,RootAccess.summary()+" · 高级材质、系统动作");
  if(lspStatus!=null)updateLabel(lspStatus,lspSummary()+" · 手势识别、输入控制");
  if(compatibilityStatus!=null){
   String detail=RuntimeBackend.status().compatibility();
   if(!detail.contentEquals(compatibilityStatus.getText()))compatibilityStatus.setText(detail);
   compatibilityStatus.setVisibility(detail.isEmpty()?View.GONE:View.VISIBLE);
  }
  if(importedRevision!=null){
   RuntimeBackend.Status state=RuntimeBackend.status();
   if(state.ready()&&importedRevision.equals(state.raw().getString("source_revision"))){
    importedRevision=null;archiveStatus="配置已导入，手势已同步";
    if(screen.equals("backup"))render();
   }
  }
 }
 private void checkRoot(boolean force){RootAccess.check(this,force,state->{if(!uiActive||isDestroyed())return;activationTried=false;activationError="";refreshRuntimeRows();pollBackend();});refreshRuntimeRows();}
 private replica.ToolAnimationPreview.Loop animationPreviews;
 private GestureDistancePreview distancePreview;
 private String updateStatus="";
 private String importedRevision;
 private ReleaseUpdate availableUpdate;
 private final Runnable refreshPageData=()->{
  if(uiActive&&!isFinishing()&&!isDestroyed()&&!Objects.equals(renderedPageData,pageData()))render();
 };
 private final android.content.SharedPreferences.OnSharedPreferenceChangeListener pagePreferenceChanged=(store,key)->{
  if(pageHost==null||!uiActive)return;
  if(trial!=null&&store==prefs&&key!=null&&GestureSnapshot.included(key)){
   trial.edited();scheduleBackendCheck();
  }
  pageHost.removeCallbacks(refreshPageData);pageHost.post(refreshPageData);
 };
 private void observePageData(boolean observe){for(String name:new String[]{"edgeflow","replica_widgets","edgeflow_launcher"}){android.content.SharedPreferences store=getSharedPreferences(name,0);if(observe)store.registerOnSharedPreferenceChangeListener(pagePreferenceChanged);else store.unregisterOnSharedPreferenceChangeListener(pagePreferenceChanged);}}
 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private String appName(){return getString(R.string.app_name);}
 @Override public void onCreate(Bundle b){boolean dark=(getResources().getConfiguration().uiMode&48)==32;setTheme(getResources().getIdentifier(dark?"AppThemeDark":"AppTheme","style",getPackageName()));super.onCreate(b);AppPrefs.defaults(this);prefs=AppPrefs.get(this);if(b!=null)restoreNavigation(b);
  if(this instanceof GestureTrialActivity){
   screen="trial";trialPackage=getIntent().getStringExtra("application");trialEditor=getIntent().getStringExtra("editor");
   if(b==null)angleMirrored=getIntent().getBooleanExtra("mirrored",false);
   setResult(RESULT_FIRST_USER);
  }
  else if(screen.equals("trial")){screen=history.isEmpty()?"home":history.remove(history.size()-1);startTrial(trialPackage);}
  pageHost=new FrameLayout(this);getWindow().setDecorFitsSystemWindows(false);setContentView(pageHost);registerReceiver(serviceStateReceiver,new IntentFilter(getPackageName()+".SERVICE_STATE"),Context.RECEIVER_NOT_EXPORTED);serviceReceiverRegistered=true;render();registerBack();observePageData(true);themeObserver=ColorOsTheme.observe(this,()->runOnUiThread(()->{themeDirty=true;if(uiActive&&!isFinishing()&&!isDestroyed())render();}));migrateWidgetsIfPresent();}
 private void restoreNavigation(Bundle b){
  motionEntering=b.getBoolean("motionEntering",true);
  overridePackage=b.getString("overridePackage");trialPackage=b.getString("trialPackage");moreNavActions=b.getBoolean("moreNavActions");
  if(b.getBundle("shortcutGroups")!=null)shortcutGroups=b.getBundle("shortcutGroups");
  Bundle indexes=b.getBundle("appPositions");if(indexes!=null)for(String route:indexes.keySet())appPositions.put(route,indexes.getInt(route));
  importedRevision=b.getString("importedRevision");
  archiveStatus=b.getString("archiveStatus","");screen=b.getString("screen","home");ArrayList<String> stack=b.getStringArrayList("history");
  if(stack!=null)history.addAll(stack);
  restoreChoice=b.getString("openChoice");
  widgetGridDraft=b.getIntArray("widgetGridDraft");
  if(widgetGridDraft!=null&&(widgetGridDraft.length!=2||!replica.WidgetGrid.dimensions(widgetGridDraft[0],widgetGridDraft[1])))widgetGridDraft=null;
  if(screen.equals("launcher_columns")){
   if(!history.isEmpty()&&history.get(history.size()-1).equals("launcher"))history.remove(history.size()-1);
   screen="launcher";restoreChoice="columns";
  }
  externalGestureKey=b.getString("externalGestureKey");externalSelect=b.getBoolean("externalSelect");
  colorHandle=b.getString("colorHandle","left");colorBoth=b.getBoolean("colorBoth");angleMirrored=b.getBoolean("angleMirrored");
  navigationEditIndex=b.getInt("navigationEditIndex",-1);
  Bundle positions=b.getBundle("positions"),filters=b.getBundle("filters");
  if(positions!=null)for(String route:positions.keySet())scrollPositions.put(route,positions.getInt(route));
  if(filters!=null)for(String route:filters.keySet())searches.put(route,filters.getString(route,""));
  String key=b.getString("chooserKey"),owner=b.getString("chooserOwner");
  if(key!=null&&ActionTarget.isKey("target_app_"+key)&&(isHandlePage(owner)||("app_gestures".equals(owner)&&Objects.equals(overridePackage,GestureMapping.packageOf(key))))){
   chooser=new ActionChooser(key,owner);
   scrollPositions.putIfAbsent("actions",Math.max(0,b.getInt("chooserScroll")));
   // Saved states before the directory used a sheet on the side page.
   if(!screen.equals("actions")&&!history.contains("actions")){
    if(screen.equals(owner)){history.add(owner);screen="actions";}
    else {int index=history.lastIndexOf(owner);if(index>=0)history.add(index+1,"actions");}
   }
  }
  if(screen.equals("app_gestures")&&!GestureMapping.validPackage(overridePackage))screen="overrides";
  if(screen.equals("color")||(screen.equals("actions")&&chooser==null)||
     (isExternalActionPage()&&(externalGestureKey==null||!ActionTarget.isKey("target_app_"+externalGestureKey))))
   screen=history.isEmpty()?"home":history.remove(history.size()-1);
 }
 @Override public void onSaveInstanceState(Bundle b){
  super.onSaveInstanceState(b);b.putBoolean("motionEntering",motionEntering);b.putString("archiveStatus",archiveStatus);b.putString("screen",screen);b.putStringArrayList("history",new ArrayList<>(history));
  b.putString("importedRevision",importedRevision);
  b.putString("externalGestureKey",externalGestureKey);b.putBoolean("externalSelect",externalSelect);
  b.putString("colorHandle",colorHandle);b.putBoolean("colorBoth",colorBoth);b.putBoolean("angleMirrored",angleMirrored);
  b.putInt("navigationEditIndex",navigationEditIndex);
  rememberDirectory();Bundle indexes=new Bundle();appPositions.forEach(indexes::putInt);b.putBundle("appPositions",indexes);
  if(scroller!=null)scrollPositions.put(screen,scroller.getScrollY());
  Bundle positions=new Bundle(),filters=new Bundle();
  scrollPositions.forEach(positions::putInt);searches.forEach(filters::putString);
  b.putBundle("positions",positions);b.putBundle("filters",filters);
  if(chooser!=null){b.putString("chooserKey",chooser.key);b.putString("chooserOwner",chooser.owner);}
  b.putString("openChoice",openChoice);b.putString("overridePackage",overridePackage);b.putString("trialPackage",trialPackage);b.putBoolean("moreNavActions",moreNavActions);
  if(widgetGridDraft!=null)b.putIntArray("widgetGridDraft",widgetGridDraft.clone());
  b.putBundle("shortcutGroups",shortcutSession==null?shortcutGroups:shortcutSession.expandedGroups());
 }
 @Override public void onResume(){
  super.onResume();uiActive=true;unavailableChecks=0;previewNavigation=false;boolean first=!resumedOnce;resumedOnce=true;
  if(themeDirty||!first&&!Objects.equals(renderedPageData,pageData()))render();
  else{if(!first&&homeControls!=null)homeControls.refresh(false);refreshGeometryPreview();}
  if(trial!=null)trial.activate();
  activationTried=false;activationError="";checkRoot(false);pollBackend();
  resumeAnimationPreviews();
  if(restoreChoice!=null){
   String choice=restoreChoice;boolean columns=choice.equals("columns");restoreChoice=null;
   String owner=choice.equals("widget_grid")?"widgets":columns?"launcher":"tasks";
   if(screen.equals(owner))scaffold.root.post(()->{
    if(uiActive&&screen.equals(owner)){if(choice.equals("widget_grid"))widgetGrid();else chooseCount(columns);}
   });
  }
 }
 @Override public void onPause(){
  uiActive=false;if(trial!=null)trial.deactivate();dismissMenu();
  backendHandler.removeCallbacks(backendPoll);
  if(animationPreviews!=null)animationPreviews.stop();
  if(distancePreview!=null)distancePreview.clear();
  dismissColorPalette();if(content!=null)android.transition.TransitionManager.endTransitions(content);endGeometryPreview();pageMotion.cancel();super.onPause();
 }
 @Override public void onStop(){endGeometryPreview();super.onStop();}
 @Override public boolean dispatchTouchEvent(MotionEvent event){
  if(trial!=null)trial.applicationTouch(event);
  return super.dispatchTouchEvent(event);
 }
 /** Returning from an overlay does not invalidate a settings page. Compare only its displayed data. */
 private String pageData(){
  if(screen.equals("tool_animations")||animationTool()!=null){
   StringBuilder state=new StringBuilder();for(replica.ToolAnimation tool:replica.ToolAnimation.values())
    state.append(tool.selection(prefs,true).id).append('/').append(tool.selection(prefs,false).id).append(';');
   return state.toString();
  }
  if(screen.equals("actions")||screen.equals("app_gestures")||isHandlePage(screen)||screen.equals("home"))
   return getSharedPreferences("edgeflow_launcher",0).getString("layout_v2","");
  if(screen.equals("widgets")){SharedPreferences w=getSharedPreferences("replica_widgets",0);return w.getBoolean("loop",false)+"/"+replica.WidgetLayout.columns(w)+"/"+replica.WidgetLayout.rows(w);}
  if(screen.equals("tools"))return Boolean.toString(prefs.getBoolean(AppPrefs.QUICK_TOOLS_ACTION_ACCENT,false));
  if(screen.equals("launcher")){android.content.SharedPreferences store=getSharedPreferences("edgeflow_launcher",0);return LauncherLayout.load(store).recent+":"+store.getInt("columns",4);}
  if(screen.equals("tasks"))return Integer.toString(getSharedPreferences("edgeflow_launcher",0).getInt("recent_limit",10));
  if(screen.equals("navigation"))return Arrays.toString(NavigationConfig.load(this))+NavigationConfig.size(this);
  if(screen.equals("permissions"))return (GestureService.instance()!=null)+":"+getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())+":"+permissionState(android.Manifest.permission.CAMERA)+permissionState(android.Manifest.permission.POST_NOTIFICATIONS)+permissionState(android.Manifest.permission.BLUETOOTH_CONNECT)+getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted();
  return "";
 }
 private void hideSearchKeyboard(){
  View focus=getCurrentFocus();
  if(focus instanceof EditText){
   getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(),0);
   focus.clearFocus();
  }
 }
 @Override public void onBackPressed(){
  previewNavigation=false;endGeometryPreview();hideSearchKeyboard();
  if(screen.equals("home")||this instanceof GestureTrialActivity){finish();return;}
  if(screen.equals("actions"))chooser=null;
  if(isExternalActionPage())externalGestureKey=null;
  transition=-1;screen=history.isEmpty()?"home":history.remove(history.size()-1);render();
 }
 private void page(String name){
  hideSearchKeyboard();endGeometryPreview();transition=1;
  if(scroller!=null)scrollPositions.put(screen,scroller.getScrollY());
  history.add(screen);screen=name;render();
 }
 private TextView text(String s,int sp,int color){TextView t=new TextView(this);t.setText(s);if(sp==16||sp==12)t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,sp==16?ColorOsTheme.titleSize(this):ColorOsTheme.summarySize(this));else t.setTextSize(sp);t.setTextColor(color);t.setTypeface(ColorOsTheme.typeface(this,400));t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
 private void render(){
  if(distancePreview!=null){distancePreview.clear();distancePreview=null;}
  if(animationPreviews!=null){animationPreviews.stop();animationPreviews=null;}
  if(trial!=null){trial.deactivate();trial=null;trialRuntime=null;}
  if(themeDirty&&chooser!=null)chooser.scaffold=null;
  closeAppDirectory();closeShortcutPage();dismissMenu();homeControls=null;rootStatus=lspStatus=compatibilityStatus=null;colorSwatches.clear();directionSummaries.clear();themeDirty=false;
  if(scroller!=null&&screen.equals(renderedScreen))scrollPositions.put(screen,scroller.getScrollY());renderedScreen=screen;
  endGeometryPreview();renderGeneration++;boolean dark=ColorOsTheme.dark(this);
  bg=ColorOsTheme.background(this);card=ColorOsTheme.card(this);fg=ColorOsTheme.text(this);secondary=ColorOsTheme.secondary(this);
  ColorOsTheme.install(this);
  if(screen.equals("actions")&&chooser!=null&&chooser.scaffold!=null){
   scaffold=chooser.scaffold;scroller=scaffold.scroll;content=scaffold.content;chooser.refresh();
   pageMotion.show(pageHost,scaffold.root,transition);transition=0;renderedPageData=pageData();return;
  }
  scaffold=new ColorSettingsScaffold(this,pageTitle(),screen.equals("home"),this::onBackPressed);
  if(screen.equals("home"))scaffold.setMore(this::moreMenu,"更多选项");
  if(uiActive&&(screen.equals("home")||screen.equals("permissions")||screen.equals("trial")||screen.equals("actions")))scheduleBackendCheck();
  scroller=scaffold.scroll;content=scaffold.content;
  switch(screen){
   case "backend":permissions();break;
   case "left":case "right":case "extra_left":case "extra_right":case "extra2_left":case "extra2_right":side(screen);break;
   case "trial":trialPage();break;case "overrides":overrideList();break;case "override_picker":overridePicker();break;case "app_gestures":appGestures();break;case "panels":panels();break;case "tool_animations":animationTools();break;case "ranges":rangeList();break;case "actions":actionDirectory();break;case "advanced":advanced();break;case "gestures":gestureSettings();break;case "angle":angleSettings();break;case "exceptions":excludedApps();break;
   case "touchpad":touchpadSettings();break;case "navigation":navigationSettings();break;case "launcher":launcherSettings();break;case "tasks":taskSettings();break;case "widgets":widgetSettings();break;case "tools":toolsSettings();break;case "keyboard":keyboardSettings();break;
   case "action_app":applicationActionSettings();break;case "action_shortcut":shortcutActionSettings();break;case "navigation_action":navigationActionSettings();break;
   case "permissions":permissions();break;case "backup":backup();break;case "widget_migration":widgetMigrationReport();break;case "about":about();break;default:if(animationTool()!=null)animationOptions(animationTool());else if(rangeHandle()!=null)rangeEditor(rangeHandle());else home();break;
  }
  int y=scrollPositions.getOrDefault(screen,0);ScrollView currentScroll=scroller;if(y>0)currentScroll.post(()->currentScroll.scrollTo(0,y));
  pageMotion.show(pageHost,scaffold.root,transition);transition=0;renderedPageData=pageData();refreshGeometryPreview();
  resumeAnimationPreviews();
 }
 private void resumeAnimationPreviews(){
  replica.ToolAnimationPreview.Loop loop=animationPreviews;
  if(uiActive&&loop!=null)pageMotion.whenSettled(()->{if(uiActive&&loop==animationPreviews)loop.start();});
 }
 private String pageTitle(){if(animationTool()!=null)return animationTool().title+"动画";if(rangeHandle()!=null)return "触钮范围";return switch(screen){case "backend"->"权限与运行";case "trial"->"手势试划";case "overrides"->"按应用设置";case "override_picker"->"选择应用";case "app_gestures"->packageTitle(overridePackage);case "panels"->"面板与工具";case "tool_animations"->"动画设置";case "ranges"->"触钮范围";case "actions"->"选择操作";case "left","right","extra_left","extra_right","extra2_left","extra2_right"->handleTitle(screen);case "advanced"->"高级设置";case "gestures"->"手势设置";case "angle"->"手势角度";case "exceptions"->"应用例外";case "touchpad"->"虚拟触控板";case "navigation"->"虚拟导航键";case "launcher"->"快速启动";case "tasks"->"任务切换器";case "widgets"->"小组件面板";case "tools"->"快速工具";case "keyboard"->"键盘快捷方式";case "navigation_action"->"选择导航动作";case "action_app"->"启动指定应用";case "action_shortcut"->"应用快捷方式";case "permissions"->"权限与运行";case "backup"->"备份与恢复";case "widget_migration"->"插件迁移结果";case "about"->"关于 "+appName();default->appName();};}
 private ImageView icon(String name,String description){return icon(name,description,false);}
 private ImageView icon(String name,String description,boolean accent){ImageView view=new ImageView(this);view.setImageDrawable(replica.SystemIcons.raw(this,name));Runnable tint=()->view.setColorFilter(accent?ColorOsTheme.accent(this):ColorOsTheme.text(this));tint.run();ColorOsTheme.watch(view,tint);view.setScaleType(ImageView.ScaleType.FIT_CENTER);view.setContentDescription(description);return view;}
 private LinearLayout card(){return card(content);}
 private LinearLayout card(LinearLayout parent){
  LinearLayout box=new LinearLayout(this);
  box.setOrientation(LinearLayout.VERTICAL);
  box.setPadding(dp(4),dp(1),dp(4),dp(1));
  box.setBackground(replica.PanelStyle.shape(this,card,20));
  LinearLayout.LayoutParams margin=new LinearLayout.LayoutParams(-1,-2);
  margin.bottomMargin=dp(14);
  parent.addView(box,margin);
  return box;
 }
 private TextView note(String value){return note(content,value);}
 private TextView note(LinearLayout parent,String value){TextView view=text(value,14,secondary);view.setLineSpacing(0,1.2f);view.setPadding(dp(12),dp(2),dp(12),dp(18));parent.addView(view);return view;}
 private void divider(LinearLayout box){
  if(box.getChildCount()==0||"settings_divider".equals(box.getChildAt(box.getChildCount()-1).getTag()))return;
  View line=new View(this);
  line.setTag("settings_divider");
  line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  line.setBackgroundColor((fg&0x00ffffff)|0x10000000);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Math.max(1,dp(.33f)));
  lp.leftMargin=lp.rightMargin=dp(12);
  box.addView(line,lp);
 }
 private LinearLayout group(String heading){
  if(!heading.isEmpty()){
   TextView label=text(heading,12,secondary);
   label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,ColorOsTheme.sectionSize(this));
   label.setTypeface(ColorOsTheme.typeface(this,500));
   label.setPadding(dp(16),dp(10),dp(16),dp(8));
   label.setAccessibilityHeading(true);
   content.addView(label);
  }
  return card();
 }
 private LinearLayout row(LinearLayout box,String title,String detail){
  divider(box);
  LinearLayout row=new LinearLayout(this);
  row.setBaselineAligned(false);
  row.setGravity(Gravity.CENTER_VERTICAL);
  boolean hasDetail=detail!=null&&!detail.isEmpty();
  int vertical=dp(hasDetail?8:2);
  // The card already supplies 4 dp. A switch adds another 2 dp inside its tap target.
  row.setPadding(dp(12),vertical,dp(10),vertical);
  row.setMinimumHeight(ColorOsTheme.preferenceHeight(row.getContext())+(hasDetail?dp(10):0));
  LinearLayout labels=new LinearLayout(this);
  labels.setOrientation(LinearLayout.VERTICAL);
  TextView rowTitle=text(title,16,fg);
  rowTitle.setTypeface(ColorOsTheme.typeface(this,500));
  rowTitle.setLineSpacing(0,1.05f);
  labels.addView(rowTitle);
  if(hasDetail){
   TextView sub=text(detail,12,secondary);
   sub.setLineSpacing(0,1.2f);
   sub.setPadding(0,dp(4),dp(4),0);
   labels.addView(sub);
  }
  row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
  box.addView(row);
  return row;
 }
 private LinearLayout link(LinearLayout box,String title,String detail,Runnable action){
  LinearLayout row=row(box,title,detail);
  ImageView arrow=new ImageView(this);
  arrow.setImageDrawable(replica.SystemIcons.raw(this,"com.android.settings:ic_arrow_forward"));
  arrow.setScaleType(ImageView.ScaleType.FIT_CENTER);
  arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  Runnable tint=()->arrow.setColorFilter(ColorOsTheme.tertiary(this));
  tint.run();
  ColorOsTheme.watch(arrow,tint);
  row.addView(arrow,new LinearLayout.LayoutParams(dp(18),dp(18)));
  row.setContentDescription(title);
  row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x15808080),null,replica.PanelStyle.shape(this,Color.WHITE,16)));
  row.setOnClickListener(v->action.run());
  return row;
 }
 private void toggle(LinearLayout box,String title,String detail,String key,boolean def){LinearLayout r=row(box,title,detail);ColorSwitch sw=new ColorSwitch(this);sw.setChecked(prefs.getBoolean(key,def));sw.setContentDescription(title);r.addView(sw);sw.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean(key,on).apply();renderedPageData=pageData();reload();});r.setOnClickListener(v->sw.commitSelection(!sw.isChecked()));}
 private void scheduleBackendCheck(){
  if(!uiActive)return;
  backendHandler.removeCallbacks(backendPoll);backendHandler.postDelayed(backendPoll,220);
 }
 private void reload(){refreshGeometryPreview();scheduleBackendCheck();}
 private void home(){new HomeControls();}
 private void beginListChange(LinearLayout parent){
  android.transition.TransitionManager.endTransitions(parent);
  if(!parent.isLaidOut()||!android.animation.ValueAnimator.areAnimatorsEnabled())return;
  android.transition.TransitionSet changes=new android.transition.TransitionSet().setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
  changes.addTransition(new android.transition.ChangeBounds().setDuration(replica.ColorMotion.EXPAND_MS).setInterpolator(replica.ColorMotion.ENTER));
  changes.addTransition(new android.transition.Fade().setDuration(120).setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator()));
  android.transition.TransitionManager.beginDelayedTransition(parent,changes);
 }
 /** Keep switches, the title and scroll position alive when state changes. */
 private final class HomeControls {
  final ColorSwitch enabled;final TextView status,add,remove,runtimeSummary,help;final LinearLayout body,pairsHost;
  final ArrayList<LinearLayout> pairs=new ArrayList<>();final HashMap<String,ColorSwitch> switches=new HashMap<>();final HashMap<String,View> markers=new HashMap<>();
  final HashMap<String,TextView> actions=new HashMap<>();
  boolean binding;
  HomeControls(){
   homeControls=this;
   LinearLayout master=card();LinearLayout masterRow=row(master,"边缘手势","已关闭");status=(TextView)((LinearLayout)masterRow.getChildAt(0)).getChildAt(1);
   enabled=new ColorSwitch(MainActivity.this);enabled.setChecked(prefs.getBoolean("enabled",true));enabled.setContentDescription("启用手势");masterRow.addView(enabled);
   enabled.setOnCheckedChangeListener((v,on)->{if(binding)return;prefs.edit().putBoolean("enabled",on).apply();activationTried=false;activationError="";refresh(false);reload();if(on)checkRoot(false);pollBackend();});masterRow.setOnClickListener(v->enabled.commitSelection(!enabled.isChecked()));

   LinearLayout runtime=link(master,"权限与运行",runtimeSummary(),()->{page("permissions");pollBackend();});runtimeSummary=(TextView)((LinearLayout)runtime.getChildAt(0)).getChildAt(1);
   help=note("");
   body=new LinearLayout(MainActivity.this);body.setOrientation(LinearLayout.VERTICAL);content.addView(body,new LinearLayout.LayoutParams(-1,-2));
   pairsHost=new LinearLayout(MainActivity.this);pairsHost.setOrientation(LinearLayout.VERTICAL);body.addView(pairsHost,new LinearLayout.LayoutParams(-1,-2));
   LinearLayout controls=new LinearLayout(MainActivity.this);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(48));cp.bottomMargin=dp(20);body.addView(controls,cp);
   add=button("添加触钮",()->{int n=HandleSettings.pairCount(prefs);if(n>=3)return;endGeometryPreview();HandleSettings.addPair(prefs);refresh(true);reload();});
   remove=button("移除触钮",MainActivity.this::removePair);controls.addView(add,new LinearLayout.LayoutParams(0,-1,1));LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-1,1);rp.leftMargin=dp(12);controls.addView(remove,rp);
   LinearLayout settings=card(body);
   link(settings,"触钮范围","宽度、大小和位置",()->page(HandleSettings.pairCount(prefs)==1&&HandleSettings.linked(prefs,"left")?"range_left":"ranges"));
   link(settings,"面板与工具","快速工具、小组件和其他手势面板",()->page("panels"));
   link(settings,"手势设置","方向、距离和振动",()->page("gestures"));
   link(settings,"手势试划","查看识别结果，调整距离和时间",()->startTrial(null));
   link(settings,"高级设置","应用例外与隐藏条件",()->page("advanced"));
   refresh(false);
  }
  void refreshStatus(){
   boolean active=enabled.isChecked();
   updateLabel(status,!active?"已关闭":RootAccess.granted()?RuntimeBackend.status().homeLabel():"等待授权");
   updateLabel(runtimeSummary,runtimeSummary());
   String guide="";
   if(!active)guide="开启后，可以从屏幕边缘向内滑动，执行下方设置的操作。";
   else if(!RootAccess.granted()&&RootAccess.state()!=RootAccess.State.CHECKING&&RootAccess.state()!=RootAccess.State.UNKNOWN)
    guide="请在「权限与运行」中检查 Root 授权和 LSPosed 作用域。";
   else if(!switches.isEmpty()&&switches.values().stream().noneMatch(ColorSwitch::isChecked))
    guide="先开启一个触钮，再从对应的屏幕边缘向内滑动。";
   updateLabel(help,guide);help.setVisibility(guide.isEmpty()?View.GONE:View.VISIBLE);
  }
  void updateActions(){
   for(TextView label:actions.values())updateLabel(label,overviewTitle((String)label.getTag()));
  }
  void refresh(boolean animate){
   if(homeControls!=this)return;binding=true;
   try{
    int count=HandleSettings.pairCount(prefs);if(animate)beginListChange(body);
    while(pairs.size()>count){int index=pairs.size()-1;String prefix=index==1?"extra_":"extra2_";switches.remove(prefix+"left");switches.remove(prefix+"right");markers.remove(prefix+"left");markers.remove(prefix+"right");actions.keySet().removeIf(k->k.startsWith("action_"+prefix));pairsHost.removeView(pairs.remove(index));}
    while(pairs.size()<count){int index=pairs.size();LinearLayout pair=card(pairsHost);pairs.add(pair);String prefix=index==0?"":index==1?"extra_":"extra2_";handleRow(pair,prefix+"left");handleRow(pair,prefix+"right");}
    boolean active=prefs.getBoolean("enabled",true);enabled.setChecked(active);
    for(Map.Entry<String,ColorSwitch> item:switches.entrySet()){String id=item.getKey();boolean on=prefs.getBoolean(id+"_enabled",!GestureHandleConfig.isExtra(id));item.getValue().setChecked(on);setGroupMarker(markers.get(id),id,on);}
    refreshStatus();
    enableTree(pairsHost,active);pairsHost.setAlpha(active?1:.4f);
    add.setEnabled(active&&count<3);remove.setVisibility(count>1?View.VISIBLE:View.GONE);remove.setEnabled(active&&count>1);add.setAlpha(count<3?1:.35f);remove.setAlpha(count>1?1:.35f);
   }finally{binding=false;}refreshGeometryPreview();
  }
 }
 private void enableTree(View v,boolean enabled){v.setEnabled(enabled);if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)enableTree(((ViewGroup)v).getChildAt(i),enabled);}
 private TextView button(String title,Runnable action){TextView t=text(title,15,ColorOsTheme.accent(this));t.setGravity(Gravity.CENTER);t.setBackground(ColorDialogBuilder.touchBackground(this,card,24));t.setContentDescription(title);t.setOnClickListener(v->action.run());return t;}
 private String handleTitle(String id){return GestureMapping.handleTitle(id);}
 private static final String[] DIRECTIONS={"straight","up","down"};
 private static int directionRotation(String id,int i){return GestureHandleConfig.isLeft(id)?(i==0?180:i==1?135:225):(i==0?0:i==1?45:-45);}
 private String overviewTitle(String action){return "none".equals(action)?"无":actionTitle(action);}
 private void overviewLine(LinearLayout parent,String id,boolean longer,Map<String,?> config){
  LinearLayout line=new LinearLayout(this);line.setBaselineAligned(false);line.setGravity(Gravity.TOP);
  line.setPadding(dp(12),0,dp(12),dp(6));parent.addView(line);
  TextView caption=text(longer?"长滑":"短滑",12,secondary);caption.setPadding(0,0,dp(10),0);line.addView(caption);
  boolean stack=getResources().getConfiguration().screenWidthDp*getResources().getDisplayMetrics().density<dp(104)+ColorOsTheme.summarySize(this)*18;
  LinearLayout cells=new LinearLayout(this);cells.setBaselineAligned(false);
  cells.setOrientation(stack?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
  line.addView(cells,new LinearLayout.LayoutParams(0,-2,1));
  for(int i=0;i<DIRECTIONS.length;i++){
   String action=GestureHandleConfig.resolveAction(config,null,id,DIRECTIONS[i],longer);
   TextView value=text(overviewTitle(action),12,secondary);value.setTag(action);
   value.setLineSpacing(0,1.08f);value.setPadding(0,0,dp(2),stack&&i<2?dp(4):0);
   android.graphics.drawable.RotateDrawable arrow=new android.graphics.drawable.RotateDrawable();
   arrow.setDrawable(replica.SystemIcons.raw(this,"status_bar_qs_back_arrow"));
   arrow.setFromDegrees(directionRotation(id,i));arrow.setToDegrees(directionRotation(id,i));arrow.setLevel(10000);
   arrow.setTint(secondary);arrow.setBounds(0,0,dp(15),dp(15));
   if(getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL)value.setCompoundDrawables(null,null,arrow,null);
   else value.setCompoundDrawables(arrow,null,null,null);
   value.setCompoundDrawablePadding(dp(2));
   cells.addView(value,stack?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
   homeControls.actions.put(GestureHandleConfig.actionKey(id,DIRECTIONS[i],longer),value);
  }
 }
 private void handleRow(LinearLayout box,String id){
  divider(box);LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);
  item.setPadding(0,0,0,dp(6));item.setBackground(ColorDialogBuilder.touchBackground(this,Color.TRANSPARENT,16));
  box.addView(item);Map<String,?> config=prefs.getAll();boolean active=GestureHandleConfig.flag(config,id+"_enabled",!GestureHandleConfig.isExtra(id));
  LinearLayout header=row(item,handleTitle(id),null);
  View color=new View(this);color.setContentDescription(handleTitle(id)+"区域标识");
  LinearLayout.LayoutParams dot=new LinearLayout.LayoutParams(dp(10),dp(10));dot.rightMargin=dp(12);header.addView(color,dot);
  ColorSwitch sw=new ColorSwitch(this);sw.setChecked(active);sw.setContentDescription("启用"+handleTitle(id));header.addView(sw);
  overviewLine(item,id,false,config);
  if(GestureHandleConfig.flag(config,id+"_long_enabled",true))overviewLine(item,id,true,config);
  HomeControls owner=homeControls;owner.switches.put(id,sw);owner.markers.put(id,color);
  sw.setOnCheckedChangeListener((v,on)->{
   if(homeControls!=owner||owner.binding)return;
   prefs.edit().putBoolean(id+"_enabled",on).apply();setGroupMarker(color,id,on);owner.refreshStatus();reload();
  });
  item.setContentDescription(handleTitle(id));item.setOnClickListener(v->page(id));
 }
 private void dismissMenu(){if(openMenu!=null){openMenu.dismissImmediately();openMenu=null;}}
 private void removePair(){
  int count=HandleSettings.pairCount(prefs);if(count<=1||homeControls==null)return;
  new ColorDialogBuilder(this).setSettingsConfirmation().setTitle("移除第 "+count+" 对触钮？").setMessage("这组触钮的动作和位置会保留，下次添加时可以继续用。")
   .setNegativeButton("取消",null).setPositiveDestructive("移除",(d,n)->{
    if(homeControls==null||HandleSettings.pairCount(prefs)!=count)return;
    endGeometryPreview();String prefix=count==3?"extra2_":"extra_";
    prefs.edit().putBoolean(prefix+"left_enabled",false).putBoolean(prefix+"right_enabled",false).putInt("handle_pair_count",count-1).apply();
    homeControls.refresh(true);reload();
   }).show();
 }
 private void moreMenu(View anchor){dismissMenu();openMenu=new ColorPopupMenu(anchor).setItems(new String[]{"权限与运行","备份与恢复","恢复默认设置","关于"},n->{switch(n){case 0:page("permissions");break;case 1:page("backup");break;case 2:resetSettings();break;case 3:page("about");break;}}).setDividerBefore(3).show();}
 private void resetSettings(){new ColorDialogBuilder(this).setSettingsConfirmation().setTitle("恢复默认设置？").setMessage("重置触钮、手势动作和识别设置。面板布局、应用快捷方式和已绑定的插件保留。").setNegativeButton("取消",null).setPositiveDestructive("恢复",(d,n)->{AppPrefs.resetGestures(this);history.clear();screen="home";scrollPositions.clear();reload();render();}).show();}
 private String permissionState(String permission){return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED?"已允许":"未允许";}
 private void permissionRow(LinearLayout box,String name,String use,String permission){
  link(box,name,permissionState(permission)+" · "+use,()->{
   if(checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED)open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
   else requestPermissions(new String[]{permission},10);
  });
 }
 @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
  super.onRequestPermissionsResult(code,permissions,results);if(code==10&&screen.equals("permissions"))render();
 }
 private void permissions(){
  LinearLayout required=group("必需授权");
  LinearLayout rootRow=link(required,"Root",RootAccess.summary()+" · 高级材质、系统动作",()->checkRoot(true));rootStatus=(TextView)((LinearLayout)rootRow.getChildAt(0)).getChildAt(1);
  LinearLayout lspRow=link(required,"LSPosed",lspSummary()+" · 手势识别、输入控制",()->{Intent launch=getPackageManager().getLaunchIntentForPackage("org.lsposed.manager");if(launch!=null)open(launch);else toast("请从 LSPosed 通知打开管理器");});lspStatus=(TextView)((LinearLayout)lspRow.getChildAt(0)).getChildAt(1);
  compatibilityStatus=note("");
  refreshRuntimeRows();
  note("在 LSPosed 中启用 Color Hand Operation，作用域为系统框架和系统界面，重启后生效。连接状态会自动刷新。");
  LinearLayout service=group("后台运行");
  link(service,"后台运行",getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())?"已允许后台运行":"允许不受电池优化限制",()->open(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:"+getPackageName()))));
  link(service,"系统自启动","前往 ColorOS 自启动设置",()->ActionExecutor.root(this,"am start -n com.oplus.battery/com.oplus.startupapp.view.StartupAppListActivity","系统自启动"));
  LinearLayout features=group("按功能授权");
  Intent magnificationSettings=new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
  if(magnificationSettings.resolveActivity(getPackageManager())!=null)
   link(features,"系统内容放大","在系统设置中打开「视觉 → 内容放大」",()->open(magnificationSettings));
  permissionRow(features,"相机","手电筒",android.Manifest.permission.CAMERA);
  permissionRow(features,"蓝牙","蓝牙快捷开关",android.Manifest.permission.BLUETOOTH_CONNECT);
  link(features,"勿扰访问权限",(getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted()?"已允许":"未允许")+" · 声音模式与勿扰",()->open(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
 }
 private void backup(){if(!archiveStatus.isEmpty())note(archiveStatus);LinearLayout g=card();link(g,"导出配置","手势、面板和快捷键，以及插件绑定信息",()->openDocument(true));link(g,"导入配置","恢复配置；插件需要重新绑定",()->openDocument(false));if(new File(getFilesDir(),"migration-widgets-report.json").isFile()){g=card();link(g,"插件迁移结果","查看需要重新设置的组件",this::showWidgetMigrationReport);}}
 private void about(){
  String version="";try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(PackageManager.NameNotFoundException ignored){}
  LinearLayout identity=card();identity.setGravity(Gravity.CENTER_HORIZONTAL);identity.setPadding(dp(16),dp(28),dp(16),dp(24));
  ImageView appIcon=new ImageView(this);appIcon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));identity.addView(appIcon,new LinearLayout.LayoutParams(dp(68),dp(68)));
  TextView name=text(appName(),20,fg);name.setTypeface(ColorOsTheme.typeface(this,600));name.setPadding(0,dp(14),0,dp(4));identity.addView(name);identity.addView(text(version,14,secondary));
  note("按 One Hand Operation+ 的操作方式设计，采用 ColorOS 风格界面。");
  aboutLinks(version);
 }
 private void aboutLinks(String installed){
  LinearLayout links=card();
  LinearLayout check=link(links,"检查更新",updateStatus.isEmpty()?null:updateStatus,()->checkUpdate(installed));
  check.setEnabled(!checkingUpdate);
  if(!updateStatus.isEmpty())check.setStateDescription(updateStatus);
  ReleaseUpdate release=availableUpdate;
  if(release!=null){
   if(release.apkUrl!=null)link(links,"下载 "+release.version+" APK",null,()->openWeb(release.apkUrl));
   link(links,"查看更新说明",null,()->openWeb(release.notesUrl));
  }else if(updateFailed){
   link(links,"查看发布页",null,()->openWeb(ReleaseUpdate.LATEST));
  }
  link(links,"GitHub 主页","FallmoonXD/Color-Hand-Operation",()->openWeb(ReleaseUpdate.HOME));
 }
 private void checkUpdate(String installed){
  if(checkingUpdate)return;
  checkingUpdate=true;updateFailed=false;availableUpdate=null;updateStatus="正在连接 GitHub…";
  render();
  io.execute(()->{
   try{
    ReleaseUpdate release=ReleaseUpdate.check(installed);
    runOnUiThread(()->finishUpdate(release));
   }catch(IOException|JSONException|SecurityException failure){
    android.util.Log.w("ReleaseUpdate","Could not check the latest release",failure);
    runOnUiThread(()->finishUpdate(null));
   }
  });
 }
 private void finishUpdate(ReleaseUpdate release){
  if(isFinishing()||isDestroyed())return;
  checkingUpdate=false;
  updateFailed=release==null;
  if(updateFailed)updateStatus="检查失败，点此重试或查看发布页";
  else if(release.comparedToInstalled>0){availableUpdate=release;updateStatus="发现新版本 "+release.version;}
  else if(release.comparedToInstalled==0)updateStatus="已是最新版本";
  else updateStatus="当前版本高于最新正式版 "+release.version;
  if(screen.equals("about"))render();
 }
 private void openWeb(String url){
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
  catch(ActivityNotFoundException|SecurityException unavailable){toast("没有可用的应用打开此链接");}
 }
 private void preview(String id){RuntimeBackend.preview(this,id,replica.NativeState.defaultGesture(this),error->{if(error!=null)toast(error);});}
 private void side(String id){
  LinearLayout shortActions=group("短距离滑动");directionRows(shortActions,id,false);
  LinearLayout longActions=group("");LinearLayout switchRow=row(longActions,"长距离滑动","滑到长滑距离并按住，可执行另一组操作。");ColorSwitch longer=new ColorSwitch(this);longer.setChecked(prefs.getBoolean(id+"_long_enabled",true));longer.setContentDescription("长距离滑动");switchRow.addView(longer);
  divider(longActions);View longLine=longActions.getChildAt(longActions.getChildCount()-1);LinearLayout longRows=new LinearLayout(this);longRows.setOrientation(LinearLayout.VERTICAL);longActions.addView(longRows);directionRows(longRows,id,true);longRows.setVisibility(longer.isChecked()?View.VISIBLE:View.GONE);longLine.setVisibility(longer.isChecked()?View.VISIBLE:View.GONE);
  longer.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean(id+"_long_enabled",on).apply();beginListChange(content);longRows.setVisibility(on?View.VISIBLE:View.GONE);longLine.setVisibility(on?View.VISIBLE:View.GONE);reload();});switchRow.setOnClickListener(v->longer.commitSelection(!longer.isChecked()));
  LinearLayout adjust=group("触钮设置");LinearLayout align=row(adjust,"对齐触钮","左侧和右侧保持相同的尺寸和位置");ColorSwitch linked=new ColorSwitch(this);linked.setChecked(HandleSettings.linked(prefs,id));linked.setContentDescription("对齐触钮");align.addView(linked);
  link(adjust,"触钮范围","宽度、大小和位置",()->page("range_"+id));
  link(adjust,"手势试划","查看识别结果",()->startTrial(null));
  linked.setOnCheckedChangeListener((v,on)->{
   endGeometryPreview();if(on)HandleSettings.write(prefs,id,HandleSettings.read(prefs,id),true);
   prefs.edit().putBoolean(HandleSettings.linkedKey(id),on).apply();reload();
  });
  align.setOnClickListener(v->linked.commitSelection(!linked.isChecked()));
 }
 private String rangeHandle(){
  if(!screen.startsWith("range_"))return null;
  String id=screen.substring(6);return isHandlePage(id)?id:null;
 }
 private void rangeList(){
  trialLink(null);
  LinearLayout list=card();
  for(int i=0;i<HandleSettings.pairCount(prefs)*2;i++){
   String id=GestureHandleConfig.IDS[i];
   boolean linked=HandleSettings.linked(prefs,id);
   if(linked&&!GestureHandleConfig.isLeft(id))continue;
   link(list,handleTitle(id),linked?"同时修改左右侧":null,()->page("range_"+id));
  }
 }
 private void rangeEditor(String id){
  trialLink(null);
  boolean linked=HandleSettings.linked(prefs,id);
  geometry(group(linked?handleTitle(id)+" · 同时修改左右侧":handleTitle(id)),id,linked);
 }
 private void panels(){
  link(card(),"动画设置","工具的入场和退场动画",()->page("tool_animations"));
  LinearLayout launch=group("面板"),controls=group("操作工具");
  link(launch,"快速工具","亮度、媒体和快捷开关",()->page("tools"));
  link(launch,"小组件面板","分页、尺寸和插件设置",()->page("widgets"));
  link(launch,"快速启动","应用、动作和文件夹",()->page("launcher"));
  link(launch,"任务切换器","最近任务与预览",()->page("tasks"));
  link(controls,"虚拟触控板","指针和触摸操作",()->page("touchpad"));
  link(controls,"虚拟导航键","按键、大小与顺序",()->page("navigation"));
  link(controls,"键盘快捷方式","按应用管理组合键",()->page("keyboard"));
 }
 private replica.ToolAnimation animationTool(){return screen.startsWith("animation/")?replica.ToolAnimation.find(screen.substring(10)):null;}
 private void animationTools(){
  LinearLayout tools=group("面板");
  for(replica.ToolAnimation tool:replica.ToolAnimation.values()){
   if(tool==replica.ToolAnimation.TOUCHPAD)tools=group("操作工具");
   if(tool==replica.ToolAnimation.VOLUME_BUTTONS)tools=group("其他工具");
   link(tools,tool.title,animationPair(tool),()->{motionEntering=true;page("animation/"+tool.id);});
  }
 }
 private String animationName(replica.ToolAnimation.Style style,boolean enter){return style==replica.ToolAnimation.Style.SCREEN&&enter?"直接显示":style.title;}
 private String animationPair(replica.ToolAnimation tool){
  return "入场 "+animationName(tool.active(this,true),true)+"　·　退场 "+animationName(tool.active(this,false),false);
 }
 private String animationDescription(replica.ToolAnimation tool,replica.ToolAnimation.Style style){
  return switch(style){
   case DEFAULT -> animationName(tool.fallback,motionEntering);
   case VOLUME -> "从触发侧缩放、平移";
   case EXPANDED_VOLUME -> "多列音量窗的入场节奏";
   case SIDEBAR -> "在边缘触钮与面板之间伸缩";
   case ANCHOR -> "以边缘为锚点缩放、淡变";
   case SLIDE -> "沿触发侧平移，不缩放";
   case CENTER -> motionEntering?"在原位放大并淡入":"在原位淡出";
   case NONE -> motionEntering?"立即显示":"立即收回";
   default -> style.title;
  };
 }
 private void segments(String first,String second,boolean secondSelected,java.util.function.Consumer<Boolean> action){
  replica.ColorPhaseTabs tabs=new replica.ColorPhaseTabs(this,first,second,secondSelected,action);
  LinearLayout.LayoutParams margin=new LinearLayout.LayoutParams(-1,-2);
  margin.bottomMargin=dp(14);
  content.addView(tabs,margin);
 }
 private void animationOptions(replica.ToolAnimation tool){
  FrameLayout host=new FrameLayout(this);
  segments("入场","退场",!motionEntering,exit->{
   motionEntering=!exit;
   animationChoices(tool,host,motionEntering);
   resumeAnimationPreviews();
  });
  content.addView(host,new LinearLayout.LayoutParams(-1,-2));
  animationChoices(tool,host,motionEntering);
 }
 private void animationChoices(replica.ToolAnimation tool,FrameLayout host,boolean enter){
  if(animationPreviews!=null)animationPreviews.stop();
  LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
  View previous=host.getChildAt(0);
  if(previous!=null&&android.animation.ValueAnimator.areAnimatorsEnabled()){
   android.transition.Fade fade=new android.transition.Fade();fade.setDuration(300);fade.setInterpolator(replica.ColorMotion.ENTER);
   fade.addTarget(previous);fade.addTarget(body);android.transition.TransitionManager.beginDelayedTransition(host,fade);
  }
  host.removeAllViews();host.addView(body,new FrameLayout.LayoutParams(-1,-2));
  animationPreviews=new replica.ToolAnimationPreview.Loop(body);
  LinearLayout options=card(body);ArrayList<replica.ColorRadioButton> radios=new ArrayList<>();
  replica.ToolAnimation.Style selected=tool.selection(prefs,enter);
  replica.ToolAnimation.Style otherPhase=tool.active(this,!enter);
  for(replica.ToolAnimation.Style style:replica.ToolAnimation.choices(enter)){
   divider(options);
   LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(12),dp(9),dp(8),dp(9));
   row.setBackground(ColorDialogBuilder.touchBackground(this,card,14));options.addView(row,new LinearLayout.LayoutParams(-1,-2));
   replica.ToolAnimation.Style candidate=tool.resolve(style);
   replica.ToolAnimationPreview preview=new replica.ToolAnimationPreview(this,enter?candidate:otherPhase,
           enter?otherPhase:candidate,animationPreviews);
   preview.setContentDescription("预览"+style.title+(enter?"入场":"退场"));
   row.addView(preview,new LinearLayout.LayoutParams(dp(72),dp(48)));
   LinearLayout names=new LinearLayout(this);names.setOrientation(LinearLayout.VERTICAL);names.setPadding(dp(12),0,0,0);
   TextView title=text(style.title,16,fg);title.setTypeface(ColorOsTheme.typeface(this,500));names.addView(title);
   TextView hint=text(animationDescription(tool,style),12,secondary);hint.setPadding(0,dp(3),0,0);names.addView(hint);
   row.addView(names,new LinearLayout.LayoutParams(0,-2,1));
   replica.ColorRadioButton radio=new replica.ColorRadioButton(this);radio.setChecked(style==selected);
   radio.setClickable(false);radio.setFocusable(false);radio.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   radios.add(radio);row.addView(radio,new LinearLayout.LayoutParams(dp(42),dp(48)));
   row.setContentDescription(style.title);row.setStateDescription(radio.isChecked()?"已选择":"未选择");
   row.setAccessibilityDelegate(new View.AccessibilityDelegate(){
    @Override public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo info){
     super.onInitializeAccessibilityNodeInfo(v,info);info.setClassName("android.widget.RadioButton");info.setCheckable(true);info.setChecked(radio.isChecked());
    }
   });
   row.setOnClickListener(v->{
    if(radio.isChecked())return;
    tool.select(prefs,enter,style);ColorOsTheme.selectionFeedback(row);
    for(replica.ColorRadioButton item:radios){item.setChecked(item==radio);((View)item.getParent()).setStateDescription(item.isChecked()?"已选择":"未选择");}
    renderedPageData=pageData();
   });
  }
  note(body,"选择「工具默认」时，各工具采用自己的样式。");
  LinearLayout footer=card(body);String phase=enter?"入场":"退场";
  TextView all=button("将"+phase+"动画应用到所有工具",()->{tool.applyToAll(prefs,enter);renderedPageData=pageData();toast("已应用到所有工具的"+phase+"动画");});
  all.setMinHeight(dp(48));
  all.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
  all.setPadding(dp(12),dp(10),dp(12),dp(10));
  footer.addView(all,new LinearLayout.LayoutParams(-1,-2));
 }
 private void directionIcon(LinearLayout row,String id,int direction,boolean longer,boolean highlighted){
  ImageView arrow=icon("status_bar_qs_back_arrow",null,true);
  arrow.setPadding(dp(9),dp(9),dp(9),dp(9));arrow.setRotation(directionRotation(id,direction));
  FrameLayout tile=new FrameLayout(this);
  int color=highlighted?ColorOsTheme.accent(this):secondary;
  arrow.setColorFilter(color);
  tile.setBackground(replica.PanelStyle.shape(this,(color&0x00ffffff)|0x12000000,longer?12:22));
  tile.addView(arrow,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(42),dp(42));lp.rightMargin=dp(16);row.addView(tile,0,lp);
 }
 private void directionRows(LinearLayout box,String id,boolean longer){
  for(int i=0;i<DIRECTIONS.length;i++){
   String direction=DIRECTIONS[i];
   String name=i==0?(GestureHandleConfig.isLeft(id)?"直线向右":"直线向左"):i==1?"对角线向上":"对角线向下";
   LinearLayout r=row(box,name,actionTitle(AppPrefs.action(this,id,direction,longer)));
   bindDirectionSummary(r,id,direction,longer);directionIcon(r,id,i,longer,true);
   r.setContentDescription((longer?"长滑":"短滑")+name);
   r.setBackground(ColorDialogBuilder.touchBackground(this,Color.TRANSPARENT,16));
   r.setOnClickListener(v->chooseAction(GestureHandleConfig.actionKey(id,direction,longer)));
  }
 }
 private void bindDirectionSummary(LinearLayout row,String id,String direction,boolean longer){TextView summary=(TextView)((LinearLayout)row.getChildAt(0)).getChildAt(1);directionSummaries.put(GestureHandleConfig.actionKey(id,direction,longer),()->summary.setText(actionTitle(AppPrefs.action(this,id,direction,longer))));}
 private void refreshDirectionSummaries(){for(Runnable bind:directionSummaries.values())bind.run();}
 private interface NumberEdit{void save(float value);}
 private LinearLayout sliderBody(LinearLayout box,String title,String description){
  divider(box);LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.VERTICAL);wrap.setPadding(dp(12),dp(10),dp(12),dp(4));box.addView(wrap);TextView label=text(title,16,fg);label.setTypeface(ColorOsTheme.typeface(this,500));wrap.addView(label);
  if(description!=null&&!description.isEmpty()){TextView detail=text(description,12,secondary);detail.setLineSpacing(0,1.2f);detail.setPadding(0,dp(2),0,0);wrap.addView(detail);}return wrap;
 }
 private interface NumberLabel{String text(float value);}
 private void valueSlider(LinearLayout box,String title,float value,float min,float max,String unit,String low,String high,NumberEdit edit){editableSlider(box,title,null,title,value,min,max,1000,low,high,v->format(v,unit,false),edit);}
 private void editableSlider(LinearLayout box,String title,String description,String accessibilityLabel,float value,float min,float max,int steps,String low,String high,NumberLabel labeler,NumberEdit edit){
  LinearLayout wrap=sliderBody(box,title,description);TextView number=sliderEndpoints(wrap,accessibilityLabel,low,high,labeler.text(value));ColorSlider seek=new ColorSlider(this);seek.setMax(steps);seek.setProgress(Math.round((value-min)/(max-min)*steps));seek.setContentDescription(accessibilityLabel);seek.setStateDescription(number.getText());wrap.addView(seek,settingsSliderLayout());
  final boolean[] cancelled={false},tracking={false};seek.setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN)cancelled[0]=false;if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)cancelled[0]=true;return false;});
  // The trial reuses only the hold-duration editor. Other numeric editors have no gesture meter.
  GestureTrial holdPreview=screen.equals("trial")?trial:null;
  seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   float current=value,committed=value;
   public void onProgressChanged(SeekBar b,int p,boolean user){
    current=min+(max-min)*p/steps;sliderNumber(number,seek,labeler.text(current));
    if(user&&!tracking[0]){edit.save(current);committed=current;reload();}
    else if(user&&holdPreview!=null)holdPreview.previewThreshold("long_delay_ms",current);
   }
   public void onStartTrackingTouch(SeekBar b){tracking[0]=true;cancelled[0]=false;}
   public void onStopTrackingTouch(SeekBar b){
    tracking[0]=false;
    if(!sliderCancelled(b,cancelled[0])){edit.save(current);committed=current;reload();}
    else seek.setProgress(Math.round((committed-min)/(max-min)*steps));
    if(holdPreview!=null)holdPreview.finishThreshold();
   }
  });
 }
 private void setGroupMarker(View view,String id,boolean enabled){
  int tone=enabled&&prefs.getBoolean("enabled",true)?HandlePreviewView.groupColor(this,id)|0xff000000:ColorOsTheme.tertiary(this);
  if(view.getTag() instanceof Integer old&&old==tone)return;
  view.setTag(tone);view.setBackground(replica.PanelStyle.shape(this,tone,5));
 }
 private interface GeometryDisplay{void show(HandleSettings.Geometry value);}
 private final class GeometryControls{
  final String id;final boolean linked;final ArrayList<GeometryDisplay> displays=new ArrayList<>();
  GeometryControls(String id,boolean linked){this.id=id;this.linked=linked;}
  void show(HandleSettings.Geometry value){for(GeometryDisplay display:displays)display.show(value);}
  void restore(){show(HandleSettings.read(prefs,id));refreshGeometryPreview();}
  void commit(HandleSettings.Geometry value,int property){
   if(property==3)HandleSettings.writeLandscapeWidth(prefs,id,value,linked);else HandleSettings.write(prefs,id,value,linked);
   show(HandleSettings.read(prefs,id));reload();
  }
 }
 private void geometry(LinearLayout box,String id,boolean linked){
  GeometryControls controls=new GeometryControls(id,linked);
  if(!GestureHandleConfig.isExtra(id))geometrySlider(box,"触摸宽度","小","大",controls,0);
  LinearLayout modeRow=row(box,"单独设置横屏宽度","关闭时沿用触摸宽度");ColorSwitch separate=new ColorSwitch(this);
  separate.setContentDescription("单独设置横屏宽度");separate.setChecked(HandleSettings.read(prefs,id).landscapeWidth>0);modeRow.addView(separate);
  LinearLayout landscape=new LinearLayout(this);landscape.setOrientation(LinearLayout.VERTICAL);box.addView(landscape);
  geometrySlider(landscape,"横屏触摸宽度","小","大",controls,3);
  GeometryDisplay visibility=g->landscape.setVisibility(g.landscapeWidth>0?View.VISIBLE:View.GONE);
  controls.displays.add(visibility);visibility.show(HandleSettings.read(prefs,id));
  separate.setOnCheckedChangeListener((v,on)->{HandleSettings.Geometry g=HandleSettings.read(prefs,id);controls.commit(g.withLandscapeWidth(on?g.width:0),3);});
  modeRow.setOnClickListener(v->separate.commitSelection(!separate.isChecked()));
  geometrySlider(box,"大小","小","大",controls,1);
  geometrySlider(box,"位置","低","高",controls,2);
  LinearLayout colorRow=row(box,"触钮颜色",null);ColorSwatch swatch=new ColorSwatch(handleColor(id));colorSwatches.put(id,swatch);colorRow.addView(swatch,new LinearLayout.LayoutParams(dp(30),dp(30)));colorRow.setContentDescription("触钮颜色");colorRow.setBackground(ColorDialogBuilder.touchBackground(this,Color.TRANSPARENT,16));colorRow.setOnClickListener(v->showColorPalette(id,linked));
 }
 private TextView sliderEndpoints(LinearLayout box,String title,String low,String high,String value){
  LinearLayout limits=new LinearLayout(this);limits.setBaselineAligned(false);limits.setPadding(0,dp(4),0,0);TextView left=text(low,12,secondary),number=text(value,12,secondary),right=text(high,12,secondary);number.setGravity(Gravity.CENTER);number.setContentDescription(title+"当前值");number.setStateDescription(value);number.setFontFeatureSettings("tnum");right.setGravity(Gravity.END);limits.addView(left,new LinearLayout.LayoutParams(0,-2,1));limits.addView(number,new LinearLayout.LayoutParams(0,-2,1));limits.addView(right,new LinearLayout.LayoutParams(0,-2,1));box.addView(limits);return number;
 }
 private LinearLayout.LayoutParams settingsSliderLayout(){LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,dp(44));layout.topMargin=-dp(8);return layout;}
 private void sliderNumber(TextView number,SeekBar seek,String value){number.setText(value);number.setStateDescription(value);seek.setStateDescription(value);}
 private void geometrySlider(LinearLayout box,String title,String low,String high,GeometryControls controls,int property){
  String id=controls.id;boolean linked=controls.linked;
  LinearLayout wrap=sliderBody(box,title,null);TextView number=sliderEndpoints(wrap,title,low,high,"");
  ColorSlider seek=new ColorSlider(this);seek.setMax(property==3?28:1000);seek.setContentDescription(title);wrap.addView(seek,settingsSliderLayout());
  HandleSettings.Geometry initial=HandleSettings.read(prefs,id);seek.setProgress(initial.sliderProgress(property));
  final boolean[] cancelled={false},tracking={false};final HandleSettings.Geometry[] baseline={initial},draft={initial};
  GeometryDisplay display=value->{if(!tracking[0])seek.setProgress(value.sliderProgress(property));sliderNumber(number,seek,property==3?format(value.effectiveLandscapeWidth(),"dp",false):property==0?format(value.width,"dp",false):property==1?format(value.size(),"%",false):format(value.sliderProgress(2)/1000f,"%",false));};controls.displays.add(display);
  seek.setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN)cancelled[0]=false;if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)cancelled[0]=true;return false;});
  seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar bar,int progress,boolean user){if(!user)return;HandleSettings.Geometry start=tracking[0]?baseline[0]:HandleSettings.read(prefs,id);draft[0]=start.withSliderProgress(property,progress);if(tracking[0]){controls.show(draft[0]);showGeometryPreview(id,linked,draft[0]);}else controls.commit(draft[0],property);}
   public void onStartTrackingTouch(SeekBar bar){tracking[0]=true;cancelled[0]=false;baseline[0]=HandleSettings.read(prefs,id);draft[0]=baseline[0];showGeometryPreview(id,linked,draft[0]);}
   public void onStopTrackingTouch(SeekBar bar){tracking[0]=false;if(!sliderCancelled(bar,cancelled[0]))controls.commit(draft[0],property);else controls.restore();}
  });
  display.show(initial);
 }
 private void refreshGeometryPreview(){showGeometryPreview(null,false,null);}
 private void showGeometryPreview(String changed,boolean both,HandleSettings.Geometry draft){
  if(!uiActive||previewNavigation||pageHost==null){endGeometryPreview();return;}
  previewHandle=changed;previewBoth=both;previewDraft=draft;
  if(!previewScheduled){previewScheduled=true;pageHost.postOnAnimation(previewPublish);}
 }
 private void publishGeometry(){
  previewScheduled=false;
  if(!uiActive||previewNavigation){endGeometryPreview();return;}
  String range=rangeHandle(),page=screen.equals("trial")?"home":range==null?screen:range;
  var values=HandleSettings.previewRegions(prefs,page,previewHandle,previewBoth,previewDraft);
  if(values.isEmpty()){endGeometryPreview();return;}
  Bundle regions=new Bundle(),colors=new Bundle();
  boolean changed=publishedRegions==null||publishedRegions.size()!=values.size();
  for(var entry:values.entrySet()){
   String id=entry.getKey();
   boolean editing=draftColorHandle!=null&&(id.equals(draftColorHandle)||draftColorBoth&&id.equals(HandleSettings.peer(draftColorHandle)));
   int color=editing?draftColor:(HandlePreviewView.groupColor(this,id)&0xffffff)|0x88000000;
   regions.putFloatArray(id,entry.getValue());colors.putInt(id,color);
   if(!changed)changed=publishedColors.getInt(id)!=color||!Arrays.equals(publishedRegions.getFloatArray(id),entry.getValue());
  }
  if(!changed)return;
  publishedRegions=regions;publishedColors=colors;sendGeometry(regions,colors);
 }
 private void sendGeometry(Bundle regions,Bundle colors){
  Bundle data=new Bundle();data.putBinder("owner",lspPreviewOwner);
  if(regions!=null){data.putBundle("regions",regions);data.putBundle("colors",colors);}
  Bundle outer=new Bundle();outer.putBundle("preview",data);RuntimeBackend.signal(this,"settings_preview",outer);
 }
 private void endGeometryPreview(){
  if(previewScheduled){pageHost.removeCallbacks(previewPublish);previewScheduled=false;}
  previewHandle=null;previewDraft=null;previewBoth=false;
  if(publishedRegions==null)return;
  publishedRegions=publishedColors=null;sendGeometry(null,null);
 }
 private void registerBack(){
  if(android.os.Build.VERSION.SDK_INT>=34){backCallback=new android.window.OnBackAnimationCallback(){
   public void onBackStarted(android.window.BackEvent event){previewNavigation=true;endGeometryPreview();}
   public void onBackProgressed(android.window.BackEvent event){if(!screen.equals("home"))pageMotion.progress(event.getProgress(),event.getSwipeEdge());}
   public void onBackCancelled(){previewNavigation=false;pageMotion.cancelBack();refreshGeometryPreview();}
   public void onBackInvoked(){onBackPressed();}
  };}else backCallback=this::onBackPressed;
  getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,backCallback);
 }
 private int handleColor(String id){return prefs.getInt(id+"_color",prefs.getInt("handle_color",0xff188dff));}
 private final class ColorSwatch extends View{
  private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);private int value;
  private final android.graphics.Path clip=new android.graphics.Path();
  ColorSwatch(int color){super(MainActivity.this);setColor(color);ColorOsTheme.watch(this,this::invalidate);}
  void setColor(int color){value=color;setContentDescription(String.format(java.util.Locale.ROOT,"#%08X",color));invalidate();}
  @Override protected void onDraw(android.graphics.Canvas canvas){super.onDraw(canvas);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(1);if(r<=0)return;clip.rewind();clip.addCircle(x,y,r,android.graphics.Path.Direction.CW);int saved=canvas.save();canvas.clipPath(clip);int cell=Math.max(1,dp(6));boolean dark=ColorOsTheme.dark(MainActivity.this);paint.setStyle(android.graphics.Paint.Style.FILL);for(int row=0;row<getHeight();row+=cell)for(int col=0;col<getWidth();col+=cell){paint.setColor(((row/cell+col/cell)&1)==0?(dark?0xff454951:0xffe8ecf2):(dark?0xff656b76:0xffc5cdd8));canvas.drawRect(col,row,col+cell,row+cell,paint);}paint.setColor(value);canvas.drawCircle(x,y,r,paint);canvas.restoreToCount(saved);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor((ColorOsTheme.secondary(MainActivity.this)&0xffffff)|0x30000000);canvas.drawCircle(x,y,r,paint);}
 }
 private void refreshColorSwatches(){for(Map.Entry<String,ColorSwatch> entry:colorSwatches.entrySet())entry.getValue().setColor(handleColor(entry.getKey()));}
 private void dismissColorPalette(){
  paletteGeneration++;draftColorHandle=null;
  if(colorPalette!=null){replica.ColorPaletteSheet previous=colorPalette;colorPalette=null;previous.dismissImmediately();}
 }
 private void showColorPalette(String id,boolean both){
  dismissColorPalette();colorHandle=id;colorBoth=both;int ticket=paletteGeneration;
  replica.ColorPaletteSheet sheet=new replica.ColorPaletteSheet(this,handleColor(id),AppPrefs.handleOpacity(prefs),new replica.ColorPaletteSheet.Listener(){
   public void onPreview(int argb,int opacity){
    if(ticket!=paletteGeneration)return;
    ColorSwatch swatch=colorSwatches.get(id);if(swatch!=null)swatch.setColor(argb);
    draftColorHandle=id;draftColorBoth=both;
    draftColor=(Math.round((argb>>>24)*opacity/100f)<<24)|(argb&0xffffff);
    refreshGeometryPreview();
   }
   public void onConfirm(int argb,int opacity){if(ticket!=paletteGeneration)return;draftColorHandle=null;if(isFinishing()||isDestroyed())return;android.content.SharedPreferences.Editor edit=prefs.edit().putInt(id+"_color",argb).putInt("handle_opacity",Math.max(0,Math.min(100,opacity)));if(both)edit.putInt(HandleSettings.peer(id)+"_color",argb);edit.apply();refreshColorSwatches();reload();}
   public void onCancel(){if(ticket!=paletteGeneration)return;draftColorHandle=null;refreshColorSwatches();refreshGeometryPreview();}
  });sheet.setOnDismissListener(()->{if(colorPalette==sheet){draftColorHandle=null;colorPalette=null;refreshGeometryPreview();}});colorPalette=sheet;sheet.show();
 }
 private String actionTitle(String id){return ActionExecutor.title(this,id)+(!actionCapabilities.supported(id)?"（暂未支持）":"");}
 private static boolean isHandlePage(String value){return value!=null&&Arrays.asList("left","right","extra_left","extra_right","extra2_left","extra2_right").contains(value);}
 private final class ActionChooser {
  final String key,owner;
  ColorSettingsScaffold scaffold;
  final ArrayList<Runnable> bindings=new ArrayList<>();
  ActionChooser(String key,String owner){this.key=key;this.owner=owner;}
  void refresh(){for(Runnable bind:bindings)bind.run();}
 }
 private void chooseAction(String key){
  chooser=new ActionChooser(key,screen);searches.remove("actions");scrollPositions.remove("actions");page("actions");
 }
 private boolean inDirectory(ActionChooser state){return chooser==state&&screen.equals("actions")&&uiActive;}
 private void actionDirectory(){
  ActionChooser state=chooser;state.scaffold=scaffold;
  String initial=searches.getOrDefault("actions","");
  scaffold.search("搜索操作",initial,query->{
   if(!inDirectory(state)||state.scaffold!=scaffold)return;
   searches.put("actions",query);scroller.scrollTo(0,0);actionResults(state,query);
  });
  actionResults(state,initial);
 }
 private static boolean matches(String query,String... fields){
  String wanted=query.trim().toLowerCase(Locale.ROOT);
  for(String field:fields)if(field!=null&&field.toLowerCase(Locale.ROOT).contains(wanted))return true;
  return false;
 }
 private void actionResults(ActionChooser state,String query){
  content.removeAllViews();state.bindings.clear();
  String pkg=GestureMapping.packageOf(state.key);
  String current=pkg==null?GestureMapping.global(prefs,state.key):prefs.getString(state.key,"");
  if(pkg!=null)note("应用覆盖 · "+packageTitle(pkg));
  if(pkg!=null&&matches(query,"继承全局")){
   String slot=state.key.substring(state.key.lastIndexOf('/')+1);
   ActionChoice inherit=actionChoiceRow(card(),"继承全局",()->{if(inDirectory(state)){GestureMapping.inherit(prefs,state.key);reload();onBackPressed();}},null);
   state.bindings.add(()->inherit.update(!prefs.contains(state.key),actionTitle(GestureMapping.global(prefs,slot))));
  }
  for(ActionCatalog.Group group:ActionCatalog.groups()){
   if(group.title.equals("打开系统页面")&&query.trim().isEmpty()){
    link(card(),group.title,Arrays.asList(group.ids).contains(current)?ActionExecutor.title(current):"设置、无障碍、热点和护眼",()->chooseSystemPage(state,group));
    continue;
   }
   LinearLayout list=null;
   for(String id:group.ids){
    String name=ActionExecutor.title(id),destination=ActionCatalog.destination(id);
    if(!matches(query,name,group.title,id))continue;
    if(list==null)list=group(group.title);else divider(list);
    ActionChoice choice=actionChoiceRow(list,name,
      ()->selectDirectoryAction(state,id),destination==null?null:()->{if(inDirectory(state))page(destination);});
    state.bindings.add(()->choice.updateCapability(id,id.equals(current)));
   }
  }
  LinearLayout external=null;
  for(boolean shortcut:new boolean[]{false,true}){
   String name=shortcut?"应用快捷方式":"启动指定应用";
   if(!matches(query,name,"应用"))continue;
   if(external==null)external=group("应用");else divider(external);
   ActionChoice choice=actionChoiceRow(external,name,()->{
    String target=ActionTarget.get(prefs,state.key,shortcut);
    if(target.isEmpty())configureExternalAction(state,shortcut,true);else selectDirectoryAction(state,target);
   },()->configureExternalAction(state,shortcut,false));
   state.bindings.add(()->{String target=ActionTarget.get(prefs,state.key,shortcut);choice.update(
     ActionTarget.matches(prefs.getString(state.key,"none"),shortcut),target.isEmpty()?null:actionTitle(target));});
  }
  LauncherLayout layout=LauncherLayout.load(getSharedPreferences("edgeflow_launcher",0));
  boolean folderMatch=matches(query,"快速启动文件夹","folder");
  for(LauncherLayout.Folder folder:layout.folders.values())folderMatch|=matches(query,folder.name);
  if(folderMatch){
   ActionChoice folder=actionChoiceRow(group("快速启动"),"快速启动文件夹",()->chooseFolder(state),()->{if(inDirectory(state))page("launcher");});
   state.bindings.add(()->{String target=prefs.getString(state.key,"");boolean bound=LauncherLayout.isFolderAction(target);
    folder.update(bound,bound?actionTitle(target):"选择文件夹");});
  }
  if(state.bindings.isEmpty())note("没有匹配的操作");
  state.refresh();
 }
 private void chooseSystemPage(ActionChooser state,ActionCatalog.Group group){
  if(!inDirectory(state))return;
  String[] names=new String[group.ids.length];for(int i=0;i<names.length;i++)names[i]=ActionExecutor.title(group.ids[i]);
  int current=Arrays.asList(group.ids).indexOf(prefs.getString(state.key,""));
  new ColorDialogBuilder(this).setTitle(group.title).setSingleChoiceItems(names,current,(dialog,index)->
    ColorDialogBuilder.dismissThen(dialog,()->selectDirectoryAction(state,group.ids[index]))).setNegativeButton("取消",null).show();
 }
 private void chooseFolder(ActionChooser state){
  if(!inDirectory(state))return;
  LauncherLayout layout=LauncherLayout.load(getSharedPreferences("edgeflow_launcher",0));
  ArrayList<String> ids=new ArrayList<>(layout.folders.keySet());
  if(ids.isEmpty()){
   new ColorDialogBuilder(this).setTitle("没有快速启动文件夹").setMessage("在快速启动的编辑栏打开「选项」，可以新建文件夹。")
    .setNegativeButton("取消",null).setPositiveButton("管理快速启动",(d,n)->{if(inDirectory(state))page("launcher");}).show();return;
  }
  String[] labels=new String[ids.size()];int checked=-1;
  for(int i=0;i<ids.size();i++){String id=ids.get(i);labels[i]=layout.folders.get(id).name;if(("folder:"+id).equals(prefs.getString(state.key,"")))checked=i;}
  new ColorDialogBuilder(this).setTitle("选择快速启动文件夹").setSingleChoiceItems(labels,checked,(dialog,index)->
    ColorDialogBuilder.dismissThen(dialog,()->selectDirectoryAction(state,"folder:"+ids.get(index)))).setNegativeButton("取消",null).show();
 }
 private boolean canAssignSystemAction(String action){
  if(actionCapabilities.supported(action))return true;
  toast("当前连接未提供"+ActionExecutor.title(action));return false;
 }
 private void selectDirectoryAction(ActionChooser state,String target){
  if(!inDirectory(state))return;
  if(!canAssignSystemAction(target)||!canSaveGesture(state.key,target))return;
  boolean changed=!target.equals(prefs.getString(state.key,null));
  ActionTarget.select(prefs,state.key,target);
  if(changed)ColorOsTheme.selectionFeedback(scaffold.root);
  reload();onBackPressed();
 }
 private boolean canSaveGesture(String key,String target){
  Map<String,Object> changed=new HashMap<>(prefs.getAll());
  changed.put(key,target);
  try{GestureSnapshot.validate(changed);return true;}
  catch(JSONException tooLarge){toast(tooLarge.getMessage());return false;}
 }
 private void actionSection(LinearLayout list,String title){
  TextView label=text(title,12,ColorOsTheme.secondary(this));label.setTypeface(ColorOsTheme.typeface(this,500));
  label.setPadding(dp(12),dp(8),dp(12),dp(3));label.setAccessibilityHeading(true);list.addView(label);
 }
 private final class ActionChoice {
  final String name;final LinearLayout row,choice;final TextView summary;final ColorRadioButton radio;
  ActionChoice(String name,LinearLayout row,LinearLayout choice,TextView summary,ColorRadioButton radio){this.name=name;this.row=row;this.choice=choice;this.summary=summary;this.radio=radio;}
  void updateCapability(String id,boolean selected){
   boolean available=actionCapabilities.supported(id);
   choice.setEnabled(available);choice.setAlpha(available?1f:.45f);
   update(selected,available?null:"暂未支持");
  }
  void update(boolean selected,String detail){
   radio.setChecked(selected);boolean hasDetail=detail!=null&&!detail.isEmpty();summary.setText(hasDetail?detail:"");summary.setVisibility(hasDetail?View.VISIBLE:View.GONE);
   row.setMinimumHeight(ColorOsTheme.preferenceHeight(row.getContext())+(hasDetail?dp(10):0));choice.setContentDescription(name+(hasDetail?"，"+detail:""));choice.setStateDescription(selected?"已选择":null);
  }
 }
 private ActionChoice actionChoiceRow(LinearLayout list,String name,Runnable select,Runnable configure){
  LinearLayout r=new LinearLayout(this);r.setBaselineAligned(false);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(8),0,dp(8),0);r.setMinimumHeight(dp(48));
  ColorRadioButton radio=new ColorRadioButton(this);radio.setClickable(false);radio.setFocusable(false);radio.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  LinearLayout choice=new LinearLayout(this){
   @Override public CharSequence getAccessibilityClassName(){return RadioButton.class.getName();}
   @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);info.setCheckable(true);info.setChecked(radio.isChecked());}
  };
  choice.setBaselineAligned(false);choice.setGravity(Gravity.CENTER_VERTICAL);choice.setMinimumHeight(dp(52));choice.setFocusable(true);
  Runnable choiceStyle=()->choice.setBackground(ColorDialogBuilder.touchBackground(this,Color.TRANSPARENT,16));choiceStyle.run();ColorOsTheme.watch(choice,choiceStyle);
  choice.addView(radio,new LinearLayout.LayoutParams(dp(40),dp(48)));
  LinearLayout labels=new LinearLayout(this);labels.setOrientation(LinearLayout.VERTICAL);labels.setPadding(0,dp(6),dp(8),dp(6));
  TextView title=text(name,16,ColorOsTheme.text(this));title.setTypeface(ColorOsTheme.typeface(this,500));title.setLineSpacing(0,1.08f);title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);labels.addView(title);
  TextView detail=text("",12,ColorOsTheme.secondary(this));detail.setMaxLines(1);detail.setEllipsize(android.text.TextUtils.TruncateAt.END);detail.setPadding(0,dp(2),0,0);detail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);detail.setVisibility(View.GONE);labels.addView(detail);
  choice.addView(labels,new LinearLayout.LayoutParams(0,-2,1));choice.setOnClickListener(v->select.run());r.addView(choice,new LinearLayout.LayoutParams(0,-2,1));
  if(configure!=null){
   ImageView setting=icon("status_bar_qs_footer_settings_icon_no_theme","设置"+name,true);setting.setPadding(dp(14),dp(14),dp(14),dp(14));setting.setFocusable(true);setting.setBackground(ColorDialogBuilder.touchBackground(this,Color.TRANSPARENT,24));setting.setOnClickListener(v->configure.run());r.addView(setting,new LinearLayout.LayoutParams(dp(48),dp(48)));
  }
  list.addView(r,new LinearLayout.LayoutParams(-1,-2));return new ActionChoice(name,r,choice,detail,radio);
 }
 private boolean isExternalActionPage(){return screen.equals("action_app")||screen.equals("action_shortcut");}
 private void closeShortcutPage(){if(shortcutSession!=null){ShortcutPicker.Session old=shortcutSession;shortcutGroups=old.expandedGroups();shortcutSession=null;old.close();}}
 private void configureExternalAction(ActionChooser state,boolean shortcut,boolean select){
  String destination=shortcut?"action_shortcut":"action_app";
  if(!inDirectory(state))return;
  externalGestureKey=state.key;externalSelect=select;scrollPositions.remove(destination);appPositions.remove(destination);searches.remove(destination);
  if(shortcut)shortcutGroups=new Bundle();
  page(destination);
 }
 private void finishExternalAction(String key,boolean shortcut,String target,boolean select){
  if(!uiActive||!isExternalActionPage()||!Objects.equals(key,externalGestureKey))return;
  if((select||ActionTarget.matches(prefs.getString(key,"none"),shortcut))&&!canSaveGesture(key,target))return;
  ActionTarget.configure(prefs,key,shortcut,target,select);reload();
  if(select&&!history.isEmpty()&&history.get(history.size()-1).equals("actions")){
   history.remove(history.size()-1);chooser=null;
  }
  onBackPressed();
 }
 private void rememberDirectory(){
  if(appDirectory!=null&&renderedScreen!=null){
   searches.put(renderedScreen,appDirectory.query());appPositions.put(renderedScreen,appDirectory.firstVisibleIndex());
  }
 }
 private void closeAppDirectory(){
  if(appDirectory!=null){rememberDirectory();appDirectory.close();appDirectory=null;}
 }
 private void applicationActionSettings(){
  String key=externalGestureKey;boolean select=externalSelect;
  appDirectory=new replica.ColorAppPickerPage(this,io,scaffold,replica.ColorAppPickerPage.Mode.SINGLE,
    Collections.emptySet(),searches.getOrDefault(screen,""),appPositions.getOrDefault(screen,0),
    item->item.key.equals(ActionTarget.get(prefs,key,false)),item->finishExternalAction(key,false,item.key,select));
 }
 private void shortcutActionSettings(){
  final String key=externalGestureKey;final boolean select=externalSelect;final int generation=renderGeneration;
  ShortcutPicker.Session session=ShortcutPicker.embedded(this,ActionTarget.get(prefs,key,true),action->{
   if(uiActive&&generation==renderGeneration&&screen.equals("action_shortcut"))finishExternalAction(key,true,action,select);
  });
  shortcutSession=session;String query=searches.getOrDefault(screen,"");
  session.restoreGroups(shortcutGroups,()->{if(shortcutSession==session)scroller.scrollTo(0,scrollPositions.getOrDefault("action_shortcut",0));});
  scaffold.search("搜索应用或快捷方式",query,value->{if(shortcutSession==session){searches.put("action_shortcut",value);scrollPositions.put("action_shortcut",0);scroller.scrollTo(0,0);session.search(value);}});
  session.search(query);content.addView(session.view(),new LinearLayout.LayoutParams(-1,-2));session.start();
 }
 private void slider(LinearLayout box,String name,String key,float min,float max,float def,boolean integer,String unit){
  slider(box,name,key,min,max,def,integer,unit,null);
 }
 private void slider(LinearLayout box,String name,String key,float min,float max,float def,boolean integer,String unit,String description){slider(box,name,key,min,max,def,integer,unit,description,null,null);}
 private void slider(LinearLayout box,String name,String key,float min,float max,float def,boolean integer,String unit,String description,String low,String high){
  LinearLayout outer=sliderBody(box,name,description);float value=integer?prefs.getInt(key,(int)def):prefs.getFloat(key,def);TextView number=sliderEndpoints(outer,name,low==null?sliderValue(key,min,unit,integer):low,high==null?sliderValue(key,max,unit,integer):high,sliderValue(key,value,unit,integer));ColorSlider seek=new ColorSlider(this);int steps=integer&&max-min<=255?Math.max(1,Math.round(max-min)):100;seek.setMax(steps);seek.setProgress(Math.round((value-min)/(max-min)*steps));seek.setContentDescription(name);seek.setStateDescription(number.getText());outer.addView(seek,settingsSliderLayout());
  final boolean[] cancelled={false},tracking={false};seek.setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN)cancelled[0]=false;if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)cancelled[0]=true;return false;});
  boolean longer=key.equals("long_trigger_dp");
  GestureDistancePreview guide=longer||key.equals("trigger_dp")?distancePreview:null;
  GestureTrial meter=guide!=null?trial:null;
  seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){float current=value,committed=value;
   private void save(){float adjusted=normalizeNumber(key,current);if(integer)prefs.edit().putInt(key,Math.round(adjusted)).apply();else prefs.edit().putFloat(key,adjusted).apply();committed=adjusted;
    if(adjusted!=current){seek.setProgress(Math.round((adjusted-min)/(max-min)*steps));toast("已保持有效的手势范围");}
    sliderNumber(number,seek,sliderValue(key,adjusted,unit,integer));reload();}
   public void onProgressChanged(SeekBar b,int p,boolean user){
    current=min+(max-min)*p/steps;float displayed=guide==null?current:normalizeNumber(key,current);
    sliderNumber(number,seek,sliderValue(key,displayed,unit,integer));
    if(!user)return;
    if(guide!=null)guide.show(b,longer,displayed);
    if(meter!=null&&tracking[0])meter.previewThreshold(key,displayed);
    if(!tracking[0]){save();if(guide!=null)guide.finish(b,false);}
   }
   public void onStartTrackingTouch(SeekBar b){tracking[0]=true;cancelled[0]=false;if(guide!=null)guide.show(b,longer,normalizeNumber(key,current));}
   public void onStopTrackingTouch(SeekBar b){tracking[0]=false;boolean cancel=sliderCancelled(b,cancelled[0]);
    if(!cancel)save();else{seek.setProgress(Math.round((committed-min)/(max-min)*steps));sliderNumber(number,seek,sliderValue(key,committed,unit,integer));}
    if(guide!=null)guide.finish(b,cancel);
    if(meter!=null)meter.finishThreshold();
   }
  });
 }
 private boolean sliderCancelled(SeekBar bar,boolean eventCancelled){return eventCancelled||!uiActive||(bar instanceof ColorSlider&&((ColorSlider)bar).isTouchCancelled());}
 private String sliderValue(String key,float value,String unit,boolean integer){return key.equals("vibration_strength")?SettingsDisplay.vibrationPercent(Math.round(value))+"%":format(value,unit,integer);}
 private float normalizeNumber(String key,float value){
  if(key.equals("trigger_dp"))return Math.min(value,prefs.getFloat("long_trigger_dp",87.43f));
  if(key.equals("long_trigger_dp"))return Math.max(value,prefs.getFloat("trigger_dp",39.43f));
  for(String side:GestureHandleConfig.IDS){boolean extra=GestureHandleConfig.isExtra(side);
   if(key.equals(side+"_handle_start_fraction"))return Math.min(value,prefs.getFloat(side+"_handle_end_fraction",extra?GestureHandleConfig.defaultEnd(side):prefs.getFloat("handle_end_fraction",1f))-.05f);
   if(key.equals(side+"_handle_end_fraction"))return Math.max(value,prefs.getFloat(side+"_handle_start_fraction",extra?GestureHandleConfig.defaultStart(side):prefs.getFloat("handle_start_fraction",.13084841f))+.05f);
  }return value;
 }
 private String format(float value,String unit,boolean integer){return SettingsDisplay.number(value,unit,integer);}
 private void advanced(){
  LinearLayout g=card();
  link(g,"按应用设置","单独覆盖应用中的手势动作",()->page("overrides"));
  link(g,"应用例外","在选定应用中停用手势",()->page("exceptions"));
  g=group("隐藏触钮");
  storeToggle(g,"横屏模式","",HandleSettings.hideInLandscape(prefs),hide->{
   HandleSettings.hideInLandscape(prefs,hide);reload();
  });
  toggle(g,"快捷面板","通知面板展开时隐藏","hide_notifications",false);
  toggle(g,"主屏幕","","hide_home",false);
  toggle(g,"键盘显示时隐藏","","hide_keyboard",prefs.getBoolean("hide_when_keyboard",false));
 }
 private void gestureSettings(){
  distancePreview=new GestureDistancePreview(scaffold.root,prefs);
  trialLink(null);
  LinearLayout g=group("短距离滑动");
  if(trial==null){
   toggle(g,"快捷操作","达到短滑距离就执行，不再等待长滑。","quick_action_short",false);
   link(g,"手势角度",null,()->page("angle"));
  }
  slider(g,"滑动距离","trigger_dp",15,100,39.43f,false,"dp",null,"短","长");
  if(HandleSettings.hasLongGestures(prefs)){g=group("长距离滑动");if(trial==null)toggle(g,"快捷操作","达到长滑距离和持续时间就执行，无需松手。","quick_action_long",true);slider(g,"滑动距离","long_trigger_dp",40,180,87.43f,false,"dp",null,"短","长");valueSlider(g,"长距离滑动持续时间",prefs.getBoolean("long_immediate",false)?0:prefs.getInt("long_delay_ms",300),0,1000,"ms","短","长",v->prefs.edit().putInt("long_delay_ms",Math.round(v)).putBoolean("long_immediate",false).apply());}
  if(trial==null)vibrationSettings(group("振动"));
  else if(prefs.getBoolean("quick_action_short",false))note("短滑快捷操作已开启。达到短滑条件时会立即判定。");
 }
 private android.content.SharedPreferences.Editor hapticEdit(){
  android.content.SharedPreferences.Editor edit=prefs.edit();if(GestureHaptics.legacyMuted(prefs.getAll()))edit.putBoolean("custom_vibration",true).putInt("vibration_duration_ms",0);return edit.putBoolean("vibration",true);
 }
 private void vibrationSettings(LinearLayout group){
  LinearLayout quickRow=row(group,"快速振动","识别到手势时振动。关闭后，执行操作时振动。");ColorSwitch quick=new ColorSwitch(this);quick.setChecked(GestureHaptics.quick(prefs.getAll()));quick.setContentDescription("快速振动");quickRow.addView(quick);
  LinearLayout customRow=row(group,"自定义振动强度","为"+appName()+" 设置自定义振动强度等级。");ColorSwitch custom=new ColorSwitch(this);custom.setChecked(GestureHaptics.custom(prefs.getAll()));custom.setContentDescription("自定义振动强度");customRow.addView(custom);
  divider(group);View line=group.getChildAt(group.getChildCount()-1);LinearLayout strength=new LinearLayout(this);strength.setOrientation(LinearLayout.VERTICAL);group.addView(strength);final boolean[] syncing={false};
  Runnable bindStrength=()->{strength.removeAllViews();boolean on=GestureHaptics.custom(prefs.getAll());syncing[0]=true;custom.setChecked(on);syncing[0]=false;if(on)editableSlider(strength,"振动级别",null,"振动级别",GestureHaptics.level(prefs.getAll()),0,30,30,"低","高",v->SettingsDisplay.vibrationLevelPercent(v)+"%",v->hapticEdit().putInt("vibration_duration_ms",Math.round(v)).apply());line.setVisibility(on?View.VISIBLE:View.GONE);strength.setVisibility(on?View.VISIBLE:View.GONE);};bindStrength.run();
  quick.setOnCheckedChangeListener((v,on)->{hapticEdit().putBoolean("quick_vibration",on).apply();beginListChange(content);bindStrength.run();reload();});quickRow.setOnClickListener(v->quick.commitSelection(!quick.isChecked()));
  custom.setOnCheckedChangeListener((v,on)->{if(syncing[0])return;hapticEdit().putBoolean("custom_vibration",on).apply();beginListChange(content);bindStrength.run();reload();});customRow.setOnClickListener(v->custom.commitSelection(!custom.isChecked()));
 }
 private void angleSettings(){
  trialLink(null);
  ArrayList<AngleEditorView> editors=new ArrayList<>();
  segments("从左侧查看","从右侧查看",angleMirrored,right->{
   angleMirrored=right;
   if(trial!=null)setResult(RESULT_FIRST_USER,new Intent().putExtra("mirrored",right));
   for(AngleEditorView editor:editors)editor.setMirrored(right);
  });
  for(boolean longer:new boolean[]{false,true}){
   LinearLayout box=group(longer?"长距离滑动":"短距离滑动");float[] values=new float[4];
   for(int index=0;index<4;index++)values[index]=GestureAngles.value(prefs.getAll(),longer,index);
   AngleEditorView editor=new AngleEditorView(this,longer,values,(index,value)->{
    prefs.edit().putFloat(GestureAngles.key(longer,index),value).apply();reload();
   });
   editor.setMirrored(angleMirrored);editors.add(editor);box.addView(editor,new LinearLayout.LayoutParams(-1,-2));
  }
 }
 private void toolsSettings(){
  LinearLayout g=card();
  link(g,"编辑按钮","调整三排按钮顺序，添加系统开关和应用",()->open(new Intent(this,replica.ToolsSettingsActivity.class)));
  storeToggle(g,"一次性动作使用强调色","用于通知栏、截屏、锁屏等按钮",prefs.getBoolean(AppPrefs.QUICK_TOOLS_ACTION_ACCENT,false),
    on->prefs.edit().putBoolean(AppPrefs.QUICK_TOOLS_ACTION_ACCENT,on).apply());
  link(g,"预览快速工具",null,()->preview("quick_tools"));
 }
 private void widgetSettings(){
  SharedPreferences store=getSharedPreferences("replica_widgets",0);LinearLayout g=card();
  storeToggle(g,"循环翻页","从最后一页继续翻到第一页",store.getBoolean("loop",false),on->store.edit().putBoolean("loop",on).apply());
  link(g,"布局",replica.WidgetLayout.columns(store)+" 列 × "+replica.WidgetLayout.rows(store)+" 行",this::widgetGrid);
  link(card(),"打开小组件面板","长按插件编辑，长按空白处管理页面",()->preview("widgets"));
 }
 private void widgetGrid(){
  openChoice="widget_grid";
  if(widgetGridDraft==null){
   SharedPreferences store=getSharedPreferences("replica_widgets",0);
   widgetGridDraft=new int[]{replica.WidgetLayout.columns(store),replica.WidgetLayout.rows(store)};
  }
  AlertDialog dialog=replica.WidgetLayoutDialog.create(this,widgetGridDraft);
  dialog.setOnDismissListener(d->{openChoice=null;widgetGridDraft=null;});
  dialog.show();
 }
 private interface BooleanEdit{void save(boolean value);}
 private void storeToggle(LinearLayout box,String title,String detail,boolean checked,BooleanEdit edit){LinearLayout r=row(box,title,detail);ColorSwitch sw=new ColorSwitch(this);sw.setChecked(checked);sw.setContentDescription(title);r.addView(sw);sw.setOnCheckedChangeListener((v,on)->{edit.save(on);renderedPageData=pageData();});r.setOnClickListener(v->sw.commitSelection(!sw.isChecked()));}
 private void launcherSettings(){
  android.content.SharedPreferences store=getSharedPreferences("edgeflow_launcher",0);LinearLayout g=card();storeToggle(g,"显示最近应用页面",null,LauncherLayout.load(store).recent,on->{LauncherLayout current=LauncherLayout.load(store);current.recent=on;current.save(store);});
  int columns=store.getInt("columns",4);link(g,"列数",columns+" 列",()->chooseCount(true));g=card();link(g,"编辑快速启动","添加应用、快捷方式和文件夹",this::editLauncher);
 }
 private void editLauncher(){
  RuntimeBackend.preview(this,"edit_launcher",replica.NativeState.defaultGesture(this),error->{if(error!=null)toast(error);});
 }
 private void chooseCount(boolean columns){
  SharedPreferences store=getSharedPreferences("edgeflow_launcher",MODE_PRIVATE);
  String key=columns?"columns":"recent_limit";int current=store.getInt(key,columns?4:10);
  int[] values=columns?replica.PanelChoices.columns(current):replica.PanelChoices.taskCounts(current);
  String[] labels=new String[values.length];int checked=-1;
  for(int i=0;i<values.length;i++){labels[i]=values[i]+(columns?" 列":" 个任务");if(values[i]==current)checked=i;}
  openChoice=key;
  new ColorDialogBuilder(this).setTitle(columns?"列数":"显示任务数量").setOnDismissListener(d->openChoice=null)
   .setSingleChoiceItems(labels,checked,(dialog,index)->{store.edit().putInt(key,values[index]).apply();dialog.dismiss();})
   .setNegativeButton("取消",null).show();
 }
 private void taskSettings(){
  LinearLayout settings=card();
  int selected=getSharedPreferences("edgeflow_launcher",MODE_PRIVATE).getInt("recent_limit",10);
  link(settings,"显示任务数量",selected+" 个任务",()->chooseCount(false));
  link(card(),"预览任务切换器",null,()->preview("task_switcher"));
 }
 private void keyboardSettings(){note("键盘快捷方式按应用分别保存。打开要操作的应用后，用手势调出此面板，再添加或编辑组合按键。");LinearLayout g=card();link(g,"预览键盘快捷方式","查看当前应用的组合按键",()->preview("keyboard_shortcuts"));}

 private void touchpadSettings(){LinearLayout g=group("光标");slider(g,"移动速度","touchpad_speed",.5f,3f,1.7f,false,"×");link(g,"预览触控板","调整后下次打开生效",()->preview("virtual_touchpad"));}
 private void navigationSettings(){
  LinearLayout g=group("边缘按钮");slider(g,"按键触控范围","navigation_button_size_dp",40,76,58,false,"dp");
  g=group("按键顺序");String[] actions=NavigationConfig.load(this);
  for(int i=0;i<actions.length;i++){
   final int index=i;String label=(i+1)+". "+ActionExecutor.title(actions[i]);LinearLayout r=row(g,label,null);
   ImageView settings=icon("status_bar_qs_footer_settings_icon_no_theme","编辑"+label,false);settings.setPadding(dp(14),dp(14),dp(14),dp(14));settings.setFocusable(true);settings.setBackground(ColorDialogBuilder.touchBackground(this,Color.TRANSPARENT,24));
   r.addView(settings,new LinearLayout.LayoutParams(dp(48),dp(48)));r.setBackground(ColorDialogBuilder.touchBackground(this,Color.TRANSPARENT,16));r.setContentDescription(label);r.setOnClickListener(v->editNavigation(settings,index));settings.setOnClickListener(v->editNavigation(settings,index));
  }
  if(actions.length<5)link(g,"添加按键","最多 5 个不同动作",()->chooseNavigation(-1));
  g=group("预览");link(g,"左侧边缘",null,()->previewNavigationRail(true));link(g,"右侧边缘",null,()->previewNavigationRail(false));
 }
 private void previewNavigationRail(boolean left){
  android.graphics.Point size=replica.PanelGeometry.screen(this);float x=left?0:size.x-1,y=size.y*.5f;
  RuntimeBackend.preview(this,"navigation_panel",new float[]{x,y,x,y},error->{if(error!=null)toast(error);});
 }
 private ArrayList<String> navigationActions(){return new ArrayList<>(Arrays.asList(NavigationConfig.load(this)));}
 private boolean saveNavigation(ArrayList<String> actions){try{prefs.edit().putString("navigation_actions",NavigationConfig.validate(new JSONArray(actions).toString())).apply();reload();return true;}catch(Exception e){toast("无法保存导航键："+e.getMessage());return false;}}
 private void editNavigation(View anchor,int index){
  dismissMenu();ArrayList<String> actions=navigationActions();if(index<0||index>=actions.size())return;
  ArrayList<String> labels=new ArrayList<>();labels.add("更换动作");if(index>0)labels.add("前移");if(index+1<actions.size())labels.add("后移");if(actions.size()>1)labels.add("移除");
  ColorPopupMenu menu=new ColorPopupMenu(anchor).setItems(labels.toArray(new String[0]),n->{
   String command=labels.get(n);if(command.equals("更换动作")){chooseNavigation(index);return;}
   ArrayList<String> current=navigationActions();if(index>=current.size())return;
   if(command.equals("移除")){if(current.size()==1)return;current.remove(index);}else{int next=index+(command.equals("前移")?-1:1);if(next<0||next>=current.size())return;Collections.swap(current,index,next);}
   if(saveNavigation(current))render();
  });
  int remove=labels.indexOf("移除");if(remove>=0)menu.setDividerBefore(remove).setDestructive(remove);openMenu=menu.show();
 }
 private void chooseNavigation(int index){navigationEditIndex=index;moreNavActions=false;searches.remove("navigation_action");scrollPositions.remove("navigation_action");page("navigation_action");}
 private void navigationActionSettings(){
  final int index=navigationEditIndex;
  String query=searches.getOrDefault(screen,"");scaffold.search("搜索导航动作",query,value->{if(screen.equals("navigation_action")){searches.put(screen,value);scroller.scrollTo(0,0);navigationResults(index,value);}});
  navigationResults(index,query);
 }
 private void navigationResults(int index,String query){
  content.removeAllViews();ArrayList<String> current=navigationActions();String selected=index>=0&&index<current.size()?current.get(index):"";
  List<String> common=Arrays.asList("back","home","recents","previous_app");
  if(query.trim().isEmpty()&&!moreNavActions&&!selected.isEmpty()&&!common.contains(selected)){
   ActionChoice currentRow=actionChoiceRow(group("当前动作"),ActionExecutor.title(selected),this::onBackPressed,null);currentRow.updateCapability(selected,true);
  }
  boolean any=false;
  for(boolean primary:new boolean[]{true,false}){
   if(!primary&&!moreNavActions&&query.trim().isEmpty()){link(card(),"更多动作",null,()->{moreNavActions=true;navigationResults(index,query);});break;}
   LinearLayout list=null;
   for(String id:primary?common:Arrays.asList(NavigationConfig.IDS)){
    if(!primary&&common.contains(id)||current.contains(id)&&!id.equals(selected)||!matches(query,ActionExecutor.title(id),ActionCatalog.groupTitle(id),id))continue;
    if(list==null)list=group(primary?"常用导航":"其他动作");else divider(list);any=true;
    ActionChoice choice=actionChoiceRow(list,ActionExecutor.title(id),()->{
     if(!canAssignSystemAction(id))return;
     ArrayList<String> values=navigationActions();if(index<0){if(values.size()>=5||values.contains(id))return;values.add(id);}
     else{if(index>=values.size()||values.contains(id)&&!values.get(index).equals(id))return;values.set(index,id);}
     if(saveNavigation(values))onBackPressed();
    },null);choice.updateCapability(id,id.equals(selected));
   }
  }
  if(!any&&!query.trim().isEmpty())note("没有匹配的动作");
 }
 private String packageTitle(String pkg){
  if(pkg==null)return "应用手势";
  try{return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}
  catch(PackageManager.NameNotFoundException unavailable){return pkg;}
 }
 private void overrideList(){
  link(card(),"选择应用",null,()->{searches.remove("override_picker");page("override_picker");});
  Set<String> packages=GestureMapping.packages(prefs);
  if(packages.isEmpty()){note("尚无应用覆盖。未配置的动作使用全局设置。");return;}
  LinearLayout list=group("已配置");for(String pkg:packages)link(list,packageTitle(pkg),pkg,()->{overridePackage=pkg;page("app_gestures");});
 }
 private void overridePicker(){
  appDirectory=new replica.ColorAppPickerPage(this,io,scaffold,replica.ColorAppPickerPage.Mode.PACKAGE,Collections.emptySet(),
    searches.getOrDefault(screen,""),appPositions.getOrDefault(screen,0),item->false,item->{
     overridePackage=item.component().getPackageName();hideSearchKeyboard();transition=1;screen="app_gestures";render();
    });
 }
 private void appGestures(){
  Map<String,?> config=prefs.getAll();int overrides=0;
  for(String key:config.keySet())if(overridePackage.equals(GestureMapping.packageOf(key)))overrides++;
  boolean excluded=AppPrefs.excludedApps(prefs).contains(overridePackage);
  String summary=overrides==0?"全部继承全局设置":"已单独设置 "+overrides+" 项，其余继承全局";
  if(excluded)summary="已加入应用例外，实际手势已停用";
  else if(!prefs.getBoolean("enabled",true))summary="手势总开关已关闭";
  link(card(),"手势试划",summary,()->startTrial(overridePackage));
  int count=HandleSettings.pairCount(prefs)*2;
  for(int i=0;i<GestureHandleConfig.IDS.length;i++){
   String handle=GestureHandleConfig.IDS[i];LinearLayout box=null;
   boolean present=i<count,enabled=GestureHandleConfig.flag(config,handle+"_enabled",!GestureHandleConfig.isExtra(handle));
   for(boolean longer:new boolean[]{false,true})for(int index=0;index<DIRECTIONS.length;index++){
    String dir=DIRECTIONS[index],slot=GestureHandleConfig.actionKey(handle,dir,longer);
    String key=GestureMapping.scoped(overridePackage,slot);boolean custom=config.containsKey(key);
    if(!present&&!custom)continue;
    if(box==null)box=group(handleTitle(handle)+(!present?" · 未添加":!enabled?" · 已关闭":""));
    String label=(longer?"长滑":"短滑")+" · "+(index==0?"直滑":index==1?"上斜":"下斜");
    String value=GestureHandleConfig.resolveAction(config,overridePackage,handle,dir,longer);
    String source=custom?"单独设置":"继承全局";
    if(longer&&!GestureHandleConfig.flag(config,handle+"_long_enabled",true))source+=" · 长滑已关闭";
    LinearLayout row=link(box,label,source+" · "+("none".equals(value)?"不执行操作":actionTitle(value)),()->chooseAction(key));
    directionIcon(row,handle,index,longer,custom);
   }
  }
  note(overridePackage);
 }
 private static final int OPEN_TRIAL=43;
 private void startTrial(String pkg){
  startActivityForResult(new Intent(this,GestureTrialActivity.class).putExtra("application",pkg)
    .putExtra("editor",screen).putExtra("mirrored",angleMirrored),OPEN_TRIAL);
 }
 private void trialLink(String pkg){
  if(!screen.equals("trial"))link(card(),"手势试划",pkg==null?"边试边调，不会执行操作":"预览此应用的手势操作",()->startTrial(pkg));
 }
 private void trialPage(){
  RuntimeBackend.Status backend=RuntimeBackend.status();
  android.content.res.Configuration config=getResources().getConfiguration();
  boolean wide=trialPackage==null&&config.screenWidthDp>=640&&config.screenWidthDp>config.screenHeightDp;
  boolean pinned=config.screenHeightDp>=660&&config.screenWidthDp>=338&&config.fontScale<=1.3f;
  LinearLayout box=new LinearLayout(this){@Override public boolean onTouchEvent(MotionEvent e){return true;}};
  box.setOrientation(LinearLayout.VERTICAL);
  box.setPadding(dp(16),dp(14),dp(16),dp(2));box.setBackground(replica.PanelStyle.shape(this,card,20));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
  if(wide)scaffold.setSidePanel(box);
  else if(pinned){
   int inset=content.getPaddingLeft();lp.setMargins(inset,dp(8),inset,dp(2));scaffold.setPinnedHeader(box,lp);
  }else{lp.bottomMargin=dp(12);content.addView(box,lp);}
  TextView result=text("",16,fg),summary=text("",12,secondary),details=text("",12,secondary);
  result.setTypeface(ColorOsTheme.typeface(this,500));result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  summary.setPadding(0,dp(4),0,0);summary.setLineSpacing(0,1.15f);
  details.setPadding(0,dp(10),0,0);details.setLineSpacing(0,1.25f);
  TrialMeter meter=new TrialMeter(this);
  box.addView(result);box.addView(summary);box.addView(meter);box.addView(details);
  LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER_VERTICAL);actions.setBaselineAligned(false);
  TextView sync=text(trialPackage==null?"全局配置":packageTitle(trialPackage),12,secondary);
  TextView data=text("判定数据",14,ColorOsTheme.accent(this));data.setFocusable(true);data.setPadding(dp(8),dp(4),dp(8),dp(4));
  data.setMinimumHeight(dp(44));data.setBackground(ColorDialogBuilder.touchBackground(this,Color.TRANSPARENT,16));
  actions.addView(sync,new LinearLayout.LayoutParams(0,-2,1));actions.addView(data);box.addView(actions);
  trial=new GestureTrial(this,trialPackage,result,summary,meter,details,data,sync);if(uiActive)trial.activate();
  if(!prefs.getBoolean("enabled",true))note("手势总开关已关闭。请先在首页开启边缘手势。");
  else{
   LinearLayout service=card();trialRuntime=service;
   link(service,"权限与运行","试划使用实际边缘触钮",()->{setResult(RESULT_OK);finish();});
   service.setVisibility(backend.active()&&backend.ready()?View.GONE:View.VISIBLE);
   if(config.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE&&HandleSettings.hideInLandscape(prefs))
    note("横屏触钮已隐藏。可在「高级设置 → 隐藏触钮」中关闭「横屏模式」。");
  }
  if(trialPackage!=null){
   note(AppPrefs.excludedApps(prefs).contains(trialPackage)?"此应用已加入应用例外。试划只预览配置，实际手势已停用。":"未单独设置的方向会继承全局操作。");
   return;
  }
  if("angle".equals(trialEditor))angleSettings();
  else if(trialEditor!=null&&trialEditor.startsWith("range_")&&isHandlePage(trialEditor.substring(6)))rangeEditor(trialEditor.substring(6));
  else gestureSettings();
 }
 private void excludedApps(){
  Set<String> excluded=AppPrefs.excludedApps(prefs);
  appDirectory=new replica.ColorAppPickerPage(this,io,scaffold,replica.ColorAppPickerPage.Mode.MULTIPLE,
   Collections.emptySet(),searches.getOrDefault(screen,""),appPositions.getOrDefault(screen,0),
   item->excluded.contains(item.component().getPackageName()),item->{
    String pkg=item.component().getPackageName();
    boolean added=excluded.add(pkg);
    if(!added)excluded.remove(pkg);
    try{AppPrefs.saveExcludedApps(prefs,excluded);reload();}
    catch(JSONException tooLarge){
     if(added)excluded.remove(pkg);else excluded.add(pkg);
     toast(tooLarge.getMessage());
    }
   });
 }
 private void openDocument(boolean export){Intent in=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);if(export)in.putExtra(Intent.EXTRA_TITLE,"color-hand-operation-settings.json");startActivityForResult(in,export?41:42);}
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request==OPEN_TRIAL){
   if(result==RESULT_OK)page("permissions");
   else if(result==RESULT_FIRST_USER){
    if(data!=null&&screen.equals("angle"))angleMirrored=data.getBooleanExtra("mirrored",angleMirrored);
    if(screen.equals("angle")||screen.equals("gestures")||rangeHandle()!=null)render();
   }
   return;
  }
  if(result!=RESULT_OK||data==null||(request!=41&&request!=42)||data.getData()==null)return;
  Uri uri=data.getData();
  io.execute(()->{
   try{
    if(request==41){
     JSONObject archive=ConfigArchive.export(this);
     try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
      if(out==null)throw new IOException("无法打开目标文件");
      out.write(archive.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
     }
     archiveResult("配置已导出");
    }else{
     ConfigArchive.Import plan;
     try(InputStream in=getContentResolver().openInputStream(uri)){plan=ConfigArchive.prepareImport(this,new JSONObject(readLimited(in)));}
     runOnUiThread(()->{
      if(isFinishing()||isDestroyed()||!screen.equals("backup"))return;
      new ColorDialogBuilder(this).setTitle("导入配置？").setMessage(plan.description()).setNegativeButton("取消",null)
       .setPositiveButton("导入",(d,n)->io.execute(()->{
        try{
         String revision=ConfigArchive.apply(this,plan);
         runOnUiThread(()->{
          if(isFinishing()||isDestroyed())return;
          archiveResult("配置已保存，等待手势同步");
          importedRevision=revision;
          reload();
         });
        }
        catch(Exception failure){archiveResult("导入失败："+failure.getMessage());}
       })).show();
     });
    }
   }catch(Exception failure){archiveResult((request==41?"导出失败：":"无法导入：")+failure.getMessage());}
  });
 }
 private void archiveResult(String message){
  runOnUiThread(()->{if(isFinishing()||isDestroyed())return;importedRevision=null;archiveStatus=message;if(screen.equals("backup"))render();});
 }
 private static String readLimited(InputStream in)throws IOException{if(in==null)throw new IOException("无法打开文件");ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>1024*1024)throw new IOException("文件过大");out.write(buffer,0,n);}return out.toString("UTF-8");}
 private void migrateWidgetsIfPresent(){final File input=new File(getFilesDir(),"migration-widgets.json");synchronized(MainActivity.class){if(migrationRunning||!input.isFile())return;migrationRunning=true;}
  io.execute(()->{JSONObject report;try(InputStream stream=new FileInputStream(input)){report=replica.WidgetMigration.migrate(getApplicationContext(),new JSONObject(readLimited(stream)));}catch(Exception e){report=new JSONObject();try{report.put("status","error").put("reason",e.toString());}catch(JSONException ignored){}}
   try{android.util.AtomicFile output=new android.util.AtomicFile(new File(getFilesDir(),"migration-widgets-report.json"));FileOutputStream out=null;try{out=output.startWrite();out.write(report.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));output.finishWrite(out);}catch(Exception e){if(out!=null)output.failWrite(out);throw e;}
    if(!input.renameTo(new File(getFilesDir(),"migration-widgets.processed.json")))android.util.Log.w("EdgeFlowMigration","Input remains; helper is idempotent");
   }catch(Exception e){android.util.Log.e("EdgeFlowMigration","Cannot persist migration report",e);}finally{synchronized(MainActivity.class){migrationRunning=false;}}
   runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&screen.equals("home"))render();});
  });
 }
 private void showWidgetMigrationReport(){page("widget_migration");}
 private void widgetMigrationReport(){
  try(InputStream in=new FileInputStream(new File(getFilesDir(),"migration-widgets-report.json"))){
   JSONObject report=new JSONObject(readLimited(in));
   String state=switch(report.optString("status")){
    case "imported"->"已迁移";case "partial"->"部分迁移完成";case "destination_not_empty"->"已有插件，未覆盖";
    case "nothing_imported"->"没有迁入的插件";default->"未完成";};
   LinearLayout summary=group(state);
   row(summary,"已迁移",Integer.toString(report.optInt("importedCount")));row(summary,"失败",Integer.toString(report.optInt("failedCount")));
   row(summary,"需要插件设置",Integer.toString(report.optInt("configurationCount")));
   if(!report.optString("reason").isEmpty())note(report.optString("reason"));
   migrationItems("未迁移的插件",report.optJSONArray("failed"));
   JSONArray pending=report.optJSONArray("needsConfiguration");migrationItems("需要设置的插件",pending);
   if(pending!=null&&pending.length()>0){link(card(),"打开小组件面板","长按插件，选择编辑插件",()->preview("widgets"));}
  }catch(Exception failure){note("无法读取迁移结果。");}
 }
 private void migrationItems(String title,JSONArray entries)throws JSONException{
  if(entries==null||entries.length()==0)return;
  LinearLayout section=group(title);
  for(int i=0;i<entries.length();i++){
   JSONObject entry=entries.getJSONObject(i);String raw=entry.optString("component"),reason=entry.optString("reason");
   ComponentName name=raw.isEmpty()?null:ComponentName.unflattenFromString(raw);
   String label=name==null?"小组件面板":name.getPackageName();
   if(name!=null)try{label=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(name.getPackageName(),0)).toString();}
   catch(PackageManager.NameNotFoundException ignored){}
   String detail=raw+(reason.isEmpty()?"":"\n"+reason);
   LinearLayout item=row(section,label,null);TextView details=text(detail.trim(),13,secondary);details.setPadding(dp(16),0,dp(16),dp(10));
   details.setVisibility(View.GONE);section.addView(details);
   item.setOnClickListener(v->{boolean open=details.getVisibility()!=View.VISIBLE;details.setVisibility(open?View.VISIBLE:View.GONE);item.setStateDescription(open?"已展开":"已收起");});
   item.setStateDescription("已收起");
  }
 }
 private void open(Intent intent){try{startActivity(intent);}catch(Exception e){toast("此系统入口不可用");}}
 private void toast(String message){if(!isFinishing()&&!isDestroyed())Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
 @Override public void onDestroy(){observePageData(false);closeAppDirectory();dismissMenu();chooser=null;dismissColorPalette();if(serviceReceiverRegistered){unregisterReceiver(serviceStateReceiver);serviceReceiverRegistered=false;}if(themeObserver!=null)try{themeObserver.close();}catch(Exception ignored){}endGeometryPreview();pageMotion.clear();if(backCallback!=null)getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);if(shortcutSession!=null)shortcutSession.close();io.shutdown();super.onDestroy();}
}
