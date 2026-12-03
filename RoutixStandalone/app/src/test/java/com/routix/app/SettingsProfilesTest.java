package com.routix.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class SettingsProfilesTest {
    private SharedPreferences fresh(){
        SharedPreferences p=RuntimeEnvironment.getApplication().getSharedPreferences("settings-profiles-test",Context.MODE_PRIVATE);
        p.edit().clear().commit();return p;
    }
    @Test public void applyingProfileRestoresOnlySettingsAndClearsMissingOverrides(){
        SharedPreferences p=fresh();SettingsProfiles profiles=new SettingsProfiles(p);
        p.edit().putString("ui_theme_mode","amoled").putInt("route_width",14)
            .putBoolean("animations",false).putString("route_folder_demo.gpx","Nord").apply();
        assertTrue(profiles.save("Nuit",false));
        p.edit().putString("ui_theme_mode","light").putInt("route_width",6)
            .putInt("ui_accent_color",0xff0000ff).putBoolean("animations",true)
            .putString("route_folder_demo.gpx","Sud").putBoolean("onboarding_complete",true).apply();
        assertTrue(profiles.apply("nuit"));
        assertEquals("amoled",p.getString("ui_theme_mode",""));assertEquals(14,p.getInt("route_width",0));
        assertFalse(p.getBoolean("animations",true));assertFalse(p.contains("ui_accent_color"));
        assertEquals("Sud",p.getString("route_folder_demo.gpx",""));assertTrue(p.getBoolean("onboarding_complete",false));
    }
    @Test public void duplicateRenameDeleteAndOverwriteAreExplicit(){
        SharedPreferences p=fresh();SettingsProfiles profiles=new SettingsProfiles(p);
        p.edit().putInt("route_width",6).apply();assertTrue(profiles.save("A",false));assertFalse(profiles.save("a",false));
        assertTrue(profiles.duplicate("A","B"));assertTrue(profiles.rename("B","C"));assertFalse(profiles.rename("C","A"));
        p.edit().putInt("route_width",18).apply();assertTrue(profiles.save("A",true));
        assertTrue(profiles.apply("C"));assertEquals(6,p.getInt("route_width",0));
        assertTrue(profiles.apply("A"));assertEquals(18,p.getInt("route_width",0));
        assertTrue(profiles.delete("A"));assertFalse(profiles.apply("A"));assertEquals(1,profiles.names().size());
    }
}
