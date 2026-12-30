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
    boolean light,compact;
    final Toolkit toolkit=new Toolkit(this);
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==Toolkit.EXPORT&&result!=RESULT_OK)toolkit.cancelExport();
        if(result==RESULT_OK&&data!=null&&request>=Toolkit.CAMERA&&request<=Toolkit.TEXT)
            toolkit.receive(request,data);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==Toolkit.CAMERA)toolkit.permission(results);
    }
    int BG=0xff0b1016, PANEL=0xff151d27, WHITE=0xfff3f7fb,
        SOFT=0xffa4b2c1, GREEN=0xff66e7c2, INK=0xff072a22,
        BORDER=0xff273342, TINT=0xff153932, WARN=0xffffb677, FIELD=0xff121a23;

    void configureTheme(){
        light=getSharedPreferences("appearance",MODE_PRIVATE).getBoolean("light",false);
        setTheme(light?R.style.PulseDay:R.style.PulseNight);
        if(light){
            BG=0xfff1f5f6; PANEL=0xffffffff; WHITE=0xff172532;
            SOFT=0xff536677; GREEN=0xff006c57; INK=0xffffffff;
            BORDER=0xffdbe4e8; TINT=0xffd7f4ea; WARN=0xffa24508; FIELD=0xffe8eff1;
        }
    }
    android.graphics.drawable.Drawable glyph(int id,int color,int size){
        android.graphics.drawable.Drawable icon=getDrawable(id).mutate();
        icon.setBounds(0,0,dp(size),dp(size));icon.setTint(color);return icon;
    }
    void leading(TextView text,int id,int color,int size){
        text.setCompoundDrawables(glyph(id,color,size),null,null,null);
        text.setCompoundDrawablePadding(dp(8));
    }
    GradientDrawable surface(int bg,int stroke,int radius){
        GradientDrawable d=box(bg,radius);
        d.setStroke(Math.max(1,dp(1)),stroke);return d;
    }
    android.graphics.drawable.RippleDrawable press(int color,int radius){
        return new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(light?0x20006c57:0x26ffffff),
            box(color,radius),box(Color.WHITE,radius));
    }
    ImageView iconView(LinearLayout row,int id,int tint,int size,int width){
        ImageView image=new ImageView(this);
        image.setImageDrawable(glyph(id,tint,size));image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad=dp((width-size)/2);
        image.setPadding(pad,pad,pad,pad);
        row.addView(image,dp(width),dp(width));return image;
    }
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
    // Retain the current filter in memory only across theme and orientation changes.
    @Override public Object onRetainNonConfigurationInstance(){
        return new String[]{tagFilter,search.getText().toString(),Integer.toString(root.getScrollY())};
    }
    @Override public void onCreate(Bundle state){
        configureTheme();
        compact=getSharedPreferences("appearance",MODE_PRIVATE).getBoolean("compact",false);
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout shell=column();
        shell.setBackgroundColor(BG);
        if(light)getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        shell.setOnApplyWindowInsetsListener((v,i)->{
            int gutter=Math.max(0,(getResources().getDisplayMetrics().widthPixels-dp(620))/2);
            v.setPadding(gutter+i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                gutter+i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
        });
        root=new ScrollView(this);
        root.setVerticalScrollBarEnabled(false);
        shell.addView(root,new LinearLayout.LayoutParams(-1,0,1));
        page=column();
        page.setPadding(dp(18),dp(10),dp(18),dp(22));
        root.addView(page);setContentView(shell);
        LinearLayout header=line(page,0);
        TextView title=label(header,"瞬码",23,WHITE,0);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        title.setMaxLines(1);
        title.setAutoSizeTextTypeUniformWithConfiguration(14,23,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        android.graphics.drawable.Drawable logo=getDrawable(R.drawable.icon);
        logo.setBounds(0,0,dp(34),dp(34));
        title.setCompoundDrawables(logo,null,null,null);
        title.setCompoundDrawablePadding(dp(10));
        TextView tools=label(header,"工具箱",14,GREEN,0);
        tools.setGravity(Gravity.CENTER);tools.setTypeface(Typeface.DEFAULT_BOLD);
        tools.setLayoutParams(new LinearLayout.LayoutParams(dp(64),dp(44)));
        tools.setBackground(press(TINT,14));tools.setOnClickListener(v->toolkit.open());
        ImageView theme=iconView(header,light?R.drawable.ic_moon:R.drawable.ic_sun,SOFT,22,48);
        theme.setBackground(press(Color.TRANSPARENT,24));
        theme.setContentDescription(light?"切换深色模式":"切换浅色模式");
        theme.setOnClickListener(v->{
            getSharedPreferences("appearance",MODE_PRIVATE).edit().putBoolean("light",!light).apply();
            recreate();
        });
        TextView update=label(header,"检查更新",13,SOFT,0);
        update.setMaxLines(1);
        update.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        update.setLayoutParams(new LinearLayout.LayoutParams(dp(getResources().getConfiguration().screenWidthDp>=380?94:68),dp(48)));
        update.setPadding(dp(8),0,dp(4),0);update.setGravity(Gravity.CENTER);
        if(getResources().getConfiguration().screenWidthDp>=380)leading(update,R.drawable.ic_refresh,SOFT,16);
        update.setBackground(press(Color.TRANSPARENT,16));
        updater=new Updater(this,update);

        page.setFocusableInTouchMode(true);
        page.requestFocus();
        vault=new Vault(getNoBackupFilesDir().toPath());
        try{accounts=vault.load();}catch(Exception ex){locked=true;}
        View divider=new View(this);divider.setBackgroundColor(BORDER);add(shell,divider,0,1);
        LinearLayout actions=line(shell,0);
        actions.setPadding(dp(18),dp(12),dp(18),dp(12));
        TextView quick=chip(actions,"临时生成",false,v->temporary());
        TextView create=chip(actions,"添加账号",true,v->edit(null,""));
        quick.setTypeface(Typeface.DEFAULT_BOLD);create.setTypeface(Typeface.DEFAULT_BOLD);
        quick.setBackground(press(TINT,16));create.setBackground(press(GREEN,16));
        quick.getLayoutParams().height=create.getLayoutParams().height=dp(52);
        actionIcon(quick,R.drawable.ic_bolt,GREEN);
        actionIcon(create,R.drawable.ic_plus,INK);
        if(getResources().getConfiguration().screenHeightDp<450){
            shell.removeView(divider);shell.removeView(actions);
            actions.setPadding(0,dp(10),0,0);page.addView(actions);
        }
        search=field(page,"搜索账号、标签或备注","",false);
        leading(search,R.drawable.ic_find,SOFT,20);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        search.setOnEditorActionListener((v,id,event)->{
            if(id!=EditorInfo.IME_ACTION_SEARCH)return false;
            page.requestFocus();
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);
            return true;
        });
        tagsScroll=new HorizontalScrollView(this);
        tagsScroll.setHorizontalScrollBarEnabled(false);
        tagsBar=new LinearLayout(this);tagsScroll.addView(tagsBar);add(page,tagsScroll,10,-1);
        String[] previous=(String[])getLastNonConfigurationInstance();
        if(previous!=null&&!accounts.isEmpty()){
            tagFilter=previous[0];search.setText(previous[1]);search.setSelection(search.length());
        }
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
        if(previous!=null)root.post(()->root.scrollTo(0,Integer.parseInt(previous[2])));
        TextView footer=label(page,"点按动态码复制，长按账号名复制账号。\n数据仅保存在本机，卸载前请备份。",12,SOFT,20);
        footer.setGravity(Gravity.CENTER);footer.setLineSpacing(dp(4),1);
    }
    void actionIcon(TextView text,int icon,int color){
        // Keep the icon and text together when the action bar stretches.
        text.setMaxLines(1);
        text.setAutoSizeTextTypeUniformWithConfiguration(11,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        text.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int pad=Math.max(0,(r-l-dp(32)-(int)Math.ceil(text.getPaint().measureText(text.getText().toString())))/2);
            if(text.getPaddingLeft()!=pad)text.setPadding(pad,0,pad,0);
        });
        leading(text,icon,color,20);
    }
    LinearLayout line(LinearLayout parent,int top){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        add(parent,row,top,-1);return row;
    }
    TextView chip(LinearLayout row,String title,boolean accent,View.OnClickListener click){
        TextView b=new TextView(this);
        b.setText(title);b.setTextSize(15);b.setTextColor(accent?INK:GREEN);
        b.setGravity(Gravity.CENTER);b.setBackground(press(accent?GREEN:TINT,13));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(46),1);
        if(row.getChildCount()>0)lp.leftMargin=dp(8);
        row.addView(b,lp);return b;
    }
    boolean copy(String value,String what){return copy(value,what,"");}
    boolean copy(String value,String what,String suffix){
        if(value.isEmpty()){message("内容为空");return false;}
        ClipData clip=ClipData.newPlainText("2FA",value);
        PersistableBundle flags=new PersistableBundle();
        flags.putBoolean("android.content.extra.IS_SENSITIVE",true);
        clip.getDescription().setExtras(flags);
        try{
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(clip);
        }catch(SecurityException denied){
            message("无法写入系统剪贴板");return false;
        }
        message(what+"已复制"+suffix);
        return true;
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
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},surface(FIELD,GREEN,15));
        states.addState(new int[]{},surface(FIELD,BORDER,15));
        f.setBackground(states);f.setPadding(dp(14),dp(13),dp(14),dp(13));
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
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(BORDER);
            canvas.drawOval(d,d,w-d,h-d,p);
            p.setColor(left<=5?WARN:GREEN);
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
            number.setLayoutParams(new LinearLayout.LayoutParams(0,dp(compact?46:58),1));
            number.setGravity(Gravity.CENTER_VERTICAL);
            number.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            number.setFontFeatureSettings("tnum");
            number.setLetterSpacing(0.045f);
            number.setMaxLines(1);
            number.setAutoSizeTextTypeUniformWithConfiguration(11,compact?26:36,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            ImageView copied=iconView(row,R.drawable.ic_duplicate,SOFT,19,44);
            Runnable restore=()->copied.setImageDrawable(glyph(R.drawable.ic_duplicate,SOFT,19));
            row.setBackground(press(Color.TRANSPARENT,12));
            if(compact)copied.setVisibility(View.GONE);
            int ringSize=dp(compact?34:40);
            row.addView(ring,ringSize,ringSize);
            row.setOnClickListener(v->{
                long now=System.currentTimeMillis()/1000;
                update(now);
                if(!copy(t.code(now),"验证码",ring.left<=5?"，剩余 "+ring.left+" 秒":""))return;
                copied.removeCallbacks(restore);
                copied.setImageDrawable(glyph(R.drawable.ic_check,GREEN,19));
                copied.postDelayed(restore,1300);
                number.setAlpha(0.55f);
                number.animate().alpha(1f).setDuration(280).start();
            });
            update(System.currentTimeMillis()/1000);
            clocks.add(this);
        }
        void update(long sec){
            ring.period=t.period;ring.left=t.period-(int)(sec%t.period);ring.invalidate();
            ring.setContentDescription(ring.left+" 秒后刷新");
            number.setTextColor(ring.left<=5?WARN:GREEN);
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
        t.setText(tag.isEmpty()?"全部":tag);
        t.setSingleLine(true);t.setMaxWidth(dp(210));t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);t.setPadding(dp(16),0,dp(16),0);t.setTextSize(14);
        boolean active=tag.equals(tagFilter);
        t.setTextColor(active?GREEN:SOFT);t.setBackground(press(active?TINT:PANEL,18));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(36));
        lp.rightMargin=dp(8);tagsBar.addView(t,lp);
        t.setOnClickListener(v->{
            tagFilter=active?"":tag;
            rebuildTags();renderBook();
            page.requestFocus();
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        });
    }
    void avatar(LinearLayout head,Entry entry){
        int[] palette=light?new int[]{0xff006b5a,0xff414fa2,0xff985026,0xff7a409c,0xff006690}
                           :new int[]{0xff78e3cb,0xffabbbff,0xffffba89,0xffd2a3fa,0xff83d6fa};
        int shade=palette[Math.floorMod(entry.name.hashCode(),palette.length)];
        int background=Color.argb(light?24:34,Color.red(shade),Color.green(shade),Color.blue(shade));
        String first=entry.name.isEmpty()?"?":entry.name.substring(0,entry.name.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT);
        TextView badge=label(head,first,17,shade,0);
        badge.setTypeface(Typeface.DEFAULT_BOLD);badge.setGravity(Gravity.CENTER);
        badge.setBackground(box(background,13));badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(40),dp(40));
        lp.rightMargin=dp(12);badge.setLayoutParams(lp);
    }
    void placeholder(boolean first){
        LinearLayout panel=column();
        panel.setPadding(dp(20),dp(26),dp(20),dp(30));
        panel.setBackground(surface(PANEL,BORDER,24));
        add(rows,panel,first?16:4,-1);
        FrameLayout seal=new FrameLayout(this);
        LinearLayout.LayoutParams sealSize=new LinearLayout.LayoutParams(dp(112),dp(112));
        sealSize.gravity=Gravity.CENTER_HORIZONTAL;panel.addView(seal,sealSize);
        for(int size:new int[]{110,84,60}){
            ImageView layer=new ImageView(this);
            if(size==60){
                if(first)layer.setImageResource(R.drawable.icon);
                else {layer.setImageDrawable(glyph(R.drawable.ic_find,GREEN,32));layer.setPadding(dp(12),dp(12),dp(12),dp(12));}
            }else layer.setBackground(surface(size==84?TINT:Color.TRANSPARENT,size==84?TINT:BORDER,60));
            seal.addView(layer,new FrameLayout.LayoutParams(dp(size),dp(size),Gravity.CENTER));
        }
        TextView h=label(panel,first?"添加第一个账号":"没有匹配的账号",20,WHITE,18);
        h.setGravity(Gravity.CENTER);h.setTypeface(Typeface.DEFAULT_BOLD);
        TextView tip=label(panel,first?"点击「添加账号」并填入 2FA 密钥，动态码会在这里自动刷新。":"试试其他关键词，或清除当前筛选。",14,SOFT,10);
        tip.setGravity(Gravity.CENTER);tip.setLineSpacing(dp(4),1);
    }
    void copyButton(LinearLayout row,String fieldName,java.util.function.Supplier<String> source){
        String title="复制"+fieldName;
        TextView button=chip(row,title,false,null);
        button.setTextSize(14);
        button.setMaxLines(1);
        button.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        Runnable reset=()->button.setText(title);
        button.setOnClickListener(v->{
            if(!copy(source.get(),fieldName))return;
            button.removeCallbacks(reset);
            button.setText("已复制");
            button.postDelayed(reset,1200);
        });
    }
    void renderBook(){
        rows.removeAllViews();clocks.clear();
        if(locked){clearFilter.setVisibility(View.GONE);search.setVisibility(View.GONE);label(rows,"无法解密记事簿，已暂停写入以保护原数据。",15,SOFT,12);return;}
        String query=search.getText().toString();
        List<Entry> visible=Entry.visible(accounts,query,tagFilter);
        boolean filtering=!tagFilter.isEmpty()||!query.isEmpty();
        summary.setText(filtering?"匹配 "+visible.size()+" / "+accounts.size()+" 个账号":"我的账号   "+accounts.size());
        summary.setTypeface(Typeface.DEFAULT_BOLD);
        ((View)summary.getParent()).setVisibility(accounts.isEmpty()?View.GONE:View.VISIBLE);
        search.setVisibility(accounts.isEmpty()?View.GONE:View.VISIBLE);
        clearFilter.setVisibility(filtering?View.VISIBLE:View.INVISIBLE);
        appendCards(visible,0);
        if(rows.getChildCount()==0)placeholder(accounts.isEmpty());
    }
    void appendCards(List<Entry> visible,int start){
        int end=Math.min(visible.size(),start+40);
        for(Entry e:visible.subList(start,end)){
            boolean withCode=!e.secret.isEmpty();
            LinearLayout item=column();
            item.setBackground(surface(PANEL,e.pinned?(light?0xff9dd8c7:0xff295047):BORDER,22));
            item.setPadding(dp(14),dp(compact?3:12),dp(12),dp(compact?4:10));
            add(rows,item,rows.getChildCount()==0?0:(compact?6:12),-1);
            LinearLayout head=line(item,0);
            head.setBackground(press(Color.TRANSPARENT,12));
            if(!compact)avatar(head,e);
            LinearLayout identity=column();
            head.addView(identity,new LinearLayout.LayoutParams(0,-2,1));
            TextView name=label(identity,e.name,16,WHITE,0);
            name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            name.setMaxLines(compact?1:2);name.setEllipsize(TextUtils.TruncateAt.END);
            if(!compact&&!e.tagSet().isEmpty()){
                TextView tags=label(identity,String.join("  ·  ",e.tagSet()),12,SOFT,2);
                tags.setMaxLines(1);tags.setEllipsize(TextUtils.TruncateAt.END);
            }
            int gold=light?0xffa56600:0xffffc76b;
            ImageView pin=iconView(head,e.pinned?R.drawable.ic_star_on:R.drawable.ic_star,e.pinned?gold:SOFT,20,48);
            pin.setBackground(press(Color.TRANSPARENT,24));
            pin.setContentDescription(e.pinned?"取消置顶":"置顶账号");
            pin.setOnClickListener(v->{
                if(commit(e,e.togglePin(),true))message(e.pinned?"已取消置顶":"已置顶");
            });
            iconView(head,R.drawable.ic_chevron,SOFT,18,24).setContentDescription("账号详情");
            head.setOnClickListener(v->edit(e,""));
            head.setOnLongClickListener(v->{copy(e.name,"账号");return true;});
            LinearLayout content=compact?line(item,0):item;
            LinearLayout codeArea=content;
            if(compact&&withCode){
                codeArea=column();content.addView(codeArea,new LinearLayout.LayoutParams(0,-2,1));
            }
            if(withCode){
                try{new LiveCode(codeArea,new Totp(e.secret));}
                catch(Exception ex){label(item,"请在详情中检查密钥",14,SOFT,6);}
            }else if(e.password.isEmpty())label(item,"未设置动态码",14,SOFT,4);
            if(!e.password.isEmpty()){
                if(compact&&withCode){
                    TextView pwd=label(content,"复制密码",13,GREEN,0);
                    pwd.setLayoutParams(new LinearLayout.LayoutParams(dp(76),dp(44)));
                    pwd.setGravity(Gravity.CENTER);pwd.setBackground(press(TINT,12));
                    pwd.setOnClickListener(v->copy(e.password,"密码"));
                    continue;
                }
                LinearLayout shortcuts=line(item,compact?0:6);
                copyButton(shortcuts,"账号",()->e.name);
                copyButton(shortcuts,"密码",()->e.password);
            }
        }
        if(end<visible.size())button(rows,"再显示 "+Math.min(40,visible.size()-end)+" 个账号",TINT,GREEN,v->{
            rows.removeView(v);appendCards(visible,end);
        });
    }
    void showPanel(AlertDialog dialog){
        Window window=dialog.getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        window.setBackgroundDrawable(box(light?PANEL:BG,24));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        int width=getResources().getDisplayMetrics().widthPixels;
        window.setLayout(Math.min(dp(520),width-dp(24)),WindowManager.LayoutParams.WRAP_CONTENT);
        Button ok=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        ok.setBackground(press(GREEN,13));ok.setTextColor(INK);ok.setMinWidth(dp(82));
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(SOFT);
        Button delete=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if(delete!=null)delete.setTextColor(light?0xffb03432:0xffff9691);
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
        copyButton(actions,title.equals("密码")?"密码":"密钥",()->f.getText().toString());
        return f;
    }
    void temporary(){
        LinearLayout form=column();form.setPadding(dp(18),0,dp(18),dp(12));
        EditText key=sensitive(form,"2FA 密钥","密钥或 otpauth 链接","");
        LinearLayout result=column();add(form,result,8,-1);
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("临时生成").setView(scroll)
            .setNegativeButton("关闭",null).setPositiveButton("生成",null).create();
        LiveCode[] temp=new LiveCode[1];
        d.setOnDismissListener(v->clocks.remove(temp[0]));
        showPanel(d);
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
        return persist(next,keepFilters);
    }
    boolean persist(List<Entry> next,boolean keepFilters){
        if(locked){message("记事簿无法读取，已暂停写入");return false;}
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
        EditText name=field(form,"账号名称或邮箱（必填）",fresh?Transfer.label(pending):old.name,false);
        EditText password=sensitive(form,"密码","选填",fresh?"":old.password);
        TextView generate=label(form,"生成随机密码  ›",14,GREEN,0);
        generate.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        generate.setMinHeight(dp(42));generate.setOnClickListener(v->toolkit.generator(password));
        EditText key=sensitive(form,"2FA 密钥","密钥或 otpauth 链接（选填）",fresh?pending:old.secret);
        label(form,"标签",15,WHITE,16);
        EditText tags=field(form,"空格或逗号分隔",fresh?"":old.tags,false);
        label(form,"备注",15,WHITE,16);
        EditText note=field(form,"选填",fresh?"":old.note,true);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(fresh?"添加账号":"账号详情")
            .setView(scroll).setPositiveButton("保存",null).setNegativeButton("取消",null)
            .setNeutralButton(fresh?null:"删除",null).create();
        showPanel(dialog);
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
