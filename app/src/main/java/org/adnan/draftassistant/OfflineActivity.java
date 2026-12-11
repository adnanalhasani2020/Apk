package org.adnan.draftassistant;

import android.app.*;
import android.content.Intent;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

public final class OfflineActivity extends Activity {
    private static final int INK=0xff15344b, TEAL=0xff00796d, LIGHT=0xffe0f3ee;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private DraftStore store;
    private JSONObject doc;
    private String id;
    private boolean dirty;
    private TextView status;
    private LinearLayout body,foot;
    private ScrollView scroll;
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private GradientDrawable bg(int color,int border){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(14));
        if(border!=0)g.setStroke(dp(1),border);
        return g;
    }
    private LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?0:1);return l;
    }
    private TextView label(LinearLayout l,String caption,int size,int color){
        TextView t=new TextView(this);t.setText(caption);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(4),dp(7),dp(4),dp(5));l.addView(t,-1,-2);return t;
    }
    private void action(LinearLayout l,String title,boolean primary,Runnable task){
        Button b=new Button(this);b.setText(title);b.setTextSize(14);b.setAllCaps(false);
        b.setTextColor(primary?0xffffffff:TEAL);b.setTypeface(null,1);b.setMinHeight(dp(48));b.setMinimumWidth(0);b.setMinWidth(0);b.setPadding(dp(7),dp(8),dp(7),dp(8));b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x2200796d),bg(primary?TEAL:LIGHT,0),null));
        b.setOnClickListener(v->task.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(5),dp(3),dp(5));l.addView(b,p);
    }
    private final ArrayList<String> sectionNames=new ArrayList<>();
    private final ArrayList<View> sectionViews=new ArrayList<>();
    private void jumpToSection(){
        if(sectionViews.isEmpty())return;
        ModernDialog.show(ModernDialog.builder(this,"أقسام الدعوى","اختر القسم للانتقال إليه")
            .setItems(sectionNames.toArray(new String[0]),(dialog,index)->{
                if(index<sectionViews.size())scroll.smoothScrollTo(0,Math.max(0,sectionViews.get(index).getTop()-dp(8)));
            }).setNegativeButton("إغلاق",null));
    }
    private LinearLayout card(String title){
        LinearLayout c=box(false);c.setPadding(dp(14),dp(8),dp(14),dp(16));c.setBackground(bg(0xffffffff,0xffdce6ec));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);body.addView(c,p);
        sectionNames.add(title);sectionViews.add(c);
        TextView heading=label(c,title,18,INK);heading.setTypeface(null,1);
        View line=new View(this);line.setBackgroundColor(0xffdae6ea);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));
        lp.bottomMargin=dp(6);lp.topMargin=dp(3);c.addView(line,lp);return c;
    }
    private boolean editorMode;
    private LinearLayout screenRoot,homeCards;
    private EditText homeSearch;
    private int homeFilter=-1;
    private void launchCase(String key){
        if(editorMode&&!save())return;
        Intent intent=new Intent(this,MainActivity.class);
        if(key==null)intent.putExtra("newCase",true);
        else intent.putExtra("draft",key);
        startActivityForResult(intent,10);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);store=new DraftStore(this);getWindow().setStatusBarColor(INK);
        String key=getIntent().getStringExtra("editorDraft");
        if(key!=null)showEditor(key);else showHome();
    }
    private LinearLayout baseScreen(String caption){
        LinearLayout root=box(false);root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);root.setBackgroundColor(0xfff3f7fa);
        LinearLayout header=box(true);header.setGravity(Gravity.CENTER_VERTICAL);header.setBackgroundColor(INK);header.setPadding(dp(12),dp(4),dp(8),dp(4));
        LinearLayout info=box(false);header.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        TextView title=label(info,caption,19,0xffffffff);title.setTypeface(null,1);title.setPadding(0,0,0,0);
        status=label(info,"",12,0xffb1e8dc);status.setPadding(0,0,0,0);status.setSingleLine(true);
        Button settings=new Button(this);settings.setText("⋮");settings.setTextSize(25);settings.setTextColor(0xffffffff);settings.setMinWidth(0);settings.setMinimumWidth(0);settings.setPadding(0,0,0,0);
        settings.setContentDescription("الخيارات");settings.setBackground(bg(0xff28495e,0));
        settings.setOnClickListener(v->{
            PopupMenu menu=new PopupMenu(this,settings);
            menu.getMenu().add(0,0,0,"استيراد نص أو مستند");
            menu.getMenu().add(0,1,1,"إدارة النموذج المحلي Qwen");
            menu.getMenu().add(0,2,2,"مفاتيح Gemini");
            if(editorMode)menu.getMenu().add(0,3,3,"أقسام الدعوى");
            menu.setOnMenuItemClickListener(item->{switch(item.getItemId()){
                case 0: if(!editorMode)showEditor(null);importMenu();break;
                case 1:modelHelp();break;
                case 2:geminiSettings();break;
                case 3:jumpToSection();break;
            }return true;});menu.show();
        });
        header.addView(settings,new LinearLayout.LayoutParams(dp(44),dp(44)));root.addView(header,-1,-2);return root;
    }
    private void showHome(){
        editorMode=false;screenRoot=baseScreen("سجل الدعاوى");body=null;foot=null;
        status.setText("جميع الدعاوى المحفوظة");
        homeSearch=new EditText(this);homeSearch.setSingleLine(true);homeSearch.setHint("بحث باسم المدعي أو المدعى عليه");homeSearch.setTextSize(14);homeSearch.setPadding(dp(12),dp(8),dp(12),dp(8));homeSearch.setBackground(bg(0xffffffff,0xffccdbe2));
        LinearLayout.LayoutParams searchParams=new LinearLayout.LayoutParams(-1,dp(46));searchParams.setMargins(dp(12),dp(8),dp(12),dp(3));screenRoot.addView(homeSearch,searchParams);
        LinearLayout filters=box(true);filters.setPadding(dp(8),0,dp(8),0);
        String[] titles={"الكل","مسودة","ناجحة","فاشلة","للمراجعة"};
        for(int n=0;n<titles.length;n++){final int filter=n-1;action(filters,titles[n],homeFilter==filter,()->{
            homeFilter=filter;for(int k=0;k<filters.getChildCount();k++){Button btn=(Button)filters.getChildAt(k);btn.setTextColor(k-1==filter?0xffffffff:TEAL);btn.setBackground(bg(k-1==filter?TEAL:LIGHT,0));}drawHome();
        });}
        screenRoot.addView(filters,-1,-2);
        ScrollView list=new ScrollView(this);homeCards=box(false);homeCards.setPadding(dp(12),dp(4),dp(12),dp(8));list.addView(homeCards);screenRoot.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=box(true);bottom.setPadding(dp(10),dp(3),dp(10),dp(5));bottom.setBackgroundColor(0xffffffff);action(bottom,"＋ دعوى جديدة",true,()->launchCase(null));screenRoot.addView(bottom,-1,-2);
        homeSearch.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){drawHome();}public void afterTextChanged(Editable e){}});
        setContentView(screenRoot);screenRoot.setFocusableInTouchMode(true);screenRoot.requestFocus();drawHome();
    }
    private void drawHome(){
        if(editorMode||homeCards==null)return;
        homeCards.removeAllViews();String q=Cases.query(homeSearch.getText().toString());int count=0;
        int[] hues={0xff3259a8,0xff00796d,0xffb13939,0xff985c0b}, fills={0xffeaf1ff,0xffdcf5ed,0xffffeeee,0xfffff3d9};
        String[] names={"مسودة","ناجحة","فاشلة","للمراجعة"};
        for(DraftStore.Entry entry:store.list()){
            if(getSharedPreferences("hiddenWebRecords",0).getBoolean(entry.id,false))continue;
            int kind=store.bucket(entry.id);if(homeFilter>=0&&kind!=homeFilter)continue;
            try{
                JSONObject data=store.load(entry.id);if(data.optJSONObject("webBackup")!=null)data=data.getJSONObject("webBackup");
                String plaintiff=Cases.names(data,0),defendant=Cases.names(data,1);
                if(!Cases.query(plaintiff+" "+defendant).contains(q))continue;
                count++;LinearLayout tile=box(false);tile.setPadding(dp(12),dp(7),dp(12),dp(9));tile.setBackground(bg(0xffffffff,hues[kind]));
                TextView badge=label(tile,names[kind],12,hues[kind]);badge.setTypeface(null,1);badge.setBackground(bg(fills[kind],0));badge.setPadding(dp(8),dp(4),dp(8),dp(4));
                label(tile,plaintiff.isEmpty()?"بدون اسم مدعٍ":plaintiff,19,INK).setTypeface(null,1);
                label(tile,"المدعى عليه: "+(defendant.isEmpty()?"غير محدد":defendant),14,INK);
                label(tile,java.text.DateFormat.getDateTimeInstance().format(new Date(entry.updated)),12,0xff52657b);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(9);homeCards.addView(tile,lp);
                tile.setFocusable(true);tile.setOnClickListener(v->launchCase(entry.id));
            }catch(Exception ignored){}
        }
        status.setText("عدد الدعاوى: "+count);
        if(count==0)label(homeCards,"لا توجد دعاوى مطابقة",15,INK).setGravity(Gravity.CENTER);
    }
    private void showEditor(String key){
        editorMode=true;LinearLayout root=baseScreen("المحرر المحلي");
        LinearLayout nav=box(true);action(nav,"السجل",false,()->{if(save())showHome();});action(nav,"استيراد",false,this::importMenu);action(nav,"الأقسام",true,this::jumpToSection);root.addView(nav,-1,-2);
        scroll=new ScrollView(this);body=box(false);body.setPadding(dp(12),dp(8),dp(12),dp(10));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        foot=box(true);action(foot,"حفظ مسودة",false,()->{if(!store.locked(id)){dirty=true;save();}});action(foot,"فتح نموذج الوزارة",true,()->{if(save())launchCase(id);});root.addView(foot,-1,-2);
        setContentView(root);if(key==null||!open(key))fresh();
    }
    @Override protected void onResume(){
        super.onResume();if(editorMode){syncLock();if(id!=null&&!dirty)status.setText("على الجهاز • "+store.outcome(id));}else drawHome();
    }
    @Override public void onBackPressed(){if(editorMode){if(save())showHome();}else super.onBackPressed();}
    private boolean hasText(){
        JSONArray a=doc.optJSONArray("fields");
        for(int i=0;i<a.length();i++)if(!a.optJSONObject(i).optString("value").isEmpty())return true;
        return false;
    }
    private static final int PICK_WORD=310, PICK_MODEL=311;
    private boolean importingModel;
    private static final String MODEL_URL="https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf?download=true";
    private void importModel(android.net.Uri uri){
        if(importingModel)return;
        java.io.File dir=getExternalFilesDir("models");
        if(dir==null){status.setText("مساحة التخزين غير متاحة");return;}
        android.content.SharedPreferences prefs=getSharedPreferences("modelDownload",0);
        if(prefs.getLong("id",-1)>=0){status.setText("ألغِ التنزيل المسجل أولاً ثم استورد الملف");return;}
        importingModel=true;
        status.setText("جارٍ استيراد نموذج Qwen…");
        new Thread(()->{
            java.io.File temp=new java.io.File(dir,"qwen-import.part"), dest=new java.io.File(dir,"Qwen3-0.6B-Q4_K_M.gguf");
            String message;
            try(java.io.InputStream in=getContentResolver().openInputStream(uri);java.io.FileOutputStream out=new java.io.FileOutputStream(temp)){
                if(in==null)throw new java.io.IOException("input");
                byte[] b=new byte[65536]; int n;long size=0;
                while((n=in.read(b))!=-1){size+=n;if(size>650000000L)throw new java.io.IOException("size");out.write(b,0,n);}
                out.getFD().sync();
                if(!validModel(temp,0)||!temp.renameTo(dest))throw new java.io.IOException("GGUF");
                message="تم استيراد النموذج • جاهز للفحص عند التحليل";
            }catch(Exception e){temp.delete();message="تعذر استيراد النموذج؛ تحقق من اكتمال الملف ومساحة التخزين";}
            final String result=message;runOnUiThread(()->{importingModel=false;if(!isDestroyed())status.setText(result);});
        }).start();
    }
    private static boolean validModel(java.io.File file,long expected){
        if(!file.isFile()||file.length()<100000000L||(expected>0&&file.length()!=expected))return false;
        try(java.io.DataInputStream in=new java.io.DataInputStream(new java.io.FileInputStream(file))){
            if(in.readInt()!=0x47475546)return false;
            int version=Integer.reverseBytes(in.readInt());
            return version==2||version==3;
        }catch(Exception e){return false;}
    }
    private void modelHelp(){
        final android.app.DownloadManager manager=(android.app.DownloadManager)getSystemService(DOWNLOAD_SERVICE);
        if(manager==null){status.setText("خدمة التنزيل غير متاحة");return;}
        final android.content.SharedPreferences prefs=getSharedPreferences("modelDownload",0);
        final java.io.File directory=getExternalFilesDir("models");
        if(directory==null){status.setText("مساحة التخزين غير متاحة");return;}
        final java.io.File file=new java.io.File(directory,"Qwen3-0.6B-Q4_K_M.gguf");
        LinearLayout panel=box(false);panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        label(panel,"Qwen3-0.6B Q4_K_M • نحو نصف جيجابايت. يعمل المحرك المدمج دون خادم بعد اكتمال التنزيل.",15,INK);
        TextView info=label(panel,"",14,INK);
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);ModernDialog.progress(progress);panel.addView(progress,-1,-2);
        LinearLayout controls=box(true);panel.addView(controls,-1,-2);
        action(controls,"تنزيل",true,()->{
            if(importingModel){info.setText("جارٍ استيراد نموذج");return;}
            long old=prefs.getLong("id",-1);
            if(old>=0){try(android.database.Cursor c=manager.query(new android.app.DownloadManager.Query().setFilterById(old))){if(c!=null&&c.moveToFirst()&&c.getInt(c.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS))!=android.app.DownloadManager.STATUS_FAILED){info.setText("يوجد تنزيل مسجل؛ راجع الحالة أو احذفه أولاً.");return;}}catch(Exception e){info.setText("تعذر فحص التنزيل السابق");return;}manager.remove(old);prefs.edit().remove("id").apply();}
            try{
                if(file.exists()){info.setText("يوجد ملف سابق؛ احذفه أولاً.");return;}
                if(directory.getUsableSpace()<650000000L){info.setText("تحتاج إلى 650 ميجابايت مساحة متاحة على الأقل.");return;}
                android.app.DownloadManager.Request req=new android.app.DownloadManager.Request(android.net.Uri.parse(MODEL_URL));
                req.setTitle("Qwen3-0.6B").setDescription("تنزيل نموذج الذكاء الاصطناعي المحلي").setAllowedOverMetered(true).setAllowedOverRoaming(false)
                    .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(this,"models",file.getName());
                prefs.edit().putLong("id",manager.enqueue(req)).commit();
            }catch(Exception e){info.setText("تعذر بدء التنزيل");}
        });
        action(controls,"إلغاء / حذف",false,()->new AlertDialog.Builder(this).setMessage("حذف ملف النموذج أو إلغاء التنزيل؟")
            .setNegativeButton("رجوع",null).setPositiveButton("حذف",(d,w)->{
                long key=prefs.getLong("id",-1);if(key>=0)manager.remove(key);
                if(file.exists()&&!file.delete()){info.setText("تعذر حذف الملف");return;}
                prefs.edit().remove("id").apply();progress.setProgress(0);info.setText("لا يوجد تنزيل");
            }).show());
        LinearLayout alternatives=box(true);panel.addView(alternatives,-1,-2);
        action(alternatives,"تنزيل بالمتصفح",false,()->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(MODEL_URL)));}catch(Exception e){info.setText("تعذر فتح المتصفح");}
        });
        action(alternatives,"استيراد GGUF",false,()->{
            if(importingModel||prefs.getLong("id",-1)>=0){info.setText("ألغِ التنزيل المسجل أولاً");return;}
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
            try{startActivityForResult(i,PICK_MODEL);}catch(Exception e){info.setText("تعذر فتح منتقي الملفات");}
        });
        AlertDialog dialog=ModernDialog.builder(this,"إدارة النموذج المحلي","Qwen • يعمل على جهازك").setView(panel).setNegativeButton("إغلاق",null).create();
        Runnable refresh=new Runnable(){public void run(){
            if(!dialog.isShowing()||isDestroyed())return;
            long key=prefs.getLong("id",-1);
            if(key<0){info.setText(importingModel?"جارٍ استيراد النموذج":validModel(file,0)?"النموذج موجود محلياً": "لا يوجد تنزيل");progress.setProgress(validModel(file,0)?100:0);}
            else try(android.database.Cursor cursor=manager.query(new android.app.DownloadManager.Query().setFilterById(key))){
                if(cursor!=null&&cursor.moveToFirst()){
                    long bytes=cursor.getLong(cursor.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    long total=cursor.getLong(cursor.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    int state=cursor.getInt(cursor.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS));
                    int reason=cursor.getInt(cursor.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_REASON));
                    int pct=total>0?(int)Math.min(100,bytes*100/total):0;progress.setProgress(pct);
                    String stateText=state==android.app.DownloadManager.STATUS_SUCCESSFUL?(validModel(file,total)?"اكتمل التنزيل • فحص أولي ناجح":"ملف غير صالح • احذف وأعد التنزيل"):state==android.app.DownloadManager.STATUS_FAILED?"فشل التنزيل • احذف وأعد المحاولة":state==android.app.DownloadManager.STATUS_PAUSED?"متوقف مؤقتاً • ينتظر الاتصال":"جارٍ التنزيل / الانتظار";
                    info.setText(stateText+((state==android.app.DownloadManager.STATUS_FAILED||state==android.app.DownloadManager.STATUS_PAUSED)?" • رمز السبب: "+reason:"")+" • "+(bytes/1000000)+" MB"+(total>0?" / "+(total/1000000)+" MB ("+pct+"%)":""));
                }else info.setText("التنزيل غير متاح • احذف السجل وأعد المحاولة");
            }catch(Exception e){info.setText("تعذر قراءة حالة التنزيل");}
            timer.postDelayed(this,1000);
        }};
        dialog.setOnDismissListener(d->timer.removeCallbacks(refresh));dialog.show();ModernDialog.style(dialog);refresh.run();
    }
    private void libraryMenu(){
        ModernDialog.choose(this,"سجل الدعاوى","اختر حالة السجلات المحفوظة على الجهاز",
            new String[]{"المسودات","الدعاوى المرفوعة","الفاشلة","للمراجعة"},
            new String[]{"متابعة تحرير الدعوى","نتائج حفظ مؤكدة","مراجعة أسباب الفشل","نتائج تحتاج تحققاً"},
            new String[]{"≡","✓","!","?"},(d,i)->browse(i));
    }
    private void toolsMenu(){
        ModernDialog.choose(this,"الأدوات والإعدادات","إدارة الاتصال ومحركات التحليل",
            new String[]{"فتح موقع الوزارة","النموذج المحلي Qwen","مفاتيح Gemini"},
            new String[]{"القوائم المباشرة وتسجيل الدخول","التنزيل وحالة النموذج","إدارة مفاتيح API المشفرة"},
            new String[]{"↗","◉","✦"},(d,i)->{
                if(i==0){if(save())startActivityForResult(new Intent(this,MainActivity.class),10);}
                else if(i==1)modelHelp();else geminiSettings();
            });
    }
    private void importMenu(){
        if(store.locked(id)){status.setText("أنشئ دعوى جديدة أولاً");return;}
        ModernDialog.choose(this,"استيراد دعوى","اختر مصدر النص أو اضبط محركات التحليل",
            new String[]{"ملف Word","كتابة أو لصق النص","النموذج المحلي","مفاتيح Gemini"},
            new String[]{"استيراد مستند DOCX","إضافة النص الكامل مباشرة","تنزيل Qwen ومتابعة حالة النموذج","إضافة وإدارة مفاتيح API"},
            new String[]{"W","¶","◉","✦"},(d,i)->{if(i==0)pickWord();else if(i==1)pasteCase();else if(i==2)modelHelp();else geminiSettings();});
    }
    private void pasteCase(){
        if(!save()||store.locked(id))return;
        final String target=id;
        LinearLayout panel=box(false);panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        label(panel,"ألصق النص كاملاً أو اكتبه. سيُحفظ الأصل محلياً قبل التحليل.",14,INK);
        EditText input=new EditText(this);input.setSaveEnabled(false);input.setGravity(Gravity.TOP|Gravity.START);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(6);input.setMaxLines(12);input.setTextSize(16);
        input.setHint("ألصق نص الدعوى هنا");input.setText(doc.optString("pendingImport"));panel.addView(input,-1,-2);ModernDialog.field(input);
        LinearLayout controls=box(true);
        action(controls,"لصق",false,()->{
            android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if(clipboard==null||!clipboard.hasPrimaryClip())return;
            android.content.ClipData clip=clipboard.getPrimaryClip();
            if(clip!=null&&clip.getItemCount()>0){CharSequence value=clip.getItemAt(0).getText();if(value!=null)input.setText(value);}
        });
        panel.addView(controls,-1,-2);
        AlertDialog dialog=ModernDialog.builder(this,"إضافة نص الدعوى","احتفظ بالنص الأصلي ثم اختر طريقة التحليل").setView(panel)
            .setNegativeButton("إغلاق",null).setPositiveButton("حفظ وتحليل",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String raw=input.getText().toString();
            if(raw.trim().isEmpty()||raw.length()>200000){input.setError("أدخل نصاً بين حرف واحد و200 ألف حرف");return;}
            if(!target.equals(id)||store.locked(id))return;
            try{doc.put("pendingImport",raw);dirty=true;if(!save())return;dialog.dismiss();chooseAnalysis(null,raw);}
            catch(Exception e){status.setText("تعذر حفظ النص");}
        }));
        dialog.show();ModernDialog.style(dialog);
    }
    private void pickWord(){
        if(store.locked(id)){status.setText("أنشئ دعوى جديدة أولاً");return;}
        if(!save())return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        try{startActivityForResult(i,PICK_WORD);}catch(Exception e){status.setText("تعذر فتح منتقي الملفات");}
    }
    private void importWord(android.net.Uri uri){chooseAnalysis(uri,null);}
    private void geminiSettings(){
        GeminiProfiles profiles=new GeminiProfiles(this);
        try{
            JSONArray saved=profiles.read();
            LinearLayout panel=box(false);panel.setPadding(dp(16),dp(8),dp(16),dp(8));
            panel.setBackgroundColor(0xfff3f7fa);
            LinearLayout overview=box(false);overview.setPadding(dp(14),dp(10),dp(14),dp(12));overview.setBackground(bg(0xff15344b,0));
            label(overview,"حسابات Gemini  •  "+saved.length(),21,0xffffffff).setTypeface(null,1);
            label(overview,saved.length()==0?"أضف مفتاحاً للبدء":"الحساب التالي: "+(profiles.nextIndex(saved.length())+1),15,0xffa6eee1);
            label(overview,"تناوب لكل طلب مستقل ضمن حدود الخدمة المصرح بها. لا إعادة إرسال تلقائية عند الخطأ.",12,0xffd7e8ed);
            panel.addView(overview,-1,-2);
            label(panel,"الحسابات المحفوظة",17,TEAL).setTypeface(null,1);
            if(saved.length()==0)label(panel,"لا توجد مفاتيح محفوظة",14,INK);
            final AlertDialog[] vDismiss=new AlertDialog[1];
            for(int i=0;i<saved.length();i++){
                final int index=i;JSONObject p=saved.getJSONObject(i);
                LinearLayout row=box(true);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(10),dp(8),dp(10),dp(8));row.setBackground(bg(0xfff8fbfc,0xffd9e5e8));
                LinearLayout info=box(false);row.addView(info,new LinearLayout.LayoutParams(0,-2,2));
                label(info,"الحساب "+(i+1),18,INK).setTypeface(null,1);
                label(info,p.getString("model"),13,0xff526779);
                boolean next=i==profiles.nextIndex(saved.length());
                TextView state=label(info,next?"التالي في الدور":"جاهز",12,TEAL);state.setBackground(bg(LIGHT,0));
                action(row,"حذف",false,()->{
                    try{JSONArray updated=new JSONArray();for(int j=0;j<saved.length();j++)if(j!=index)updated.put(saved.getJSONObject(j));profiles.save(updated);status.setText("تم حذف المفتاح");vDismiss[0].dismiss();geminiSettings();}
                    catch(Exception e){status.setText("تعذر حفظ الإعدادات");}
                });LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.bottomMargin=dp(8);panel.addView(row,rp);
            }
            label(panel,"إضافة حساب جديد",18,TEAL).setTypeface(null,1);
            label(panel,"مفتاح API (لا يظهر بعد الحفظ)",13,INK);
            EditText key=new EditText(this);key.setSaveEnabled(false);key.setSingleLine(true);
            key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);key.setHint("مفتاح API جديد");panel.addView(key,-1,-2);ModernDialog.field(key);
            label(panel,"النموذج المصرح به في الحساب",13,INK);
            EditText model=new EditText(this);model.setSaveEnabled(false);model.setSingleLine(true);model.setHint("اسم نموذج Gemini");panel.addView(model,-1,-2);ModernDialog.field(model);
            ScrollView view=new ScrollView(this);view.addView(panel);
            AlertDialog dialog=ModernDialog.builder(this,"إدارة مفاتيح Gemini","مفاتيح مشفرة • تناوب تلقائي").setView(view).setNegativeButton("إغلاق",null).setPositiveButton("إضافة مفتاح",null).create();
            vDismiss[0]=dialog;
            dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                String k=key.getText().toString().trim(),m=model.getText().toString().trim();
                if(!k.matches("[A-Za-z0-9_-]{20,256}")){key.setError("أدخل مفتاح API وليس رابطاً");return;}
                if(!m.matches("gemini-[a-zA-Z0-9.-]+")){model.setError("أدخل اسم النموذج");return;}
                try{JSONArray current=profiles.read();for(int j=0;j<current.length();j++)if(k.equals(current.getJSONObject(j).getString("key"))){key.setError("المفتاح موجود");return;}
                    if(current.length()>=20){key.setError("الحد 20 مفتاحاً");return;}
                    current.put(new JSONObject().put("key",k).put("model",m));profiles.save(current);dialog.dismiss();geminiSettings();
                }catch(Exception e){status.setText("تعذر حفظ المفتاح");}
            }));dialog.show();ModernDialog.style(dialog);
        }catch(Exception e){status.setText("تعذر قراءة إعدادات Gemini");}
    }
    private void chooseAnalysis(android.net.Uri uri,String pasted){
        ModernDialog.choose(this,"طريقة تحليل الدعوى","اختر المحرك المناسب لمعالجة النص",
            new String[]{"التحليل البرمجي","خادم محلي","Gemini API","Qwen المدمج"},
            new String[]{"دون إنترنت أو تنزيل نموذج","llama-server على الجهاز","معالجة خارجية تتطلب اتصالاً وموافقة","ذكاء اصطناعي محلي دون إنترنت"},
            new String[]{"≡","⌘","✦","◉"},(d,mode)->{
            if(mode==0||mode==3){analyzeWord(uri,pasted,mode,null,null);return;}
            if(mode==2){
                GeminiProfiles profiles=new GeminiProfiles(this);
                try{
                    JSONArray list=profiles.read();
                    if(list.length()==0){geminiSettings();return;}
                    new AlertDialog.Builder(this).setTitle("موافقة على التحليل الخارجي")
                    .setMessage("سيُرسل نص الدعوى الكامل إلى Google باستخدام المفتاح التالي. استخدم بيانات مصرحاً بمعالجتها فقط.")
                    .setNeutralButton("إدارة المفاتيح",(a,b)->geminiSettings())
                    .setNegativeButton("إلغاء",null).setPositiveButton("أوافق وأحلل",(a,b)->{
                        try{JSONObject p=profiles.take();analyzeWord(uri,pasted,2,p.getString("key"),p.getString("model"));}
                        catch(Exception e){status.setText("تعذر اختيار المفتاح");}
                    }).show();
                }catch(Exception e){status.setText("تعذر قراءة المفاتيح");}
                return;
            }
            LinearLayout settings=box(false);settings.setPadding(dp(18),dp(8),dp(18),dp(8));
            EditText secret=new EditText(this);secret.setSingleLine(true);secret.setSaveEnabled(false);
            secret.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            secret.setHint(mode==1?"مفتاح الخادم المحلي":"مفتاح Gemini API");
            label(settings,mode==1?"شغّل خادم llama.cpp الموثوق على جهازك فقط، بعنوان 127.0.0.1:8080، مع مفتاح حماية. لا يرسل التطبيق النص إلى الإنترنت في هذا الوضع.":"سيُرسل النص الكامل إلى Google. لا تستخدم ملفات قضايا حقيقية إلا بتصريح مناسب وبعد مراجعة سياسة الخصوصية. المفتاح لهذه العملية فقط.",14,INK);
            settings.addView(secret,-1,-2);
            EditText model=new EditText(this);model.setSingleLine(true);model.setSaveEnabled(false);
            if(mode==2){model.setHint("اسم نموذج Gemini المتاح في حسابك");settings.addView(model,-1,-2);}
            new AlertDialog.Builder(this).setTitle(mode==1?"إعداد النموذج المحلي":"موافقة على التحليل الخارجي").setView(settings)
                .setNegativeButton("إلغاء",null).setPositiveButton(mode==1?"تحليل محلي":"أوافق على إرسال النص",(x,y)->{
                    String key=secret.getText().toString().trim();
                    String m=model.getText().toString().trim();
                    if(key.isEmpty()||(mode==2&&!m.matches("gemini-[a-zA-Z0-9.-]+"))){status.setText("أكمل إعدادات التحليل");return;}
                    analyzeWord(uri,pasted,mode,key,m);
                }).show();
        });
    }
    private void analyzeWord(android.net.Uri uri,String pasted,int mode,String secret,String model){
        final String target=id;
        final java.util.concurrent.atomic.AtomicBoolean cancelled=new java.util.concurrent.atomic.AtomicBoolean(false);
        final ModernDialog.AnalysisProgress progress=new ModernDialog.AnalysisProgress(this,()->{cancelled.set(true);status.setText("أُلغي التحليل • لم تُعدّل الحقول");});
        if(mode==3)progress.show();
        status.setText(mode==2?"جارٍ التحليل عبر Gemini":"جارٍ تحليل النص محلياً");
        new Thread(()->{
            try{
                final String raw;
                if(pasted!=null)raw=pasted;
                else try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new java.io.IOException();raw=WordImport.read(in);}
                java.io.File modelDir=getExternalFilesDir("models");
                java.io.File localFile=modelDir==null?null:new java.io.File(modelDir,"Qwen3-0.6B-Q4_K_M.gguf");
                if(mode==3&&(localFile==null||!validModel(localFile,0)))throw new java.io.IOException("Download model first");
                java.util.Map<String,String> sections=mode==3?LocalInference.analyze(localFile,raw,cancelled,(done,total)->runOnUiThread(()->{if(!isDestroyed()&&!cancelled.get()){progress.setProgress(total==0?0:done*100/total);progress.setMessage("الأجزاء المكتملة: "+done+" / "+total);}})):AnalysisEngine.analyze(raw,mode,secret,model);
                runOnUiThread(()->{
                    if(!isDestroyed()&&progress.isShowing())progress.dismiss();
                    if(cancelled.get()||isFinishing()||isDestroyed()||!target.equals(id)||store.locked(id))return;
                    StringBuilder summary=new StringBuilder("سيتم ملء الحقول الفارغة فقط بالقيم المستخرجة. تحقق من كل حقل قبل الاعتماد. النص الكامل سيبقى في الملاحظات المحلية للمراجعة. لن تُرسل البيانات إلى الوزارة.\n\n");
                    for(java.util.Map.Entry<String,String> e:sections.entrySet()){
                        String v=e.getValue();summary.append(v.length()>140?v.substring(0,140)+"…":v).append("\n\n");
                    }
                    if(sections.isEmpty())summary.append("لم نجد عناوين واضحة؛ سيُحفظ النص في الملاحظات فقط.");
                    ModernDialog.show(ModernDialog.builder(this,"مراجعة نتائج التحليل","تحقق من البيانات قبل اعتمادها").setMessage(summary.toString())
                        .setNegativeButton("إلغاء",null).setPositiveButton("استيراد إلى المسودة",(d,w)->{
                            if(!target.equals(id)||store.locked(id))return;
                            try{
                                JSONArray fields=doc.getJSONArray("fields");
                                for(int n=0;n<fields.length();n++){
                                    JSONObject f=fields.getJSONObject(n);JSONArray k=Cases.key(f);String name=k.optString(1),value=null;
                                    if(!f.optString("value").trim().isEmpty())continue;
                                    if("rich-text".equals(k.optString(0)))value=sections.get(name);
                                    else if(name.equals("Plaintiffs[0].LitName"))value=sections.get("plaintiff");
                                    else if(name.equals("Defendants[0].LitName"))value=sections.get("defendant");
                                    else if(name.equals("Plaintiffs[0].LitPhone"))value=sections.get("plaintiffPhone");
                                    else if(name.equals("Defendants[0].LitPhone"))value=sections.get("defendantPhone");
                                    else if(name.equals("Plaintiffs[0].LitAdres"))value=sections.get("plaintiffAddress");
                                    else if(name.equals("Defendants[0].LitAdres"))value=sections.get("defendantAddress");
                                    else if(name.equals("Plaintiffs[0].JobDet"))value=sections.get("plaintiffJob");
                                    else if(name.equals("Defendants[0].JobDet"))value=sections.get("defendantJob");
                                    else if(name.equals("Plaintiffs[0].LitEmail"))value=sections.get("plaintiffEmail");
                                    else if(name.equals("Defendants[0].LitEmail"))value=sections.get("defendantEmail");
                                    else if(name.matches("(?i)Lawsuit\\\\.(subject|lawssubject|lawstitle)"))value=sections.get("subject");
                                    if(value==null||value.isEmpty())continue;
                                    JSONObject meta=f.optJSONObject("meta");int max=meta==null?-1:meta.optInt("max",-1);
                                    if(max>=0&&value.length()>max)continue;
                                    f.put("value",value);
                                }
                                String notes=doc.optString("notes");
                                doc.put("notes",notes+(notes.isEmpty()?"":"\n\n")+"النص الأصلي المستورد:\n"+raw);
                                if(pasted!=null)doc.remove("pendingImport");
                                dirty=true;boolean ok=save();render();
                                status.setText(ok?"تم الاستيراد محلياً • راجع جميع الحقول":"تعذر الحفظ • لا تغلق الشاشة");
                            }catch(Exception e){status.setText("تعذر إكمال الاستيراد");}
                        }));
                });
            }catch(Exception e){runOnUiThread(()->{if(!isDestroyed()){if(progress.isShowing())progress.dismiss();if(!cancelled.get())status.setText("تعذر التحليل • تحقق من الملف وإعدادات المحرك أو اختر التحليل البرمجي");}});}
        }).start();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK_MODEL){if(result==RESULT_OK&&data!=null&&data.getData()!=null)importModel(data.getData());return;}
        if(request==PICK_WORD){if(result==RESULT_OK&&data!=null&&data.getData()!=null)importWord(data.getData());return;}
        if(request==10&&!editorMode){drawHome();return;}
        if(request==10&&result==RESULT_OK&&data!=null)open(data.getStringExtra("draft"));
        else if(request==10&&id.equals(getSharedPreferences("editor",0).getString("last",""))){
            for(DraftStore.Entry e:store.list())if(e.id.equals(id)){open(id);return;}
            getSharedPreferences("editor",0).edit().remove("last").apply();fresh();
        }
    }
    private void fresh(){
        try{
            id=UUID.randomUUID().toString();
            doc=new JSONObject().put("starter",true).put("page","local").put("fields",new JSONArray())
                .put("rows",new JSONArray("[0,0,0]"));
            addParty(0);addParty(1);
            String[] keys={"lawsDetlsEditor","lawsResEditor","plaReqEditor"};
            String[] titles={"تفاصيل الدعوى","أسباب الدعوى","طلبات المدعي"};
            for(int i=0;i<keys.length;i++)doc.getJSONArray("fields").put(new JSONObject()
                .put("key",new JSONArray().put("rich-text").put(keys[i]).toString()).put("value","")
                .put("meta",new JSONObject().put("label",titles[i])));
            dirty=false;render();
        }catch(Exception e){status.setText("تعذر فتح النموذج");}
    }
    private void addParty(int group)throws Exception{
        JSONArray rows=doc.getJSONArray("rows");int n=rows.getInt(group);
        String prefix=(group==0?"Plaintiffs":"Defendants")+"["+n+"].";
        String[] names={"LitName","JobDet","LitPhone","LitAdres","LitEmail"};
        String[] labels={"الاسم الكامل","العمل","رقم الهاتف","العنوان","البريد الإلكتروني"};
        for(int i=0;i<names.length;i++){
            String key=new JSONArray().put("").put(prefix+names[i]).put("text").put("").toString();
            doc.getJSONArray("fields").put(new JSONObject().put("key",key).put("value","").put("meta",new JSONObject().put("label",labels[i]).put("max",i<2?70:-1).put("required",true)));
        }
        rows.put(group,n+1);
    }
    private boolean open(String key){
        try{
            JSONObject next=store.load(key);
            if(next.optJSONObject("webBackup")!=null){
                JSONObject web=next.getJSONObject("webBackup");
                if(next.has("notes"))web.put("notes",next.optString("notes"));next=web;
            }
            if(!next.optBoolean("offline")&&!next.optBoolean("starter")){
                JSONArray a=next.getJSONArray("fields");
                for(int i=0;i<a.length();i++){
                    JSONObject f=a.getJSONObject(i);
                    if(!f.has("meta"))f.put("meta",new JSONObject().put("label",Cases.key(f).optString(1)).put("options",new JSONArray()));
                }
            }
            doc=next;id=key;dirty=false;render();remember();return true;
        }catch(Exception e){Toast.makeText(this,"تعذّر فتح المسودة",1).show();return false;}
    }
    private void remember(){getSharedPreferences("editor",0).edit().putString("last",id).putString("lastDraft",id).commit();}
    private void newCase(){
        if(!save())return;
        try{
            JSONObject template=doc;
            if(!doc.optBoolean("offline")){
                for(DraftStore.Entry e:store.list()){
                    JSONObject item=store.load(e.id);
                    if(item.optBoolean("offline")){template=item;break;}
                }
            }
            if(!template.optBoolean("offline")){fresh();return;}
            JSONObject blank=Cases.blank(template);
            id=UUID.randomUUID().toString();doc=blank;dirty=false;render();syncLock();
            status.setText("دعوى جديدة • احتفظنا بالقوائم");
        }catch(Exception ex){status.setText("تعذر تجهيز نسخة فارغة");}
    }
    private void enabled(View v,boolean allow){
        v.setEnabled(allow);
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)enabled(g.getChildAt(i),allow);
        }
    }
    private void syncLock(){
        if(id==null||foot==null)return;
        boolean locked=store.locked(id);
        for(int i=0;i<body.getChildCount();i++)enabled(body.getChildAt(i),!locked);
        Button saveButton=(Button)foot.getChildAt(0);saveButton.setEnabled(!locked);saveButton.setAlpha(locked?.6f:1f);
        Button send=(Button)foot.getChildAt(1);send.setEnabled(!locked);
        send.setText(!locked?"فتح نموذج الوزارة":store.bucket(id)==1?"محفوظة بالوزارة • للقراءة فقط":"تحقق من النتيجة قبل الرفع");
        send.setAlpha(locked?.6f:1f);
    }
    private void partyButton(LinearLayout c,int side){
        LinearLayout row=box(true);c.addView(row,-1,-2);
        action(row,side==0?"+  إضافة مدعٍ":"+  إضافة مدعى عليه",false,()->{
            try{
                if(store.locked(id))return;
                int y=c.getBottom();
                Cases.append(doc,side);dirty=true;boolean ok=save();render();
                if(!ok)status.setText("تعذر الحفظ • لا تغلق الشاشة");
                scroll.post(()->scroll.scrollTo(0,Math.max(0,y-dp(60))));
            }catch(Exception ex){status.setText("تعذرت إضافة الطرف • راجع الحقول المنسوخة");}
        });
    }
    private void browse(int bucket){
        if(!save())return;
        new RecordDialog(this,store,key->{if(!open(key))status.setText("تعذر فتح السجل");},key->{
            if(key.equals(id)){getSharedPreferences("editor",0).edit().remove("last").apply();fresh();}
        }).browse(bucket);
    }
    private final Runnable auto=()->save();
    private void change(JSONObject f,String key,Object value){
        try{f.put(key,value);}catch(Exception e){status.setText("تعذر تعديل الحقل");return;}
        dirty=true;status.setText("تعديلات محلية • جارٍ الحفظ");timer.removeCallbacks(auto);timer.postDelayed(auto,550);
    }
    private boolean save(){
        timer.removeCallbacks(auto);if(!editorMode||!dirty)return true;
        try{
            if(doc.toString().length()>480000)throw new IllegalArgumentException();
            if(store.locked(id)){status.setText(store.outcome(id));return false;}
            store.save(id,doc);remember();dirty=false;status.setText("محفوظ على الجهاز فقط  •  "+id.substring(0,8));return true;
        }catch(Exception e){status.setText("فشل الحفظ • لا تغلق الشاشة");return false;}
    }
    @Override protected void onPause(){save();super.onPause();}
    @Override protected void onDestroy(){timer.removeCallbacks(auto);synchronized(store){store.close();}super.onDestroy();}

    private final String[] cascade={"Lawsuit.LawsTypeNo","Lawsuit.Side1No","Lawsuit.Side2No"};
    private JSONObject named(String name)throws Exception{
        JSONArray a=doc.getJSONArray("fields");
        for(int i=0;i<a.length();i++){JSONObject f=a.getJSONObject(i);if(Cases.key(f).optString(1).equals(name))return f;}
        return null;
    }
    private String context(int level)throws Exception{
        JSONArray a=new JSONArray();
        for(int i=0;i<level;i++){JSONObject f=named(cascade[i]);a.put(f==null?"":f.optString("value"));}
        return a.toString();
    }
    private JSONArray optionsFor(JSONObject field,String name)throws Exception{
        JSONObject meta=field.getJSONObject("meta");
        JSONArray options=meta.optJSONArray("options");
        int level=java.util.Arrays.asList(cascade).indexOf(name);
        if(level<1)return options==null?new JSONArray():options;
        for(int i=0;i<level;i++){JSONObject parent=named(cascade[i]);if(parent==null||parent.optString("value").trim().isEmpty())return new JSONArray();}
        String key=context(level);
        JSONArray cached=store.cachedOptions(name,key);
        if(cached.length()>0)return cached;
        if(key.equals(meta.optString("context"))&&options!=null)return options;
        return new JSONArray();
    }
    private void cascadeChanged(String name){
        int level=java.util.Arrays.asList(cascade).indexOf(name);
        if(level<0)return;
        try{
            for(int i=level+1;i<cascade.length;i++){
                JSONObject f=named(cascade[i]);if(f==null)continue;
                f.put("value","");
                JSONArray opts=optionsFor(f,cascade[i]);
                f.getJSONObject("meta").put("options",opts).put("context",context(i));
            }
            dirty=true;save();int y=scroll.getScrollY();render();scroll.post(()->scroll.scrollTo(0,y));
            status.setText("تم تحديث القوائم المحلية • الخيارات غير المخزنة تحتاج اتصالاً");
        }catch(Exception e){status.setText("راجع التصنيفات عند الاتصال");}
    }
    private void render()throws Exception{
        sectionNames.clear();sectionViews.clear();body.removeAllViews();scroll.scrollTo(0,0);
        boolean starter=doc.optBoolean("starter");
        status.setText((starter?"نموذج أساسي":"نسخة من الموقع")+"  •  "+store.outcome(id));
        TextView guide=label(body,starter?"أدخل بيانات الأطراف الآن. لبقية الحقول افتح نموذج إنشاء دعوى في الموقع واختر «نسخ للتحرير».":"القوائم من آخر نسخة محفوظة من الموقع. تحقق من القوائم المرتبطة عند الاتصال. أعد إرفاق الملفات يدوياً.",13,0xff485f70);
        guide.setPadding(dp(6),dp(2),dp(6),dp(10));guide.setLineSpacing(dp(2),1f);
        JSONArray fields=doc.getJSONArray("fields");String section="";LinearLayout c=null;
        for(int i=0;i<fields.length();i++){
            JSONObject field=fields.getJSONObject(i);JSONArray key=new JSONArray(field.getString("key"));
            String name=key.optString(1),type="rich-text".equals(key.optString(0))?"textarea":key.optString(2);
            String next="تفاصيل الدعوى";
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("^(Plaintiffs|Defendants|Attachments)\\[(\\d+)\\]").matcher(name);
            if(m.find())next=(name.startsWith("Plaintiffs")?"المدعي":name.startsWith("Defendants")?"المدعى عليه":"المرفق")+"  "+(1+Integer.parseInt(m.group(2)));
            if(!section.equals(next)){
                if(c!=null&&section.startsWith("المدعي "))partyButton(c,0);
                if(c!=null&&section.startsWith("المدعى عليه "))partyButton(c,1);
                section=next;c=card(section);
            }
            JSONObject meta=field.getJSONObject("meta");
            String title=meta.optString("label");if(title.equals("lawsDetlsEditor"))title="تفاصيل الدعوى";if(title.equals("lawsResEditor"))title="أسباب الدعوى";if(title.equals("plaReqEditor"))title="طلبات المدعي";if(title.isEmpty())title=name;
            label(c,title+(meta.optBoolean("required")?" *":""),15,INK);
            if(type.equals("select-one")){
                JSONArray options=optionsFor(field,name);Button pick=new Button(this);
                pick.setMinHeight(dp(48));pick.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);pick.setPadding(dp(12),dp(8),dp(12),dp(8));pick.setBackground(bg(0xfff3f9f8,0xffbadad5));pick.setTextColor(TEAL);pick.setText("اختر من القائمة");
                String[] labels=new String[options.length()],values=new String[options.length()];
                for(int j=0;j<values.length;j++){
                    JSONArray pair=options.getJSONArray(j);labels[j]=pair.getString(1);values[j]=pair.getString(0);
                    if(values[j].equals(field.optString("value")))pick.setText(labels[j]);
                }
                if(values.length==0){
                    if(values.length==0)pick.setText(field.optString("value",""));
                    pick.setText(pick.getText()+"   •   تغيير في الموقع");
                    pick.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("قائمة مرتبطة بالموقع")
                        .setMessage("افتح نموذج الوزارة ووافق على التعبئة ثم غيّر الاختيار هناك لتحديث بقية القوائم. لن يتم الإرسال تلقائياً.")
                        .setPositiveButton("فتح النموذج",(a,b)->{if(save()){Intent intent=new Intent(this,MainActivity.class);intent.putExtra("draft",id);startActivityForResult(intent,10);}}).setNegativeButton("إلغاء",null).show());
                }else pick.setOnClickListener(v->new AlertDialog.Builder(this).setItems(labels,(d,k)->{
                    pick.setText(labels[k]);change(field,"value",values[k]);
                    if(java.util.Arrays.asList(cascade).contains(name))cascadeChanged(name);
                    else if(meta.optBoolean("linked"))status.setText("اختيار محلي • تحقق عند الاتصال");
                }).show());c.addView(pick,-1,-2);
            }else if(type.equals("checkbox")){
                CheckBox cb=new CheckBox(this);cb.setChecked(field.optBoolean("value"));cb.setText("تحديد");
                cb.setOnCheckedChangeListener((b,on)->change(field,"value",on));c.addView(cb);
            }else if(type.equals("radio")||type.equals("select-multiple")){
                if(type.equals("radio")){
                    RadioButton radio=new RadioButton(this);radio.setText(title);radio.setChecked(field.optBoolean("value"));c.addView(radio);
                    radio.setOnClickListener(v->{
                        try{
                            for(int j=0;j<fields.length();j++){
                                JSONObject other=fields.getJSONObject(j);JSONArray parts=new JSONArray(other.getString("key"));
                                if("radio".equals(parts.optString(2))&&!name.isEmpty()&&name.equals(parts.optString(1)))other.put("value",false);
                            }
                            change(field,"value",true);int y=scroll.getScrollY();render();scroll.post(()->scroll.scrollTo(0,y));
                        }catch(Exception ex){status.setText("راجع الاختيار في الموقع");}
                    });
                }else{
                    JSONArray options=meta.getJSONArray("options");
                    for(int j=0;j<options.length();j++){
                        JSONArray opt=options.getJSONArray(j);String value=opt.getString(0);
                        CheckBox check=new CheckBox(this);check.setText(opt.optString(1));
                        JSONArray values=field.getJSONArray("value");
                        for(int k=0;k<values.length();k++)if(value.equals(values.optString(k)))check.setChecked(true);
                        check.setOnCheckedChangeListener((b,on)->{
                            JSONArray result=new JSONArray(),old=field.optJSONArray("value");
                            for(int k=0;k<options.length();k++){
                                String x=options.optJSONArray(k).optString(0);boolean selected=false;
                                for(int h=0;h<old.length();h++)if(x.equals(old.optString(h)))selected=true;
                                if(x.equals(value)?on:selected)result.put(x);
                            }
                            change(field,"value",result);
                        });c.addView(check);
                    }
                }
            }else input(c,field,"value",name,type);
        }
        if(c!=null&&section.startsWith("المدعي "))partyButton(c,0);
        if(c!=null&&section.startsWith("المدعى عليه "))partyButton(c,1);
        LinearLayout notes=card("ملاحظات محلية");
        label(notes,"لصياغة الموضوع والطلبات • انسخها يدوياً إلى الموقع",14,INK);
        input(notes,doc,"notes","","textarea");syncLock();
    }
    private void input(LinearLayout c,JSONObject f,String key,String name,String type){
        EditText e=new EditText(this);e.setSaveEnabled(false);e.setTextSize(16);e.setTextColor(INK);
        e.setBackground(bg(0xfff7fafc,0xffcbdce6));e.setPadding(dp(12),dp(10),dp(12),dp(10));
        e.setMinHeight(dp(50));
        if(type.equals("textarea")){e.setMinLines(4);e.setGravity(Gravity.TOP|Gravity.START);}
        else e.setSingleLine(true);
        if(name.endsWith("LitPhone")||type.equals("tel"))e.setInputType(InputType.TYPE_CLASS_PHONE);
        if(name.endsWith("LitEmail")||type.equals("email"))e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        JSONObject rules=f.optJSONObject("meta");
        if(rules==null)rules=new JSONObject();
        final JSONObject r=rules;
        int max=r.optInt("max",-1),min=r.optInt("min",-1);
        e.setHint(r.optString("hint",""));
        e.setText(f.optString(key,""));
        if(max>=0)e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        c.addView(e,-1,-2);ModernDialog.field(e);
        TextView hint=label(c,"",12,TEAL);
        Runnable update=()->{
            String v=e.getText().toString();int n=v.length();
            String err="";
            if(r.optBoolean("required")&&v.trim().isEmpty())err="مطلوب";
            else if(n>0&&n<min)err="ينقص "+(min-n);
            else if(max>=0&&n>max)err="تجاوز الحد";
            else if(n>0&&(r.optBoolean("email")||name.endsWith("LitEmail"))&&!android.util.Patterns.EMAIL_ADDRESS.matcher(v).matches())err="تحقق من البريد";
            if(type.equals("number")&&n>0){
                try{
                    double x=Double.parseDouble(v);
                    if(x<r.optDouble("low",Double.NEGATIVE_INFINITY)||x>r.optDouble("high",Double.POSITIVE_INFINITY))err="خارج النطاق";
                }catch(Exception ex){err="أدخل رقماً";}
            }
            boolean showError=!err.isEmpty()&&(n>0||e.hasFocus());
            boolean count=max>=0||type.equals("textarea");
            hint.setVisibility(showError||count?View.VISIBLE:View.GONE);
            hint.setPadding(dp(4),0,dp(4),dp(4));
            hint.setText((showError?err:"")+(showError&&count?"  •  ":"")+
                (max>=0?n+" من "+max:count?"عدد الأحرف "+n:""));
            hint.setTextColor(showError?0xffa92f36:ModernDialog.MUTED);
        };
        e.setOnFocusChangeListener((view,focused)->update.run());
        update.run();
        e.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int n){}
            public void onTextChanged(CharSequence s,int a,int b,int n){}
            public void afterTextChanged(Editable s){update.run();change(f,key,s.toString());}
        });
        if(type.equals("date")||r.optBoolean("date")){
            String mask=r.optString("hint","").toLowerCase(Locale.US);
            String sep=mask.contains("/")?"/":"-";
            String format=type.equals("date")?"yyyy-MM-dd":mask.startsWith("dd")?"dd"+sep+"MM"+sep+"yyyy":"yyyy"+sep+"MM"+sep+"dd";
            java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat(format,Locale.US);
            fmt.setLenient(false);
            Runnable pick=()->{
                Calendar cal=Calendar.getInstance();
                try{cal.setTime(fmt.parse(e.getText().toString()));}catch(Exception ignored){}
                DatePickerDialog dialog=new DatePickerDialog(this,(view,y,m,d)->{
                    cal.set(y,m,d);e.setText(fmt.format(cal.getTime()));
                },cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH));
                try{dialog.getDatePicker().setMinDate(fmt.parse(r.optString("low")).getTime());}catch(Exception ignored){}
                try{dialog.getDatePicker().setMaxDate(fmt.parse(r.optString("high")).getTime());}catch(Exception ignored){}
                dialog.show();
            };
            e.setFocusable(false);e.setOnClickListener(v->pick.run());
            LinearLayout row=box(true);c.addView(row,-1,-2);
            action(row,"📅  اختيار التاريخ",false,pick);action(row,"مسح",false,()->e.setText(""));
        }
    }
}
