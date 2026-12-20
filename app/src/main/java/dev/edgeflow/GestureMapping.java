package dev.edgeflow;

import android.content.SharedPreferences;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Absence of a scoped key means inherit; an explicit "none" is a real override. */
final class GestureMapping {
    private static final String PREFIX="app_override/";
    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+");
    private static final Pattern SLOT=Pattern.compile("action_(extra2?_)?(left|right)_(up|straight|down)_(short|long)");
    static boolean validPackage(String pkg){return pkg!=null&&pkg.length()<=255&&PACKAGE.matcher(pkg).matches();}
    static String scoped(String pkg,String slot){return PREFIX+pkg+"/"+slot;}
    static boolean isKey(String key){
        if(SLOT.matcher(key).matches())return true;
        return packageOf(key)!=null;
    }
    static String packageOf(String key){
        if(!key.startsWith(PREFIX))return null;
        int at=key.indexOf('/',PREFIX.length());if(at<0)return null;
        String pkg=key.substring(PREFIX.length(),at);
        return validPackage(pkg)&&SLOT.matcher(key.substring(at+1)).matches()?pkg:null;
    }
    static String resolve(SharedPreferences prefs,String pkg,String handle,String direction,boolean longer){
        return GestureHandleConfig.resolveAction(prefs.getAll(),validPackage(pkg)?pkg:"",handle,direction,longer);
    }
    static TreeSet<String> bindings(SharedPreferences prefs,String action){
        TreeSet<String> keys=new TreeSet<>();
        for(var entry:prefs.getAll().entrySet())
            if(action.equals(entry.getValue())&&isKey(entry.getKey()))keys.add(entry.getKey());
        return keys;
    }
    static String handleTitle(String id){
        String side=GestureHandleConfig.isLeft(id)?"左侧触钮":"右侧触钮";
        return side+(id.startsWith("extra2_")?" 3":id.startsWith("extra_")?" 2":"");
    }
    static String describe(String key){
        String slot=key.substring(key.lastIndexOf('/')+1);
        int last=slot.lastIndexOf('_'),direction=slot.lastIndexOf('_',last-1);
        String handle=slot.substring(7,direction);
        String angle=switch(slot.substring(direction+1,last)){
            case "up"->"上斜";
            case "down"->"下斜";
            default->"直线";
        };
        String pkg=packageOf(key);
        return handleTitle(handle)+" · "+angle+(slot.endsWith("_long")?"长滑":"短滑")+(pkg==null?"":" · "+pkg);
    }
    static String global(SharedPreferences prefs,String slot){
        int last=slot.lastIndexOf('_'),direction=slot.lastIndexOf('_',last-1);
        return resolve(prefs,null,slot.substring(7,direction),slot.substring(direction+1,last),slot.endsWith("_long"));
    }
    static TreeSet<String> packages(SharedPreferences prefs){
        TreeSet<String> packages=new TreeSet<>();
        for(String key:prefs.getAll().keySet()){
            String pkg=packageOf(key);if(pkg!=null)packages.add(pkg);
        }
        return packages;
    }
    static void inherit(SharedPreferences prefs,String key){
        if(packageOf(key)==null)return;
        prefs.edit().remove(key).remove(ActionTarget.key(key,false)).remove(ActionTarget.key(key,true)).apply();
    }
    private GestureMapping(){}
}
