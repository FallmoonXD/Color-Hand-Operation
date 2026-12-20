package dev.edgeflow;

import android.content.Context;
import dev.edgeflow.lsp.PersistentState;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The settings editor and the provider must measure the same input profile. */
final class GestureSnapshot {
    private static final Set<String> FIELDS=Set.of("schema","enabled","trigger_dp","long_trigger_dp",
            "long_delay_ms","long_immediate","quick_action_short","quick_action_long","direction_angle_degrees",
            "hide_landscape","landscape_enabled","hide_home","hide_notifications","hide_keyboard","hide_when_keyboard",
            "disabled_apps","excluded_packages","quick_vibration","vibration","haptics","custom_vibration",
            "vibration_duration_ms","vibration_strength");

    static boolean included(String key){
        return FIELDS.contains(key)||GestureMapping.isKey(key)||key.startsWith("handle_")
                ||key.startsWith("short_angle_")||key.startsWith("long_angle_")
                ||key.matches("(?:extra2?_)?(?:left|right)_(?:enabled|long_enabled|color|(?:landscape_)?handle_.*)");
    }

    static String encode(Map<String,?> all,boolean lsp,boolean accessibility,Set<String> folders)throws JSONException{
        JSONObject values=new JSONObject();
        for(String key:new TreeSet<>(all.keySet())){
            if(!included(key))continue;
            Object value=all.get(key);
            if(key.equals("handle_opacity"))value=GestureAppearance.opacityPercent(value);
            if(value instanceof Set<?> set)value=new JSONArray(new TreeSet<>(set));
            // Retain the saved ID for editing and backups. A missing folder has no executable target.
            if(folders!=null&&value instanceof String id&&LauncherLayout.isFolderAction(id)
                    &&GestureMapping.isKey(key)&&!folders.contains(id.substring(7)))value="";
            values.put(key,value);
        }
        if(all.isEmpty())values.put("enabled",false);
        values.put("backend_lsp",lsp);
        return new JSONObject().put("version",1).put("accessibility_input",accessibility)
                .put("values",values).toString();
    }

    static boolean usesFolder(Map<String,?> values){
        for(Object value:values.values()){
            if(value instanceof String id&&LauncherLayout.isFolderAction(id))return true;
        }
        return false;
    }

    static String current(Context context,Map<String,?> values)throws JSONException{
        Set<String> folders=usesFolder(values)
                ?LauncherLayout.load(context.getSharedPreferences("edgeflow_launcher",0)).folders.keySet():null;
        return encode(values,BackendChoice.lsp(context),false,folders);
    }

    static void validate(Map<String,?> values)throws JSONException{
        try{
            PersistentState.checkedRevision(encode(values,true,false,null));
        }catch(IllegalArgumentException rejected){
            throw new JSONException("手势配置超出同步范围，请减少按应用设置、快捷方式或应用例外后重试");
        }
    }

    private GestureSnapshot(){}
}
