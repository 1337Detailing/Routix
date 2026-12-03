package com.routix.app;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.core.graphics.ColorUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class ThemeAccessibilityTest {
    @Test public void everyThemeAndAccentKeepReadableTextAndButtonInk(){
        SharedPreferences p=RuntimeEnvironment.getApplication().getSharedPreferences("theme_contrast_test",Context.MODE_PRIVATE);
        for(String mode:new String[]{"light","dark","amoled","auto"}){
            for(int accent:new int[]{0xff344fa1,0xffabbfff,0xff000000,0xffffffff,0xff149b72,0xffe25168}){
                p.edit().clear().putString("ui_theme_mode",mode).putInt("ui_accent_color",accent).commit();
                RoutixTheme.Tokens t=RoutixTheme.from(p);
                assertTrue(mode+" text",ColorUtils.calculateContrast(t.text,t.base)>=4.5);
                assertTrue(mode+" supporting text",ColorUtils.calculateContrast(t.muted(),t.base)>=4.5);
                assertTrue(mode+" accent label",ColorUtils.calculateContrast(t.readable(t.accent),t.base)>=4.5);
                assertTrue(mode+" button ink",ColorUtils.calculateContrast(t.onAccent(),t.accent)>=4.5);
            }
        }
    }
    @Test public void mapFollowsThemeUnlessExplicitlyOverridden(){
        SharedPreferences p=RuntimeEnvironment.getApplication().getSharedPreferences("theme_test",Context.MODE_PRIVATE);
        for(String mode:new String[]{"light","dark","amoled","auto"}){
            p.edit().clear().putString("ui_theme_mode",mode).putString("map_appearance","light").commit();
            assertFalse(MapStyles.dark(p));
            p.edit().putString("map_appearance","dark").commit();assertTrue(MapStyles.dark(p));
            p.edit().putString("map_appearance","theme").commit();
            assertEquals(!RoutixTheme.from(p).light(),MapStyles.dark(p));
        }
    }
}
