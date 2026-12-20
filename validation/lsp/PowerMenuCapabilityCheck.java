package dev.edgeflow;

public final class PowerMenuCapabilityCheck {
    public static void main(String[] args){
        for(String id:new String[]{"quick_launcher","folder:example","folder:旧版/常用"})
            if(!ToolHostContract.followsGesture(id))throw new AssertionError("Missing glide target "+id);
        for(String id:new String[]{"quick_tools","edit_launcher","folder:","widgets","volume_up","wifi","back"})
            if(ToolHostContract.followsGesture(id))throw new AssertionError("Unneeded tool motion "+id);
        var subset=new BackendActions.Capabilities(false,false,false,false,false,false,java.util.Set.of("wifi","previous_app","not_a_control"));
        if(!subset.nativeAction("wifi")||!subset.nativeAction("previous_app")||subset.nativeAction("bluetooth")
                ||subset.nativeAction("not_a_control")||!subset.supported("bluetooth")||BackendActions.isSystemControl("close_app"))
            throw new AssertionError("Negotiated system controls and retained host routes");
        for(boolean power:new boolean[]{false,true})for(boolean split:new boolean[]{false,true})for(boolean scroll:new boolean[]{false,true})for(boolean magnification:new boolean[]{false,true})for(boolean picker:new boolean[]{false,true})for(boolean oneHanded:new boolean[]{false,true}){
            BackendActions.Capabilities actions=new BackendActions.Capabilities(power,split,scroll,magnification,picker,oneHanded);
            if(actions.nativeAction("power_menu")!=power||actions.supported("power_menu")!=power)throw new AssertionError("Power menu");
            if(actions.nativeAction("split_screen")!=split||actions.supported("split_screen")!=split)throw new AssertionError("Split screen");
            if(BackendActions.window("split_screen")||BackendActions.command("split_screen"))throw new AssertionError("Unexpected host route");
            if(!actions.supported("back")||!actions.supported("none"))throw new AssertionError("Unrelated route");
            for(String id:new String[]{"scroll_up","scroll_down"})
                if(actions.nativeAction(id)!=scroll||actions.supported(id)!=scroll||!BackendActions.requiresProbe(id))throw new AssertionError(id);
            if(actions.nativeAction("system_magnification")!=magnification||actions.supported("system_magnification")!=magnification
                    ||!BackendActions.requiresProbe("system_magnification"))throw new AssertionError("Magnification");
            if(!actions.nativeAction(BackendActions.SCREEN_OFF)||!BackendActions.command(BackendActions.SCREEN_OFF)
                    ||!ToolHostContract.supports(BackendActions.SCREEN_OFF))throw new AssertionError("Direct sleep and older host route");
            if(!actions.nativeAction(BackendActions.SCREENSHOT)||!BackendActions.command(BackendActions.SCREENSHOT)
                    ||!ToolHostContract.supports(BackendActions.SCREENSHOT))throw new AssertionError("Direct screenshot and older host route");
            for(String page:new String[]{"settings","hotspot_settings","eye_comfort_settings","accessibility_settings"})
                if(!BackendActions.isSettingsPage(page)||!actions.nativeAction(page)
                        ||(!page.equals("settings")&&!ToolHostContract.supports(page)))throw new AssertionError(page);
            if(actions.nativeAction("keyboard")!=picker||!actions.supported("keyboard")||!ToolHostContract.supports("keyboard"))
                throw new AssertionError("Picker capability and compatible app route");
            if(actions.nativeAction("one_hand")!=oneHanded||!actions.supported("one_hand")||!ToolHostContract.supports("one_hand"))
                throw new AssertionError("One-handed capability and compatible host route");
            for(String missing:new String[]{"screen_magnifier","screen_free_move"})
                if(actions.supported(missing))throw new AssertionError("Unavailable action offered: "+missing);
        }
        System.out.println("PASS independent power-menu split-screen scroll and magnification capabilities and existing routes");
    }
}
