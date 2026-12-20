package dev.edgeflow;
import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import dev.edgeflow.lsp.PersistentState;
import org.json.*;
import java.util.*;
public final class DeviceConfigCheck {
    private static void require(boolean expected,String message){
        if(!expected)throw new AssertionError(message);
    }
    public static String run(Activity host)throws Exception{
        require(host.getPackageName().equals("dev.edgeflow.motiontest"),"only test data");
        AppPrefs.defaults(host);
        SharedPreferences p=AppPrefs.get(host);
        String nav="[\"recents\",\"notifications\",\"back\",\"screen_off\"]";
        p.edit().putString("navigation_actions",nav).putFloat("navigation_button_size_dp",72f)
           .putFloat("touchpad_speed",2.35f).putBoolean(AppPrefs.QUICK_TOOLS_ACTION_ACCENT,true)
           .putBoolean("landscape_enabled",false).putString("excluded_packages","org.example.game;org.example.book")
           .putStringSet("disabled_apps",Set.of("org.example.mail")).commit();
        JSONObject old=ConfigArchive.export(host);
        ConfigArchive.Import imported=ConfigArchive.prepareImport(host,old);
        String actual=ConfigArchive.apply(host,imported);
        require(actual.equals(PersistentState.checkedRevision(GestureSnapshot.current(host,p.getAll()))),"synchronized profile");
        require(HandleSettings.hideInLandscape(p),"old landscape");
        HandleSettings.hideInLandscape(p,false);
        require(!HandleSettings.hideInLandscape(p)&&!p.contains("landscape_enabled"),"old landscape editor");
        Set<String> apps=AppPrefs.excludedApps(p);
        require(apps.size()==3&&apps.remove("org.example.game"),"old+new exclusions");
        AppPrefs.saveExcludedApps(p,apps);
        require(!p.contains("excluded_packages")&&p.getStringSet("disabled_apps",Set.of()).equals(Set.of("org.example.mail","org.example.book")),"edited exceptions");
        String id="folder:checked";
        String key="action_right_straight_short";
        p.edit().putString(key,id).commit();
        String missing=new JSONObject(GestureSnapshot.current(host,p.getAll())).getJSONObject("values").getString(key);
        require(!BackendActions.Capabilities.NONE.supported(missing),"orphan cannot start a tool");
        AppPrefs.resetGestures(host);
        require(p.getString("navigation_actions","").equals(nav)&&NavigationConfig.size(host)==72,"navigation retained");
        require(p.getBoolean(AppPrefs.QUICK_TOOLS_ACTION_ACCENT,false)&&p.getFloat("touchpad_speed",0)==2.35f,"panel preferences retained");
        require(!p.getBoolean("enabled",true)&&"back".equals(p.getString(key,"")),"gesture reset");
        JSONObject large=ConfigArchive.export(host);
        Map<String,?> last=new HashMap<>(p.getAll());
        JSONObject values=large.getJSONObject("preferences");
        for(int i=0;i<54;i++)for(String handle:GestureHandleConfig.IDS)
         for(String dir:List.of("up","down","straight"))for(boolean longer:new boolean[]{true,false})
          values.put(GestureMapping.scoped("org.demo.app"+i,GestureHandleConfig.actionKey(handle,dir,longer)),longer?"quick_tools":"back");
        boolean refused=false;
        try{ConfigArchive.prepareImport(host,large);}catch(JSONException invalid){refused=invalid.getMessage().contains("同步范围");}
        require(refused&&last.equals(p.getAll()),"oversize before storage");
        JSONObject aliases=ConfigArchive.export(host);
        aliases.getJSONObject("tools").put("items",new JSONArray().put(new JSONObject().put("key","1")).put(new JSONObject().put("key","01")));
        boolean invalidTiles=false;
        try{ConfigArchive.prepareImport(host,aliases);}catch(JSONException invalid){invalidTiles=invalid.getMessage().contains("重复");}
        require(invalidTiles,"tile alias preflight");
        Bundle available=new Bundle();
        available.putBoolean("persistent_available",true);
        available.putBoolean(BackendActions.FIRMWARE_VERIFIED,false);
        available.putBoolean(BackendActions.SCROLL_AVAILABLE,true);
        available.putBoolean(BackendActions.POWER_MENU_AVAILABLE,true);
        RuntimeBackend.Status state=new RuntimeBackend.Status(true,true,true,true,true,"RUNNING","",available);
        String reason=state.compatibility();
        require(state.limited()&&reason.contains("分屏")&&reason.contains("系统屏幕放大")&&reason.contains("连续调节音量")&&reason.contains("Wi-Fi"),"degradation note");
        for(String cap:List.of(BackendActions.FIRMWARE_VERIFIED,BackendActions.SPLIT_SCREEN_AVAILABLE,BackendActions.MAGNIFICATION_AVAILABLE,BackendActions.ONE_HANDED_AVAILABLE,BackendActions.IME_PICKER_AVAILABLE,BackendActions.VOLUME_CONTINUITY))available.putBoolean(cap,true);
        ArrayList<String> controls=new ArrayList<>();
        for(String action:ActionCatalog.orderedIds())if(BackendActions.isSystemControl(action))controls.add(action);
        available.putStringArrayList(BackendActions.SYSTEM_CONTROLS_AVAILABLE,controls);
        require(!state.limited()&&state.compatibility().isEmpty(),"normal capability status");
        return "PASS isolated Android preferences, archive, legacy, limits, folder, capability status";
    }
}
