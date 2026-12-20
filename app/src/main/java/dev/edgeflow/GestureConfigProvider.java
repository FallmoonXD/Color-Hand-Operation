package dev.edgeflow;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.util.*;
import org.json.*;

/** Same-signature read-only snapshot; updates only an already armed pilot. */
public final class GestureConfigProvider extends ContentProvider {
    private final Handler main=new Handler(Looper.getMainLooper());
    private SharedPreferences preferences;
    // Same process as the editor. A revision describes the exact serialized payload, never a UI guess.
    private static volatile String pendingRevision;
    private static volatile long editGeneration;
    static String pendingRevision(){return pendingRevision;}
    private final java.util.concurrent.ExecutorService sync=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Runnable publish=()->{
        Context c=getContext();
        if(c.checkSelfPermission("dev.edgeflow.lsp.pilot.CONTROL")!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        String authority=BackendChoice.lsp(c)?"dev.edgeflow.lsp.persistent":"dev.edgeflow.lsp.pilot.persistent";
        if(c.getPackageManager().resolveContentProvider(authority,0)==null)return;
        final long edit=editGeneration;
        sync.execute(()->{
            String profile;
            try{
                Snapshot data=snapshot();profile=data.profile;
                if(edit!=editGeneration)return;
                main.post(()->{if(edit==editGeneration)pendingRevision=data.revision;});
            }
            catch(IllegalStateException invalid){
                android.util.Log.w("CHOConfig","Gesture settings could not be synchronized",invalid);
                main.post(()->android.widget.Toast.makeText(c,"手势配置无法同步，请减少按应用设置或应用例外",android.widget.Toast.LENGTH_LONG).show());
                return;
            }
            // The source pushes while its settings are being edited. ColorOS can deny
            // a background companion's attempt to pull from this provider.
            try{c.getContentResolver().call(Uri.parse("content://"+authority),"sync",profile,null);}
            catch(RuntimeException unavailable){android.util.Log.w("CHOConfig","Persistent sync unavailable: "+unavailable.getClass().getSimpleName());}
            c.sendBroadcast(new Intent("dev.edgeflow.lsp.pilot.CONFIG_CHANGED").setPackage("com.android.systemui").putExtra("profile",profile).putExtra("module_package",authority.equals("dev.edgeflow.lsp.persistent")?"dev.edgeflow":"dev.edgeflow.lsp.pilot"));
        });
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(p,key)->{
        if(p!=preferences){
            if(key!=null&&!"layout_v2".equals(key))return;
            if(!GestureSnapshot.usesFolder(preferences.getAll()))return;
        }else if(key!=null&&!GestureSnapshot.included(key))return;
        editGeneration++;pendingRevision=null;main.removeCallbacks(publish);main.postDelayed(publish,100);
    };
    @Override public boolean onCreate(){
        preferences=getContext().getSharedPreferences("edgeflow",0);
        preferences.registerOnSharedPreferenceChangeListener(changes);
        getContext().getSharedPreferences("edgeflow_launcher",0).registerOnSharedPreferenceChangeListener(changes);
        return true;
    }
    private record Snapshot(String profile,String revision){}
    private Snapshot snapshot(){
        try{
            String profile;
            synchronized(AppPrefs.class){
                profile=GestureSnapshot.current(getContext(),preferences.getAll());
            }
            return new Snapshot(profile,dev.edgeflow.lsp.PersistentState.checkedRevision(profile));
        }catch(JSONException|IllegalArgumentException error){throw new IllegalStateException(error);}
    }
    @Override public Bundle call(String method,String arg,Bundle extras){
        getContext().enforceCallingOrSelfPermission("dev.edgeflow.permission.READ_GESTURES","Gesture configuration is private");
        if(!"snapshot".equals(method))throw new IllegalArgumentException("Read-only snapshot endpoint");
        Bundle result=new Bundle();result.putString("profile",snapshot().profile);return result;
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){throw new UnsupportedOperationException();}
    @Override public String getType(Uri uri){return "application/json";}
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
}
