package app.pulse.totp;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.google.zxing.PlanarYUVLuminanceSource;
import java.util.concurrent.*;

@SuppressWarnings("deprecation")
public final class ScannerActivity extends Activity implements SurfaceHolder.Callback {
    private final ExecutorService decoder=Executors.newSingleThreadExecutor();
    private Camera camera;
    private SurfaceView preview;
    private boolean active;
    private TextView hint;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout layout=new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);layout.setGravity(Gravity.CENTER);
        layout.setBackgroundColor(0xff0b1016);
        layout.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
        });
        hint=new TextView(this);hint.setText("请将 2FA 二维码放在画面中央");
        hint.setTextSize(17);hint.setTextColor(Color.WHITE);hint.setGravity(Gravity.CENTER);
        layout.addView(hint,-1,-2);
        FrameLayout area=new FrameLayout(this);
        layout.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        preview=new SurfaceView(this);
        area.addView(preview,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        preview.getHolder().addCallback(this);
        Button cancel=new Button(this);cancel.setText("取消扫码");cancel.setOnClickListener(v->finish());
        layout.addView(cancel,-1,-2);setContentView(layout);
    }
    @Override protected void onResume(){super.onResume();active=true;start();}
    @Override protected void onPause(){active=false;stop();super.onPause();}
    @Override protected void onDestroy(){decoder.shutdownNow();super.onDestroy();}
    public void surfaceCreated(SurfaceHolder holder){start();}
    public void surfaceDestroyed(SurfaceHolder holder){stop();}
    public void surfaceChanged(SurfaceHolder h,int fmt,int w,int height){start();}
    private void stop(){
        Camera old=camera;camera=null;
        if(old!=null)old.release();
    }
    private void start(){
        if(!active||camera!=null||!preview.getHolder().getSurface().isValid()||preview.getWidth()==0)return;
        try{
            int id=0;Camera.CameraInfo info=new Camera.CameraInfo();
            for(;id<Camera.getNumberOfCameras();id++){
                Camera.getCameraInfo(id,info);
                if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK)break;
            }
            if(id==Camera.getNumberOfCameras()){id=0;Camera.getCameraInfo(id,info);}
            camera=Camera.open(id);
            int rotation=getWindowManager().getDefaultDisplay().getRotation()*90;
            int angle=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT?
                (720-info.orientation-rotation)%360:(info.orientation-rotation+360)%360;
            camera.setDisplayOrientation(angle);
            Camera.Parameters p=camera.getParameters();
            Camera.Size best=p.getPreviewSize();
            for(Camera.Size size:p.getSupportedPreviewSizes())
                if(Math.abs(size.width-1280)<Math.abs(best.width-1280))best=size;
            p.setPreviewSize(best.width,best.height);p.setPreviewFormat(ImageFormat.NV21);
            if(p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(p);
            int w=angle%180==0?best.width:best.height,h=angle%180==0?best.height:best.width;
            View area=(View)preview.getParent();
            float scale=Math.min(area.getWidth()/(float)w,area.getHeight()/(float)h);
            preview.setLayoutParams(new FrameLayout.LayoutParams(Math.round(w*scale),Math.round(h*scale),Gravity.CENTER));
            camera.setPreviewDisplay(preview.getHolder());camera.startPreview();request(camera);
        }catch(Exception ex){stop();Toast.makeText(this,"相机不可用，请尝试从相册导入",Toast.LENGTH_LONG).show();finish();}
    }
    private void request(Camera session){
        if(!active||session!=camera||isFinishing())return;
        session.setOneShotPreviewCallback((bytes,c)->{
            if(c!=camera||bytes==null||decoder.isShutdown())return;
            Camera.Size size=c.getParameters().getPreviewSize();
            decoder.execute(()->{
                String text=Qr.decode(new PlanarYUVLuminanceSource(bytes,size.width,size.height,0,0,size.width,size.height,false));
                runOnUiThread(()->{
                    if(camera!=session||!active)return;
                    if(Qr.supported(text)){
                        setResult(RESULT_OK,new Intent().putExtra("totp",text));finish();return;
                    }
                    if(text!=null)hint.setText("仅支持单个 TOTP 绑定二维码");
                    preview.postDelayed(()->request(session),180);
                });
            });
        });
    }
}
