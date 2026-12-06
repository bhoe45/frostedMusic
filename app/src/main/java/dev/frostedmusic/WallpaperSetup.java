package dev.frostedmusic;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class WallpaperSetup extends Activity {
    int id; LinearLayout page; SharedPreferences prefs;
    File temporaryWall;
    SeekBar blur; TextView amount; ImageView preview; Bitmap previewCrop;
    String draft; boolean startAlignment; Button save;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);setResult(RESULT_CANCELED);
        id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
        if(id<1||AppWidgetManager.getInstance(this).getAppWidgetInfo(id)==null){finish();return;}
        prefs=Wallpaper.prefs(this,id);
        draft=state==null?UUID.randomUUID().toString():state.getString("draft");
        temporaryWall=new File(getCacheDir(),draft+".wall");
        ScrollView scroll=new ScrollView(this);page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(22),dp(36),dp(22),dp(32));scroll.addView(page);setContentView(scroll);
        label("Frosted Music",29);
        label("Wallpaper blur",19);label("Place and resize the widget first. To align it automatically, show the four markers, take a home-screen screenshot, then tap between the markers to import it.",14);
        button(page,"Show alignment markers",()->{startAlignment=true;commit();});
        if(prefs.getBoolean("aligning",false))button(page,"Import marker screenshot",()->pick("image/*",4));
        button(page,"Choose wallpaper",()->pick("image/*",2));
        amount=new TextView(this);page.addView(amount);
        blur=new SeekBar(this);blur.setContentDescription("Wallpaper blur strength");blur.setMax(100);
        blur.setProgress(state==null?prefs.getInt("blur",45):state.getInt("blur"));page.addView(blur);
        preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.CENTER_CROP);page.addView(preview,-1,dp(82));
        loadPreview();
        blur.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int value,boolean user){updatePreview();}
        });
        save=button(page,"Save widget",this::commit);
    }
    void loadPreview(){
        File crop=temporaryWall.isFile()?temporaryWall:Wallpaper.file(this,id,"crop");
        previewCrop=crop.isFile()?BitmapFactory.decodeFile(crop.getPath()):null;
        preview.setImageBitmap(previewCrop);updatePreview();
    }
    void updatePreview(){
        int value=blur.getProgress();
        amount.setText(value==0?"0% · Transparent":value+"% blur"+(previewCrop==null?" · Choose a wallpaper image":""));
        preview.setVisibility(previewCrop==null?View.GONE:View.VISIBLE);
        float radius=Math.max(0.1f,dp(14)*value/100f);
        preview.setRenderEffect(value==0?null:RenderEffect.createBlurEffect(radius,radius,Shader.TileMode.CLAMP));
    }
    int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    void label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setPadding(0,dp(9),0,dp(4));page.addView(t);}
    Button button(LinearLayout parent,String s,Runnable run){Button b=new Button(this);b.setText(s);b.setAllCaps(false);parent.addView(b);b.setOnClickListener(v->run.run());return b;}
    void notice(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override public void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);b.putInt("blur",blur.getProgress());b.putString("draft",draft);
    }
    void pick(String type,int code){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type),code);}
    @Override public void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        try{
            if(request==2||request==4){
                Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->{
                    int longest=Math.max(info.getSize().getWidth(),info.getSize().getHeight());
                    decoder.setTargetSampleSize(Math.max(1,(longest+1199)/1200));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
                if(request==4){
                    Bitmap aligned;
                    try{aligned=Alignment.extract(bitmap);}catch(IllegalArgumentException e){notice("Four markers could not be matched. Choose the original full-screen screenshot.");return;}
                    try(OutputStream out=new FileOutputStream(temporaryWall)){if(!aligned.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();}
                    if(blur.getProgress()==0)blur.setProgress(45);
                    loadPreview();notice("Wallpaper aligned. Tap Save widget.");return;
                }
                Crop crop=new Crop(bitmap);
                new AlertDialog.Builder(this).setTitle("Tap the widget’s position").setView(crop)
                    .setPositiveButton("Use this crop",(d,w)->{try{crop.store();loadPreview();notice("Wallpaper crop ready");}catch(IOException e){notice("Could not save crop");}})
                    .setNegativeButton("Cancel",null).show();
            }
        }catch(Exception e){notice("Could not open that file");}
    }
    class Crop extends View {
        Bitmap source;RectF image=new RectF(),box=new RectF();Paint pen=new Paint(3);float cx=.5f,cy=.5f;
        Crop(Bitmap bitmap){super(WallpaperSetup.this);source=bitmap;}
        @Override protected void onMeasure(int w,int h){setMeasuredDimension(MeasureSpec.getSize(w),Math.min(dp(340),getResources().getDisplayMetrics().heightPixels/2));}
        void place(){
            float scale=Math.min((float)getWidth()/source.getWidth(),(float)getHeight()/source.getHeight());
            float w=source.getWidth()*scale,h=source.getHeight()*scale;
            image.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
            Bundle opts=AppWidgetManager.getInstance(WallpaperSetup.this).getAppWidgetOptions(id);
            float widgetWidth=Math.max(100,opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,196));
            float widgetHeight=Math.max(100,opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,210));
            float cw=w*Math.min(.95f,widgetWidth/getResources().getConfiguration().screenWidthDp);
            float ch=Math.min(h,cw*widgetHeight/widgetWidth);
            float x=image.left+Math.max(0,Math.min(w-cw,cx*w-cw/2)), y=image.top+Math.max(0,Math.min(h-ch,cy*h-ch/2));
            box.set(x,y,x+cw,y+ch);
        }
        @Override protected void onDraw(Canvas c){
            place();pen.setStyle(Paint.Style.FILL);pen.setColor(-1);c.drawBitmap(source,null,image,pen);
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(3));c.drawRoundRect(box,dp(8),dp(8),pen);
        }
        @Override public boolean onTouchEvent(MotionEvent e){if(image.width()>0){cx=(e.getX()-image.left)/image.width();cy=(e.getY()-image.top)/image.height();invalidate();}return true;}
        void store() throws IOException {
            place();float scale=source.getWidth()/image.width();
            Rect src=new Rect(Math.max(0,(int)((box.left-image.left)*scale)),Math.max(0,(int)((box.top-image.top)*scale)),
                Math.min(source.getWidth(),Math.round((box.right-image.left)*scale)),Math.min(source.getHeight(),Math.round((box.bottom-image.top)*scale)));
            Bitmap crop=Bitmap.createBitmap(source,src.left,src.top,Math.max(1,src.width()),Math.max(1,src.height()));
            try(OutputStream out=new FileOutputStream(temporaryWall)){crop.compress(Bitmap.CompressFormat.PNG,100,out);}
        }
    }
    void commit(){
        if(!startAlignment && blur.getProgress()>0 && previewCrop==null){
            if(prefs.getBoolean("aligning",false)){blur.setProgress(0);}
            else{notice("Import a wallpaper, show the alignment markers, or use 0% for transparent.");return;}
        }
        try{
            if(temporaryWall.isFile())java.nio.file.Files.copy(temporaryWall.toPath(),Wallpaper.file(this,id,"crop").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            int strength=blur.getProgress();
            File cache=Wallpaper.file(this,id,"blurred");
            if(strength>0 && previewCrop!=null){
                Bitmap bg=Frost.blur(previewCrop,strength);
                android.util.AtomicFile output=new android.util.AtomicFile(cache);
                FileOutputStream stream=output.startWrite();
                try{
                    if(!bg.compress(Bitmap.CompressFormat.PNG,100,stream))throw new IOException();
                    output.finishWrite(stream);
                }catch(IOException|RuntimeException e){output.failWrite(stream);throw e;}
            }else cache.delete();
            prefs.edit().putBoolean("aligning",startAlignment).putInt("blur",strength).apply();
            Wallpaper.invalidate(id);PlayerWidget.configure(this);
            setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));finish();
        }catch(Exception e){notice("Could not save widget. Please try again.");}
    }
    @Override public void onDestroy(){
        if(isFinishing() && temporaryWall!=null)temporaryWall.delete();
        super.onDestroy();
    }
}
