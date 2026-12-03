package com.routix.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Polyline;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Routix navigation and route tools. */
public class RoutixActivity extends AppCompatActivity {
    private static final int LOCATION_PERMISSION=42, NOTIFICATION_PERMISSION=43, IMPORT_GPX=1337, MAX_DISPLAY_ROUTE_POINTS=5000;
    private RoutixTheme.Tokens theme;
    private int BG,SURFACE,SURFACE2,TEXT,MUTED,GREEN,PEACH,RED,MAUVE,BLUE,PINK,TEAL,YELLOW;

    private SharedPreferences prefs; private RouteStore store; private RouteFolderStore folderStore; private Location lastLocation; private final RoadRestrictionProvider roadRestrictions=new RoadRestrictionProvider();
    private ModernMapController modern; private TrackingService tracker; private boolean bound,visible,headingUp=true,offline; private Bundle mapState; private boolean recoveryOffered;
    private FrameLayout root; private MapView map; private View topBar,dock,recordSheet; private LinearLayout contentHost; private CompactSpeedometer headerSpeed; private TextView gpsStatus,recordElapsed,recordAverage; private TextView mapAttribution;
    private Polyline remainingLine,aheadLine,approachLine,recordingLine; private RouteArrowsOverlay routeArrows,approachArrows; private int systemTop,systemBottom; private String selectedTab="map"; private int accent;
    private boolean recording,paused,guiding,guidanceCameraFollow=true; private long recordingStarted,guidanceSession,lastOfflineCameraMs; private double recordedDistance;
    private DepartureNavigation.Result approachRoute; private int approachIndex; private boolean approachingStart,approachPending,finishSummaryShown; private long approachGeneration; private String approachRouteName;
    private float nextActionDistance=Float.MAX_VALUE;
    private TextView recordMain,recordStatus,recordDistance,recordPoints,recordEvents,reverseButton,twoSidesButton,pauseButton,guideCue,guideDistance,guideProgress;
    private File detailFile;
    private String settingsCategory="";
    private GuidanceEngine guidance; private RouteStore.Summary guidingRoute;

    @Override protected void onCreate(Bundle state){
        setTheme(RoutixTheme.activityStyle(getSharedPreferences("routix",MODE_PRIVATE)));super.onCreate(state);mapState=state;WindowCompat.setDecorFitsSystemWindows(getWindow(),false);getWindow().setStatusBarColor(Color.TRANSPARENT);getWindow().setNavigationBarColor(BG);
        prefs=getSharedPreferences("routix",MODE_PRIVATE);headingUp=prefs.getBoolean("default_heading_up",true);applyThemeTokens();RoutixTheme.systemBars(this,theme);migrateMapPreference();accent=theme.accent;store=new RouteStore(this,prefs);folderStore=new RouteFolderStore(prefs);
        Configuration.getInstance().setCacheMapTileCount((short)64);Configuration.getInstance().setTileFileSystemCacheMaxBytes(64L*1024*1024);Configuration.getInstance().setTileFileSystemCacheTrimBytes(48L*1024*1024);Configuration.getInstance().setUserAgentValue(getPackageName()+"/2.1 Routix");Configuration.getInstance().setOsmdroidBasePath(new File(getCacheDir(),"osmdroid"));Configuration.getInstance().setOsmdroidTileCache(new File(getCacheDir(),"osmdroid/tiles"));
        root=new FrameLayout(this);root.setBackgroundColor(BG);buildMap();topBar=buildTopBar();contentHost=linear();contentHost.setOrientation(LinearLayout.VERTICAL);dock=buildDock();root.addView(topBar);root.addView(contentHost);root.addView(dock);setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,in)->{androidx.core.graphics.Insets b=in.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());systemTop=b.top;systemBottom=b.bottom;positionChrome();return in;});ViewCompat.requestApplyInsets(root);
        if(state!=null)settingsCategory=state.getString("settings_category","");if(state!=null&&state.getString("detail_file")!=null)detailFile=new File(store.routesDir(),new File(state.getString("detail_file")).getName());showTab(state==null?"map":state.getString("workspace","map"),false);ensureLocation();applyRuntimePrefs();new Thread(()->{store.restoreBackups();runOnUiThread(()->{if(!isDestroyed()&&"routes".equals(selectedTab))showTab("routes",false);});},"restore-backups").start();
    }

    private void applyThemeTokens(){theme=RoutixTheme.from(prefs);BG=theme.background;SURFACE=theme.surface;SURFACE2=theme.surface0;TEXT=theme.content;MUTED=theme.secondaryContent;GREEN=theme.success;PEACH=theme.warning;RED=theme.error;MAUVE=theme.mauve;BLUE=theme.blue;PINK=theme.pink;TEAL=theme.teal;YELLOW=theme.yellow;}

    private void migrateMapPreference(){String s=prefs==null?null:prefs.getString("map_style",null);if(s==null||s.startsWith("apple_")||"terrain".equals(s))prefs.edit().putString("map_style","osm").apply();}

    private void buildMap(){
        map=new MapView(this);map.setUseDataConnection(false);map.setMultiTouchControls(true);map.setMinZoomLevel(3.0);map.setMaxZoomLevel(20.0);map.getController().setZoom(18.0);map.setHorizontalMapRepetitionEnabled(false);map.setVerticalMapRepetitionEnabled(false);map.setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&guiding)guidanceCameraFollow=false;return false;});applyMapStyle();root.addView(map,new FrameLayout.LayoutParams(-1,-1));

        approachLine=new Polyline();approachLine.getOutlinePaint().setStrokeCap(Paint.Cap.ROUND);approachLine.getOutlinePaint().setStrokeJoin(Paint.Join.ROUND);map.getOverlays().add(approachLine);approachArrows=new RouteArrowsOverlay();map.getOverlays().add(approachArrows);
        recordingLine=new Polyline();recordingLine.getOutlinePaint().setStrokeCap(Paint.Cap.ROUND);recordingLine.getOutlinePaint().setStrokeJoin(Paint.Join.ROUND);recordingLine.getOutlinePaint().setColor(recordingColor());recordingLine.getOutlinePaint().setAlpha(184);recordingLine.getOutlinePaint().setStrokeWidth(dp(7));map.getOverlays().add(recordingLine);remainingLine=new Polyline();remainingLine.getOutlinePaint().setStrokeCap(Paint.Cap.ROUND);remainingLine.getOutlinePaint().setStrokeJoin(Paint.Join.ROUND);map.getOverlays().add(remainingLine);aheadLine=new Polyline();aheadLine.getOutlinePaint().setStrokeCap(Paint.Cap.ROUND);aheadLine.getOutlinePaint().setStrokeJoin(Paint.Join.ROUND);map.getOverlays().add(aheadLine);routeArrows=new RouteArrowsOverlay();map.getOverlays().add(routeArrows);

        mapAttribution=text("© OpenFreeMap · OpenMapTiles · OpenStreetMap",9,Typeface.NORMAL,MUTED);
        mapAttribution.setGravity(Gravity.CENTER_VERTICAL);
        mapAttribution.setPadding(dp(8),0,dp(8),0);
        mapAttribution.setBackground(surface(SURFACE,8));
        mapAttribution.setContentDescription("Cartographic attribution");
        mapAttribution.setOnClickListener(v->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/copyright"))));
        root.addView(mapAttribution,new FrameLayout.LayoutParams(-2,dp(22)));
    }

    private void applyMapStyle(){
        if(map==null)return;map.setUseDataConnection(false);offline=false;
        FranceOfflineManager.Pack pack=FranceOfflineManager.find(prefs.getString("offline_pack",""));
        if(pack!=null&&FranceOfflineManager.isInstalled(this,pack))try{
            org.mapsforge.map.android.graphics.AndroidGraphicFactory.createInstance(getApplication());
            String name=MapStyles.dark(prefs)?"dark":"light";File theme=new File(getCacheDir(),"offline-"+name+".xml");
            try(java.io.InputStream in=getAssets().open("maps/"+name+".xml")){java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];int read;while((read=in.read(buffer))!=-1)bytes.write(buffer,0,read);java.nio.file.Files.write(theme.toPath(),MapStyles.offlineTheme(bytes.toString("UTF-8"),MapStyles.tokens(prefs)).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            org.osmdroid.mapsforge.MapsForgeTileSource source=org.osmdroid.mapsforge.MapsForgeTileSource.createFromFiles(new File[]{FranceOfflineManager.file(this,pack)},new org.mapsforge.map.rendertheme.ExternalRenderTheme(theme),"routix-"+name,"fr");
            map.setTileProvider(new org.osmdroid.mapsforge.MapsForgeTileProvider(new org.osmdroid.tileprovider.util.SimpleRegisterReceiver(this),source,null));offline=true;
        }catch(Exception e){DiagnosticLog.error("offline map",e);toast("Pack hors ligne illisible : carte en ligne utilisée");}
        if(modern!=null){modern.refreshStyle();modern.setVisible(!offline&&"map".equals(selectedTab));}
        map.setVisibility(offline&&"map".equals(selectedTab)?View.VISIBLE:View.GONE);map.setAlpha(offline?1:0);if(mapAttribution!=null)mapAttribution.setText(offline?"© OpenStreetMap contributors":"© OpenFreeMap · OpenMapTiles · OpenStreetMap");if(guiding)redrawGuidance();map.invalidate();
    }

    private Bitmap createPositionIcon(String style){
        int z=dp(prefs==null?54:prefs.getInt("position_icon_size",54));Bitmap b=Bitmap.createBitmap(z,z,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setShadowLayer(dp(5),0,dp(2),theme.crust);p.setColor(Color.argb(226,Color.red(accent),Color.green(accent),Color.blue(accent)));c.drawCircle(z/2f,z/2f,z*.43f,p);p.clearShadowLayer();p.setColor(theme.onAccent());
        if("Bonhomme".equals(style)){c.drawCircle(z*.5f,z*.31f,z*.09f,p);c.drawRoundRect(z*.43f,z*.40f,z*.57f,z*.67f,dp(4),dp(4),p);p.setStrokeWidth(dp(4));p.setStrokeCap(Paint.Cap.ROUND);c.drawLine(z*.45f,z*.51f,z*.34f,z*.61f,p);c.drawLine(z*.55f,z*.51f,z*.66f,z*.61f,p);c.drawLine(z*.47f,z*.65f,z*.40f,z*.78f,p);c.drawLine(z*.53f,z*.65f,z*.60f,z*.78f,p);}
        else if("Voiture".equals(style)){c.drawRoundRect(z*.31f,z*.20f,z*.69f,z*.80f,dp(7),dp(7),p);p.setColor(theme.crust);c.drawRoundRect(z*.36f,z*.31f,z*.64f,z*.49f,dp(4),dp(4),p);p.setColor(theme.onAccent());c.drawRect(z*.27f,z*.30f,z*.32f,z*.45f,p);c.drawRect(z*.68f,z*.30f,z*.73f,z*.45f,p);c.drawRect(z*.27f,z*.58f,z*.32f,z*.73f,p);c.drawRect(z*.68f,z*.58f,z*.73f,z*.73f,p);}
        else if("Flèche".equals(style)){android.graphics.Path path=new android.graphics.Path();path.moveTo(z*.5f,z*.18f);path.lineTo(z*.72f,z*.76f);path.lineTo(z*.5f,z*.64f);path.lineTo(z*.28f,z*.76f);path.close();c.drawPath(path,p);}
        else if("Point".equals(style)){c.drawCircle(z*.5f,z*.5f,z*.18f,p);}
        else {c.drawRoundRect(z*.29f,z*.17f,z*.71f,z*.78f,dp(7),dp(7),p);p.setColor(theme.crust);c.drawRoundRect(z*.34f,z*.22f,z*.66f,z*.38f,dp(3),dp(3),p);p.setColor(theme.surface2);c.drawRoundRect(z*.34f,z*.44f,z*.66f,z*.69f,dp(4),dp(4),p);p.setColor(theme.onAccent());c.drawRect(z*.25f,z*.26f,z*.31f,z*.43f,p);c.drawRect(z*.69f,z*.26f,z*.75f,z*.43f,p);c.drawRect(z*.25f,z*.57f,z*.31f,z*.74f,p);c.drawRect(z*.69f,z*.57f,z*.75f,z*.74f,p);}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(theme.onAccent());c.drawCircle(z/2f,z/2f,z*.43f,p);return b;
    }

    private View buildTopBar(){
        LinearLayout bar=linear();
        bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(16),dp(6),dp(10),dp(6));
        bar.setBackground(surface(SURFACE,28));bar.setElevation(dp(3));
        LinearLayout brand=column();
        TextView word=text("routix.",25,Typeface.BOLD,TEXT);word.setLetterSpacing(-.045f);
        brand.addView(word);
        gpsStatus=text("GPS · acquisition",11,Typeface.BOLD,MUTED);
        gpsStatus.setContentDescription("État GPS");brand.addView(gpsStatus);
        bar.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        headerSpeed=new CompactSpeedometer(this);headerSpeed.setBackground(surface(SURFACE2,14));
        bar.addView(headerSpeed,new LinearLayout.LayoutParams(dp(82),-1));
        return bar;
    }
    private View buildMapControls(){
        LinearLayout actions=linear();actions.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        TextView layers=actionIcon("settings","Fond de carte",this::showMapStyleMenu);actions.addView(layers,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView north=pill(headingUp?"CAP":"NORD",SURFACE);
        north.setContentDescription(headingUp?"Cap en haut. Basculer vers le nord.":"Nord en haut. Basculer vers le cap.");
        north.setOnClickListener(v->{press(v);headingUp=!headingUp;north.setText(headingUp?"CAP":"NORD");north.setContentDescription(headingUp?"Cap en haut. Basculer vers le nord.":"Nord en haut. Basculer vers le cap.");guidanceCameraFollow=true;if(modern!=null)modern.heading(headingUp);if(offline){if(headingUp&&lastLocation!=null&&lastLocation.hasBearing())map.setMapOrientation(360-lastLocation.getBearing());else map.setMapOrientation(0);}recenter();});
        addBeside(actions,north,dp(72),dp(48),8);
        TextView loc=actionIcon("locate","Recentrer la carte",()->{guidanceCameraFollow=true;recenter();});
        addBeside(actions,loc,dp(48),dp(48),8);return actions;
    }
    private View buildDock(){
        LinearLayout row=linear();row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8),dp(5),dp(8),dp(5));row.setBackgroundColor(SURFACE);row.setElevation(dp(7));
        tab(row,getString(R.string.tab_map),"map");tab(row,getString(R.string.tab_record),"record");
        tab(row,getString(R.string.tab_routes),"routes");tab(row,"Espace","more");return row;
    }
    private void tab(LinearLayout row,String label,String key){
        TextView t=text(label,11,Typeface.BOLD,MUTED);t.setGravity(Gravity.CENTER);t.setPadding(dp(2),dp(5),dp(2),dp(5));
        t.setTag(key);t.setContentDescription(label);t.setMaxLines(1);
        t.setOnClickListener(v->{press(v);if("more".equals(key))settingsCategory="";showTab(key,true);});
        row.addView(t,new LinearLayout.LayoutParams(0,-1,1));
    }

    private void showTab(String key,boolean animate){
        if("hours".equals(key)||"planlab".equals(key))key="more";
        selectedTab=key;if(!"record".equals(key)){recordMain=null;recordStatus=null;recordDistance=null;recordPoints=null;recordEvents=null;recordElapsed=null;recordAverage=null;reverseButton=null;twoSidesButton=null;pauseButton=null;}guideCue=null;guideDistance=null;guideProgress=null;contentHost.animate().cancel();contentHost.setAlpha(1);contentHost.setTranslationY(0);contentHost.setScaleX(1);contentHost.setScaleY(1);contentHost.removeAllViews();boolean mapMode="map".equals(key);map.setVisibility(mapMode&&offline?View.VISIBLE:View.GONE);if(modern!=null)modern.setVisible(mapMode&&!offline);topBar.setVisibility(mapMode?View.VISIBLE:View.GONE);if(mapAttribution!=null){mapAttribution.setVisibility(mapMode?View.VISIBLE:View.GONE);mapAttribution.setText(offline?"© OpenStreetMap contributors":"© OpenFreeMap · OpenMapTiles · OpenStreetMap");}
        if(mapMode){contentHost.addView(mapCard());}else if("record".equals(key))contentHost.addView(recordPage());else if("routes".equals(key))contentHost.addView(routesPage());else if("detail".equals(key)&&detailFile!=null)contentHost.addView(routeDetailPage(detailFile));else if("gpxlab".equals(key))contentHost.addView(gpxLabPage());else if("settings".equals(key))contentHost.addView(settingsPage());else if("stats".equals(key))contentHost.addView(statsPage());else if("more".equals(key))contentHost.addView(morePage());recordSheet="record".equals(key)?contentHost:null;applyRuntimePrefs();updateDock();positionChrome();if(mapMode)drawRecordingTrace();
        if(mapMode&&guiding&&tracker!=null)updateRouteGuidance(lastLocation);if(animate&&RoutixTheme.motion(prefs)&&!(guiding&&prefs.getBoolean("battery_saver",true))){int d=animDuration();contentHost.setAlpha(0);contentHost.setTranslationY(dp((RoutixTheme.motion(prefs)&&prefs.getBoolean("rich_animations",false))?20:8));contentHost.setScaleX((RoutixTheme.motion(prefs)&&prefs.getBoolean("rich_animations",false))?.982f:1f);contentHost.setScaleY((RoutixTheme.motion(prefs)&&prefs.getBoolean("rich_animations",false))?.982f:1f);contentHost.animate().alpha(1).translationY(0).scaleX(1).scaleY(1).setDuration(d).start();}
    }
    private void updateDock(){
        ViewGroup row=(ViewGroup)dock;
        for(int i=0;i<row.getChildCount();i++){
            TextView t=(TextView)row.getChildAt(i);String key=String.valueOf(t.getTag());
            boolean on=selectedTab.equals(key)||("routes".equals(key)&&"detail".equals(selectedTab))||("more".equals(key)&&!"map".equals(selectedTab)&&!"record".equals(selectedTab)&&!"routes".equals(selectedTab)&&!"detail".equals(selectedTab));
            int ink=on?RoutixTheme.ink(accent):MUTED;
            TerrainIcon glyph=new TerrainIcon(key,ink);glyph.setBounds(0,0,dp(24),dp(24));
            t.setTextColor(ink);t.setCompoundDrawables(null,glyph,null,null);t.setCompoundDrawablePadding(dp(3));
            t.setSelected(on);t.setBackground(on?surface(accent,18):null);
            t.animate().cancel();t.setScaleX(1);t.setScaleY(1);
        }
    }
    private View mapCard(){
        boolean wide=guiding&&getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout floating=wide?linear():column();floating.setGravity(Gravity.BOTTOM);
        View controls=buildMapControls();LinearLayout.LayoutParams ctl=new LinearLayout.LayoutParams(-2,dp(48));
        ctl.gravity=Gravity.END;ctl.bottomMargin=dp(8);if(!wide)floating.addView(controls,ctl);
        LinearLayout card=column();card.setPadding(dp(12),dp(10),dp(12),dp(10));card.setBackground(surface(SURFACE,28));card.setElevation(dp(4));
        if(!guiding){
            LinearLayout launch=linear();launch.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout caption=column();caption.addView(text(recording?"Session en cours":"Prêt à partir",16,Typeface.BOLD,TEXT));
            caption.addView(text(recording?formatDistance(recordedDistance):"Choisir une tournée",11,Typeface.NORMAL,MUTED));
            launch.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
            TextView open=pill(recording?"Session":"Parcourir",accent);open.setOnClickListener(v->showTab(recording?"record":"routes",true));
            launch.addView(open,new LinearLayout.LayoutParams(dp(108),dp(48)));
            card.addView(launch);floating.addView(card);return floating;
        }
        LinearLayout title=linear();title.setGravity(Gravity.CENTER_VERTICAL);
        String routeName=guidingRoute!=null&&guidingRoute.file!=null?store.displayName(guidingRoute.file):"Guidage";
        TextView name=text(routeName,12,Typeface.BOLD,MUTED);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        guideProgress=text("EN ROUTE",10,Typeface.BOLD,theme.readable(accent));guideProgress.setGravity(Gravity.END);guideProgress.setMaxLines(2);title.addView(guideProgress,new LinearLayout.LayoutParams(-2,-2));card.addView(title);
        guideCue=text("GPS en attente…",prefs.getInt("guide_text_size",24),Typeface.BOLD,TEXT);
        guideCue.setMaxLines(wide?2:3);guideCue.setPadding(0,dp(8),0,dp(8));card.addView(guideCue,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout essential=linear();essential.setGravity(Gravity.CENTER_VERTICAL);
        guideDistance=compactMetric("—",getString(R.string.metric_remaining));essential.addView(guideDistance,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView follow=actionIcon("locate",getString(R.string.route_follow),()->{guidanceCameraFollow=true;recenter();});addBeside(essential,follow,dp(48),dp(48),5);
        TextView stop=pill(getString(R.string.route_stop),RED);stop.setOnClickListener(v->stopGuidance());addBeside(essential,stop,dp(72),dp(48),5);
        TextView more=actionIcon("menu","Actions de guidage",null);
        addBeside(essential,more,dp(48),dp(48),5);card.addView(essential);
        more.setOnClickListener(v->{press(v);new RoutixDialogs.Builder(this).setTitle("Actions de guidage")
            .setItems(new String[]{"Reprendre ici","Repère : marche arrière","Repère : deux côtés"},(d,w)->{
                if(w==0)resumeGuidanceHere();else if(w==1)addGuidanceFlag("REVERSE","Marche arrière");else addGuidanceFlag("TWO_SIDES","2 côtés");}).show();});
        if(wide){floating.addView(card,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams side=new LinearLayout.LayoutParams(-2,dp(48));side.leftMargin=dp(8);floating.addView(controls,side);}
        else floating.addView(card);return floating;
    }
    

    private View recordPage(){
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);LinearLayout p=page("Session","Enregistrement GPS");
        LinearLayout hero=column();hero.setPadding(dp(18),dp(18),dp(18),dp(16));hero.setBackground(surface(SURFACE,28));
        recordStatus=text(getString(recording?(paused?R.string.record_status_paused:R.string.record_status_active):R.string.record_status_ready),12,Typeface.BOLD,recording?GREEN:MUTED);
        recordStatus.setLetterSpacing(.08f);hero.addView(recordStatus);
        recordDistance=text("",42,Typeface.BOLD,TEXT);recordDistance.setGravity(Gravity.START);
        setLiveMetric(recordDistance,formatDistance(recordedDistance),"Distance parcourue",42);addSpaced(hero,recordDistance,-2,16);
        RecordingSummary.Snapshot session=RecordingSummary.from(recordingStarted,recordedDistance,System.currentTimeMillis());
        LinearLayout live=linear();recordElapsed=liveMetric(formatDuration(session.elapsedMs),"Durée");
        recordAverage=liveMetric(String.format(Locale.getDefault(),"%.1f km/h",session.averageKmh),"Vitesse moyenne");
        live.addView(recordElapsed,new LinearLayout.LayoutParams(0,dp(66),1));addBeside(live,recordAverage,0,dp(66),12,1);addSpaced(hero,live,-2,14);
        recordMain=pill(getString(recording?R.string.record_finish:R.string.record_start),recording?RED:accent);
        recordMain.setOnClickListener(v->{press(v);if(recording)finishRecording();else startRecording();});addSpaced(hero,recordMain,64,16);p.addView(hero);
        LinearLayout counters=linear();
        recordPoints=liveMetric(String.valueOf(tracker==null?0:tracker.points.size()),"Points GPS");
        recordEvents=liveMetric(String.valueOf(tracker==null?0:tracker.events.size()),"Repères");
        counters.addView(recordPoints,new LinearLayout.LayoutParams(0,dp(72),1));addBeside(counters,recordEvents,0,dp(72),8,1);addSpaced(p,counters,-2,10);
        p.addView(section("Actions de terrain"));
        LinearLayout flags=linear();reverseButton=pill(getString(R.string.record_reverse),SURFACE);twoSidesButton=pill(getString(R.string.record_both_sides),SURFACE);
        reverseButton.setOnClickListener(v->addEvent("REVERSE","Marche arrière"));twoSidesButton.setOnClickListener(v->addEvent("TWO_SIDES","2 côtés"));
        flags.addView(reverseButton,new LinearLayout.LayoutParams(0,dp(56),1));addBeside(flags,twoSidesButton,0,dp(56),8,1);p.addView(flags);
        pauseButton=pill(getString(paused?R.string.notification_resume:R.string.notification_pause),SURFACE2);pauseButton.setOnClickListener(v->togglePause());addSpaced(p,pauseButton,52,10);
        setFlagEnabled(recording);if(paused){reverseButton.setEnabled(false);twoSidesButton.setEnabled(false);reverseButton.setAlpha(.38f);twoSidesButton.setAlpha(.38f);}
        TextView mapAction=pill("Afficher la carte",SURFACE);mapAction.setOnClickListener(v->showTab("map",true));addSpaced(p,mapAction,52,10);
        TextView info=text(getString(R.string.record_help),12,Typeface.NORMAL,MUTED);addSpaced(p,info,-2,14);sv.addView(p);return sv;
    }

    private View routesPage(){
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);LinearLayout p=page("Bibliothèque",store.routeFiles().size()+" tournée"+(store.routeFiles().size()==1?" enregistrée":"s enregistrées"));
        LinearLayout actions=linear();TextView imp=pill("Importer GPX",accent);imp.setOnClickListener(v->{press(v);importGpx();});
        actions.addView(imp,new LinearLayout.LayoutParams(0,dp(52),1));
        TextView folder=actionIcon("folder","Créer un dossier",this::createFolderDialog);addBeside(actions,folder,dp(52),dp(52),8);
        TextView rec=actionIcon("add","Nouvelle tournée",()->showTab("record",true));addBeside(actions,rec,dp(52),dp(52),8);p.addView(actions);
        EditText search=searchField(getString(R.string.routes_search));addSpaced(p,search,52,16);
        LinearLayout filters=linear();
        TextView sort=pill(prefs.getBoolean("routes_sort_name",false)?"Nom A–Z":"Récentes",SURFACE);
        TextView favOnly=pill(prefs.getBoolean("routes_favorites_only",false)?"Favoris":"Toutes",SURFACE);
        filters.addView(sort,new LinearLayout.LayoutParams(0,dp(48),1));addBeside(filters,favOnly,0,dp(48),8,1);addSpaced(p,filters,-2,8);
        LinearLayout list=column();addSpaced(p,list,-2,10);List<File> files=store.routeFiles();renderRoutes(list,files,"");
        sort.setOnClickListener(v->{boolean byName=!prefs.getBoolean("routes_sort_name",false);prefs.edit().putBoolean("routes_sort_name",byName).apply();sort.setText(byName?"Nom A–Z":"Récentes");renderRoutes(list,files,search.getText().toString());});
        favOnly.setOnClickListener(v->{boolean fav=!prefs.getBoolean("routes_favorites_only",false);prefs.edit().putBoolean("routes_favorites_only",fav).apply();favOnly.setText(fav?"Favoris":"Toutes");renderRoutes(list,files,search.getText().toString());});
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){renderRoutes(list,files,s.toString());}public void afterTextChanged(Editable e){}});
        sv.addView(p);return sv;
    }

    private void renderRoutes(LinearLayout list,List<File> files,String query){
        list.removeAllViews();String q=query==null?"":query.trim().toLowerCase(Locale.ROOT);int shown=0,index=0;
        files=new ArrayList<>(files);if(prefs.getBoolean("routes_favorites_only",false))files.removeIf(f->!store.isFavorite(f));
        if(prefs.getBoolean("routes_sort_name",false))files.sort(java.util.Comparator.comparing(f->store.displayName(f),String.CASE_INSENSITIVE_ORDER));else files.sort(java.util.Comparator.comparingLong(File::lastModified).reversed());
        if(!q.isEmpty()){
            for(File f:files)if(store.displayName(f).toLowerCase(Locale.ROOT).contains(q)){list.addView(routeCard(f,index++));shown++;}
        }else{
            for(String folder:folderStore.folders()){
                List<File> inside=new ArrayList<>();for(File f:files)if(folder.equals(folderStore.folderOf(f)))inside.add(f);
                list.addView(folderHeader(folder,inside.size()));
                if(folderStore.expanded(folder))for(File f:inside){list.addView(routeCard(f,index++));shown++;}
            }
            List<File> rootFiles=new ArrayList<>();for(File f:files)if(RouteFolderStore.ROOT.equals(folderStore.folderOf(f)))rootFiles.add(f);
            if(!rootFiles.isEmpty()||!folderStore.folders().isEmpty()){TextView rootLabel=text("Sans dossier  ·  "+rootFiles.size(),14,Typeface.BOLD,MUTED);rootLabel.setGravity(Gravity.CENTER_VERTICAL);rootLabel.setMinHeight(dp(48));rootLabel.setPadding(dp(12),0,dp(12),0);rootLabel.setBackground(surface(SURFACE,20));installFolderDrop(rootLabel,RouteFolderStore.ROOT);list.addView(rootLabel);for(File f:rootFiles){list.addView(routeCard(f,index++));shown++;}}
        }
        if(shown==0&&(!q.isEmpty()||files.isEmpty())){TextView e=infoCard(q.isEmpty()?getString(R.string.routes_none):getString(R.string.routes_no_results),q.isEmpty()?getString(R.string.routes_empty_help):getString(R.string.routes_search_help));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(14);list.addView(e,lp);}
    }

    private View folderHeader(String folder,int count){
        LinearLayout row=linear();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(10),dp(8),dp(10));row.setBackground(surface(SURFACE,20));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);row.setLayoutParams(lp);
        int folderColor=folderStore.color(folder,accent);
        TextView badge=text(folderGlyph(folderStore.icon(folder)),20,Typeface.BOLD,TEXT);badge.setTextColor(RoutixTheme.ink(folderColor));badge.setGravity(Gravity.CENTER);badge.setBackground(surface(folderColor,20));badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(badge,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView arrow=text(folderStore.expanded(folder)?"⌄":"›",19,Typeface.BOLD,theme.readable(accent));arrow.setGravity(Gravity.CENTER);row.addView(arrow,new LinearLayout.LayoutParams(dp(30),dp(48)));
        LinearLayout title=linear();title.setOrientation(LinearLayout.VERTICAL);title.addView(text(" "+folder,15,Typeface.BOLD,TEXT));title.addView(text(count+" tournée(s)",10,Typeface.NORMAL,MUTED));row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView more=icon("•••");more.setContentDescription("Actions du dossier "+folder);more.setOnClickListener(v->{press(v);folderMenu(folder);});row.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));
        row.setOnClickListener(v->{folderStore.setExpanded(folder,!folderStore.expanded(folder));showTab("routes",false);});installFolderDrop(row,folder);return row;
    }

    private String folderGlyph(String icon){
        switch(icon){case "work":return "▦";case "home":return "⌂";case "star":return "★";case "truck":return "⇥";default:return "▱";}
    }
    private void installFolderDrop(View target,String folder){
        target.setOnDragListener((v,event)->{
            if(!(event.getLocalState() instanceof File))return false;
            switch(event.getAction()){
                case android.view.DragEvent.ACTION_DRAG_STARTED:return true;
                case android.view.DragEvent.ACTION_DRAG_ENTERED:v.setAlpha(.65f);return true;
                case android.view.DragEvent.ACTION_DRAG_EXITED:
                case android.view.DragEvent.ACTION_DRAG_ENDED:v.setAlpha(1f);return true;
                case android.view.DragEvent.ACTION_DROP:
                    v.setAlpha(1f);File route=(File)event.getLocalState();
                    if(!store.routeFiles().contains(route)||!folderStore.move(route,folder))return false;
                    if(!folder.isEmpty())folderStore.setExpanded(folder,true);
                    v.post(()->{if(!isDestroyed()&&"routes".equals(selectedTab))showTab("routes",false);});return true;
                default:return true;
            }
        });
    }
    private void chooseFolderStyle(String folder,boolean color){
        if(color){
            int[] colors={0xff344fa1,0xff149b72,0xffbd7149,0xff8457ba,0xffd24f73,0xff64869d};
            String[] labels={"Indigo","Menthe","Cuivre","Violet","Framboise","Ardoise"};
            new RoutixDialogs.Builder(this).setTitle("Couleur du dossier").setItems(labels,(d,w)->{
                folderStore.setStyle(folder,colors[w],folderStore.icon(folder));showTab("routes",false);
            }).show();
        }else{
            String[] icons={"folder","work","home","star","truck"};
            String[] labels={"Dossier","Travail","Maison","Favori","Transport"};
            new RoutixDialogs.Builder(this).setTitle("Icône du dossier").setItems(labels,(d,w)->{
                folderStore.setStyle(folder,folderStore.color(folder,accent),icons[w]);showTab("routes",false);
            }).show();
        }
    }

    private void createFolderDialog(){EditText e=new EditText(this);e.setHint(getString(R.string.routes_folder_name));e.setSingleLine(true);new RoutixDialogs.Builder(this).setTitle(getString(R.string.routes_new_folder)).setView(e).setNegativeButton(getString(R.string.action_cancel),null).setPositiveButton(getString(R.string.action_create),(d,w)->{boolean ok=folderStore.create(e.getText().toString());toast(ok?getString(R.string.routes_folder_created):getString(R.string.routes_folder_invalid));if(ok)showTab("routes",false);}).show();}
    private void folderMenu(String folder){
        new RoutixDialogs.Builder(this).setTitle(folder).setItems(new String[]{getString(R.string.routes_folder_add),getString(R.string.action_rename),"Couleur","Icône",getString(R.string.routes_folder_delete)},(d,w)->{
            if(w==0)addRoutesToFolder(folder);
            else if(w==1){EditText e=new EditText(this);e.setText(folder);e.setSingleLine(true);new RoutixDialogs.Builder(this).setTitle(getString(R.string.routes_folder_rename)).setView(e).setNegativeButton(getString(R.string.action_cancel),null).setPositiveButton(getString(R.string.action_rename),(x,y)->{boolean ok=folderStore.rename(folder,e.getText().toString());toast(ok?getString(R.string.routes_folder_renamed):getString(R.string.routes_rename_failed));if(ok)showTab("routes",false);}).show();}
            else if(w==2)chooseFolderStyle(folder,true);
            else if(w==3)chooseFolderStyle(folder,false);
            else new RoutixDialogs.Builder(this).setTitle(getString(R.string.routes_folder_delete_question)).setMessage(getString(R.string.routes_folder_delete_body)).setNegativeButton(getString(R.string.action_cancel),null).setPositiveButton(getString(R.string.action_delete),(x,y)->{folderStore.delete(folder);showTab("routes",false);}).show();
        }).show();
    }

    private void addRoutesToFolder(String folder){
        List<File> candidates=new ArrayList<>();for(File f:store.routeFiles())if(!folder.equals(folderStore.folderOf(f)))candidates.add(f);
        if(candidates.isEmpty()){toast(getString(R.string.routes_folder_all_added));return;}
        String[] labels=new String[candidates.size()];boolean[] checked=new boolean[candidates.size()];
        for(int i=0;i<candidates.size();i++){File f=candidates.get(i);String current=folderStore.folderOf(f);labels[i]=store.displayName(f)+(current.isEmpty()?"":"  •  "+current);}
        new RoutixDialogs.Builder(this).setTitle("Ajouter à "+folder).setMultiChoiceItems(labels,checked,(d,which,isChecked)->checked[which]=isChecked)
            .setNegativeButton(getString(R.string.action_cancel),null).setPositiveButton(getString(R.string.action_add),(d,w)->{int moved=0;for(int i=0;i<candidates.size();i++)if(checked[i]&&folderStore.move(candidates.get(i),folder))moved++;folderStore.setExpanded(folder,true);toast(moved==0?getString(R.string.routes_folder_nothing_selected):moved+" tournée(s) ajoutée(s)");showTab("routes",false);}).show();
    }

    private View routeCard(File f,int index){
        RouteStore.Summary s=store.parse(f);LinearLayout card=linear();card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(9),dp(9),dp(6),dp(9));
        card.setBackground(surface(SURFACE,18));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.topMargin=dp(8);card.setLayoutParams(cp);
        RoutePreviewView preview=new RoutePreviewView(this);preview.setPoints(s.points);preview.setBackground(surface(SURFACE2,16));preview.setClipToOutline(true);
        card.addView(preview,new LinearLayout.LayoutParams(dp(82),dp(90)));
        LinearLayout labels=column();labels.setPadding(dp(12),0,dp(4),0);
        TextView name=text(store.displayName(f),16,Typeface.BOLD,TEXT);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(name);
        TextView distance=text(formatDistance(s.distanceM)+"  ·  "+formatDuration(s.durationMs),13,Typeface.BOLD,TEXT);addSpaced(labels,distance,-2,5);
        TextView sub=text((store.isFavorite(f)?"★  ":"")+s.events.size()+" repères",11,Typeface.NORMAL,MUTED);addSpaced(labels,sub,-2,3);
        card.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        TextView more=actionIcon("menu","Actions de "+store.displayName(f),()->routeMenu(f,s));card.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));
        card.setOnClickListener(v->{detailFile=f;showTab("detail",true);});
        card.setOnLongClickListener(v->{if(folderStore.folders().isEmpty()){moveRouteDialog(f);return true;}android.content.ClipData clip=android.content.ClipData.newPlainText("Tournée",store.displayName(f));return v.startDragAndDrop(clip,new View.DragShadowBuilder(v),f,0);});
        animateCard(card,index);return card;
    }

    private View routeDetailPage(File file){
        RouteStore.Summary route=store.parse(file);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout page=page("Parcours",store.displayName(file));
        LinearLayout tools=linear();
        TextView back=pill("‹  Bibliothèque",SURFACE);back.setOnClickListener(v->showTab("routes",true));tools.addView(back,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView fav=actionIcon("star",store.isFavorite(file)?"Retirer des favoris":"Ajouter aux favoris",()->{store.setFavorite(file,!store.isFavorite(file));showTab("detail",false);});
        if(store.isFavorite(file))setActionIcon(fav,"star",theme.onAccent(),accent);
        addBeside(tools,fav,dp(48),dp(48),8);TextView more=actionIcon("menu","Outils du parcours",()->routeMenu(file,route));addBeside(tools,more,dp(48),dp(48),8);page.addView(tools);
        LinearLayout portrait=column();portrait.setPadding(dp(12),dp(12),dp(12),dp(12));portrait.setBackground(surface(SURFACE,28));
        RoutePreviewView preview=new RoutePreviewView(this);preview.setPoints(route.points);preview.setBackground(surface(SURFACE2,22));preview.setClipToOutline(true);portrait.addView(preview,new LinearLayout.LayoutParams(-1,dp(205)));
        TextView distance=text("",38,Typeface.BOLD,TEXT);setLiveMetric(distance,formatDistance(route.distanceM),"Longueur du parcours",38);distance.setPadding(dp(6),0,0,0);addSpaced(portrait,distance,-2,14);
        LinearLayout metrics=linear();metrics.addView(liveMetric(formatDuration(route.durationMs),"Durée"),new LinearLayout.LayoutParams(0,dp(66),1));
        addBeside(metrics,liveMetric(String.valueOf(route.events.size()),"Repères"),0,dp(66),8,1);addSpaced(portrait,metrics,-2,12);
        TextView start=pill(getString(R.string.routes_guide),accent);start.setOnClickListener(v->startGuidance(route));addSpaced(portrait,start,58,14);addSpaced(page,portrait,-2,12);
        page.addView(section("Préparer la tournée"));
        menu(page,getString(R.string.routes_plan),route.points.size()+" points",()->PrintablePlan.open(this,route,store.displayName(file)));
        menu(page,getString(R.string.routes_improve),getString(R.string.routes_reorder_help),()->improveRoute(file,route));
        StreetPassageStore.Insight insight=new StreetPassageStore(this).read(file.getName());
        if(insight!=null){page.addView(section("Intelligence de tournée"));LinearLayout intel=column();intel.setPadding(dp(14),dp(12),dp(14),dp(12));intel.setBackground(surface(SURFACE,18));
            intel.addView(text(insight.unique+" rues reconnues • "+insight.passages+" passages • "+insight.repeats+" répétitions",13,Typeface.BOLD,TEXT));
            intel.addView(text(formatDistance(insight.coveredMeters)+" de portions reconnues • "+insight.directedCells+" secteurs directionnels"+(insight.opposite>0?" • "+insight.opposite+" parcourus dans les 2 sens":""),12,Typeface.NORMAL,MUTED));
            int shown=Math.min(8,insight.streets.size());for(int i=0;i<shown;i++)intel.addView(text(insight.streets.get(i),12,Typeface.NORMAL,MUTED));if(insight.streets.size()>shown)intel.addView(text("+"+(insight.streets.size()-shown)+" autres rues",12,Typeface.BOLD,TEXT));page.addView(intel);}
        page.addView(section("Organisation"));
        menu(page,"Dossier",folderStore.folderOf(file).isEmpty()?getString(R.string.routes_no_folder):folderStore.folderOf(file),()->moveRouteDialog(file));
        menu(page,getString(R.string.action_rename),store.displayName(file),()->rename(file));
        menu(page,getString(R.string.action_share),"Fichier GPX",()->share(file));
        menu(page,"Tous les outils","Duplication, export, GPX Lab et suppression",()->routeMenu(file,route));scroll.addView(page);return scroll;
    }

    private void routeMenu(File f,RouteStore.Summary s){String[] x={store.isFavorite(f)?getString(R.string.routes_remove_favourite):getString(R.string.routes_add_favourite),getString(R.string.routes_move),getString(R.string.action_rename),getString(R.string.action_duplicate),getString(R.string.routes_improve),"Partager le GPX","Générer le plan","Avancé : GPX Lab",getString(R.string.export_kml),getString(R.string.export_csv),getString(R.string.action_delete)};new RoutixDialogs.Builder(this).setTitle(store.displayName(f)).setMessage(formatDistance(s.distanceM)+" • "+formatDuration(s.durationMs)+" • "+s.points.size()+" points").setItems(x,(d,w)->{if(w==0){store.setFavorite(f,!store.isFavorite(f));showTab("routes",false);}else if(w==1)moveRouteDialog(f);else if(w==2)rename(f);else if(w==3){File copy=store.duplicate(f);if(copy!=null)folderStore.move(copy,folderStore.folderOf(f));showTab("routes",false);}else if(w==4)improveRoute(f,s);else if(w==5)share(f);else if(w==6)PrintablePlan.open(this,s,store.displayName(f));else if(w==7){prefs.edit().putString("gpx_lab_file",f.getName()).apply();showTab("gpxlab",true);}else if(w==8)shareConverted(f,true);else if(w==9)shareConverted(f,false);else confirmDelete(f);}).show();}
    private void improveRoute(File source,RouteStore.Summary original){
        LinearLayout panel=linear();panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(18),dp(18),dp(18));TextView title=text(getString(R.string.routes_improve),22,Typeface.BOLD,TEXT),status=text("Préparation…",13,Typeface.NORMAL,MUTED);android.widget.ProgressBar progress=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);panel.addView(title);panel.addView(status);LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(8));pp.topMargin=dp(14);panel.addView(progress,pp);TextView note=text("L’original ne sera jamais modifié. OSM + OSRM sont utilisés uniquement après cette action.",11,Typeface.NORMAL,MUTED);note.setPadding(0,dp(12),0,0);panel.addView(note);
        AlertDialog wait=new RoutixDialogs.Builder(this).setView(panel).setNegativeButton(getString(R.string.action_cancel),(d,w)->{}).create();wait.setCanceledOnTouchOutside(false);wait.show();RoutixDialogs.style(wait,this);
        new Thread(()->{try{RouteImprovementEngine.Result result=RouteImprovementEngine.improve(original,(pct,label)->runOnUiThread(()->{progress.setProgress(pct);status.setText(label+" • "+pct+" %");}));runOnUiThread(()->{if(!wait.isShowing())return;wait.dismiss();showImprovementPreview(source,original,result);});}catch(Exception ex){DiagnosticLog.error("route improvement",ex);runOnUiThread(()->{if(wait.isShowing())wait.dismiss();new RoutixDialogs.Builder(this).setTitle("Amélioration impossible").setMessage(improvementError(ex)).setPositiveButton("OK",null).show();});}},"route-improvement").start();
    }
    private String improvementError(Exception e){String m=e.getMessage();if(m==null||m.trim().isEmpty())m="Le calcul n’a pas pu aboutir.";if(m.contains("timed out")||m.contains("Unable to resolve")||m.contains("réseau")||m.contains("HTTP"))return "Connexion OSM/OSRM indisponible. Vérifie le réseau puis réessaie.\n\n"+m;return m;}
    private void showImprovementPreview(File source,RouteStore.Summary original,RouteImprovementEngine.Result r){
        LinearLayout panel=linear();panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(16),dp(18),dp(14));panel.addView(text("Aperçu de l’amélioration",22,Typeface.BOLD,TEXT));RouteCompareView preview=new RouteCompareView(this);preview.setRoutes(original.points,r.points,guidanceColor(),aheadColor());LinearLayout.LayoutParams pv=new LinearLayout.LayoutParams(-1,dp(250));pv.topMargin=dp(12);panel.addView(preview,pv);
        String gain=r.gainM()>0?formatDistance(r.gainM())+" gagnés • "+String.format(Locale.getDefault(),"%.1f %%",r.gainPct()):"aucun gain de distance";TextView stats=infoCard("Avant "+formatDistance(r.beforeM)+"  →  Après "+formatDistance(r.afterM),gain+" • "+r.requiredArcs+" passages OSM requis");LinearLayout.LayoutParams st=new LinearLayout.LayoutParams(-1,-2);st.topMargin=dp(10);panel.addView(stats,st);
        new RoutixDialogs.Builder(this).setView(scrollPanel(panel)).setNegativeButton(getString(R.string.action_cancel),null).setPositiveButton("Enregistrer la version améliorée",(d,w)->{File saved=store.createImprovedRoute(source,r.points);if(saved!=null){folderStore.move(saved,folderStore.folderOf(source));toast("Version améliorée enregistrée");showTab("routes",false);}else toast("Enregistrement impossible");}).show();
    }

    private void moveRouteDialog(File f){List<String> folders=folderStore.folders();String[] labels=new String[folders.size()+1];labels[0]=getString(R.string.routes_no_folder);for(int i=0;i<folders.size();i++)labels[i+1]=""+folders.get(i);new RoutixDialogs.Builder(this).setTitle("Déplacer "+store.displayName(f)).setItems(labels,(d,w)->{folderStore.move(f,w==0?RouteFolderStore.ROOT:folders.get(w-1));showTab("routes",false);}).show();}
    private void rename(File f){EditText e=new EditText(this);e.setText(store.displayName(f));e.setSingleLine(true);new RoutixDialogs.Builder(this).setTitle(getString(R.string.routes_name)).setMessage(getString(R.string.routes_rename_file_warning)).setView(e).setNegativeButton(getString(R.string.action_cancel),null).setPositiveButton(getString(R.string.action_save),(d,w)->{String old=f.getName();File renamed=store.rename(f,e.getText().toString());if(renamed!=null)folderStore.migrateFileName(old,renamed.getName());toast(renamed==null?getString(R.string.routes_rename_failed):getString(R.string.routes_renamed));showTab("routes",false);}).show();}
    private void confirmDelete(File f){new RoutixDialogs.Builder(this).setTitle(getString(R.string.routes_delete_question)).setMessage(getString(R.string.routes_delete_warning)).setNegativeButton(getString(R.string.action_cancel),null).setPositiveButton(getString(R.string.action_delete),(a,b)->{folderStore.forget(f);boolean ok=store.delete(f);toast(ok?getString(R.string.routes_deleted):getString(R.string.routes_delete_failed));showTab("routes",false);}).show();}
    private void shareConverted(File file,boolean kml){
        new Thread(()->{
            try{
                File output=RouteExporter.write(this,store.parse(file),store.displayName(file),kml);
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    try{
                        Uri uri=FileProvider.getUriForFile(this,getPackageName()+".files",output);
                        Intent intent=new Intent(Intent.ACTION_SEND);
                        intent.setType(kml?"application/vnd.google-earth.kml+xml":"text/csv");
                        intent.putExtra(Intent.EXTRA_STREAM,uri);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(intent,getString(R.string.share_export)));
                    }catch(RuntimeException e){DiagnosticLog.error("share export",e);toast(getString(R.string.export_error));}
                });
            }catch(Exception e){
                DiagnosticLog.error("route export",e);
                runOnUiThread(()->{if(!isDestroyed())toast(getString(R.string.export_error));});
            }
        },"route-export").start();
    }
    private void share(File f){try{Uri u=FileProvider.getUriForFile(this,getPackageName()+".files",f);Intent i=new Intent(Intent.ACTION_SEND);i.setType("application/gpx+xml");i.putExtra(Intent.EXTRA_STREAM,u);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,getString(R.string.routes_share_title)));}catch(Exception e){toast(getString(R.string.routes_share_failed));}}

    private View gpxLabPage(){
        ScrollView sv=new ScrollView(this);LinearLayout p=page(getString(R.string.screen_gpx),"");List<File> files=store.routeFiles();if(files.isEmpty()){p.addView(infoCard(getString(R.string.routes_no_gpx),getString(R.string.routes_analysis_no_files)));sv.addView(p);return sv;}File f=files.get(0);String wanted=prefs.getString("gpx_lab_file",null);if(wanted!=null)for(File x:files)if(x.getName().equals(wanted)){f=x;break;}final File selected=f;RouteStore.Summary after=store.parse(selected);int input=prefs.getInt("import_input_"+selected.getName(),after.points.size()),output=prefs.getInt("import_output_"+selected.getName(),after.points.size()),invalid=prefs.getInt("import_invalid_"+selected.getName(),0),dup=prefs.getInt("import_duplicates_"+selected.getName(),0),simp=prefs.getInt("import_simplified_"+selected.getName(),Math.max(0,input-output));boolean matched=prefs.getBoolean("import_matched_"+selected.getName(),false);int confidence=prefs.getInt("import_confidence_"+selected.getName(),matched?0:100),generated=prefs.getInt("import_generated_steps_"+selected.getName(),0);
        TextView choose=pill("Fichier : "+store.displayName(selected)+"  ▾",SURFACE2);choose.setOnClickListener(v->{String[] labels=new String[files.size()];for(int i=0;i<files.size();i++)labels[i]=store.displayName(files.get(i));new RoutixDialogs.Builder(this).setTitle("GPX à analyser").setItems(labels,(d,w)->{prefs.edit().putString("gpx_lab_file",files.get(w).getName()).apply();showTab("gpxlab",false);}).show();});p.addView(choose,new LinearLayout.LayoutParams(-1,dp(50)));p.addView(section("Avant / après"));LinearLayout compare=linear();compare.addView(bigMetric(String.valueOf(input),"AVANT\npoints bruts",PEACH),new LinearLayout.LayoutParams(0,dp(112),1));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(112),1);cp.leftMargin=dp(9);compare.addView(bigMetric(String.valueOf(output),"APRÈS\npoints utiles",GREEN),cp);p.addView(compare);TextView delta=infoCard("Transformation","−"+Math.max(0,input-output)+" points • "+invalid+" invalides • "+dup+" doublons • "+simp+" simplifiés");LinearLayout.LayoutParams dl=new LinearLayout.LayoutParams(-1,-2);dl.topMargin=dp(9);p.addView(delta,dl);p.addView(section("Pipeline"));p.addView(stage("01","Validation GPS",invalid+" points rejetés",invalid>0?PEACH:GREEN));p.addView(stage("02","Déduplication",dup+" points trop proches supprimés",dup>0?BLUE:GREEN));p.addView(stage("03","Simplification conservatrice",simp+" points retirés sans casser les retours",MAUVE));p.addView(stage("04","Recalage routier",matched?("Actif • confiance "+confidence+" % • "+generated+" étapes ajoutées"):"Non appliqué / trace propre conservée",matched?TEAL:MUTED));p.addView(section("Contrôles"));p.addView(toggleRow("Optimiseur GPX","OFF = import brut : aucun point supprimé, simplifié ou recalé. ON = nettoyage et recalage routier.","gpx_match_roads",true,()->{}));sv.addView(p);return sv;
    }

    private View morePage(){
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);LinearLayout p=page("Espace","Ton environnement de travail");
        LinearLayout banner=column();banner.setPadding(dp(18),dp(20),dp(18),dp(18));banner.setBackground(surface(accent,28));
        TextView brand=text("routix.",38,Typeface.BOLD,TEXT);brand.setTextColor(RoutixTheme.ink(accent));brand.setLetterSpacing(-.05f);banner.addView(brand);
        TextView edition=text(RoutixTheme.DESIGN_REVISION,12,Typeface.BOLD,TEXT);edition.setTextColor(RoutixTheme.ink(accent));edition.setLetterSpacing(.16f);banner.addView(edition);
        TextView open=pill("Personnaliser",SURFACE);open.setOnClickListener(v->{settingsCategory="";showTab("settings",true);});addSpaced(banner,open,52,18);p.addView(banner);
        p.addView(section("Outils"));
        menu(p,getString(R.string.screen_stats),"Historique et activité",()->showTab("stats",true));
        menu(p,getString(R.string.menu_offline),"Télécharger et gérer les régions",this::offlineMenu);
        menu(p,getString(R.string.screen_gpx),"Analyser un parcours",()->showTab("gpxlab",true));
        p.addView(section("Application"));
        menu(p,getString(R.string.menu_updates),"Version et installation",this::updateMenu);
        menu(p,getString(R.string.menu_diagnostics),"Exporter un rapport",this::exportDiagnostics);
        menu(p,getString(R.string.menu_privacy),"Données et confidentialité",()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://1337detailing.github.io/Routix/privacy.html"))));
        sv.addView(p);return sv;
    }

    private View statsPage(){
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);LinearLayout p=page("Activité","Historique de guidage");
        List<SessionStatsStore.Entry> entries=new SessionStatsStore(prefs).entries();
        long totalDuration=SessionStatsStore.totalDuration(entries);double totalDistance=SessionStatsStore.totalDistance(entries);
        double avgKmh=totalDuration>0?totalDistance*3600d/totalDuration:0;
        LinearLayout hero=column();hero.setPadding(dp(18),dp(18),dp(18),dp(18));hero.setBackground(surface(SURFACE,28));
        TextView total=text("",42,Typeface.BOLD,TEXT);setLiveMetric(total,formatDistance(totalDistance),"Distance cumulée",42);hero.addView(total);
        LinearLayout bottom=linear();bottom.addView(liveMetric(String.valueOf(entries.size()),"Tournées"),new LinearLayout.LayoutParams(0,dp(72),1));addBeside(bottom,liveMetric(formatDuration(totalDuration),"Durée"),0,dp(72),8,1);addSpaced(hero,bottom,-2,16);
        addSpaced(hero,liveMetric(String.format(Locale.getDefault(),"%.1f km/h",avgKmh),"Vitesse moyenne"),66,8);p.addView(hero);
        p.addView(section(getString(R.string.stats_history)));
        if(entries.isEmpty())p.addView(infoCard(getString(R.string.stats_no_routes),getString(R.string.stats_no_routes_summary)));
        else for(int i=0;i<Math.min(30,entries.size());i++){
            SessionStatsStore.Entry e=entries.get(i);String name=e.route.isEmpty()?"Tournée":e.route.replaceFirst("\\.gpx$","");
            LinearLayout row=column();row.setPadding(dp(14),dp(12),dp(14),dp(12));row.setBackground(surface(SURFACE,18));
            row.addView(text(name,16,Typeface.BOLD,TEXT));row.addView(text(formatDate(e.started),12,Typeface.NORMAL,MUTED));
            LinearLayout metrics=linear();metrics.addView(liveMetric(formatDistance(e.distanceM),"Distance"),new LinearLayout.LayoutParams(0,dp(58),1));addBeside(metrics,liveMetric(formatDuration(e.durationMs),"Durée"),0,dp(58),8,1);addSpaced(row,metrics,-2,8);addSpaced(p,row,-2,8);
        }
        sv.addView(p);return sv;
    }

    private void menu(LinearLayout p,String title,String subtitle,Runnable action){LinearLayout row=settingsRow(title,subtitle);row.setMinimumHeight(dp(64));row.setOnClickListener(v->action.run());p.addView(row);}
    private View settingsPage(){
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);LinearLayout p=page("Réglages","Configuration de Routix");
        EditText search=searchField("Rechercher un réglage");addSpaced(p,search,54,4);
        p.addView(section("Profils"));
        menu(p,"Profils de réglages","Sauvegarder et basculer",this::profilesMenu);
        p.addView(section("Apparence"));
        p.addView(appearancePreview());
        if(android.os.Build.VERSION.SDK_INT>=31)p.addView(toggleRow("Couleurs système","Palette Android Material You","ui_dynamic_color",false,this::refreshInterfaceTheme));
        p.addView(stringChoiceRow("Thème","ui_theme_mode",new String[]{"auto","light","dark","amoled"},new String[]{"Système","Clair","Sombre","AMOLED"},"auto",this::refreshInterfaceTheme));
        p.addView(colorSettingRow("Couleur d’accent","ui_accent_color",accent,this::refreshInterfaceTheme));
        p.addView(toggleRow("Interface compacte","Réduire les espacements","compact_ui",false,()->showTab("settings",false)));
        p.addView(choiceRow("Arrondi des coins","ui_corner_level",new int[]{0,1,2},new String[]{"Discret","Doux","Très arrondi"},1,this::refreshChromeOnly));
        p.addView(choiceRow("Taille du texte","ui_text_scale",new int[]{90,100,115,130},new String[]{"90 %","100 %","115 %","130 %"},100,this::refreshChromeOnly));
        p.addView(stringChoiceRow("Police","ui_font",new String[]{"sans-serif","sans-serif-condensed","serif","monospace"},new String[]{"Standard","Compacte","Avec empattements","Monospace"},"sans-serif",this::refreshChromeOnly));
        menu(p,"Réinitialiser l’apparence","",()->{prefs.edit().remove("ui_theme_mode").remove("ui_accent_color").remove("ui_dynamic_color").remove("compact_ui").remove("ui_corner_level").remove("ui_text_scale").remove("ui_font").apply();refreshInterfaceTheme();showTab("settings",false);});
        p.addView(section("Langue"));
        p.addView(stringChoiceRow(getString(R.string.language_title),"app_language",
            new String[]{"","fr","en","ru","de","pl"},
            new String[]{getString(R.string.language_auto),getString(R.string.language_french),getString(R.string.language_english),
                getString(R.string.language_russian),getString(R.string.language_german),getString(R.string.language_polish)},
            "",()->androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.forLanguageTags(prefs.getString("app_language","")))));
        
        p.addView(section("Carte"));
        p.addView(colorSettingRow(getString(R.string.setting_recording_trace),"recording_color",TEAL,()->{drawRecordingTrace();if(modern!=null)modern.refreshStyle();}));p.addView(colorSettingRow(getString(R.string.setting_guidance_trace),"guidance_color",accent,()->{redrawGuidance();if(modern!=null)modern.refreshStyle();}));p.addView(colorSettingRow(getString(R.string.setting_ahead_trace),"ahead_color",PEACH,()->{redrawGuidance();if(modern!=null)modern.refreshStyle();}));p.addView(stringChoiceRow(getString(R.string.setting_guidance_style),"guidance_trace_style",new String[]{"solid","dashed","arrows","soft"},new String[]{"━━━━  Ligne pleine","━ ━ ━  Ligne pointillée","➜ ➜ ➜  Flèches de direction","━━━━  Progressif doux"},"arrows",()->{if(modern!=null)modern.refreshStyle();redrawGuidance();}));
        p.addView(colorSettingRow(getString(R.string.setting_marker_color),"marker_color",PEACH,()->{if(modern!=null)modern.refreshStyle();}));
        p.addView(stringChoiceRow(getString(R.string.setting_map_background),"map_appearance",new String[]{"theme","light","dark"},new String[]{getString(R.string.map_theme_auto),getString(R.string.map_theme_light),getString(R.string.map_theme_dark)},"theme",this::applyMapStyle));
        p.addView(toggleRow(getString(R.string.setting_night_mode),getString(R.string.setting_night_summary),"auto_night",false,this::applyMapStyle));
        p.addView(stringChoiceRow(getString(R.string.setting_position_icon),"position_icon",new String[]{"Camion","Voiture","Flèche","Point"},new String[]{getString(R.string.position_truck),getString(R.string.position_car),getString(R.string.position_arrow),getString(R.string.position_dot)},"Camion",this::refreshPositionMarker));
        p.addView(choiceRow("Épaisseur du tracé","route_width",new int[]{6,10,14,18},new String[]{"Fin","Normal","Épais","Très épais"},10,()->{redrawGuidance();drawRecordingTrace();if(modern!=null)modern.refreshStyle();}));
        p.addView(choiceRow("Taille du marqueur (carte en ligne)","map_marker_size",new int[]{60,80,100,120},new String[]{"Petit","Normal","Grand","Très grand"},80,()->{if(modern!=null)modern.refreshStyle();}));
        p.addView(toggleRow("Zoom automatique","Adapter le zoom à la prochaine instruction","map_auto_zoom",true,this::recenterIfLocated));
        p.addView(choiceRow("Zoom fixe","map_fixed_zoom",new int[]{15,16,17,18,19},new String[]{"15","16","17","18","19"},17,this::recenterIfLocated));
        p.addView(toggleRow("Vue inclinée (carte en ligne)","Perspective durant le guidage","map_tilt",true,this::recenterIfLocated));
        menu(p,"Cartes hors ligne","",this::offlineMenu);
        menu(p,"Réinitialiser la carte","",()->resetSettingsSection("recording_color","guidance_color","ahead_color","guidance_trace_style","marker_color","map_appearance","auto_night","route_width","map_marker_size","map_auto_zoom","map_fixed_zoom","map_tilt","position_icon"));
        p.addView(section("Guidage"));
        p.addView(toggleRow("Cap en haut","Mode de suivi par défaut","default_heading_up",true,()->{headingUp=prefs.getBoolean("default_heading_up",true);if(modern!=null)modern.heading(headingUp);if(offline&&!headingUp)map.setMapOrientation(0);}));
        p.addView(toggleRow(getString(R.string.setting_guide_departure),getString(R.string.setting_guide_departure_summary),"guide_to_start",true,()->{}));
        p.addView(choiceRow(getString(R.string.setting_offroute),"offroute_m",new int[]{25,35,45,60,80},new String[]{"25 m","35 m","45 m","60 m","80 m"},45,()->{}));
        p.addView(toggleRow("Vitesse","Afficher le compteur GPS","show_speed",true,this::applyRuntimePrefs));
        p.addView(choiceRow("Taille des instructions","guide_text_size",new int[]{18,24,30},new String[]{"Compacte","Normale","Grande"},24,()->{}));
        menu(p,"Réinitialiser le guidage","",()->resetSettingsSection("default_heading_up","guide_to_start","offroute_m","show_speed","guide_text_size"));
        p.addView(section("Voix et sons"));
        p.addView(toggleRow("Vibrations","Retour tactile","haptics",true,()->{}));
        p.addView(toggleRow(getString(R.string.setting_voice_markers),getString(R.string.setting_voice_summary),"voice_markers",true,()->{}));
        menu(p,"Réinitialiser voix et sons","",()->resetSettingsSection("haptics","voice_markers"));
        p.addView(section("Batterie et performance"));
        p.addView(toggleRow(getString(R.string.setting_battery_saver),getString(R.string.setting_battery_summary),"battery_saver",true,this::applyRuntimePrefs));
        p.addView(toggleRow(getString(R.string.setting_keep_screen),getString(R.string.setting_keep_screen_summary),"keep_screen",false,this::applyRuntimePrefs));
        p.addView(choiceRow("Rafraîchissement de carte","map_refresh_ms",new int[]{350,700,1400,2500},new String[]{"Fluide","Équilibré","Économique","Minimal"},350,()->{}));
        menu(p,"Réinitialiser batterie et performance","",()->resetSettingsSection("battery_saver","keep_screen","map_refresh_ms"));
        p.addView(section("Animations et GPS"));
        LinearLayout extra=linear();extra.setOrientation(LinearLayout.VERTICAL);extra.setVisibility(View.VISIBLE);
        extra.addView(toggleRow(getString(R.string.setting_animations),getString(R.string.setting_animations_summary),"animations",true,()->{}));
        extra.addView(choiceRow(getString(R.string.setting_animation_speed),"anim_speed",new int[]{120,180,220,320,450},new String[]{"Très rapide","Rapide","Équilibrée","Douce","Cinématique"},220,()->{}));
        extra.addView(toggleRow(getString(R.string.setting_rich_animations),getString(R.string.setting_rich_animations_summary),"rich_animations",true,()->{}));
        extra.addView(choiceRow(getString(R.string.setting_gps_accuracy),"record_accuracy",new int[]{20,30,45,60},new String[]{"20 m","30 m","45 m","60 m"},45,()->{}));
        extra.addView(toggleRow(getString(R.string.setting_optimize_import),getString(R.string.setting_optimize_import_summary),"gpx_match_roads",false,()->{}));
        menu(extra,"Réinitialiser animations et GPS","",()->resetSettingsSection("animations","anim_speed","rich_animations","record_accuracy","gpx_match_roads"));
        menu(extra,getString(R.string.menu_background_gps),"",this::openBackgroundGpsSettings);
         menu(extra,getString(R.string.menu_battery),"",this::openBatterySettings);
         menu(extra,getString(R.string.menu_diagnostics),"",this::exportDiagnostics);p.addView(extra);
        // Move the existing setting controls into actual category pages, retaining their callbacks.
        List<String> categories=new ArrayList<>();List<LinearLayout> groups=new ArrayList<>();
        int first=p.indexOfChild(search)+1;LinearLayout group=null;
        while(p.getChildCount()>first){
            View child=p.getChildAt(first);p.removeViewAt(first);
            if("signal.section".equals(child.getTag())){
                categories.add(((TextView)child).getText().toString());group=column();groups.add(group);
            }else if(group!=null){
                if(child==extra){while(extra.getChildCount()>0){View item=extra.getChildAt(0);extra.removeViewAt(0);group.addView(item);}}
                else group.addView(child);
            }
        }
        LinearLayout results=column();addSpaced(p,results,-2,10);
        Runnable render=()->renderSettingsGroups(results,categories,groups,search.getText().toString());
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence v,int st,int c,int a){}public void onTextChanged(CharSequence v,int st,int before,int count){render.run();}public void afterTextChanged(Editable v){}});
        render.run();sv.addView(p);return sv;
    }
    private View appearancePreview(){
        LinearLayout panel=column();panel.setPadding(dp(15),dp(14),dp(15),dp(14));panel.setBackground(surface(SURFACE,28));
        panel.addView(text("Aperçu de l’interface",15,Typeface.BOLD,TEXT));
        LinearLayout sample=linear();sample.addView(pill("Action",accent),new LinearLayout.LayoutParams(0,dp(48),1));addBeside(sample,liveMetric("12,5 km","Exemple"),0,dp(48),8,1);addSpaced(panel,sample,-2,12);
        panel.addView(text("Palette active · forme et taille actuelles",11,Typeface.NORMAL,MUTED));return panel;
    }
    private void renderSettingsGroups(LinearLayout out,List<String> categories,List<LinearLayout> groups,String value){
        out.removeAllViews();String query=value.trim().toLowerCase(Locale.ROOT);
        if(query.isEmpty()&&settingsCategory.isEmpty()){
            for(int i=0;i<categories.size();i++){
                final String category=categories.get(i);int count=groups.get(i).getChildCount();LinearLayout row=settingsRow(category,count+(count==1?" option":" options"));
                row.setOnClickListener(v->{settingsCategory=category;renderSettingsGroups(out,categories,groups,"");});out.addView(row);
            }
            return;
        }
        if(query.isEmpty()){
            TextView back=pill("‹  Toutes les catégories",SURFACE);back.setOnClickListener(v->{settingsCategory="";renderSettingsGroups(out,categories,groups,"");});
            out.addView(back,new LinearLayout.LayoutParams(-1,dp(48)));
        }
        int shown=0;
        for(int i=0;i<categories.size();i++){
            String name=categories.get(i);LinearLayout group=groups.get(i);
            boolean categoryMatch=name.toLowerCase(Locale.ROOT).contains(query);
            if(query.isEmpty()&&!settingsCategory.equals(name))continue;
            boolean found=false;
            for(int j=0;j<group.getChildCount();j++){View row=group.getChildAt(j);boolean match=query.isEmpty()||categoryMatch||matchesSetting(row,query);row.setVisibility(match?View.VISIBLE:View.GONE);found|=match;}
            if(found){shown++;out.addView(section(name));out.addView(group);}
        }
        if(shown==0)out.addView(infoCard("Aucun résultat","Essaie un autre terme."));
    }

    private void profilesMenu(){
        SettingsProfiles profiles=new SettingsProfiles(prefs);List<String> names=profiles.names();
        List<String> options=new ArrayList<>();options.add("Enregistrer les réglages actuels");options.addAll(names);
        new RoutixDialogs.Builder(this).setTitle("Profils de réglages").setItems(options.toArray(new String[0]),(d,w)->{
            if(w==0)profileNameDialog("Nouveau profil","",name->profiles.save(name,false));
            else profileActions(profiles,names.get(w-1));
        }).show();
    }
    private void profileActions(SettingsProfiles profiles,String name){
        String[] actions={"Appliquer","Mettre à jour","Renommer","Dupliquer","Supprimer"};
        new RoutixDialogs.Builder(this).setTitle(name).setItems(actions,(d,w)->{
            switch(w){
                case 0:
                    if(profiles.apply(name)){
                        headingUp=prefs.getBoolean("default_heading_up",true);if(modern!=null)modern.heading(headingUp);
                        if(offline&&!headingUp)map.setMapOrientation(0);
                        refreshInterfaceTheme();refreshPositionMarker();showTab("settings",false);toast("Profil appliqué");
                    }else toast("Profil indisponible");
                    break;
                case 1:
                    new RoutixDialogs.Builder(this).setTitle("Remplacer le profil ?").setNegativeButton("Annuler",null)
                        .setPositiveButton("Remplacer",(x,y)->{toast(profiles.save(name,true)?"Profil enregistré":"Enregistrement impossible");}).show();
                    break;
                case 2:profileNameDialog("Renommer",name,value->profiles.rename(name,value));break;
                case 3:profileNameDialog("Dupliquer",name+" (copie)",value->profiles.duplicate(name,value));break;
                case 4:new RoutixDialogs.Builder(this).setTitle("Supprimer "+name+" ?").setNegativeButton("Annuler",null)
                    .setPositiveButton("Supprimer",(x,y)->{profiles.delete(name);profilesMenu();}).show();break;
            }
        }).show();
    }
    private void profileNameDialog(String title,String initial,java.util.function.Predicate<String> save){
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(initial);input.setHint("Nom");
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60)});
        AlertDialog dialog=new RoutixDialogs.Builder(this).setTitle(title).setView(input)
            .setNegativeButton("Annuler",null).setPositiveButton("Enregistrer",null).create();
        dialog.show();RoutixDialogs.style(dialog,this);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(save.test(input.getText().toString())){dialog.dismiss();profilesMenu();}
            else input.setError("Nom vide, déjà utilisé ou indisponible");
        });
    }
    private void refreshPositionMarker(){
        if(offlinePosition!=null){
            map.getOverlays().remove(offlinePosition);offlinePosition=null;
        }
        if(modern!=null){modern.onPause();modern.onStop();modern.onDestroy();modern=null;createModernMap();if(visible)modern.onResume();}
        if(lastLocation!=null&&offline){
            offlinePosition=new org.osmdroid.views.overlay.Marker(map);
            offlinePosition.setIcon(new android.graphics.drawable.BitmapDrawable(getResources(),createPositionIcon(prefs.getString("position_icon","Camion"))));
            offlinePosition.setAnchor(.5f,.5f);offlinePosition.setPosition(new GeoPoint(lastLocation.getLatitude(),lastLocation.getLongitude()));
            map.getOverlays().add(offlinePosition);map.invalidate();
        }
    }
    private void resetSettingsSection(String... keys){
        SharedPreferences.Editor edit=prefs.edit();for(String key:keys)edit.remove(key);edit.apply();
        List<String> changed=java.util.Arrays.asList(keys);
        if(changed.contains("default_heading_up")){
            headingUp=prefs.getBoolean("default_heading_up",true);
            if(modern!=null)modern.heading(headingUp);
            if(offline&&!headingUp)map.setMapOrientation(0);
        }
        if(changed.contains("map_appearance")){applyMapStyle();refreshPositionMarker();}
        applyRuntimePrefs();showTab("settings",false);
    }
    private void recenterIfLocated(){if(lastLocation!=null)recenter();}
    private boolean matchesSetting(View view,String query){
        if(query.isEmpty())return true;
        if(view instanceof TextView)return ((TextView)view).getText().toString().toLowerCase(Locale.ROOT).contains(query);
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)if(matchesSetting(group.getChildAt(i),query))return true;}
        return false;
    }
    private void showMapStyleMenu(){new RoutixDialogs.Builder(this).setTitle("Fond de carte").setItems(new String[]{"Clair","Sombre"},(d,w)->{prefs.edit().putString("map_appearance",w==0?"light":"dark").putBoolean("auto_night",false).apply();applyMapStyle();}).show();}
    private void offlineMenu(){List<String> labels=new ArrayList<>();labels.add("Carte en ligne");for(FranceOfflineManager.Pack p:FranceOfflineManager.PACKS)labels.add(p.label+(FranceOfflineManager.isInstalled(this,p)?" • installé":" • télécharger"));new RoutixDialogs.Builder(this).setTitle("Cartes hors ligne").setItems(labels.toArray(new String[0]),(d,w)->{if(w==0){prefs.edit().remove("offline_pack").apply();applyMapStyle();return;}FranceOfflineManager.Pack pack=FranceOfflineManager.PACKS.get(w-1);if(FranceOfflineManager.isInstalled(this,pack)){prefs.edit().putString("offline_pack",pack.id).apply();applyMapStyle();toast("Carte hors ligne : "+pack.label);}else try{FranceOfflineManager.download(this,pack);toast("Téléchargement lancé. Sélectionne le pack une fois terminé.");}catch(RuntimeException e){DiagnosticLog.error("offline download",e);toast("Téléchargement indisponible");}}).show();}
    private void updateMenu(){
        String installed;try{installed=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){installed="?";}
        LinearLayout box=linear();box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(8),dp(18),dp(10));
        TextView version=text("Version installée : "+installed,13,Typeface.NORMAL,MUTED);box.addView(version);
        TextView state=text("Recherche de la dernière bêta…",14,Typeface.BOLD,TEXT);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(14);box.addView(state,sp);
        android.widget.ProgressBar progress=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgress(5);LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(7));pp.topMargin=dp(10);box.addView(progress,pp);
        TextView beta=pill("Vérification…",SURFACE2);beta.setEnabled(false);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(54));bp.topMargin=dp(16);box.addView(beta,bp);
        TextView stable=pill("Voir les versions stables",SURFACE2);stable.setOnClickListener(v->openStableReleases());LinearLayout.LayoutParams st=new LinearLayout.LayoutParams(-1,dp(50));st.topMargin=dp(8);box.addView(stable,st);
        AlertDialog dialog=new RoutixDialogs.Builder(this).setTitle("Mises à jour Routix").setView(box).setNegativeButton("Fermer",null).create();dialog.show();RoutixDialogs.style(dialog,this);
        InAppUpdater updater=new InAppUpdater(this);updater.checkBeta(new InAppUpdater.Callback(){public void status(String s,int p){state.setText(s);progress.setProgress(p);}public void error(String m){progress.setVisibility(View.GONE);state.setText(m);beta.setText("Revérifier la bêta");beta.setEnabled(true);beta.setOnClickListener(v->{dialog.dismiss();updateMenu();});}public void ready(InAppUpdater.Update u){progress.setProgress(100);state.setText("Build #"+u.runNumber+" disponible · "+u.version());beta.setText("Mettre à jour vers la build #"+u.runNumber);beta.setEnabled(true);beta.setBackground(surface(accent,99));beta.setOnClickListener(v->{dialog.dismiss();downloadBeta(updater,u);});}});
    }
    private void openStableReleases(){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/1337Detailing/Routix/releases/latest")));}catch(Exception e){toast("Page des versions indisponible");}}
    private void checkBetaUpdate(){
        LinearLayout box=linear();box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(14),dp(18),dp(14));TextView state=text("Connexion à GitHub Actions…",14,Typeface.BOLD,TEXT);android.widget.ProgressBar bar=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(5);box.addView(state);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(8));bp.topMargin=dp(14);box.addView(bar,bp);AlertDialog wait=new RoutixDialogs.Builder(this).setTitle("Canal bêta").setView(box).setNegativeButton("Fermer",null).create();wait.show();RoutixDialogs.style(wait,this);
        InAppUpdater updater=new InAppUpdater(this);updater.checkBeta(new InAppUpdater.Callback(){public void status(String s,int p){state.setText(s);bar.setProgress(p);}public void error(String m){if(wait.isShowing())wait.dismiss();new RoutixDialogs.Builder(RoutixActivity.this).setTitle("Mise à jour bêta").setMessage(m).setPositiveButton("OK",null).show();}public void ready(InAppUpdater.Update u){if(wait.isShowing())wait.dismiss();new RoutixDialogs.Builder(RoutixActivity.this).setTitle("Bêta "+u.version()).setMessage("Build #"+u.runNumber+" réussie sur master.\nCommit "+(u.sha.length()>8?u.sha.substring(0,8):u.sha)+"\n\nL’APK sera téléchargé depuis l’artefact officiel GitHub Actions puis Android demandera confirmation pour l’installation.").setNegativeButton(getString(R.string.action_cancel),null).setPositiveButton("Télécharger et installer",(d,w)->downloadBeta(updater,u)).show();}});
    }
    private void downloadBeta(InAppUpdater updater,InAppUpdater.Update u){
        LinearLayout box=linear();box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(14),dp(18),dp(14));TextView state=text("Téléchargement…",14,Typeface.BOLD,TEXT);android.widget.ProgressBar bar=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);box.addView(state);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(8));bp.topMargin=dp(14);box.addView(bar,bp);AlertDialog wait=new RoutixDialogs.Builder(this).setTitle("Installation bêta").setView(box).setNegativeButton("Masquer",null).create();wait.show();RoutixDialogs.style(wait,this);updater.downloadAndInstall(u,new InAppUpdater.Callback(){public void status(String s,int p){state.setText(s);bar.setProgress(p);}public void ready(InAppUpdater.Update ignored){}public void error(String m){if(wait.isShowing())wait.dismiss();new RoutixDialogs.Builder(RoutixActivity.this).setTitle("Téléchargement impossible").setMessage(m).setPositiveButton("OK",null).show();}});
    }

    private void openBackgroundGpsSettings(){
        new RoutixDialogs.Builder(this).setTitle(R.string.menu_background_gps)
            .setMessage(R.string.background_gps_explanation)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.permission_settings,(d,w)->{
                Intent i=new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:"+getPackageName()));
                startActivity(i);
            }).show();
    }
    private void openBatterySettings(){
        new RoutixDialogs.Builder(this).setTitle(R.string.menu_battery)
            .setMessage(R.string.battery_explanation)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.permission_settings,(d,w)->
                startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)))
            .show();
    }
    private void exportDiagnostics(){try{File f=DiagnosticLog.export(this);Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM,FileProvider.getUriForFile(this,getPackageName()+".files",f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,"Rapport Routix"));}catch(Exception e){DiagnosticLog.error("export diagnostic",e);toast("Export impossible");}}

    private View colorSettingRow(String title,String key,int def,Runnable changed){
        int value=prefs.getInt(key,def);LinearLayout row=settingsRow(title,String.format(Locale.US,"#%06X",0xFFFFFF&value));TextView swatch=new TextView(this);swatch.setBackground(surface(value,99));row.addView(swatch,0,new LinearLayout.LayoutParams(dp(28),dp(28)));row.setOnClickListener(v->{press(v);showColorPicker(title,key,value,changed);});return row;
    }
    private void showColorPicker(String title,String key,int current,Runnable changed){
        int[] palette={MAUVE,BLUE,GREEN,PEACH,TEAL,PINK,YELLOW,RED,theme.rosewater,theme.flamingo,theme.sky,theme.lavender};
        LinearLayout panel=linear();panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(14),dp(18),dp(8));android.widget.GridLayout chips=new android.widget.GridLayout(this);chips.setColumnCount(4);
        EditText hex=new EditText(this);hex.setSingleLine(true);hex.setText(String.format(Locale.US,"#%06X",0xFFFFFF&current));hex.setTextColor(TEXT);hex.setHintTextColor(MUTED);hex.setInputType(InputType.TYPE_CLASS_TEXT);hex.setBackground(surface(SURFACE2,16));hex.setPadding(dp(12),0,dp(12),0);
        for(int color:palette){TextView chip=new TextView(this);chip.setBackground(surface(color,99));android.widget.GridLayout.LayoutParams cp=new android.widget.GridLayout.LayoutParams();cp.width=dp(52);cp.height=dp(48);cp.setMargins(dp(4),dp(4),dp(4),dp(4));chip.setContentDescription(String.format(Locale.US,"Couleur #%06X",color&0xffffff));chips.addView(chip,cp);chip.setOnClickListener(v->hex.setText(String.format(Locale.US,"#%06X",0xFFFFFF&color)));}
        panel.addView(chips,new LinearLayout.LayoutParams(-1,-2));LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,dp(50));hp.topMargin=dp(12);panel.addView(hex,hp);
        new RoutixDialogs.Builder(this).setTitle(title).setMessage("Choisis un preset ou saisis librement une couleur hexadécimale (#RRGGBB).").setView(panel).setNegativeButton(getString(R.string.action_cancel),null).setPositiveButton("Appliquer",(d,w)->{try{String raw=hex.getText().toString().trim();if(!raw.startsWith("#"))raw="#"+raw;int color=Color.parseColor(raw);SharedPreferences.Editor editor=prefs.edit().putInt(key,color);if("ui_accent_color".equals(key))editor.putBoolean("ui_dynamic_color",false);editor.apply();if(changed!=null)changed.run();showTab("settings",false);}catch(Exception e){toast("Couleur invalide");}}).show();
    }
    private void animateCard(View v,int index){if(v==null||!RoutixTheme.motion(prefs))return;v.setAlpha(0);v.setTranslationY(dp(16));v.setScaleX(.985f);v.setScaleY(.985f);v.animate().alpha(1).translationY(0).scaleX(1).scaleY(1).setDuration(animDuration()).setStartDelay(Math.min(260,index*35L)).start();}
    private void successPulse(View v){if(v==null||!RoutixTheme.motion(prefs))return;v.animate().scaleX(1.035f).scaleY(1.035f).setDuration(Math.max(80,animDuration()/3)).withEndAction(()->v.animate().scaleX(1).scaleY(1).setDuration(Math.max(100,animDuration()/2)).start()).start();}

    private View choiceRow(String title,String key,int[] values,String[] labels,int def,Runnable changed){int cur=prefs.getInt(key,def),idx=0;for(int i=0;i<values.length;i++)if(values[i]==cur){idx=i;break;}final int selected=idx;LinearLayout row=settingsRow(title,labels[selected]);row.setOnClickListener(v->new RoutixDialogs.Builder(this).setTitle(title).setSingleChoiceItems(labels,selected,(d,w)->{prefs.edit().putInt(key,values[w]).apply();d.dismiss();if(changed!=null)changed.run();showTab("settings",false);}).show());return row;}
    private View stringChoiceRow(String title,String key,String[] values,String[] labels,String def,Runnable changed){String cur=prefs.getString(key,def);int found=0;for(int i=0;i<values.length;i++)if(values[i].equals(cur)){found=i;break;}final int idx=found;LinearLayout row=settingsRow(title,labels[idx]);row.setOnClickListener(v->new RoutixDialogs.Builder(this).setTitle(title).setSingleChoiceItems(labels,idx,(d,w)->{prefs.edit().putString(key,values[w]).apply();d.dismiss();if(changed!=null)changed.run();showTab("settings",false);}).show());return row;}
    private LinearLayout settingsRow(String title,String value){
        LinearLayout row=linear();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(13),dp(12),dp(13));row.setMinimumHeight(dp(64));row.setBackground(surface(SURFACE,18));
        LinearLayout labels=column();labels.addView(text(title,15,Typeface.BOLD,TEXT));if(value!=null&&!value.trim().isEmpty())addSpaced(labels,text(value,12,Typeface.NORMAL,MUTED),-2,4);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));TextView arrow=actionIcon("chevron",null,null);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow,new LinearLayout.LayoutParams(dp(34),dp(34)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);row.setLayoutParams(lp);return row;
    }
    private View toggleRow(String title,String sub,String key,boolean def,Runnable changed){
        LinearLayout row=linear();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(12),dp(12),dp(12));row.setMinimumHeight(dp(64));row.setBackground(surface(SURFACE,18));
        LinearLayout labels=column();labels.addView(text(title,15,Typeface.BOLD,TEXT));if(sub!=null&&!sub.isEmpty())addSpaced(labels,text(sub,12,Typeface.NORMAL,MUTED),-2,3);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        androidx.appcompat.widget.SwitchCompat state=new androidx.appcompat.widget.SwitchCompat(this);
        state.setContentDescription(title);state.setShowText(false);state.setChecked(prefs.getBoolean(key,def));
        state.setThumbTintList(android.content.res.ColorStateList.valueOf(theme.light()?Color.WHITE:theme.text));
        state.setTrackTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,theme.overlay0}));
        row.addView(state,new LinearLayout.LayoutParams(dp(58),dp(48)));
        state.setOnCheckedChangeListener((button,on)->{prefs.edit().putBoolean(key,on).apply();if(changed!=null)changed.run();if("ui_dynamic_color".equals(key))showTab("settings",false);});
        row.setOnClickListener(v->state.setChecked(!state.isChecked()));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);row.setLayoutParams(lp);return row;
    }

    private void startRecording(){if(tracker==null||!tracker.beginRecording()){ensureLocation();toast(getString(R.string.record_wait_location));return;}successPulse(recordMain);toast(getString(R.string.record_started));showTab("record",true);}
    private void finishRecording(){if(tracker==null||tracker.points.size()<2){toast(getString(R.string.record_not_enough));return;}toast(getString(R.string.record_saving));tracker.finish(f->{if(isDestroyed())return;toast(f==null?getString(R.string.record_save_failed):getString(R.string.record_saved));showTab(f==null?"record":"routes",true);});}
    private void togglePause(){if(tracker!=null)tracker.togglePause();showTab("record",false);}
    private void addEvent(String type,String label){if(tracker==null||!recording||paused||lastLocation==null){toast(getString(R.string.record_gps_required));return;}tracker.addEvent(type,label);successPulse("REVERSE".equals(type)?reverseButton:twoSidesButton);toast(label+" ajouté");}
    private void addGuidanceFlag(String type,String label){if(tracker==null||!guiding||lastLocation==null){toast("GPS ou tournée indisponible");return;}tracker.addGuidanceEvent(type,label);toast("Repère ajouté");}
    private void setFlagEnabled(boolean on){for(TextView t:new TextView[]{reverseButton,twoSidesButton,pauseButton})if(t!=null){t.setEnabled(on);t.setAlpha(on?1:.38f);}}
    private void offerDraftRecovery(){RouteStore.Summary draft=store.draftSummary();new RoutixDialogs.Builder(this).setTitle(getString(R.string.record_recovery_title)).setMessage(draft.points.size()+" points récupérables.").setNegativeButton(getString(R.string.record_later),null).setPositiveButton(getString(R.string.record_recover),(d,w)->{if(tracker!=null)tracker.recoverDraft(draft);showTab("record",true);}).show();}

    private void importGpx(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT_GPX);}
    @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;if(r==IMPORT_GPX){Uri u=data.getData();toast(getString(R.string.record_import_analysis));new Thread(()->{File f=store.importGpx(u);runOnUiThread(()->{toast(f==null?getString(R.string.record_import_failed):getString(R.string.record_import_success));if(f!=null)prefs.edit().putString("gpx_lab_file",f.getName()).apply();if(!isDestroyed())showTab("routes",false);});},"routix-import").start();}}

    private void startGuidance(RouteStore.Summary selected){
        if(selected==null||selected.file==null||tracker==null||!tracker.ready){toast(getString(R.string.navigation_route_missing));return;}
        if(tracker.recording||tracker.guidance!=null){toast("Termine la session en cours avant de démarrer une autre tournée.");return;}
        RouteStore.Summary fresh=store.parse(selected.file);
        if(fresh.points.size()<2){toast(getString(R.string.navigation_invalid_route));return;}
        clearApproach();finishSummaryShown=false;nextActionDistance=Float.MAX_VALUE;
        tracker.beginGuidance(fresh);if(tracker.guidance==null){toast("Impossible de démarrer le guidage. Vérifie le GPS.");return;}guidingCameraStart();showTab("map",true);drawRemaining(tracker.guidanceState);recenter();
        if(prefs.getBoolean("guide_to_start",true))requestApproachIfNeeded(fresh,tracker.location!=null?tracker.location:lastLocation);
    }
    private void guidingCameraStart(){guidanceCameraFollow=true;headingUp=prefs.getBoolean("default_heading_up",true);if(modern!=null)modern.heading(headingUp);if(offline&&!headingUp)map.setMapOrientation(0);}

    private void requestApproachIfNeeded(RouteStore.Summary selected,Location origin){
        if(selected==null||selected.points.isEmpty())return;approachRouteName=selected.file.getName();
        if(!DepartureNavigation.isFreshFix(origin)){approachPending=true;DiagnosticLog.info("approach waiting for fresh GPS: "+approachRouteName);if(guideCue!=null)guideCue.setText("GPS en cours d’acquisition…");return;}
        RouteStore.Point first=selected.points.get(0);float d=DepartureNavigation.distanceTo(origin,first);
        if(d<=85){approachPending=false;return;}
        if(!Float.isFinite(d)||d>DepartureNavigation.MAX_APPROACH_DISTANCE_M){approachPending=false;DiagnosticLog.info("approach rejected implausible distance="+d+" route="+approachRouteName);toast("Départ à "+formatDistance(d)+" : guidage d’approche ignoré, vérifie la tournée");return;}
        approachPending=false;approachingStart=true;final long token=++approachGeneration;final String routeName=selected.file.getName();Location frozen=new Location(origin);
        if(guideCue!=null)guideCue.setText("Calcul de l’itinéraire vers le départ…");
        DepartureNavigation.calculate(frozen,first,result->runOnUiThread(()->{
            if(isDestroyed()||token!=approachGeneration||!guiding||tracker==null||tracker.route==null)return;
            RouteStore.Summary current=tracker.route;if(current.file==null||!routeName.equals(current.file.getName())||current.points.isEmpty())return;
            RouteStore.Point currentFirst=current.points.get(0);
            if(result==null||!result.usable()||!result.matchesTarget(currentFirst)){DiagnosticLog.info("approach callback rejected: route/target changed");approachingStart=false;clearApproach();return;}
            approachRoute=result;approachIndex=0;updateApproach(lastLocation!=null?lastLocation:frozen);toast(result.roadRouted?"Trajet vers le départ prêt":"Itinéraire indisponible : distance à vol d’oiseau uniquement");
        }));
    }
    private void maybeStartPendingApproach(Location l){
        if(!approachPending||!DepartureNavigation.isFreshFix(l)||tracker==null||tracker.route==null||tracker.route.file==null)return;
        if(approachRouteName!=null&&!approachRouteName.equals(tracker.route.file.getName())){DiagnosticLog.info("discarded pending approach for stale route");clearApproach();return;}
        requestApproachIfNeeded(tracker.route,l);
    }

    private void updateRouteGuidance(Location l){if(!guiding||tracker==null)return;GuidanceEngine.State state=tracker.guidanceState;if(state==null){drawRemaining(null);return;}
        maybeStartPendingApproach(l);
        if(approachingStart&&l!=null&&guidingRoute!=null&&!guidingRoute.points.isEmpty()){RouteStore.Point first=guidingRoute.points.get(0);float[] toStart=new float[1];Location.distanceBetween(l.getLatitude(),l.getLongitude(),first.lat,first.lon,toStart);
            if(toStart[0]<=45){approachingStart=false;clearApproach();toast("Départ atteint • guidage de tournée");}
            else updateApproach(l);
        }
        drawRemaining(state);
        GuidanceEngine.Maneuver maneuver=guidance==null?null:guidance.nextManeuver(state);
        if(approachingStart){
            nextActionDistance=(float)distanceToApproachEnd(l);if(guideDistance!=null)guideDistance.setText(formatDistance(nextActionDistance)+"\nDÉPART");if(guideProgress!=null)guideProgress.setText("→\nAPPROCHE");
            if(guideCue!=null)guideCue.setText(approachRoute!=null&&!approachRoute.roadRouted?"Départ à vol d’oiseau\n"+formatDistance(nextActionDistance):"↑  Rejoignez le départ\n"+formatDistance(nextActionDistance));
        }else{
            if(guideDistance!=null)guideDistance.setText(formatDistance(state.remainingM)+"\nRESTANT");int coverage=tracker.guidanceCoverage==null?state.progressPercent:tracker.guidanceCoverage.percent();int missed=tracker.guidanceCoverage==null?0:tracker.guidanceCoverage.missedCountBefore(state.nearestIndex);if(guideProgress!=null)guideProgress.setText(coverage+" %\nCOUVERT"+(missed>0?" • "+missed+" À REVOIR":""));
            nextActionDistance=maneuver==null?Float.MAX_VALUE:maneuver.distanceM;
            if(guideCue!=null){
                if(state.poorAccuracy)guideCue.setText(getString(R.string.navigation_gps_imprecise));
                else if(state.rerouted)guideCue.setText("✓  Itinéraire adapté • continuez");
                else if(state.offRoute)guideCue.setText("Recherche d’un passage cohérent…");
                else if(missed>0&&missed<=3)guideCue.setText("⚠  "+missed+" portion"+(missed>1?"s":"")+" précédente"+(missed>1?"s":"")+" à revoir");
                else if(state.finished)guideCue.setText(getString(R.string.navigation_finish));
                else if(state.nextEvent!=null&&state.distanceToNextEventM<nextActionDistance)guideCue.setText("⚑  "+state.nextEvent.label+"\nDans "+formatDistance(state.distanceToNextEventM));
                else if(maneuver!=null)guideCue.setText(maneuverGlyph(maneuver)+"  "+maneuver.instruction+"\nDans "+formatDistance(maneuver.distanceM));
            }
        }
        followCamera(l,nextActionDistance);
        if(state.finished&&!finishSummaryShown&&!approachingStart){finishSummaryShown=true;showFinishSummary();}
    }
    private String maneuverGlyph(GuidanceEngine.Maneuver m){if(m==null)return "↑";if(m.direction<0)return "↰";if(m.direction==1)return "↱";if(m.direction==2)return "↶";return "↑";}

    private final List<Polyline> extraRecordingLines=new ArrayList<>();
    private int renderedTracePoints=-1,renderedTraceColor,renderedTraceWidth;
    private long renderedTraceSession=-1;
    private boolean renderedTraceOffline,renderedTraceRecording;
    private void drawRecordingTrace(){
        // The recording page still receives GPS updates, but its map is not visible.
        if(!"map".equals(selectedTab)){renderedTracePoints=-1;return;}
        int count=tracker==null?0:tracker.points.size();
        int color=recordingColor(),width=dp(Math.max(5,prefs.getInt("route_width",10)-2));
        long session=tracker==null?-1:tracker.started;
        if(renderedTracePoints==count&&renderedTraceColor==color&&renderedTraceWidth==width
            &&renderedTraceSession==session&&renderedTraceRecording==recording&&renderedTraceOffline==offline)return;
        renderedTracePoints=count;renderedTraceColor=color;renderedTraceWidth=width;
        renderedTraceSession=session;renderedTraceRecording=recording;renderedTraceOffline=offline;
        if(recordingLine==null)return;
        if(!recording||tracker==null||tracker.points.size()<2){
            recordingLine.setPoints(Collections.emptyList());
            for(Polyline line:extraRecordingLines)map.getOverlays().remove(line);
            extraRecordingLines.clear();
            if(modern!=null)modern.setRecordingSegments(Collections.emptyList());
            map.invalidate();return;
        }
        List<List<GeoPoint>> segments=new ArrayList<>();
        List<GeoPoint> active=new ArrayList<>();
        segments.add(active);
        List<RouteStore.Point> source=tracker.points;
        int stride=Math.max(1,(int)Math.ceil(source.size()/(double)MAX_DISPLAY_ROUTE_POINTS));
        for(int i=0;i<source.size();i++){
            RouteStore.Point p=source.get(i);
            if(p.breakBefore&&!active.isEmpty()){active=new ArrayList<>();segments.add(active);}
            if(i%stride==0||p.breakBefore||i==source.size()-1)
                active.add(new GeoPoint(p.lat,p.lon));
        }
        while(extraRecordingLines.size()<segments.size()-1){
            Polyline line=new Polyline();
            line.getOutlinePaint().setStrokeCap(Paint.Cap.ROUND);
            line.getOutlinePaint().setStrokeJoin(Paint.Join.ROUND);
            extraRecordingLines.add(line);map.getOverlays().add(line);
        }
        while(extraRecordingLines.size()>segments.size()-1)
            map.getOverlays().remove(extraRecordingLines.remove(extraRecordingLines.size()-1));
        for(int i=0;i<segments.size();i++){
            Polyline line=i==0?recordingLine:extraRecordingLines.get(i-1);
            line.setPoints(offline?segments.get(i):Collections.emptyList());
            line.getOutlinePaint().setColor(color);line.getOutlinePaint().setAlpha(180);
            line.getOutlinePaint().setStrokeWidth(width);
        }
        if(modern!=null)modern.setRecordingSegments(segments);
        map.invalidate();
    }

    private void drawRemaining(GuidanceEngine.State state){if(!guiding||guidingRoute==null||!"map".equals(selectedTab))return;boolean erase=prefs.getBoolean("erase_passed",true);int start=!erase||state==null?0:Math.max(0,Math.min(guidingRoute.points.size()-2,state.nearestIndex));int from=start+(erase&&state!=null?1:0);List<GeoPoint> pts=new ArrayList<>();if(state!=null&&erase&&Double.isFinite(state.position.lat)&&Double.isFinite(state.position.lon))pts.add(new GeoPoint(state.position.lat,state.position.lon));int available=Math.max(0,guidingRoute.points.size()-from),slots=Math.max(2,MAX_DISPLAY_ROUTE_POINTS-pts.size()),stride=Math.max(1,(int)Math.ceil(available/(double)slots));for(int i=from;i<guidingRoute.points.size();i+=stride){RouteStore.Point p=guidingRoute.points.get(i);pts.add(new GeoPoint(p.lat,p.lon));}if(from<guidingRoute.points.size()){RouteStore.Point last=guidingRoute.points.get(guidingRoute.points.size()-1);if(pts.isEmpty()||pts.get(pts.size()-1).getLatitude()!=last.lat||pts.get(pts.size()-1).getLongitude()!=last.lon)pts.add(new GeoPoint(last.lat,last.lon));}if(modern!=null){modern.setRoute(pts);modern.setEvents(guidingRoute.events);}remainingLine.setPoints(offline?pts:Collections.emptyList());remainingLine.getOutlinePaint().setColor(guidanceColor());remainingLine.getOutlinePaint().setStrokeWidth(dp(prefs.getInt("route_width",10)));String traceStyle=prefs.getString("guidance_trace_style","arrows");remainingLine.getOutlinePaint().setPathEffect("dashed".equals(traceStyle)?new android.graphics.DashPathEffect(new float[]{dp(14),dp(10)},0):null);if(offline&&"arrows".equals(traceStyle))routeArrows.setPoints(pts);else routeArrows.setPoints(new ArrayList<>());List<GeoPoint> ahead=firstMeters(pts,50);aheadLine.setPoints(offline?ahead:Collections.emptyList());aheadLine.getOutlinePaint().setColor(aheadColor());aheadLine.getOutlinePaint().setStrokeWidth(dp(prefs.getInt("route_width",10)+2));aheadLine.getOutlinePaint().setPathEffect(null);if(modern!=null)modern.setAheadRoute(ahead);map.invalidate();}
    private void updateApproach(Location l){if(!approachingStart||approachRoute==null||!approachRoute.usable())return;approachIndex=DepartureNavigation.advanceIndex(approachRoute.points,approachIndex,l);List<GeoPoint> pts=approachRoute.roadRouted?DepartureNavigation.remaining(approachRoute,approachIndex,l):Collections.emptyList();
        if(modern!=null)modern.setApproach(pts);approachLine.setPoints(offline?pts:Collections.emptyList());approachLine.getOutlinePaint().setColor(TEAL);approachLine.getOutlinePaint().setStrokeWidth(dp(8));if(offline)approachArrows.setPoints(pts);else approachArrows.setPoints(Collections.emptyList());map.invalidate();}
    private double distanceToApproachEnd(Location l){if(l==null||guidingRoute==null||guidingRoute.points.isEmpty())return 0;RouteStore.Point first=guidingRoute.points.get(0);float[] d=new float[1];Location.distanceBetween(l.getLatitude(),l.getLongitude(),first.lat,first.lon,d);return d[0];}
    private void clearApproach(){approachGeneration++;approachRoute=null;approachIndex=0;approachingStart=false;approachPending=false;approachRouteName=null;approachLine.setPoints(Collections.emptyList());approachArrows.setPoints(Collections.emptyList());if(modern!=null)modern.setApproach(Collections.emptyList());map.invalidate();}
    private List<GeoPoint> firstMeters(List<GeoPoint> input,float meters){List<GeoPoint> out=new ArrayList<>();if(input==null||input.isEmpty())return out;out.add(input.get(0));float used=0;for(int i=1;i<input.size()&&used<meters;i++){GeoPoint a=input.get(i-1),b=input.get(i);float[] d=new float[1];Location.distanceBetween(a.getLatitude(),a.getLongitude(),b.getLatitude(),b.getLongitude(),d);if(used+d[0]<=meters){out.add(b);used+=d[0];}else{double t=d[0]<=0?0:(meters-used)/d[0];out.add(new GeoPoint(a.getLatitude()+(b.getLatitude()-a.getLatitude())*t,a.getLongitude()+(b.getLongitude()-a.getLongitude())*t));break;}}return out;}
    private void redrawGuidance(){if(tracker!=null)drawRemaining(tracker.guidanceState);}
    private void showFinishSummary(){
        if(tracker==null||guidingRoute==null||isFinishing())return;
        long end=System.currentTimeMillis(),start=tracker.guidanceStartedAt>0?tracker.guidanceStartedAt:end;long duration=Math.max(0,end-start);
        double travelled=tracker.guidanceTravelDistance;int reverse=0,two=0;for(RouteStore.Event e:guidingRoute.events){if("REVERSE".equals(e.type))reverse++;else if("TWO_SIDES".equals(e.type))two++;}new SessionStatsStore(prefs).add(new SessionStatsStore.Entry(start,end,duration,travelled,0,tracker.guidanceReverseAdded,tracker.guidanceTwoSidesAdded,store.displayName(guidingRoute.file)));
        RouteStore.Summary completed=guidingRoute;
        LinearLayout panel=column();panel.setPadding(dp(20),dp(20),dp(20),dp(12));panel.setBackground(surface(SURFACE,28));
        TextView eyebrow=text("ROUTIX  /  SESSION",11,Typeface.BOLD,theme.readable(accent));eyebrow.setLetterSpacing(.14f);panel.addView(eyebrow);
        TextView title=text(getString(R.string.navigation_finish),30,Typeface.BOLD,TEXT);addSpaced(panel,title,-2,8);
        TextView sub=text(store.displayName(completed.file)+" · "+formatClock(start)+" → "+formatClock(end),13,Typeface.NORMAL,MUTED);addSpaced(panel,sub,-2,5);
        RoutePreviewView preview=new RoutePreviewView(this);preview.setPoints(completed.points);preview.setBackground(surface(SURFACE2,22));preview.setClipToOutline(true);addSpaced(panel,preview,150,14);
        TextView distance=text("",38,Typeface.BOLD,TEXT);setLiveMetric(distance,formatDistance(travelled),"Distance parcourue",38);addSpaced(panel,distance,-2,12);
        LinearLayout stats=linear();stats.addView(liveMetric(formatDuration(duration),"Durée"),new LinearLayout.LayoutParams(0,dp(68),1));
        double avg=duration>0?travelled*3600d/duration:0;addBeside(stats,liveMetric(String.format(Locale.getDefault(),"%.1f km/h",avg),"Vitesse moyenne"),0,dp(68),8,1);addSpaced(panel,stats,-2,12);
        panel.addView(section("Repères de terrain"));panel.addView(infoCard("Ajoutés pendant le guidage","Marche arrière : "+tracker.guidanceReverseAdded+" · Deux côtés : "+tracker.guidanceTwoSidesAdded));
        panel.addView(infoCard("Repères du parcours","Marche arrière : "+reverse+" · Deux côtés : "+two));
        AlertDialog dialog=new RoutixDialogs.Builder(this).setView(scrollPanel(panel)).setCancelable(false)
                .setNegativeButton(getString(R.string.navigation_detail),(d,w)->PrintablePlan.open(this,completed,store.displayName(completed.file)))
                .setNeutralButton(getString(R.string.navigation_share_gpx),(d,w)->share(completed.file))
                .setPositiveButton(getString(R.string.navigation_save_exit),(d,w)->{stopGuidance();showTab("routes",true);}).create();
        dialog.show();RoutixDialogs.style(dialog,this);successPulse(panel);Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawable(surface(BG,22));w.setDimAmount(.62f);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);}
    }
    private static String formatClock(long ms){return new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date(ms));}

    private void resumeGuidanceHere(){if(tracker==null||!tracker.reposition()){toast(getString(R.string.navigation_weak_gps));return;}guidanceCameraFollow=true;recenter();toast(getString(R.string.navigation_follow_resume));}
    private void stopGuidance(){clearApproach();finishSummaryShown=false;if(tracker!=null)tracker.stopGuidance();remainingLine.setPoints(new ArrayList<>());aheadLine.setPoints(new ArrayList<>());routeArrows.setPoints(new ArrayList<>());if(modern!=null){modern.setRoute(new ArrayList<>());modern.setAheadRoute(new ArrayList<>());modern.setEvents(Collections.emptyList());}showTab("map",true);}
    private void followCamera(Location l,float actionDistance){if(l==null)return;if(modern!=null)modern.update(l,guiding,actionDistance);if(offline&&guidanceCameraFollow){long now=android.os.SystemClock.elapsedRealtime();boolean moving=l.hasSpeed()&&l.getSpeed()>.8f;long throttle=Math.max(prefs.getInt("map_refresh_ms",350),prefs.getBoolean("battery_saver",true)?(moving?900:3500):500);if(now-lastOfflineCameraMs>=throttle){lastOfflineCameraMs=now;if(RoutixTheme.motion(prefs))map.getController().animateTo(new GeoPoint(l.getLatitude(),l.getLongitude()));else map.getController().setCenter(new GeoPoint(l.getLatitude(),l.getLongitude()));double z=prefs.getBoolean("map_auto_zoom",true)?(actionDistance<55?19:actionDistance<150?18.5:actionDistance<350?18:17.4):prefs.getInt("map_fixed_zoom",17);map.getController().setZoom(z);if(headingUp&&l.hasBearing()&&moving)map.setMapOrientation((float)MapStyles.smoothBearing(map.getMapOrientation(),360-l.getBearing()));}}}
    public void onLocationChanged(@NonNull Location l){lastLocation=l;if(headerSpeed!=null&&"map".equals(selectedTab))headerSpeed.update(l);if("map".equals(selectedTab)&&!offline&&modern!=null){RoadRestrictionProvider.Snapshot rs=roadRestrictions.snapshot(l.getLatitude(),l.getLongitude());modern.setBridges(rs.bridges);}if(guiding)updateRouteGuidance(l);else if(modern!=null)modern.update(l,false);if(offline){if(offlinePosition==null){offlinePosition=new org.osmdroid.views.overlay.Marker(map);offlinePosition.setIcon(new android.graphics.drawable.BitmapDrawable(getResources(),createPositionIcon(prefs.getString("position_icon","Camion"))));offlinePosition.setAnchor(.5f,.5f);map.getOverlays().add(offlinePosition);}offlinePosition.setPosition(new GeoPoint(l.getLatitude(),l.getLongitude()));map.invalidate();}}
    private org.osmdroid.views.overlay.Marker offlinePosition;
    private void ensureLocation(){if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)ActivityCompat.requestPermissions(this,new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION_PERMISSION);else{ensureNotificationPermission();if(tracker!=null&&visible)tracker.observe(this::syncTracking);}}
    private void ensureNotificationPermission(){if(android.os.Build.VERSION.SDK_INT<33||ContextCompat.checkSelfPermission(this,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED||prefs.getBoolean("notification_permission_prompted",false))return;prefs.edit().putBoolean("notification_permission_prompted",true).apply();ActivityCompat.requestPermissions(this,new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATION_PERMISSION);}
    @Override public void onRequestPermissionsResult(int r,@NonNull String[] p,@NonNull int[] g){super.onRequestPermissionsResult(r,p,g);if(r==LOCATION_PERMISSION&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)ensureLocation();}
    private void recenter(){guidanceCameraFollow=true;if(lastLocation==null){toast(getString(R.string.navigation_wait_gps));return;}if(modern!=null)modern.recenter(lastLocation,guiding);if(offline){GeoPoint point=new GeoPoint(lastLocation.getLatitude(),lastLocation.getLongitude());if(RoutixTheme.motion(prefs))map.getController().animateTo(point);else map.getController().setCenter(point);map.getController().setZoom(prefs.getBoolean("map_auto_zoom",true)?18.0:prefs.getInt("map_fixed_zoom",17));}}
    private final android.content.ServiceConnection connection=new android.content.ServiceConnection(){
        public void onServiceConnected(android.content.ComponentName name,android.os.IBinder binder){tracker=((TrackingService.LocalBinder)binder).service();if(visible)tracker.observe(RoutixActivity.this::syncTracking);}
        public void onServiceDisconnected(android.content.ComponentName name){tracker=null;DiagnosticLog.info("tracking service disconnected");}
    };
    private void syncTracking(){if(tracker==null||!tracker.ready||isDestroyed())return;boolean changed=recording!=tracker.recording||paused!=tracker.paused||guiding!=(tracker.guidance!=null);recording=tracker.recording;paused=tracker.paused;recordingStarted=tracker.started;recordedDistance=tracker.distance;guiding=tracker.guidance!=null;guidingRoute=tracker.route;guidance=tracker.guidance;
        // Copy only the counters into the existing recording UI; service owns the point lists.
        if(recordDistance!=null)setLiveMetric(recordDistance,formatDistance(recordedDistance),"Distance parcourue",42);
        RecordingSummary.Snapshot session=RecordingSummary.from(recordingStarted,recordedDistance,System.currentTimeMillis());
        if(recordElapsed!=null)setLiveMetric(recordElapsed,formatDuration(session.elapsedMs),"Durée",23);
        if(recordAverage!=null)setLiveMetric(recordAverage,String.format(Locale.getDefault(),"%.1f km/h",session.averageKmh),"Vitesse moyenne",23);
        updateGpsStatus();if(recordPoints!=null)setLiveMetric(recordPoints,String.valueOf(tracker.points.size()),"Points GPS",23);if(recordEvents!=null)setLiveMetric(recordEvents,String.valueOf(tracker.events.size()),"Repères",23);
        if(changed)showTab(selectedTab,false);if(recordMain!=null)recordMain.setEnabled(!tracker.saving);drawRecordingTrace();if(tracker.location!=null)onLocationChanged(tracker.location);else if(guiding)drawRemaining(tracker.guidanceState);applyRuntimePrefs();
        if(!recoveryOffered){recoveryOffered=true;if(!recording&&store.hasDraft())offerDraftRecovery();}
    }

    private ScrollView scrollPanel(View panel){ScrollView scroll=new ScrollView(this);scroll.addView(panel);return scroll;}
    private LinearLayout linear(){LinearLayout row=new LinearLayout(this);row.setBaselineAligned(false);return row;}
    private LinearLayout column(){LinearLayout p=linear();p.setOrientation(LinearLayout.VERTICAL);return p;}
    private void addSpaced(LinearLayout parent,View child,int height,int space){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));lp.topMargin=dp(space);parent.addView(child,lp);
    }
    private void addBeside(LinearLayout row,View child,int width,int height,int gap){addBeside(row,child,width,height,gap,0);}
    private void addBeside(LinearLayout row,View child,int width,int height,int gap,float weight){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width,height,weight);lp.leftMargin=dp(gap);row.addView(child,lp);
    }
    private TextView actionIcon(String kind,String label,Runnable action){
        TextView t=text("",16,Typeface.BOLD,TEXT);t.setGravity(Gravity.CENTER);
        setActionIcon(t,kind,TEXT,SURFACE);t.setContentDescription(label);
        if(action!=null)t.setOnClickListener(v->{press(v);action.run();});return t;
    }
    private void setActionIcon(TextView target,String kind,int ink,int fill){
        TerrainIcon glyph=new TerrainIcon(kind,ink);
        android.graphics.drawable.LayerDrawable icon=new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{surface(fill,18),glyph});
        icon.setLayerSize(1,dp(22),dp(22));icon.setLayerGravity(1,Gravity.CENTER);
        target.setCompoundDrawables(null,null,null,null);target.setBackground(icon);
    }
    private EditText searchField(String hint){
        EditText search=new EditText(this);search.setHint(hint);search.setHintTextColor(MUTED);search.setTextColor(TEXT);search.setTextSize(14);search.setSingleLine(true);
        search.setPadding(dp(14),0,dp(14),0);search.setBackground(surface(SURFACE,18));TerrainIcon glyph=new TerrainIcon("search",MUTED);
        glyph.setBounds(0,0,dp(20),dp(20));search.setCompoundDrawables(glyph,null,null,null);search.setCompoundDrawablePadding(dp(10));return search;
    }
    private TextView liveMetric(String value,String label){
        TextView t=text("",23,Typeface.BOLD,TEXT);t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);t.setPadding(dp(12),dp(4),dp(8),dp(4));t.setBackground(surface(SURFACE2,18));setLiveMetric(t,value,label,23);return t;
    }
    private void setLiveMetric(TextView target,String value,String label,int size){
        String combined=value+"\n"+label;if(combined.contentEquals(target.getText()))return;
        android.text.SpannableString span=new android.text.SpannableString(combined);
        span.setSpan(new android.text.style.AbsoluteSizeSpan(Math.round(RoutixTheme.textSize(prefs,size)),true),0,value.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new android.text.style.AbsoluteSizeSpan(Math.round(RoutixTheme.textSize(prefs,11)),true),value.length()+1,combined.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new android.text.style.ForegroundColorSpan(MUTED),value.length()+1,combined.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        target.setText(span);target.setContentDescription(value+" "+label);
    }
    private LinearLayout page(String title,String sub){
        LinearLayout p=column();int pad=prefs.getBoolean("compact_ui",false)?12:18;
        p.setPadding(dp(pad),dp(18),dp(pad),dp(28));
        TextView word=text("ROUTIX  /  SIGNAL",10,Typeface.BOLD,theme.readable(accent));word.setLetterSpacing(.15f);p.addView(word);
        TextView heading=text(title,36,Typeface.BOLD,TEXT);heading.setLetterSpacing(-.045f);ViewCompat.setAccessibilityHeading(heading,true);addSpaced(p,heading,-2,8);
        if(sub!=null&&!sub.trim().isEmpty()){TextView secondary=text(sub,14,Typeface.NORMAL,MUTED);addSpaced(p,secondary,-2,4);}
        View space=new View(this);p.addView(space,new LinearLayout.LayoutParams(-1,dp(18)));return p;
    }
    private TextView section(String s){TextView t=text(s,13,Typeface.BOLD,MUTED);t.setPadding(dp(2),dp(20),0,dp(8));t.setLetterSpacing(.04f);t.setTag("signal.section");ViewCompat.setAccessibilityHeading(t,true);return t;}

    private TextView text(String s,float size,int style,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(RoutixTheme.textSize(prefs,size));t.setTextColor(theme.readable(color));t.setTypeface(RoutixTheme.typeface(prefs,style));t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1);return t;}
    private TextView pill(String s,int color){TextView t=text(s,13,Typeface.BOLD,(color==accent||color==GREEN||color==PEACH||color==RED)?RoutixTheme.ink(color):TEXT);t.setTextColor((color==accent||color==GREEN||color==PEACH||color==RED)?RoutixTheme.ink(color):TEXT);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(52));t.setPadding(dp(8),dp(8),dp(8),dp(8));t.setMaxLines(2);androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(t,Math.round(RoutixTheme.textSize(prefs,11)),Math.round(RoutixTheme.textSize(prefs,15)),1,android.util.TypedValue.COMPLEX_UNIT_SP);t.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(theme.tint(accent)),surface(color,RoutixTheme.CORNER),null));return t;}
    private TextView compactMetric(String value,String label){TextView t=text(value+"\n"+label,13,Typeface.BOLD,TEXT);t.setGravity(Gravity.CENTER);t.setMaxLines(2);t.setBackground(surface(SURFACE2,14));return t;}
    private TextView metric(String value,String label){TextView t=text(value+"\n"+label,13,Typeface.BOLD,TEXT);t.setGravity(Gravity.CENTER);t.setBackground(surface(SURFACE,20));return t;}
    private TextView bigMetric(String value,String label,int color){TextView t=text(value+"\n"+label,18,Typeface.BOLD,TEXT);t.setGravity(Gravity.CENTER);t.setBackground(surface(theme.tint(color),24));return t;}
    private TextView icon(String s){String kind="◎".equals(s)?"locate":("↑".equals(s)||"N".equals(s))?"north":"star".equals(s)?"star":"menu";return actionIcon(kind,"menu".equals(kind)?"Actions":null,null);}

    private TextView infoCard(String title,String body){TextView t=text(title+"\n"+body,12,Typeface.NORMAL,MUTED);t.setPadding(dp(14),dp(12),dp(14),dp(12));t.setBackground(surface(SURFACE,20));return t;}
    private View stage(String number,String title,String sub,int color){LinearLayout r=linear();r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(12),dp(10),dp(12),dp(10));r.setBackground(surface(SURFACE,18));TextView n=text(number,12,Typeface.BOLD,color);n.setGravity(Gravity.CENTER);n.setBackground(surface(SURFACE2,14));r.addView(n,new LinearLayout.LayoutParams(dp(42),dp(42)));LinearLayout tx=linear();tx.setOrientation(LinearLayout.VERTICAL);tx.setPadding(dp(11),0,0,0);tx.addView(text(title,13,Typeface.BOLD,TEXT));tx.addView(text(sub,11,Typeface.NORMAL,MUTED));r.addView(tx,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);r.setLayoutParams(lp);return r;}
    private View summaryStat(String label,String value){LinearLayout c=linear();c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER);c.addView(text(value,13,Typeface.BOLD,TEXT));c.addView(text(label,9,Typeface.BOLD,MUTED));return c;}
    private GradientDrawable surface(int color,float radius){return RoutixTheme.surface(theme,color,RoutixTheme.radius(prefs,radius),getResources().getDisplayMetrics().density);}

    private void press(View v){if(v==null)return;if(prefs.getBoolean("haptics",true))v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);if(RoutixTheme.motion(prefs)&&!(guiding&&prefs.getBoolean("battery_saver",true)))v.animate().scaleX(.94f).scaleY(.94f).setDuration(70).withEndAction(()->v.animate().scaleX(1).scaleY(1).setDuration(150).start()).start();}
    private int animDuration(){return prefs.getInt("anim_speed",220);}
    private int routeColor(){return guidanceColor();}
    private int guidanceColor(){return prefs.getInt("guidance_color",prefs.getInt("route_color",accent));}
    private int recordingColor(){return prefs.getInt("recording_color",TEAL);}
    private int aheadColor(){return prefs.getInt("ahead_color",PEACH);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private static String formatDistance(double m){return m<1000?Math.round(m)+" m":String.format(Locale.getDefault(),"%.1f km",m/1000d);}
    private static String formatDuration(long ms){long min=Math.max(0,ms/60000);return String.format(Locale.FRANCE,"%dh%02d",min/60,min%60);}
    private static String formatDate(long ms){return new SimpleDateFormat("dd MMM yyyy • HH:mm",Locale.getDefault()).format(new Date(ms));}
    private void refreshChromeOnly(){rebuildChrome();}
    private void refreshInterfaceTheme(){applyThemeTokens();accent=theme.accent;root.setBackgroundColor(BG);RoutixTheme.systemBars(this,theme);rebuildChrome();applyMapStyle();}
    private void rebuildChrome(){if(root==null)return;if(topBar!=null)root.removeView(topBar);if(dock!=null)root.removeView(dock);topBar=buildTopBar();topBar.setVisibility("map".equals(selectedTab)?View.VISIBLE:View.GONE);dock=buildDock();root.addView(topBar);root.addView(dock);topBar.bringToFront();contentHost.bringToFront();dock.bringToFront();updateDock();positionChrome();applyRuntimePrefs();}
    private void updateGpsStatus(){
        if(gpsStatus==null||tracker==null)return;
        Location current=tracker.location;
        long age=current==null?Long.MAX_VALUE:
            (android.os.SystemClock.elapsedRealtimeNanos()-current.getElapsedRealtimeNanos())/1_000_000L;
        if(age<0||age>20_000||current==null){
            gpsStatus.setText(getString(R.string.gps_missing));gpsStatus.setTextColor(theme.readable(PEACH));
        }else if(current.getAccuracy()>35){
            gpsStatus.setText(getString(R.string.gps_weak));gpsStatus.setTextColor(theme.readable(PEACH));
        }else{
            gpsStatus.setText(getString(R.string.gps_ok));gpsStatus.setTextColor(theme.readable(GREEN));
        }
    }
    private void applyRuntimePrefs(){boolean saver=prefs.getBoolean("battery_saver",true);if((recording||guiding)&&!saver&&prefs.getBoolean("keep_screen",false))getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(headerSpeed!=null)headerSpeed.setVisibility(prefs.getBoolean("show_speed",true)?View.VISIBLE:View.GONE);}
    private void positionChrome(){
        if(root==null||topBar==null||dock==null||contentHost==null)return;
        boolean mapMode="map".equals(selectedTab);int top=systemTop+dp(8),bottom=systemBottom,topH=dp(62),dockH=dp(66);
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(-1,topH,Gravity.TOP);hp.setMargins(dp(12),top,dp(12),0);topBar.setLayoutParams(hp);
        FrameLayout.LayoutParams nav=new FrameLayout.LayoutParams(-1,dockH,Gravity.BOTTOM);nav.setMargins(0,0,0,bottom);dock.setLayoutParams(nav);
        if(modern!=null)modern.inset(top+topH);
        if(mapAttribution!=null){FrameLayout.LayoutParams ml=new FrameLayout.LayoutParams(-2,dp(20),Gravity.TOP|Gravity.START);ml.setMargins(dp(12),top+topH+dp(5),0,0);mapAttribution.setLayoutParams(ml);}
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,mapMode?-2:-1,mapMode?Gravity.BOTTOM:Gravity.TOP);
        if(mapMode)cp.setMargins(dp(12),top+topH+dp(4),dp(12),bottom+dockH+dp(10));else cp.setMargins(0,systemTop,0,bottom+dockH);
        contentHost.setLayoutParams(cp);
    }

    private void createModernMap(){if(modern!=null)return;renderedTracePoints=-1;modern=new ModernMapController(this,root,createPositionIcon(prefs.getString("position_icon","Camion")),mapState);modern.onStart();modern.heading(headingUp);modern.setVisible(!offline&&"map".equals(selectedTab));positionChrome();}
    @Override protected void onStart(){super.onStart();if(modern==null)createModernMap();else modern.onStart();bound=bindService(new Intent(this,TrackingService.class),connection,BIND_AUTO_CREATE);}
    @Override protected void onResume(){super.onResume();visible=true;if(map!=null&&offline)map.onResume();if(modern!=null)modern.onResume();if(tracker!=null)tracker.observe(this::syncTracking);}
    @Override protected void onPause(){visible=false;if(tracker!=null)tracker.observe(null);if(modern!=null)modern.onPause();if(map!=null)map.onPause();super.onPause();}
    @Override protected void onStop(){visible=false;if(tracker!=null)tracker.observe(null);if(bound){unbindService(connection);bound=false;tracker=null;}if(modern!=null)modern.onStop();super.onStop();}
    @Override @Deprecated public void onBackPressed(){
        if(!"map".equals(selectedTab)){
            if("settings".equals(selectedTab)&&!settingsCategory.isEmpty()){settingsCategory="";showTab("settings",true);return;}
            String previous="detail".equals(selectedTab)?"routes":
                ("settings".equals(selectedTab)||"stats".equals(selectedTab)||
                 "gpxlab".equals(selectedTab))?"more":"map";
            showTab(previous,true);
            return;
        }
        super.onBackPressed();
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("workspace",selectedTab);out.putString("settings_category",settingsCategory);if(detailFile!=null)out.putString("detail_file",detailFile.getName());if(modern!=null)modern.onSaveInstanceState(out);}
    @Override public void onLowMemory(){super.onLowMemory();if(modern!=null)modern.onLowMemory();if(map!=null)map.getTileProvider().clearTileCache();}
    @Override protected void onDestroy(){guidanceSession++;if(modern!=null)modern.onDestroy();if(map!=null)map.onDetach();super.onDestroy();}
}
