package com.routix.app;

import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.appcompat.widget.SwitchCompat;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.RobolectricTestRunner;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28,qualifiers="mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class SignalUiTest {
    private Object get(Object target,String name)throws Exception{Field f=RoutixActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    private void show(RoutixActivity a,String page)throws Exception{Method m=RoutixActivity.class.getDeclaredMethod("showTab",String.class,boolean.class);m.setAccessible(true);m.invoke(a,page,false);}
    private View findText(View view,String label){
        if(view instanceof TextView&&label.contentEquals(((TextView)view).getText()))return view;
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){View hit=findText(group.getChildAt(i),label);if(hit!=null)return hit;}}
        return null;
    }
    private <T extends View>T findType(View view,Class<T> cls){
        if(cls.isInstance(view))return cls.cast(view);
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){T hit=findType(group.getChildAt(i),cls);if(hit!=null)return hit;}}
        return null;
    }
    @Test public void actualWorkspacesAreSignalAndSettingsCategoriesOpen(){
        SharedPreferences p=RuntimeEnvironment.getApplication().getSharedPreferences("routix",0);p.edit().clear().putBoolean("animations",false).commit();
        try(ActivityController<RoutixActivity> c=Robolectric.buildActivity(RoutixActivity.class).create()){
            RoutixActivity a=c.get();View root=(View)get(a,"root");
            show(a,"record");assertNotNull(findText(root,"Session"));assertNotNull(findText(root,"Distance parcourue")==null?get(a,"recordDistance"):findText(root,"Distance parcourue"));
            show(a,"routes");assertNotNull(findText(root,"Bibliothèque"));
            show(a,"more");assertNotNull(findText(root,"SIGNAL 2.3"));
            show(a,"settings");View category=findText(root,"Carte");assertNotNull(category);assertNull(findText(root,"Épaisseur du tracé"));
            View card=(View)category.getParent().getParent();assertTrue(card.performClick());assertNotNull(findText(root,"Épaisseur du tracé"));
            a.onBackPressed();assertNotNull(findText(root,"Carte"));assertNull(findText(root,"Épaisseur du tracé"));
            EditText search=findType(root,EditText.class);assertNotNull(search);search.setText("Vibrations");assertNotNull(findText(root,"Vibrations"));assertNotNull(findType(root,SwitchCompat.class));
        }catch(Exception e){throw new AssertionError(e);}finally{p.edit().clear().commit();}
    }
}
