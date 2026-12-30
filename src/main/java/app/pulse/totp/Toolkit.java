package app.pulse.totp;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.google.zxing.RGBLuminanceSource;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class Toolkit {
    static final int CAMERA=201,PHOTO=202,EXPORT=203,RESTORE=204,TEXT=205;
    final MainActivity a;
    Toolkit(MainActivity activity){a=activity;}

    private LinearLayout form(){
        LinearLayout l=a.column();int pad=a.dp(18);l.setPadding(pad,a.dp(8),pad,a.dp(10));return l;
    }
    private AlertDialog panel(String title,LinearLayout l,String ok){
        ScrollView scroll=new ScrollView(a);scroll.addView(l);
        AlertDialog d=new AlertDialog.Builder(a).setTitle(title).setView(scroll)
            .setNegativeButton("取消",null).setPositiveButton(ok,null).create();
        a.showPanel(d);return d;
    }
    private void hint(LinearLayout l,String text){
        a.label(l,text,14,a.SOFT,8).setLineSpacing(a.dp(4),1);
    }
    private void pair(LinearLayout l,String left,String right,Runnable first,Runnable second){
        LinearLayout bar=a.line(l,10);
        a.chip(bar,left,false,v->first.run());
        a.chip(bar,right,false,v->second.run());
    }
    void open(){
        LinearLayout l=form();
        a.label(l,"添加与导入",14,a.SOFT,4);
        AlertDialog d=panel("工具箱",l,"完成");
        pair(l,"相机扫码","相册识别",()->{d.dismiss();camera();},()->{d.dismiss();pick(PHOTO,"image/*");});
        pair(l,"批量导入","密码生成器",()->{d.dismiss();bulk("");},()->{d.dismiss();generator(null);});
        a.label(l,"数据迁移",14,a.SOFT,18);
        pair(l,"加密备份","恢复备份",()->{
            if(a.locked||a.accounts.isEmpty()){a.message("没有可备份的记录");return;}
            d.dismiss();passphrase(null,true);
        },()->{d.dismiss();pick(RESTORE,"*/*");});
        hint(l,"备份含密码和密钥。请妥善保存备份密码，忘记后无法恢复。");
        Switch compact=new Switch(a);
        compact.setText("紧凑模式");compact.setTextColor(a.WHITE);compact.setTextSize(16);
        compact.setChecked(a.compact);a.add(l,compact,12,48);
        compact.setOnCheckedChangeListener((v,on)->{
            a.compact=on;a.getSharedPreferences("appearance",0).edit().putBoolean("compact",on).apply();
            a.renderBook();
        });
        d.getButton(-1).setOnClickListener(v->d.dismiss());
    }
    private void camera(){
        if(a.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
            a.requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA);
        else a.startActivityForResult(new Intent(a,ScannerActivity.class),CAMERA);
    }
    void permission(int[] grants){
        if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)camera();
        else a.message("相机权限未开启，仍可从相册识别");
    }
    private void pick(int request,String mime){
        Intent i=new Intent(request==EXPORT?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE).setType(mime);
        if(request==EXPORT)i.putExtra(Intent.EXTRA_TITLE,"Pulse2FA-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date())+".p2fa");
        try{a.startActivityForResult(i,request);}
        catch(ActivityNotFoundException ex){if(request==EXPORT)cancelExport();a.message("系统文件选择器不可用");}
    }
    void receive(int request,Intent data){
        if(request==CAMERA){scanned(data.getStringExtra("totp"));return;}
        Uri uri=data.getData();
        if(uri==null||!"content".equals(uri.getScheme())){a.message("请选择有效文件");return;}
        if(request==EXPORT)writeExport(uri);
        else if(request==RESTORE)passphrase(uri,false);
        else if(request==PHOTO)run("正在本机识别…",()->photo(uri),this::scanned,"无法识别图片，请换一张清晰的二维码截图");
        else if(request==TEXT)run("读取文本…",()->StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(read(uri,1024*1024))).toString(),this::bulk,"请使用不超过 1 MB 的 UTF-8 文本文件");
    }
    private byte[] read(Uri uri,int size) throws IOException {
        try(InputStream stream=a.getContentResolver().openInputStream(uri)){return Transfer.read(stream,size);}
    }
    private String photo(Uri uri) throws Exception {
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        try(InputStream in=a.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opt);}
        if(opt.outWidth<1||opt.outHeight<1)throw new IOException();
        opt.inJustDecodeBounds=false;opt.inSampleSize=1;
        while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>2048)opt.inSampleSize*=2;
        opt.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap bitmap;
        try(InputStream in=a.getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in,null,opt);}
        if(bitmap==null)throw new IOException();
        int w=bitmap.getWidth(),h=bitmap.getHeight();
        int[] pixels=new int[w*h];
        bitmap.getPixels(pixels,0,w,0,0,w,h);bitmap.recycle();
        return Qr.decode(new RGBLuminanceSource(w,h,pixels));
    }
    private void scanned(String text){
        if(!Qr.supported(text)){a.message("未发现有效的单个 TOTP 绑定二维码");return;}
        a.edit(null,text);
    }
    private <T> void run(String title,Callable<T> job,Consumer<T> success,String error){
        AlertDialog wait=new AlertDialog.Builder(a).setMessage(title).setCancelable(false).show();
        wait.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        new Thread(()->{
            try{
                T value=job.call();
                a.runOnUiThread(()->{
                    if(!a.isDestroyed()&&!a.isFinishing()){wait.dismiss();success.accept(value);}
                });
            }catch(Exception ex){
                a.runOnUiThread(()->{
                    if(!a.isDestroyed()&&!a.isFinishing()){wait.dismiss();a.message(error);}
                });
            }
        },"pulse-file").start();
    }
    private File pendingFile(){return new File(a.getCacheDir(),"export.p2fa");}
    void cancelExport(){pendingFile().delete();}
    private void writeExport(Uri uri){
        run("正在写入并核对备份…",()->{
            try{
                byte[] bytes=java.nio.file.Files.readAllBytes(pendingFile().toPath());
                if(bytes.length<52)throw new IOException();
                try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException();
                    out.write(bytes);
                }
                if(!Arrays.equals(bytes,read(uri,Transfer.LIMIT)))throw new IOException();
                return true;
            }finally{cancelExport();}
        },ok->a.message("备份已写入并核对成功"),"写入或核对失败，请重新备份");
    }
    private void passphrase(Uri uri,boolean export){
        if(a.locked||export&&a.accounts.isEmpty()){a.message("当前记事簿不可用");return;}
        LinearLayout l=form();
        hint(l,export?"将导出 "+a.accounts.size()+" 条记录，包括密码、密钥、标签、备注和置顶状态。请使用独立密码并妥善保管。":"请输入创建备份时使用的密码。恢复前可预览，已有记录不会被覆盖。");
        EditText pass=a.field(l,"备份密码（至少 10 位）","",false);
        pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        pass.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        EditText repeat=export?a.field(l,"再次输入备份密码","",false):null;
        if(export){repeat.setInputType(pass.getInputType());repeat.setTransformationMethod(pass.getTransformationMethod());}
        CheckBox reveal=new CheckBox(a);reveal.setText("显示备份密码");reveal.setTextColor(a.SOFT);
        a.add(l,reveal,6,44);
        reveal.setOnCheckedChangeListener((v,on)->{
            pass.setTransformationMethod(on?null:android.text.method.PasswordTransformationMethod.getInstance());
            if(repeat!=null)repeat.setTransformationMethod(pass.getTransformationMethod());
        });
        AlertDialog dialog=panel(export?"加密备份":"恢复备份",l,export?"开始备份":"解密预览");
        dialog.getButton(-1).setOnClickListener(v->{
            if(pass.length()<10||pass.length()>512){pass.setError("请输入 10 至 512 位密码");return;}
            if(export&&!TextUtils.equals(pass.getText(),repeat.getText())){repeat.setError("两次输入不一致");return;}
            char[] pwd=new char[pass.length()];pass.getText().getChars(0,pwd.length,pwd,0);
            pass.setText("");if(export)repeat.setText("");dialog.dismiss();
            List<Entry> snapshot=new ArrayList<>(a.accounts);
            if(export)run("正在加密备份…",()->{
                try{
                    byte[] bytes=Transfer.backup(snapshot,pwd);
                    java.nio.file.Files.write(pendingFile().toPath(),bytes);
                    return true;
                }finally{Arrays.fill(pwd,'\0');}
            },ok->pick(EXPORT,"application/octet-stream"),"加密失败，请检查存储空间后重试");
            else run("正在解密备份…",()->{
                try{
                    List<Entry> restored=Transfer.restore(read(uri,Transfer.LIMIT),pwd);
                    Transfer.Plan plan=new Transfer.Plan(snapshot);
                    for(Entry e:restored)plan.accept(e);
                    return plan;
                }finally{Arrays.fill(pwd,'\0');}
            },plan->preview(plan,null),"恢复失败，请核对密码和备份文件，原记录未改动");
        });
    }
    private void bulk(String value){
        LinearLayout l=form();
        hint(l,"每行一条，按「账号|密码|密钥|标签|备注」排列。也支持制表符、四个短横线或每行一个 otpauth://totp/ 链接。密码保留原样，不要在分隔符旁加空格。");
        EditText input=a.field(l,"账号|密码|密钥|标签|备注",value,true);
        input.setMinLines(4);input.setMaxLines(8);input.setGravity(Gravity.TOP);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        AlertDialog dialog=panel("批量导入",l,"预览");
        pair(l,"粘贴文本","选择文件",()->a.paste(input),()->{dialog.dismiss();pick(TEXT,"*/*");});
        dialog.getButton(-1).setOnClickListener(v->{
            if(input.length()==0||input.length()>1048576){input.setError("请输入不超过 1 MB 的文本");return;}
            String raw=input.getText().toString();
            List<Entry> existing=new ArrayList<>(a.accounts);
            run("正在检查导入内容…",()->{
                Transfer.Plan plan=new Transfer.Plan(existing);plan.parseLines(raw);return plan;
            },plan->preview(plan,dialog),"请检查格式，每批最多 2000 行");
        });
    }
    private void preview(Transfer.Plan plan,AlertDialog previous){
        LinearLayout l=form();
        a.label(l,"可新增 "+plan.add.size()+" 条 · 重复跳过 "+plan.duplicates+" 条",16,a.WHITE,6);
        if(plan.conflicts>0)hint(l,"有 "+plan.conflicts+" 条同名但内容不同，确认后将同时保留。");
        if(!plan.errors.isEmpty())a.label(l,"以下行格式有误，将跳过（共 "+plan.errors.size()+" 行）\n"+
            plan.errors.subList(0,Math.min(20,plan.errors.size())),14,a.WARN,12);
        for(int i=0;i<Math.min(12,plan.add.size());i++){
            Entry e=plan.add.get(i);
            a.label(l,e.name+(e.secret.isEmpty()?"":"   ·   2FA"),15,a.WHITE,10).setMaxLines(2);
        }
        if(plan.add.size()>12)hint(l,"仅展示前 12 条");
        AlertDialog dialog=panel("导入预览",l,"确认导入");
        dialog.getButton(-1).setEnabled(!a.locked&&!plan.add.isEmpty());
        dialog.getButton(-1).setOnClickListener(v->{
            List<Entry> next=new ArrayList<>(a.accounts);next.addAll(plan.add);
            if(a.persist(next,false)){
                if(previous!=null)previous.dismiss();
                dialog.dismiss();a.message("已导入 "+plan.add.size()+" 条记录");
            }
        });
    }
    void generator(EditText target){
        LinearLayout l=form();
        TextView value=a.label(l,"",19,a.GREEN,4);
        value.setTypeface(Typeface.MONOSPACE);value.setTextIsSelectable(true);value.setMinLines(2);
        TextView count=a.label(l,"",15,a.WHITE,8);
        SeekBar length=new SeekBar(a);length.setMin(8);length.setMax(64);length.setProgress(20);
        a.add(l,length,2,42);
        CheckBox[] checks=new CheckBox[4];
        String[] names={"小写字母","大写字母","数字","特殊字符"};
        for(int i=0;i<4;i++){
            checks[i]=new CheckBox(a);checks[i].setText(names[i]);checks[i].setTextColor(a.WHITE);
            checks[i].setChecked(true);a.add(l,checks[i],0,42);
        }
        Runnable generate=()->{
            count.setText("密码长度   "+length.getProgress());
            int mask=0;
            for(int i=0;i<4;i++)if(checks[i].isChecked())mask|=1<<i;
            value.setText(mask==0?"":Transfer.generate(length.getProgress(),mask));
            if(mask==0)a.message("请至少选择一类字符");
        };
        for(CheckBox check:checks)check.setOnCheckedChangeListener((b,on)->generate.run());
        length.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int n,boolean user){generate.run();}
        });
        generate.run();
        pair(l,"换一个","复制密码",generate,()->a.copy(value.getText().toString(),"密码"));
        AlertDialog d=panel("密码生成器",l,target==null?"完成":"填入密码");
        d.getButton(-1).setOnClickListener(v->{
            if(target!=null){
                if(value.length()==0){a.message("请至少选择一类字符");return;}
                target.setText(value.getText().toString());
            }
            d.dismiss();
        });
    }
}
