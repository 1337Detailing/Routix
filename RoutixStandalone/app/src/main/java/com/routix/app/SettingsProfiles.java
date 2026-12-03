package com.routix.app;

import android.content.SharedPreferences;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Snapshots only user settings; routes, sessions, permissions and recovery state are never modified. */
final class SettingsProfiles {
    private static final String STORE="ui_profiles_v1";
    private static final Map<String,Class<?>> TYPES=new LinkedHashMap<>();
    static {
        add(Boolean.class,"compact_ui","ui_dynamic_color","auto_night","map_auto_zoom","map_tilt","default_heading_up",
            "guide_to_start","show_speed","haptics","voice_markers","battery_saver","keep_screen",
            "animations","rich_animations","gpx_match_roads","erase_passed","routes_favorites_only","routes_sort_name");
        add(Integer.class,"ui_accent_color","ui_corner_level","ui_text_scale","recording_color",
            "guidance_color","route_color","ahead_color","marker_color","route_width","map_marker_size",
            "map_fixed_zoom","offroute_m","guide_text_size","map_refresh_ms","anim_speed",
            "record_accuracy","record_spacing","position_icon_size");
        add(String.class,"ui_theme_mode","ui_font","guidance_trace_style","map_appearance",
            "position_icon","offline_pack","map_style");
    }
    private static void add(Class<?> type,String... keys){for(String key:keys)TYPES.put(key,type);}
    private final SharedPreferences prefs;
    SettingsProfiles(SharedPreferences prefs){this.prefs=prefs;}
    private JSONObject read(){
        try{return new JSONObject(prefs.getString(STORE,"{}"));}catch(Exception e){return new JSONObject();}
    }
    private boolean write(JSONObject value){return prefs.edit().putString(STORE,value.toString()).commit();}
    private static String clean(String name){return name==null?"":name.trim();}
    private static boolean valid(String name){return !name.isEmpty()&&name.length()<=60;}
    private static String find(JSONObject all,String name){
        Iterator<String> keys=all.keys();while(keys.hasNext()){String k=keys.next();if(k.equalsIgnoreCase(name))return k;}return null;
    }
    List<String> names(){
        List<String> names=new ArrayList<>();Iterator<String> it=read().keys();
        while(it.hasNext())names.add(it.next());names.sort(String.CASE_INSENSITIVE_ORDER);return names;
    }
    boolean save(String name,boolean overwrite){
        name=clean(name);if(!valid(name))return false;
        JSONObject all=read();String existing=find(all,name);
        if(existing!=null&&!overwrite)return false;
        if(existing!=null)name=existing;
        JSONObject snapshot=new JSONObject();Map<String,?> current=prefs.getAll();
        try{
            for(Map.Entry<String,Class<?>> entry:TYPES.entrySet()){
                Object value=current.get(entry.getKey());
                if(entry.getValue().isInstance(value))snapshot.put(entry.getKey(),value);
            }
            all.put(name,snapshot);return write(all);
        }catch(JSONException e){return false;}
    }
    boolean apply(String name){
        JSONObject all=read();String actual=find(all,clean(name));if(actual==null)return false;
        JSONObject snapshot=all.optJSONObject(actual);if(snapshot==null)return false;
        SharedPreferences.Editor edit=prefs.edit();
        for(Map.Entry<String,Class<?>> entry:TYPES.entrySet()){
            String key=entry.getKey();Object value=snapshot.opt(key);Class<?> type=entry.getValue();
            if(type==Boolean.class&&value instanceof Boolean)edit.putBoolean(key,(Boolean)value);
            else if(type==Integer.class&&value instanceof Number)edit.putInt(key,((Number)value).intValue());
            else if(type==String.class&&value instanceof String)edit.putString(key,(String)value);
            else edit.remove(key);
        }
        edit.apply();return true;
    }
    boolean rename(String from,String to){return copy(from,to,true);}
    boolean duplicate(String from,String to){return copy(from,to,false);}
    private boolean copy(String from,String to,boolean move){
        to=clean(to);if(!valid(to))return false;
        JSONObject all=read();String old=find(all,clean(from)),existing=find(all,to);
        if(old==null||(existing!=null&&(!move||!existing.equals(old))))return false;
        JSONObject source=all.optJSONObject(old);if(source==null)return false;
        try{
            if(move)all.remove(old);
            all.put(to,source);return write(all);
        }catch(JSONException e){return false;}
    }
    boolean delete(String name){
        JSONObject all=read();String old=find(all,clean(name));if(old==null)return false;
        all.remove(old);return write(all);
    }
}
