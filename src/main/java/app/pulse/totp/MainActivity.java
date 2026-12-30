package app.pulse.totp;

import android.app.Activity;
import android.app.AlertDialog;
import java.util.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

public class MainActivity extends Activity {
    static final int BG=0xff0b121c, PANEL=0xff172536, WHITE=0xfff3f7ff,
        SOFT=0xffabc0d4, GREEN=0xff67efc6, INK=0xff09271f;
    LinearLayout page;

    Updater updater;
    ScrollView root;
    LinearLayout rows;
    EditText search;
    LinearLayout tagsBar;
    HorizontalScrollView tagsScroll;
    String tagFilter="";
    TextView summary,clearFilter;
    Vault vault;
    boolean locked;
    List<Entry> accounts=new ArrayList<>();
    final List<LiveCode> clocks=new ArrayList<>();
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable timer=new Runnable(){
        public void run(){
            long now=System.currentTimeMillis();
            for(LiveCode c:clocks)c.update(now/1000);
            handler.postDelayed(this,1000-now%1000);
        }
    };
    @Override protected void onPause(){handler.removeCallbacks(timer);super.onPause();}
    @Override protected void onResume(){super.onResume();timer.run();updater.resume();}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable box(int color,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setCornerRadius(dp(radius)); d.setColor(color); return d;
    }
    void add(LinearLayout parent,View v,int top,int height){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,height<0?-2:dp(height));
        lp.topMargin=dp(top); parent.addView(v,lp);
    }
    TextView label(LinearLayout parent,String text,int size,int color,int top){
        TextView v=new TextView(this);
        v.setText(text); v.setTextSize(size); v.setTextColor(color);
        add(parent,v,top,-1);return v;
    }
    TextView button(LinearLayout parent,String title,int bg,int fg,View.OnClickListener listener){
        Button b=new Button(this);
        b.setText(title); b.setTextSize(16); b.setTextColor(fg); b.setBackground(box(bg,15));
        b.setMinHeight(dp(52)); b.setOnClickListener(listener);
        add(parent,b,16,-1); return b;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        root=new ScrollView(this);
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()); return i;
        });
        page=new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16),dp(14),dp(16),dp(30));
        root.addView(page);setContentView(root);
        LinearLayout header=line(page,0);
        TextView title=label(header,"瞬码  2FA",22,WHITE,0);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        TextView update=label(header,"检查更新",15,GREEN,0);
        update.setLayoutParams(new LinearLayout.LayoutParams(dp(94),dp(48)));
        update.setGravity(Gravity.CENTER);
        updater=new Updater(this,update);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setCompoundDrawablesWithIntrinsicBounds(R.drawable.icon,0,0,0);
        title.setCompoundDrawablePadding(dp(12));

        page.setFocusableInTouchMode(true);
        page.requestFocus();
        vault=new Vault(getNoBackupFilesDir().toPath());
        try{accounts=vault.load();}catch(Exception ex){locked=true;}
        LinearLayout actions=line(page,12);
        chip(actions,"＋ 添加账号",true,v->edit(null,""));
        chip(actions,"临时生成",false,v->temporary());
        search=field(page,"搜索账号、标签或备注","",false);
        tagsScroll=new HorizontalScrollView(this);
        tagsScroll.setHorizontalScrollBarEnabled(false);
        tagsBar=new LinearLayout(this);tagsScroll.addView(tagsBar);add(page,tagsScroll,10,-1);
        rebuildTags();
        LinearLayout counts=line(page,2);
        summary=label(counts,"",13,SOFT,0);
        summary.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        clearFilter=label(counts,"清除筛选",14,GREEN,0);
        clearFilter.setLayoutParams(new LinearLayout.LayoutParams(dp(80),dp(40)));
        clearFilter.setGravity(Gravity.CENTER);
        clearFilter.setOnClickListener(v->{
            tagFilter="";rebuildTags();search.setText("");page.requestFocus();
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        });
        rows=column();add(page,rows,0,-1);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){renderBook();}
        });
        renderBook();
        label(page,"点按动态码复制，长按账号名复制账号。数据仅保存在本机，卸载前请备份。",13,SOFT,20);
    }
    LinearLayout line(LinearLayout parent,int top){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        add(parent,row,top,-1);return row;
    }
    TextView chip(LinearLayout row,String title,boolean accent,View.OnClickListener click){
        TextView b=new TextView(this);
        b.setText(title);b.setTextSize(15);b.setTextColor(accent?INK:GREEN);
        b.setGravity(Gravity.CENTER);b.setBackground(box(accent?GREEN:PANEL,14));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(46),1);
        if(row.getChildCount()>0)lp.leftMargin=dp(8);
        row.addView(b,lp);return b;
    }
    void copy(String value,String what){copy(value,what,"");}
    void copy(String value,String what,String suffix){
        if(value.isEmpty()){message("内容为空");return;}
        ClipData clip=ClipData.newPlainText("2FA",value);
        PersistableBundle flags=new PersistableBundle();
        flags.putBoolean("android.content.extra.IS_SENSITIVE",true);
        clip.getDescription().setExtras(flags);
        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(clip);
        message(what+"已复制"+suffix);
    }
    void message(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void paste(EditText target){
        try{
            ClipData clip=getSystemService(android.content.ClipboardManager.class).getPrimaryClip();
            CharSequence text=clip==null||clip.getItemCount()==0?null:clip.getItemAt(0).getText();
            if(text!=null && text.length()>0){
                target.setText(text.toString());
                target.setSelection(target.length());target.setError(null);
                return;
            }
        }catch(SecurityException ignored){}
        message("未读取到文本，请复制后重试或长按输入框粘贴");
    }
    EditText field(LinearLayout parent,String hint,String value,boolean multi){
        EditText f=new EditText(this);
        f.setSingleLine(!multi);f.setTextSize(15);f.setHint(hint);f.setHintTextColor(SOFT);
        f.setTextColor(WHITE);f.setSaveEnabled(false);f.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        f.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        f.setBackground(box(PANEL,12));f.setPadding(dp(12),dp(14),dp(12),dp(14));
        f.setText(value);add(parent,f,10,-1);return f;
    }
    LinearLayout column(){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;
    }

    class Ring extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        int left,period;
        Ring(){super(MainActivity.this);}
        @Override protected void onDraw(Canvas canvas){
            int w=getWidth(),h=getHeight(),d=dp(3);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d);p.setColor(0xff32485b);
            canvas.drawOval(d,d,w-d,h-d,p);
            p.setColor(left<=5?0xffffba81:GREEN);
            canvas.drawArc(d,d,w-d,h-d,-90,360f*left/period,false,p);
            p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(dp(left>999?11:15));
            canvas.drawText(Integer.toString(left),w/2f,h/2f-(p.ascent()+p.descent())/2,p);
        }
    }
    class LiveCode {
        final Totp t;
        final Ring ring=new Ring();
        final TextView number;
        long counter=-1;
        LiveCode(LinearLayout parent,Totp totp){
            t=totp;
            LinearLayout row=line(parent,2);
            number=label(row,"",36,GREEN,0);
            number.setLayoutParams(new LinearLayout.LayoutParams(0,dp(58),1));
            number.setGravity(Gravity.CENTER_VERTICAL);
            number.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
            number.setMaxLines(1);
            number.setAutoSizeTextTypeUniformWithConfiguration(12,36,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            row.addView(ring,dp(44),dp(44));
            row.setOnClickListener(v->{
                long now=System.currentTimeMillis()/1000;
                update(now);
                copy(t.code(now),"验证码",ring.left<=5?"，剩余 "+ring.left+" 秒":"");
                number.setAlpha(0.48f);
                number.animate().alpha(1f).setDuration(280).start();
            });
            update(System.currentTimeMillis()/1000);
            clocks.add(this);
        }
        void update(long sec){
            ring.period=t.period;ring.left=t.period-(int)(sec%t.period);ring.invalidate();
            ring.setContentDescription(ring.left+" 秒后刷新");
            number.setTextColor(ring.left<=5?0xffffba81:GREEN);
            if(counter!=sec/t.period){
                counter=sec/t.period;
                String raw=t.code(sec);
                number.setText(raw.substring(0,t.digits/2)+" "+raw.substring(t.digits/2));
            }
        }
    }
    void rebuildTags(){
        Set<String> tags=new LinkedHashSet<>();
        for(Entry e:accounts)tags.addAll(e.tagSet());
        if(!tags.contains(tagFilter))tagFilter="";
        tagsScroll.setVisibility(tags.isEmpty()?View.GONE:View.VISIBLE);
        tagsBar.removeAllViews();
        addTag("");
        for(String tag:tags)addTag(tag);
        if(tagFilter.isEmpty())tagsScroll.scrollTo(0,0);
    }
    void addTag(String tag){
        TextView t=new TextView(this);
        t.setText(tag.isEmpty()?"全部":"# "+tag);
        t.setSingleLine(true);t.setMaxWidth(dp(210));t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);t.setPadding(dp(16),0,dp(16),0);t.setTextSize(14);
        boolean active=tag.equals(tagFilter);
        t.setTextColor(active?INK:SOFT);t.setBackground(box(active?GREEN:PANEL,22));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(42));
        lp.rightMargin=dp(8);tagsBar.addView(t,lp);
        t.setOnClickListener(v->{
            tagFilter=active?"":tag;
            rebuildTags();renderBook();
            page.requestFocus();
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        });
    }
    void renderBook(){
        rows.removeAllViews();clocks.clear();
        if(locked){label(rows,"无法解密记事簿，已暂停写入以保护原数据。",15,SOFT,12);return;}
        String query=search.getText().toString();
        List<Entry> visible=Entry.visible(accounts,query,tagFilter);
        boolean filtering=!tagFilter.isEmpty()||!query.isEmpty();
        summary.setText(filtering?"匹配 "+visible.size()+" / "+accounts.size()+" 个账号":"共 "+accounts.size()+" 个账号");
        clearFilter.setVisibility(filtering?View.VISIBLE:View.INVISIBLE);
        for(Entry e:visible){
            boolean withCode=!e.secret.isEmpty();
            LinearLayout item=column();item.setBackground(box(PANEL,18));
            item.setPadding(dp(16),dp(8),dp(14),dp(10));add(rows,item,rows.getChildCount()==0?0:12,-1);
            LinearLayout head=line(item,0);
            TextView name=label(head,e.name,17,WHITE,0);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);
            TextView pin=label(head,e.pinned?"★":"☆",24,e.pinned?0xffffcc70:SOFT,0);
            pin.setLayoutParams(new LinearLayout.LayoutParams(dp(44),dp(46)));
            pin.setGravity(Gravity.CENTER);
            pin.setContentDescription(e.pinned?"取消置顶":"置顶账号");
            pin.setOnClickListener(v->{
                if(commit(e,e.togglePin(),true))message(e.pinned?"已取消置顶":"已置顶");
            });
            TextView more=label(head,"详情 ›",14,SOFT,0);
            more.setGravity(Gravity.CENTER);
            more.setLayoutParams(new LinearLayout.LayoutParams(dp(60),dp(44)));
            head.setOnClickListener(v->edit(e,""));
            head.setOnLongClickListener(v->{copy(e.name,"账号");return true;});
            if(!e.tags.isEmpty())label(item,"# "+e.tags.replaceAll("[，,、\\s]+","   # "),13,SOFT,0).setMaxLines(2);
            if(withCode){
                try{new LiveCode(item,new Totp(e.secret));}
                catch(Exception ex){label(item,"请在详情中检查密钥",14,SOFT,6);}
            }else label(item,"未设置动态码",14,SOFT,4);
        }
        if(rows.getChildCount()==0)label(rows,accounts.isEmpty()?"点击「添加账号」保存密钥，验证码会在这里自动刷新。":"没有匹配的账号",15,SOFT,24);
    }
    EditText sensitive(LinearLayout form,String title,String hint,String value){
        label(form,title,15,WHITE,16);
        EditText f=field(form,hint,value,false);
        f.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        f.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        LinearLayout actions=line(form,6);
        chip(actions,"粘贴",false,v->paste(f));
        chip(actions,"显示",false,v->{
            boolean showing=f.getTransformationMethod()==null;
            f.setTransformationMethod(showing?android.text.method.PasswordTransformationMethod.getInstance():null);
            f.setSelection(f.length());((TextView)v).setText(showing?"显示":"隐藏");
        });
        chip(actions,"复制",false,v->copy(f.getText().toString(),title));
        return f;
    }
    void temporary(){
        LinearLayout form=column();form.setPadding(dp(18),0,dp(18),dp(12));
        EditText key=sensitive(form,"2FA 密钥","密钥或 otpauth 链接","");
        LinearLayout result=column();add(form,result,8,-1);
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("临时生成").setView(scroll)
            .setNegativeButton("关闭",null).setPositiveButton("生成",null).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LiveCode[] temp=new LiveCode[1];
        d.setOnDismissListener(v->clocks.remove(temp[0]));
        d.show();
        d.getButton(-1).setOnClickListener(v->{
            result.removeAllViews();clocks.remove(temp[0]);
            String value=key.getText().toString().trim();
            try{
                if(value.length()>4096)throw new IllegalArgumentException();
                temp[0]=new LiveCode(result,new Totp(value));
            }catch(Exception ex){key.setError("请检查密钥");return;}
            key.getText().clear();
            button(result,"存入记事簿",GREEN,INK,b->{d.dismiss();edit(null,value);});
        });
    }
    boolean commit(Entry old,Entry replacement){
        return commit(old,replacement,false);
    }
    boolean commit(Entry old,Entry replacement,boolean keepFilters){
        List<Entry> next=new ArrayList<>(accounts);
        if(old==null)next.add(0,replacement);
        else if(replacement==null)next.remove(old);
        else next.set(next.indexOf(old),replacement);
        try{vault.save(next);}catch(Exception ex){message("写入失败，原记录未更改");return false;}
        accounts=next;
        page.requestFocus();
        if(keepFilters)renderBook();
        else{tagFilter="";rebuildTags();search.setText("");}
        root.post(()->root.scrollTo(0,0));return true;
    }
    void edit(Entry old,String pending){
        if(locked){message("记事簿无法读取");return;}
        boolean fresh=old==null;
        ScrollView scroll=new ScrollView(this);
        LinearLayout form=column();scroll.addView(form);form.setPadding(dp(18),dp(12),dp(18),dp(12));

        label(form,"账号",15,WHITE,0);
        EditText name=field(form,"账号名称或邮箱（必填）",fresh?"":old.name,false);
        EditText password=sensitive(form,"密码","选填",fresh?"":old.password);
        EditText key=sensitive(form,"2FA 密钥","密钥或 otpauth 链接（选填）",fresh?pending:old.secret);
        label(form,"标签",15,WHITE,16);
        EditText tags=field(form,"空格或逗号分隔",fresh?"":old.tags,false);
        label(form,"备注",15,WHITE,16);
        EditText note=field(form,"选填",fresh?"":old.note,true);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(fresh?"添加账号":"账号详情")
            .setView(scroll).setPositiveButton("保存",null).setNegativeButton("取消",null)
            .setNeutralButton(fresh?null:"删除",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{
            String title=name.getText().toString().trim(), tag=tags.getText().toString().trim(),
                memo=note.getText().toString().trim(), secret=key.getText().toString().trim();
            if(title.isEmpty()){name.setError("请输入账号名称");return;}
            if(title.length()>256||tag.length()>512||memo.length()>8000){message("账号、标签或备注过长");return;}
            if(password.length()>4096){password.setError("密码过长");return;}
            if(!secret.isEmpty()){
                try{if(secret.length()>4096)throw new IllegalArgumentException();new Totp(secret);}
                catch(Exception ex){key.setError("密钥或 TOTP 链接无效");return;}
            }
            Entry entry=new Entry(title,tag,memo,secret,password.getText().toString(),!fresh && old.pinned);
            Runnable save=()->{if(commit(old,entry)){
                dialog.dismiss();

                message("账号已保存");
            }};
            if(!fresh && ((!old.secret.isEmpty() && entry.secret.isEmpty()) ||
                           (!old.password.isEmpty() && entry.password.isEmpty()))){
                new AlertDialog.Builder(this).setTitle("确认清空？")
                    .setMessage("已清空的密码或密钥将从本机删除，无法恢复。")
                    .setNegativeButton("取消",null).setPositiveButton("确认保存",(d,i)->save.run()).show();
            }else save.run();
        });
        if(!fresh)dialog.getButton(-3).setOnClickListener(v->new AlertDialog.Builder(this)
            .setTitle("删除这条账号记录？").setMessage("密码、标签、备注及保存的密钥将一并删除，无法恢复。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(d,i)->{
                if(commit(old,null))dialog.dismiss();
            }).show());
    }
}
