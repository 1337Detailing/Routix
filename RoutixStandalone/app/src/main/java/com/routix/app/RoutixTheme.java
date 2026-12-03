package com.routix.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import androidx.core.graphics.ColorUtils;

/** Shared glacier and graphite design tokens. */
final class RoutixTheme {
    static final int BLACK=Color.rgb(18,23,34), SAND=Color.rgb(171,191,255);
    static final int CARD=Color.rgb(28,35,49), CARD_HIGH=Color.rgb(39,48,66);
    static final int INK=Color.rgb(240,244,255), MUTED=Color.rgb(183,195,216);
    static final int OUTLINE=Color.rgb(65,76,99);
    static final int CORNER=24, CORNER_LARGE=32, TAP_MIN=48;
    static final int MOTION_SHORT=180, MOTION_MEDIUM=300;
    static final class Tokens {
        final String flavor;
        final int background,surface,content,secondaryContent,success,error,warning,info,navigation;
        final int base,mantle,crust,surface0,surface1,surface2,overlay0,overlay1,overlay2,text,subtext1,subtext0;
        final int rosewater,flamingo,pink,mauve,red,maroon,peach,yellow,green,teal,sky,sapphire,blue,lavender,accent;
        Tokens(boolean light) { this(light,false); }
        Tokens(boolean light, boolean amoled) { this(light,amoled,null); }
        Tokens(boolean light, boolean amoled, Integer customAccent) {
            flavor=light?"map-light":amoled?"amoled":"graphite";
            base=light?Color.rgb(244,247,252):amoled?Color.BLACK:BLACK;
            mantle=light?Color.rgb(255,255,255):amoled?Color.rgb(14,14,18):CARD;
            crust=light?Color.rgb(232,238,249):amoled?Color.BLACK:Color.rgb(11,15,24);
            surface0=light?Color.rgb(226,234,248):amoled?Color.rgb(25,27,34):CARD_HIGH;
            surface1=light?Color.rgb(198,211,235):OUTLINE;
            surface2=light?Color.rgb(214,225,246):Color.rgb(50,61,83);
            overlay0=light?Color.rgb(167,184,213):Color.rgb(85,101,132);
            overlay1=light?Color.rgb(105,124,159):Color.rgb(125,142,171);
            overlay2=light?Color.rgb(75,93,127):Color.rgb(160,177,204);
            text=light?Color.rgb(20,33,58):INK;
            subtext1=light?Color.rgb(50,68,99):Color.rgb(208,219,239);
            subtext0=light?Color.rgb(71,88,120):MUTED;
            rosewater=Color.rgb(222,192,170);flamingo=rosewater;
            pink=Color.rgb(199,159,159);mauve=SAND;
            red=Color.rgb(224,121,116);maroon=red;
            peach=Color.rgb(223,174,120);yellow=SAND;
            green=Color.rgb(150,200,159);teal=Color.rgb(139,187,175);
            sky=Color.rgb(151,184,198);sapphire=SAND;blue=sky;lavender=SAND;
            accent=customAccent!=null?(customAccent|0xff000000):light?Color.rgb(52,79,161):SAND;
            background=base;surface=mantle;content=text;secondaryContent=subtext0;
            success=green;error=red;warning=peach;info=blue;navigation=accent;
        }
        int readable(int color) {
            return ColorUtils.calculateContrast(color,base)>=4.5 &&
                ColorUtils.calculateContrast(color,mantle)>=4.5?color:text;
        }
        int muted(){return subtext0;}
        int onAccent(){return ink(accent);}
        int tint(int color){return ColorUtils.blendARGB(base,color,.16f);}
        boolean light(){return "map-light".equals(flavor);}
    }
    static Tokens from(SharedPreferences p){
        String mode=p.getString("ui_theme_mode","auto");
        boolean light="light".equals(mode)||("auto".equals(mode)&&(android.content.res.Resources.getSystem().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)!=android.content.res.Configuration.UI_MODE_NIGHT_YES);
        Integer custom=p.contains("ui_accent_color")?p.getInt("ui_accent_color",SAND):null;
        return new Tokens(light,"amoled".equals(mode),custom);
    }
    static Tokens darkMap(){return new Tokens(false);}
    static Tokens from(Context context){return from(context.getSharedPreferences("routix",0));}
    static Tokens lightMap(){return new Tokens(true);}
    static Tokens flavor(String flavor,String accent){return "map-light".equals(flavor)?lightMap():new Tokens(false);}
    static String[] flavors(){return new String[]{"Sand"};}
    static String[] accents(){return new String[]{"Sand"};}
    static void setFlavor(SharedPreferences p,String flavor){p.edit().remove("theme_flavor").apply();}
    static void setAccent(SharedPreferences p,String accent){p.edit().remove("accent_name").apply();}
    static int ink(int color){return ColorUtils.calculateContrast(Color.BLACK,color)>=4.5?Color.BLACK:Color.WHITE;}
    static GradientDrawable surface(Tokens t,int color,int radiusDp,float density){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setCornerRadius(Math.max(4,radiusDp)*density);
        if(color==t.base||color==t.mantle||color==t.surface0)
            d.setStroke(Math.max(1,Math.round(density)),t.surface1);
        return d;
    }
    static int radius(SharedPreferences p,float requested){
        if(requested>=90)return 99;
        int level=p.getInt("ui_corner_level",1);
        int base=requested<=16?CORNER:CORNER_LARGE;
        return level==0?Math.max(8,base-12):level==2?base+8:base;
    }
    static float textSize(SharedPreferences p,float requested){
        return Math.max(12f,requested)*Math.max(90,Math.min(130,p.getInt("ui_text_scale",100)))/100f;
    }
    static android.graphics.Typeface typeface(SharedPreferences p,int style){
        String family=p.getString("ui_font","sans-serif");
        if("sans-serif".equals(family)&&style==android.graphics.Typeface.BOLD)
            return android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL);
        return android.graphics.Typeface.create(family,style);
    }
    static boolean motion(SharedPreferences p){
        return p.getBoolean("animations",true)&&android.animation.ValueAnimator.areAnimatorsEnabled();
    }
    static int activityStyle(SharedPreferences p){return R.style.Theme_Routix;}
    static void systemBars(android.app.Activity a,Tokens t){
        a.getWindow().setStatusBarColor(t.base);a.getWindow().setNavigationBarColor(t.base);
        androidx.core.view.WindowInsetsControllerCompat c=androidx.core.view.WindowCompat
            .getInsetsController(a.getWindow(),a.getWindow().getDecorView());
        c.setAppearanceLightStatusBars(t.light());c.setAppearanceLightNavigationBars(t.light());
    }
}
