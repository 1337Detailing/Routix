package com.routix.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import androidx.core.graphics.ColorUtils;

/** Signal: warm paper, carbon and electric citron. Shared design tokens. */
final class RoutixTheme {
    static final String DESIGN_REVISION="SIGNAL 2.3";
    static final int BLACK=Color.rgb(16,19,17), SAND=Color.rgb(211,250,81);
    static final int CARD=Color.rgb(27,32,28), CARD_HIGH=Color.rgb(39,46,40);
    static final int INK=Color.rgb(240,245,232), MUTED=Color.rgb(180,192,178);
    static final int OUTLINE=Color.rgb(62,73,63);
    static final int CORNER=18, CORNER_LARGE=28, TAP_MIN=48;
    static final int MOTION_SHORT=180, MOTION_MEDIUM=300;
    static final class Tokens {
        final String flavor;
        final int background,surface,content,secondaryContent,success,error,warning,info,navigation;
        final int base,mantle,crust,surface0,surface1,surface2,overlay0,overlay1,overlay2,text,subtext1,subtext0;
        final int rosewater,flamingo,pink,mauve,red,maroon,peach,yellow,green,teal,sky,sapphire,blue,lavender,accent;
        Tokens(boolean light) { this(light,false); }
        Tokens(boolean light, boolean amoled) { this(light,amoled,null); }
        Tokens(boolean light, boolean amoled, Integer customAccent) {
            flavor=light?"map-light":amoled?"amoled":"signal";
            base=light?Color.rgb(244,244,235):amoled?Color.BLACK:BLACK;
            mantle=light?Color.rgb(255,255,249):amoled?Color.rgb(15,17,15):CARD;
            crust=light?Color.rgb(224,229,215):amoled?Color.BLACK:Color.rgb(9,12,10);
            surface0=light?Color.rgb(231,235,222):amoled?Color.rgb(28,32,28):CARD_HIGH;
            surface1=light?Color.rgb(199,210,190):OUTLINE;
            surface2=light?Color.rgb(219,226,209):Color.rgb(48,57,49);
            overlay0=light?Color.rgb(170,186,159):Color.rgb(87,105,87);
            overlay1=light?Color.rgb(101,121,94):Color.rgb(125,147,122);
            overlay2=light?Color.rgb(71,92,65):Color.rgb(157,181,153);
            text=light?Color.rgb(25,34,24):INK;
            subtext1=light?Color.rgb(53,70,49):Color.rgb(208,224,202);
            subtext0=light?Color.rgb(76,92,70):MUTED;
            rosewater=Color.rgb(222,192,170);flamingo=rosewater;
            pink=Color.rgb(199,159,159);mauve=SAND;
            red=Color.rgb(231,112,106);maroon=red;
            peach=Color.rgb(235,168,93);yellow=SAND;
            green=Color.rgb(125,205,147);teal=Color.rgb(61,175,154);
            sky=Color.rgb(151,184,198);sapphire=SAND;blue=sky;lavender=SAND;
            accent=customAccent!=null?(customAccent|0xff000000):light?Color.rgb(66,98,14):SAND;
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
        if(p.getBoolean("ui_dynamic_color",false)&&android.os.Build.VERSION.SDK_INT>=31){
            android.content.res.Resources resources=android.content.res.Resources.getSystem();
            int id=resources.getIdentifier(light?"system_accent1_600":"system_accent1_200","color","android");
            if(id!=0)try{custom=resources.getColor(id,null);}catch(android.content.res.Resources.NotFoundException ignored){}
        }
        return new Tokens(light,"amoled".equals(mode),custom);
    }
    static Tokens darkMap(){return new Tokens(false);}
    static Tokens from(Context context){return from(context.getSharedPreferences("routix",0));}
    static Tokens lightMap(){return new Tokens(true);}
    static Tokens flavor(String flavor,String accent){return "map-light".equals(flavor)?lightMap():new Tokens(false);}
    static String[] flavors(){return new String[]{"Signal"};}
    static String[] accents(){return new String[]{"Signal"};}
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
        return Math.max(10f,requested)*Math.max(90,Math.min(130,p.getInt("ui_text_scale",100)))/100f;
    }
    static android.graphics.Typeface typeface(SharedPreferences p,int style){
        String family=p.getString("ui_font","sans-serif");
        if("sans-serif".equals(family)&&style==android.graphics.Typeface.BOLD)
            return android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD);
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
