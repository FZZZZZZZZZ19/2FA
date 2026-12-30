package app.pulse.totp;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.TextView;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import org.json.*;

final class Updater {
    private final MainActivity activity;
    private final TextView button;
    private Release pending;
    private final PackageManager pm;
    Updater(MainActivity activity,TextView button){
        this.activity=activity;this.button=button;pm=activity.getPackageManager();
        button.setOnClickListener(v->check());
    }
    private void open(Intent intent){
        try{activity.startActivity(intent);}
        catch(ActivityNotFoundException|SecurityException ex){activity.message("系统无法打开，请前往 GitHub Releases 手动更新");}
    }
    private void page(){open(new Intent(Intent.ACTION_VIEW,Uri.parse(Release.PAGE)));}
    private void busy(String text){button.setEnabled(false);button.setText(text);}
    private void done(Runnable action){
        activity.runOnUiThread(()->{
            if(activity.isDestroyed()||activity.isFinishing())return;
            button.setText("检查更新");button.setEnabled(true);action.run();
        });
    }
    private void failure(String reason){
        done(()->new AlertDialog.Builder(activity).setTitle("更新未完成").setMessage(reason)
                .setNegativeButton("关闭",null).setPositiveButton("打开发布页",(d,i)->page()).show());
    }
    private void check(){
        busy("检查中…");
        new Thread(()->{
            try{
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                Release.fetch(Release.API,bytes,1048576);
                JSONObject data=new JSONObject(bytes.toString("UTF-8"));
                String tag=data.getString("tag_name");
                if(!tag.startsWith("v")||data.getBoolean("draft")||data.getBoolean("prerelease"))
                    throw new IllegalArgumentException();
                String version=tag.substring(1);
                String current=pm.getPackageInfo(activity.getPackageName(),0).versionName;
                if(Release.number(version)<=Release.number(current)){
                    done(()->activity.message("当前已是最新版本 v"+current));return;
                }
                JSONArray assets=data.getJSONArray("assets");
                for(int i=0;i<assets.length();i++){
                    JSONObject asset=assets.getJSONObject(i);
                    if(!asset.getString("name").equals("Pulse2FA-"+version+".apk"))continue;
                    Release release=new Release(version,asset.getString("browser_download_url"),
                            asset.getLong("size"),asset.getString("digest"));
                    done(()->new AlertDialog.Builder(activity).setTitle("发现新版本 "+tag)
                        .setMessage("当前版本 v"+current+"，从 GitHub 直接下载 "+((release.size+1023)/1024)+" KB。安装前将进行校验。")
                        .setNeutralButton("发布说明",(d,j)->page()).setNegativeButton("稍后",null)
                        .setPositiveButton("下载更新",(d,j)->download(release)).show());
                    return;
                }
                failure("发布页暂无匹配的安装包。");
            }catch(Exception ex){failure("无法读取 GitHub 最新正式版，请检查网络或稍后重试。");}
        },"check-release").start();
    }
    private static android.content.pm.Signature[] signatures(PackageInfo info){
        return Build.VERSION.SDK_INT>=28?info.signingInfo.getApkContentsSigners():info.signatures;
    }
    private void verifyPackage(File apk,Release release) throws Exception {
        release.verify(apk);
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo installed=pm.getPackageInfo(activity.getPackageName(),flags);
        PackageInfo candidate=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags);
        if(candidate==null||!installed.packageName.equals(candidate.packageName)||
            !release.version.equals(candidate.versionName)||candidate.versionCode<=installed.versionCode||
            signatures(installed).length!=1||!Arrays.equals(signatures(installed),signatures(candidate)))
            throw new SecurityException();
    }
    private void download(Release release){
        busy("下载中…");
        new Thread(()->{
            File temp=null;
            try{
                temp=File.createTempFile("release-",".apk",activity.getCacheDir());
                try(FileOutputStream out=new FileOutputStream(temp)){Release.fetch(release.url,out,release.size);}
                verifyPackage(temp,release);
                Files.move(temp.toPath(),UpdateProvider.apk(activity).toPath(),
                    StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                done(()->install(release));
            }catch(SecurityException ex){failure("安装包校验失败，已停止安装。");}
            catch(Exception ex){failure("无法下载或验证安装包，请检查网络和剩余空间。");}
            finally{if(temp!=null)temp.delete();}
        },"download-release").start();
    }
    void resume(){
        if(pending==null)return;
        Release release=pending;pending=null;
        if(pm.canRequestPackageInstalls())install(release);
        else activity.message("未获得安装权限，可从发布页手动安装");
    }
    private void install(Release release){
        if(!pm.canRequestPackageInstalls()){
            new AlertDialog.Builder(activity).setTitle("允许安装更新")
                .setMessage("安装包已校验。请在系统设置中允许瞬码安装应用，返回后确认更新。")
                .setNegativeButton("取消",null).setPositiveButton("去设置",(d,i)->{
                    pending=release;
                    open(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));
                }).show();
            return;
        }
        open(new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateProvider.URI,UpdateProvider.MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }
}
