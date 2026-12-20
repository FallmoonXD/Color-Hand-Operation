package dev.edgeflow;
import java.util.Set;
/** Shared capabilities for the settings chooser and both sides of the LSP action channel. */
public final class BackendActions {
    public static final String POWER_MENU="power_menu", POWER_MENU_AVAILABLE="power_menu_available";
    public static final String SPLIT_SCREEN="split_screen", SPLIT_SCREEN_AVAILABLE="split_screen_available";
    public static final String MAGNIFICATION="system_magnification", MAGNIFICATION_AVAILABLE="magnification_available";
    public static final String SCREEN_OFF="screen_off", SCREENSHOT="screenshot";
    public static final int SCREENSHOT_DELAY_MS=180;
    public static final String ONE_HANDED="one_hand", ONE_HANDED_AVAILABLE="one_handed_available";
    public static final String IME_PICKER="keyboard", IME_PICKER_AVAILABLE="ime_picker_available";
    public static final String SYSTEM_CONTROLS_AVAILABLE="system_controls_available";
    public static final String FIRMWARE_VERIFIED="firmware_verified";
    public static final String VOLUME_CONTINUITY="volume_continuity";
    private static final Set<String> SYSTEM_CONTROLS=Set.of("previous_app","assistant","screen_record","rotate_right","rotate_left",
            "sound_mode","dnd","flashlight","wifi","bluetooth","mobile_data","airplane","nfc","location","rotation",
            "dark_mode","auto_brightness","color_inversion","battery_saver");
    public static boolean isSystemControl(String id){return id!=null&&SYSTEM_CONTROLS.contains(id);}
    public static final String SCROLL_AVAILABLE="scroll_available";
    public static boolean isScroll(String id){return "scroll_up".equals(id)||"scroll_down".equals(id);}
    private static final Set<String> SETTINGS_PAGES=Set.of("settings","hotspot_settings","eye_comfort_settings","accessibility_settings");
    public static boolean isSettingsPage(String id){return id!=null&&SETTINGS_PAGES.contains(id);}
    private static final Set<String> NATIVE=Set.of("none",SCREEN_OFF,SCREENSHOT,"back","home","recents","search","menu","browser_forward","media_previous","media_play_pause","media_next","volume_up","volume_down","volume_mute","notifications","quick_settings");
    private static final Set<String> WINDOWS=Set.of("quick_tools","widgets","quick_launcher","task_switcher","navigation_panel","virtual_touchpad","keyboard_shortcuts","screen_timeout","app_launcher");
    // Older SystemUI sessions can still send sleep, screenshot and settings requests to the host after an upgrade.
    private static final Set<String> COMMANDS=Set.of("previous_app",SCREEN_OFF,SCREENSHOT,ONE_HANDED,"sidebar","assistant","close_app","flashlight","rotation","rotate_right","rotate_left","wifi","bluetooth","mobile_data","airplane","sound_mode","dnd","nfc","dark_mode","auto_brightness","screen_record",IME_PICKER,"color_inversion","battery_saver","location","hotspot_settings","eye_comfort_settings","accessibility_settings");
    public static boolean requiresProbe(String id){return POWER_MENU.equals(id)||SPLIT_SCREEN.equals(id)||isScroll(id)||MAGNIFICATION.equals(id);}
    public record Capabilities(boolean powerMenu,boolean splitScreen,boolean scroll,boolean magnification,boolean imePicker,boolean oneHanded,Set<String> controls){
        public Capabilities { controls=Set.copyOf(controls); }
        public Capabilities(boolean powerMenu,boolean splitScreen,boolean scroll,boolean magnification,boolean imePicker,boolean oneHanded){
            this(powerMenu,splitScreen,scroll,magnification,imePicker,oneHanded,Set.of());
        }
        public static final Capabilities NONE=new Capabilities(false,false,false,false,false,false);
        public boolean nativeAction(String id){
            return id!=null&&(NATIVE.contains(id)||(isSystemControl(id)&&controls.contains(id))||isSettingsPage(id)||id.startsWith("app:")||POWER_MENU.equals(id)&&powerMenu||SPLIT_SCREEN.equals(id)&&splitScreen||isScroll(id)&&scroll||MAGNIFICATION.equals(id)&&magnification||IME_PICKER.equals(id)&&imePicker||ONE_HANDED.equals(id)&&oneHanded);
        }
        public boolean supported(String id){return nativeAction(id)||window(id)||command(id);}
    }
    public static boolean window(String id){return id!=null&&(WINDOWS.contains(id)||id.equals("volume_up")||id.equals("volume_down")||ToolHostContract.isFolderAction(id));}
    public static boolean command(String id){return id!=null&&(COMMANDS.contains(id)||id.startsWith("shortcut:")||id.startsWith("launcher_shortcut:"));}
    private BackendActions(){}
}
