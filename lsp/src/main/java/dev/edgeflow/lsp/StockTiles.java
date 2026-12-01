package dev.edgeflow.lsp;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import android.util.Log;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Read the current owner's existing tiles; never create, add or rearrange a tile. */
final class StockTiles {
    private static volatile StockTiles current;
    private final Object host;
    private final Method tiles, user, spec, available, refresh, click, listen, listening, state;
    private final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<String,String> SPECS = Map.ofEntries(
            Map.entry("wifi","wifi"), Map.entry("bluetooth","bt"), Map.entry("mobile_data","cell"),
            Map.entry("airplane","airplane"), Map.entry("nfc","nfc"), Map.entry("flashlight","flashlight"),
            Map.entry("rotation","rotation"), Map.entry("dnd","dnd"), Map.entry("dark_mode","darkmode"),
            Map.entry("screen_record","screenrecord"));

    private StockTiles(Object host, Class<?> api, Class<?> tile, Class<?> expandable) throws ReflectiveOperationException {
        this.host=host;
        tiles=api.getMethod("getTiles");
        user=api.getMethod("getUserId");
        spec=tile.getMethod("getTileSpec");
        available=tile.getMethod("isAvailable");
        refresh=tile.getMethod("refreshState");
        click=tile.getMethod("click",expandable);
        listen=tile.getMethod("setListening",Object.class,boolean.class);
        listening=tile.getMethod("isListening");
        state=tile.getMethod("getState");
    }

    static void install(ModuleEntry module, ClassLoader loader) throws ReflectiveOperationException {
        if(!BackendIdentity.PKR110_BUILD.equals(Build.FINGERPRINT))return;
        Class<?> adapter=Class.forName("com.android.systemui.qs.QSHostAdapter",false,loader);
        Class<?> api=Class.forName("com.android.systemui.qs.QSHost",false,loader);
        Class<?> tile=Class.forName("com.android.systemui.plugins.qs.QSTile",false,loader);
        Class<?> expandable=Class.forName("com.android.systemui.animation.Expandable",false,loader);
        Constructor<?>[] constructors=adapter.getDeclaredConstructors();
        if(constructors.length!=1)throw new NoSuchMethodException("Unexpected QS host constructor");
        module.hook(constructors[0]).intercept(chain->{
            Object result=chain.proceed();
            try{current=new StockTiles(chain.getThisObject(),api,tile,expandable);}
            catch(ReflectiveOperationException|RuntimeException e){Log.w("CHOSystemActions","Stock tiles unavailable",e);}
            return result;
        });
    }

    private Map<String,Object> ownerTiles() throws ReflectiveOperationException {
        Map<String,Object> result=new HashMap<>();
        if(!Integer.valueOf(0).equals(user.invoke(host)))return result;
        for(Object item:(Collection<?>)tiles.invoke(host)){
            String name=(String)spec.invoke(item);
            if(name!=null&&SPECS.containsValue(name))result.put(name,item);
        }
        return result;
    }

    static java.util.Set<String> actions(){
        StockTiles source=current;
        if(source==null)return java.util.Set.of();
        try{
            Map<String,Object> items=source.ownerTiles();
            var result=new java.util.HashSet<String>();
            SPECS.forEach((id,name)->{if(items.containsKey(name))result.add(id);});
            return result;
        }catch(ReflectiveOperationException|RuntimeException e){return java.util.Set.of();}
    }

    static boolean handles(String id){return SPECS.containsKey(id);}

    static void request(Context context,String id,BooleanSupplier allowed,Consumer<String> done){
        StockTiles source=current;
        if(source==null){done.accept("当前系统磁贴不可用");return;}
        try{
            Object item=source.ownerTiles().get(SPECS.get(id));
            if(item==null||!Boolean.TRUE.equals(source.available.invoke(item))){done.accept("当前系统磁贴不可用");return;}
            new Press(source,item,id,context,allowed,done).begin();
        }catch(ReflectiveOperationException|RuntimeException failure){done.accept("无法读取系统磁贴");}
    }

    /** A hidden shade may have stopped listening; wait for the switch value to agree with its service. */
    private record Press(StockTiles source,Object item,String id,Context context,BooleanSupplier allowed,Consumer<String> done) {
        void begin() throws ReflectiveOperationException {
            source.listen.invoke(item,this,true);
            try{
                source.refresh.invoke(item);
                long deadline=SystemClock.uptimeMillis()+1800;
                source.main.postDelayed(()->attempt(deadline),100);
            }catch(ReflectiveOperationException|RuntimeException failure){release();throw failure;}
        }
        void attempt(long deadline){
            String failure="系统磁贴状态尚未就绪";
            try{
                if(!allowed.getAsBoolean()||source!=current||source.ownerTiles().get(SPECS.get(id))!=item){
                    failure="前台或系统磁贴已变化";
                }else if(Boolean.TRUE.equals(source.listening.invoke(item))&&matchesService()){
                    source.click.invoke(item,(Object)null);
                    source.main.postDelayed(this::release,350);
                    done.accept(null);return;
                }else if(SystemClock.uptimeMillis()<deadline){
                    source.refresh.invoke(item);
                    source.main.postDelayed(()->attempt(deadline),90);return;
                }
            }catch(ReflectiveOperationException|RuntimeException e){Log.w("CHOSystemActions","Stock tile unavailable: "+id,e);}
            release();done.accept(failure);
        }
        // The code runs in SystemUI; the CHO manifest deliberately does not request phone-state access.
        @android.annotation.SuppressLint("MissingPermission")
        boolean matchesService() throws ReflectiveOperationException {
            if(id.equals("bluetooth")&&context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
                    !=android.content.pm.PackageManager.PERMISSION_GRANTED)throw new SecurityException("Bluetooth state unavailable");
            if(id.equals("mobile_data")&&context.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)
                    !=android.content.pm.PackageManager.PERMISSION_GRANTED
                    &&context.checkSelfPermission(android.Manifest.permission.ACCESS_NETWORK_STATE)
                    !=android.content.pm.PackageManager.PERMISSION_GRANTED)throw new SecurityException("Data state unavailable");
            Boolean expected=switch(id){
                case "wifi" -> context.getSystemService(android.net.wifi.WifiManager.class).isWifiEnabled();
                case "bluetooth" -> context.getSystemService(android.bluetooth.BluetoothManager.class).getAdapter().isEnabled();
                case "mobile_data" -> context.getSystemService(android.telephony.TelephonyManager.class)
                        .createForSubscriptionId(android.telephony.SubscriptionManager.getDefaultDataSubscriptionId()).isDataEnabled();
                case "nfc" -> android.nfc.NfcAdapter.getDefaultAdapter(context).isEnabled();
                case "airplane" -> Settings.Global.getInt(context.getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0)!=0;
                case "flashlight" -> Settings.Secure.getInt(context.getContentResolver(),"flashlight_enabled",0)!=0;
                case "dnd" -> Settings.Global.getInt(context.getContentResolver(),"zen_mode",0)!=0;
                case "dark_mode" -> (context.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
                case "rotation" -> Settings.System.getInt(context.getContentResolver(),Settings.System.ACCELEROMETER_ROTATION,0)!=0;
                default -> null; // The recorder queries its running session in its ordinary click handler.
            };
            if(expected==null)return true;
            Object value=source.state.invoke(item);
            return expected.equals(value.getClass().getField("value").get(value));
        }
        void release(){
            try{source.listen.invoke(item,this,false);}
            catch(ReflectiveOperationException|RuntimeException e){Log.w("CHOSystemActions","Cannot release tile observer",e);}
        }
    }
}
