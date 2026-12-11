package org.adnan.draftassistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.webkit.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.UUID;

public final class MainActivity extends Activity {
    private static final String HOME="https://judg.moj.gov.ye:8065/";
    private static final String FORM=HOME+"Lawsuits/CreateCombined";
    private WebView web;
    private WebView localForm;
    private String archiveScript, archiveSession;
    private long archiveVisit = -1;
    private TextView archiveStatus;
    private boolean isMinistryForm(String url){
        if(!trusted(url))return false;
        String path=Uri.parse(url).getEncodedPath();
        return "/Lawsuits/CreateCombined".equalsIgnoreCase(path) || "/Lawsuits/CreateCombined/".equalsIgnoreCase(path);
    }
    private void checkArchive(long visit,int retries){
        if(visit!=pageVisit || isDestroyed() || !usable() || !isMinistryForm(web.getUrl()) || archiveVisit==visit)return;
        web.evaluateJavascript("!!document.getElementById('da-mobile') && !document.querySelector('input[type=password]') && !!document.getElementsByName('Plaintiffs[0].LitName').length && !!document.getElementsByName('Defendants[0].LitName').length",result->{
            if(visit!=pageVisit || isDestroyed() || !usable() || !isMinistryForm(web.getUrl()) || archiveVisit==visit)return;
            if("true".equals(result)){archivePage();return;}
            if(retries>0)handler.postDelayed(()->checkArchive(visit,retries-1),1000);
            else archiveStatus.setText("لم يكتمل نموذج الدعوى. اضغط هنا لإعادة محاولة الحفظ");
        });
    }
    private java.io.File archiveFile(){return new java.io.File(getFilesDir(),"ministry-v19.html");}
    private void archivePage(){
        if(archiveVisit==pageVisit || !isMinistryForm(web.getUrl()))return;
        archiveVisit=pageVisit;
        final long visit=pageVisit;
        archiveStatus.setText("جارٍ حفظ صفحة الوزارة الأصلية…");
        evaluate("archiveHtml",null,j->{
            if(visit!=pageVisit||isDestroyed())return;
            java.io.File temp=null;
            try{
                String html=j.getString("html");
                if(html.length()<200||html.length()>12000000)throw new java.io.IOException("size");
                temp=java.io.File.createTempFile("ministry-", ".html",getFilesDir());
                try(java.io.FileOutputStream out=new java.io.FileOutputStream(temp)){
                    out.write(html.getBytes(StandardCharsets.UTF_8));out.getFD().sync();
                }
                if(!temp.renameTo(archiveFile()))throw new java.io.IOException("rename");
                archiveStatus.setText("تم حفظ الصفحة");note("تم تنزيل الصفحة");
            }catch(Exception ex){if(temp!=null)temp.delete();archiveVisit=-1;archiveStatus.setText("فشل حفظ الصفحة؛ اضغط لإعادة المحاولة");}
        });
        handler.postDelayed(()->{if(visit==pageVisit&&!archiveFile().isFile()){archiveVisit=-1;archiveStatus.setText("لم يتم حفظ الصفحة؛ اضغط لإعادة المحاولة");}},10000);
    }
    private long pageVisit;
    private JSONObject localDoc;
    private String localId;
    private boolean localDirty,localMode;
    private long lastOptionsPoll;
    private String previousOptionsFingerprint;
    private void learnBrowserOptions(){
        if(!usable()||busy||candidate!=null||!Uri.parse(FORM).getPath().equals(Uri.parse(web.getUrl()).getPath()))return;
        long now=android.os.SystemClock.elapsedRealtime();if(now-lastOptionsPoll<1600)return;lastOptionsPoll=now;
        evaluate("offline",null,j->{
            try{
                org.json.JSONArray fields=j.optJSONArray("fields");if(fields==null)return;
                org.json.JSONArray fingerprint=new org.json.JSONArray();
                for(int i=0;i<fields.length();i++){
                    JSONObject f=fields.getJSONObject(i),meta=f.optJSONObject("meta");
                    if(meta!=null&&meta.optJSONArray("options")!=null)fingerprint.put(new org.json.JSONArray().put(f.optString("key")).put(meta.optString("context")).put(meta.optJSONArray("options")));
                }
                String current=fingerprint.toString();
                if(current.equals(previousOptionsFingerprint)){store.cacheOptions(j);cacheBrowserTemplate(j);}
                previousOptionsFingerprint=current;
            }catch(Exception ignored){}
        });
    }
    private final Runnable localSave=()->saveLocal();
    private void cacheBrowserTemplate(JSONObject snapshot){
        try{
            if(snapshot.has("error")||snapshot.optJSONArray("rows")==null||snapshot.getJSONArray("rows").optInt(0)<1||snapshot.getJSONArray("rows").optInt(1)<1)return;
            JSONObject blank=Cases.blank(snapshot);
            if(blank.toString().length()<500000){
                try{if(blank.toString().equals(store.load("browser_template_v1").toString()))return;}catch(Exception ignored){}
                store.save("browser_template_v1",blank);
            }
        }catch(Exception ignored){}
    }
    private boolean saveLocal(){
        if(!localMode||!localDirty)return true;
        try{
            if(localDoc.toString().length()>500000||store.locked(localId)||store.duplicate(localDoc))throw new IllegalStateException();
            store.save(localId,localDoc);
            getSharedPreferences("editor",0).edit().putString("lastDraft",localId).apply();
            localDirty=false;note("مسودة محفوظة على الجهاز • دون اتصال");return true;
        }catch(Exception ex){note("تعذر حفظ المسودة المحلية");return false;}
    }
    private void localChange(JSONObject field,Object value){
        try{field.put("value",value);localDirty=true;handler.removeCallbacks(localSave);handler.postDelayed(localSave,350);}catch(Exception ignored){}
    }
    private void offlineBrowser(String key){
        if(localMode&&!saveLocal())return;
        if(!archiveFile().isFile()){note("افتح نموذج الوزارة بالإنترنت أول مرة لحفظ الصفحة الأصلية");return;}
        try{
            JSONObject item=store.load(key==null?"browser_template_v1":key);
            if(item.optJSONObject("webBackup")!=null)item=item.getJSONObject("webBackup");
            if(item.optJSONArray("fields")==null)throw new IllegalStateException();
            localDoc=item;localId=key==null?UUID.randomUUID().toString():key;localDirty=false;
        }catch(Exception ex){note("لا توجد نسخة محلية؛ افتح نموذج الوزارة مرة واحدة بالإنترنت");return;}
        localMode=true;autoPaused=true;disarm();
        web.setVisibility(android.view.View.GONE);recovery.setVisibility(android.view.View.GONE);
        localForm.setVisibility(android.view.View.VISIBLE);
        archiveSession=UUID.randomUUID().toString();
        try{
            localForm.loadUrl(ARCHIVE_URL);
        }catch(Exception ex){localMode=false;localForm.setVisibility(android.view.View.GONE);web.setVisibility(android.view.View.VISIBLE);note("تعذر قراءة الصفحة المحفوظة");}
        if(localMode)note("وضع دون اتصال • لا يتم الإرسال إلى الوزارة");
    }
    private static final String[] CASCADE={"Lawsuit.LawsTypeNo","Lawsuit.Side1No","Lawsuit.Side2No"};
    private JSONObject localField(String name){
        org.json.JSONArray fields=localDoc.optJSONArray("fields");
        if(fields!=null)for(int i=0;i<fields.length();i++)try{JSONObject f=fields.getJSONObject(i);if(name.equals(Cases.key(f).optString(1)))return f;}catch(Exception ignored){}
        return null;
    }
    private int cascadeIndex(String name){return java.util.Arrays.asList(CASCADE).indexOf(name);}
    private String localContext(int index){
        org.json.JSONArray context=new org.json.JSONArray();
        for(int i=0;i<index;i++){JSONObject f=localField(CASCADE[i]);context.put(f==null?"":f.optString("value"));}
        return context.toString();
    }
    private org.json.JSONArray localOptions(JSONObject f,String name){
        JSONObject meta=f.optJSONObject("meta");
        int index=cascadeIndex(name);
        if(index>0){
            String context=localContext(index);
            org.json.JSONArray cached=store.cachedOptions(name,context);
            if(cached.length()>0)return cached;
            if(meta!=null&&context.equals(meta.optString("context"))&&meta.optJSONArray("options")!=null)return meta.optJSONArray("options");
            return new org.json.JSONArray();
        }
        return meta!=null&&meta.optJSONArray("options")!=null?meta.optJSONArray("options"):new org.json.JSONArray();
    }
    private void selectLocal(JSONObject field,String name,String value){
        if(!localMode||store.locked(localId)||value.equals(field.optString("value")))return;
        localChange(field,value);
        int index=cascadeIndex(name);
        if(index<0)return;
        try{
            for(int i=index+1;i<CASCADE.length;i++){
                JSONObject child=localField(CASCADE[i]);if(child==null)continue;
                child.put("value","");
                JSONObject meta=child.optJSONObject("meta");
                if(meta!=null){org.json.JSONArray options=localOptions(child,CASCADE[i]);meta.put("context",localContext(i));meta.put("options",options);}
            }
            localDirty=true;renderLocal();
        }catch(Exception ex){note("تعذر تحديث الخيارات التابعة");}
    }
    private void renderLocal(){
        try{
            JSONObject view=new JSONObject(localDoc.toString());
            org.json.JSONArray fields=view.getJSONArray("fields");
            for(int i=0;i<fields.length();i++){
                JSONObject f=fields.getJSONObject(i);
                org.json.JSONArray key=Cases.key(f);
                if("select-one".equals(key.optString(2)))f.put("archiveOptions",localOptions(f,key.optString(1)));
            }
            localForm.evaluateJavascript(archiveScript+"("+view+","+store.locked(localId)+","+JSONObject.quote(archiveSession)+")",ok->{
                if(!localMode)return;
                if("true".equals(ok)){localForm.scrollTo(0,localForm.getScrollY());localForm.setVisibility(android.view.View.VISIBLE);note("صفحة الوزارة محفوظة • دون اتصال");}
                else note("تعذر عرض النموذج المحفوظ؛ افتح الصفحة مجدداً بالإنترنت");
            });
        }catch(Exception ex){note("تعذر تعبئة الصفحة المحفوظة");}
    }
    private static final String ARCHIVE_URL="https://offline.invalid/ministry/form.html";
    private WebView archiveView(){
        WebView v=new WebView(this);
        WebSettings settings=v.getSettings();
        settings.setUseWideViewPort(true);settings.setLoadWithOverviewMode(true);
        settings.setBuiltInZoomControls(true);settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setBlockNetworkLoads(false);settings.setJavaScriptEnabled(true);
        v.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,String url){return true;}
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                if(r.isForMainFrame() && ARCHIVE_URL.equals(r.getUrl().toString())){
                    try{return new WebResourceResponse("text/html","UTF-8",new java.io.FileInputStream(archiveFile()));}
                    catch(java.io.IOException ex){return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",java.util.Collections.emptyMap(),new java.io.ByteArrayInputStream(new byte[0]));}
                }
                return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",java.util.Collections.emptyMap(),new java.io.ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageFinished(WebView w,String url){if(localMode&&ARCHIVE_URL.equals(url))renderLocal();}
            @Override public void onReceivedError(WebView w,WebResourceRequest r,WebResourceError error){if(localMode&&r.isForMainFrame())note("تعذر فتح ملف الوزارة المحلي: "+error.getErrorCode());}
        });
        v.addJavascriptInterface(new Object(){
            @JavascriptInterface public void record(String message,String data){runOnUiThread(()->{
                if(!localMode||!archiveSession.equals(message)||store.locked(localId))return;
                try{
                    org.json.JSONArray event=new org.json.JSONArray(data);
                    if("append".equals(event.getString(0))){int side=event.getInt(1);if(side==0||side==1)appendLocal(side);return;}
                    org.json.JSONArray change=event.getJSONArray(1),fields=localDoc.getJSONArray("fields");
                    for(int i=0;i<fields.length();i++){
                        JSONObject f=fields.getJSONObject(i);
                        if(!f.getString("key").equals(change.getString(0)))continue;
                        String name=Cases.key(f).optString(1);
                        if(cascadeIndex(name)>=0)selectLocal(f,name,change.getString(1));
                        else localChange(f,change.get(1));
                        break;
                    }
                }catch(Exception ex){note("تعذر تسجيل التغيير");}
            });}
        },"ArchiveDraft");
        return v;
    }
    private void appendLocal(int side){try{Cases.append(localDoc,side);localDirty=true;saveLocal();renderLocal();}catch(Exception ex){note("تعذر إضافة الطرف");}}
    private void returnOnline(){
        if(!saveLocal())return;
        String key=localId;
        if(!localMode)return;
        localMode=false;localForm.setVisibility(android.view.View.GONE);web.setVisibility(android.view.View.VISIBLE);
        source=null;try{if(!store.locked(key)){store.load(key);source=key;}}catch(Exception ignored){}
        offered=false;tracking=null;nonce=null;candidate=null;autoPaused=false;openEntry();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void recordBar(LinearLayout root){
        LinearLayout row=new LinearLayout(this);row.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_RTL);
        row.setPadding(dp(4),dp(4),dp(4),dp(4));row.setBackgroundColor(0xfff2f6fa);
        String[] titles={"المسودات","المرفوعة","الفاشلة"};
        int[] colors={0xff304f9b,0xff006957,0xffa13440};
        for(int i:new int[]{1,0,2}){
            Button b=button(titles[i],()->records(i));
            b.setTextSize(15);b.setTypeface(null,1);b.setPadding(0,0,0,0);b.setMinWidth(0);b.setMinimumWidth(0);
            android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
            shape.setColor(colors[i]);shape.setCornerRadius(dp(12));b.setBackground(shape);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(dp(3),0,dp(3),0);row.addView(b,p);
        }
        root.addView(row,-1,-2);
    }
    private void records(int bucket){
        new RecordDialog(this,store,key->{
            preserveNewBeforeOpen(()->openRecord(key));
        },key->{if(key.equals(activeId)){autoPaused=true;disarm();}if(key.equals(source)){source=null;tracking=null;nonce=null;}}).browse(bucket);
    }
    private void preserveNewBeforeOpen(Runnable next){
        if(localMode){if(saveLocal())next.run();return;}
        if(busy||candidate!=null){note("انتظر اكتمال الحفظ أو الاستعادة ثم أعد المحاولة");return;}
        if(!usable()||!Uri.parse(FORM).getPath().equals(Uri.parse(web.getUrl()).getPath())){next.run();return;}
        // An existing record must never be copied into a new draft.
        if(linked||source!=null||tracking!=null){
            if(activeId!=null&&!store.locked(activeId))capture(true,next);
            else next.run();
            return;
        }
        evaluate("offline",null,j->{
            if(j.has("error")||j.optJSONArray("rows")==null){note("تعذر قراءة البيانات الحالية؛ لم يتم فتح سجل آخر");return;}
            if(!hasTypedContent(j)){next.run();return;}
            try{
                if(j.toString().length()>500000)throw new IllegalStateException();
                jSafe(j);
                if(!store.duplicate(j)){
                    String id=activeId==null?UUID.randomUUID().toString():activeId;
                    store.save(id,j);
                    getSharedPreferences("editor",0).edit().putString("lastDraft",id).commit();
                    source=id;lastSaved=j.toString();
                }
                next.run();
            }catch(Exception ex){note("تعذر حفظ البيانات الجديدة؛ لم يتم فتح سجل آخر");}
        });
    }
    private void openRecord(String key){
            if(localMode){offlineBrowser(key);return;}
            if(store.locked(key)){
                try{
                    JSONObject data=store.load(key);
                    if(data.optJSONObject("webBackup")!=null)data=data.optJSONObject("webBackup");
                    StringBuilder detail=new StringBuilder(store.outcome(key));
                    org.json.JSONArray fields=data.getJSONArray("fields");
                    for(int i=0;i<fields.length();i++){
                        JSONObject f=fields.getJSONObject(i),meta=f.optJSONObject("meta");
                        String text=f.optString("value"),label=Cases.key(f).optString(1);
                        if(text.trim().isEmpty())continue;
                        if(meta!=null){
                            label=meta.optString("label",label);
                            org.json.JSONArray options=meta.optJSONArray("options");
                            if(options!=null)for(int k=0;k<options.length();k++){
                                org.json.JSONArray opt=options.getJSONArray(k);if(text.equals(opt.optString(0))){text=opt.optString(1);break;}
                            }
                        }
                        detail.append("\n\n").append(label).append("\n").append(text);
                    }
                    new AlertDialog.Builder(this).setTitle("تفاصيل الدعوى").setMessage(detail.toString()).setPositiveButton("إغلاق",null).show();
                }catch(Exception ignored){note("تعذر عرض السجل");}
                return;
            }
            Runnable show=()->{
                if(usable()&&FORM.equals(web.getUrl()))restore(key);
                else new AlertDialog.Builder(this).setTitle("فتح النموذج").setMessage("ستغادر الصفحة الحالية. احفظ أي تغييرات قبل المتابعة.")
                    .setPositiveButton("فتح",(a,b)->{source=key;tracking=null;nonce=null;offered=false;routing=true;step=0;web.loadUrl(FORM);})
                    .setNegativeButton("إلغاء",null).show();
            };
            show.run();
    }

    private String source, tracking, nonce, candidate;
    private boolean offered,checking,routing=true,linked,autoPaused;
    private int step;
    private boolean loginPage;
    private void openEntry(){
        routing=true;step=0;loginPage=false;
        boolean seen=getSharedPreferences("webSession",0).getBoolean("formReached",false);
        web.loadUrl(seen?FORM:HOME);
    }
    private void expand(JSONObject draft,long token,int wait){
        if(token!=generation||!usable()||isDestroyed()||isFinishing())return;
        if(draft.optJSONArray("rows")==null){restoreStep(draft,"parents",60,token);return;}
        JSONObject request=new JSONObject();
        try{request.put("rows",draft.getJSONArray("rows")).put("page",draft.optString("page")).put("starter",draft.optBoolean("starter"));}catch(Exception ignored){}
        evaluate("expand",request,j->{
            if(j.optBoolean("added")||(j.optBoolean("pending")&&wait>0)){
                note("جارٍ تجهيز صفوف الأطراف");
                handler.postDelayed(()->expand(draft,token,j.optBoolean("added")?8:wait-1),450);
            }else restoreStep(draft,"parents",60,token);
        });
    }
    private void layoutPage(){
        evaluate("layout",null,j->{
            if("auth".equals(j.optString("error"))){
                loginPage=true;step=0;
                note("سجل الدخول إلى موقع الوزارة أولاً");
                return;
            }
            if(!j.optBoolean("lawsuit")){
                if(!j.has("error")&&routing&&step==0&&tracking==null&&!Uri.parse(FORM).getPath().equals(Uri.parse(web.getUrl()).getPath())){
                    step=1;web.loadUrl(FORM);
                }
                return;
            }
            loginPage=false;
            getSharedPreferences("webSession",0).edit().putBoolean("formReached",true).apply();
            CookieManager.getInstance().flush();
            routing=false;
            evaluate("offline",null,snapshot->{try{if(!snapshot.has("error")){cacheBrowserTemplate(snapshot);store.cacheOptions(snapshot);checkArchive(pageVisit,15);}}catch(Exception ignored){}});
            String path=j.optString("path");
            if(path.matches("/[a-zA-Z0-9_/-]+")&&!path.equals("/"))getSharedPreferences("editor",0).edit().putString("path",path).apply();
            if(source!=null&&!offered&&tracking==null){
                offered=true;
                restore(source);
            }
        });
    }
    private void checkResult(){
        if(!usable()||tracking==null||checking)return;
        final String key=tracking,token=nonce;
        checking=true;
        evaluate("result",object(token),j->{
            checking=false;
            if(!token.equals(nonce))return;
            String s=j.optString("state");
            if(s.equals("saved")||s.equals("failed")||s.equals("unknown")){
                if(!s.equals("unknown")||!store.outcome(key).startsWith("نتيجة"))store.mark(key,s);note(store.outcome(key));
                if(!s.equals("unknown")){tracking=null;nonce=null;if(store.locked(key)){autoPaused=true;disarm();}}
            }
        });
    }
    private JSONObject object(String token){
        JSONObject data=new JSONObject();try{data.put("nonce",token);}catch(Exception ignored){}return data;
    }
    private void record(){
        String key=tracking!=null?tracking:source;
        if(store.bucket(key)==1){note("محفوظة بالوزارة • الرفع موقوف");return;}
        if(key==null){note("افتح مسودة من المحرر أولاً");return;}
        new AlertDialog.Builder(this).setTitle(store.outcome(key)).setMessage("بعد التحقق من قائمة الدعاوى في حسابك، سجّل نتيجة هذه المسودة يدوياً. لا يعيد هذا إرسال الدعوى.")
            .setNeutralButton("إغلاق",null).setPositiveButton("تأكدت من الحفظ",(d,w)->manual(key,"manualYes"))
            .setNegativeButton("تأكدت من الفشل",(d,w)->manual(key,"manualNo")).show();
    }
    private void manual(String key,String state){tracking=null;nonce=null;store.mark(key,state);note(store.outcome(key));}

    private TextView status;
    private DraftStore store;
    private String script, activeId, activeUrl, lastSaved;
    private long generation;
    private boolean busy, resumed, ready;
    private boolean pageFailed, blockedResource;
    private String loadingUrl=HOME;
    private ScrollView recovery;
    private TextView explanation;

    private static boolean sameDocument(String a,String b){
        return b!=null && Uri.parse(a).buildUpon().fragment(null).build().equals(
            Uri.parse(b).buildUpon().fragment(null).build());
    }

    private void openBrowser(){
        try{
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse(FORM))
                .addCategory(android.content.Intent.CATEGORY_BROWSABLE));
        }catch(android.content.ActivityNotFoundException | SecurityException ex){
            note("تعذر فتح المتصفح. افتح "+HOME+" يدوياً");
        }
    }

    private void addRecovery(LinearLayout root){
        recovery=new ScrollView(this);
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(20*getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        explanation=new TextView(this);
        explanation.setTextSize(17);
        explanation.setTextIsSelectable(true);
        panel.addView(explanation);
        panel.addView(button("فتح موقع الوزارة / تسجيل الدخول",()->{routing=true;step=0;web.loadUrl(HOME);}));
        panel.addView(button("فتح نموذج الدعوى",this::openEntry));
        panel.addView(button("فتح الموقع في المتصفح",this::openBrowser));
        TextView hint=new TextView(this);
        hint.setText("الحفظ التلقائي للمسودات يعمل داخل التطبيق فقط. إذا ظهر تحذير أمان في المتصفح فلا تدخل بياناتك.");
        panel.addView(hint);
        recovery.addView(panel);
        recovery.setVisibility(android.view.View.GONE);
        root.addView(recovery,new LinearLayout.LayoutParams(-1,0,1));
    }
    private android.widget.ProgressBar progress;
    private String pendingSchema;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean switchingOffline;
    private boolean physicallyOffline(){
        ConnectivityManager c=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        NetworkCapabilities n=c.getNetworkCapabilities(c.getActiveNetwork());
        return n==null || !n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
    private void switchOnDisconnect(){
        if(localMode||switchingOffline||!usable()||!isMinistryForm(web.getUrl())||!physicallyOffline()||!archiveFile().isFile()||busy||candidate!=null)return;
        switchingOffline=true;
        final long visit=pageVisit;
        evaluate("offline",null,j->{
            switchingOffline=false;
            if(visit!=pageVisit||localMode||!physicallyOffline()||j.has("error")||j.optJSONArray("fields")==null)return;
            try{
                String id=activeId!=null?activeId:source;
                if(id!=null&&store.locked(id)){offlineBrowser(id);return;}
                cacheBrowserTemplate(j);
                if(hasValues(j)){
                    if(id==null)id=UUID.randomUUID().toString();
                    jSafe(j);
                    if(j.toString().length()>500000)throw new IllegalStateException();
                    if(linked&&source!=null&&source.equals(id)){
                        JSONObject root=store.load(id);root.put("webBackup",j);store.save(id,root);
                    }else store.save(id,j);
                    getSharedPreferences("editor",0).edit().putString("lastDraft",id).commit();
                }
                final int position=web.getScrollY();
                offlineBrowser(id);
                if(localMode)localForm.postDelayed(()->{if(localMode)localForm.scrollTo(0,position);},700);
            }catch(Exception ex){note("تعذر نقل البيانات؛ أبقينا الصفحة الحالية");}
        });
        handler.postDelayed(()->switchingOffline=false,2500);
    }
    private final Runnable tick=new Runnable(){public void run(){if(resumed){refreshPortalStatus();switchOnDisconnect();if(!switchingOffline&&!localMode){autoCapture();checkResult();learnBrowserOptions();}handler.postDelayed(this,500);}}};
    private boolean trusted(String u){
        if(u==null)return false;
        Uri a=Uri.parse(u);
        return "https".equalsIgnoreCase(a.getScheme())&&"judg.moj.gov.ye".equalsIgnoreCase(a.getHost())&&a.getPort()==8065&&a.getUserInfo()==null;
    }
    private String network(){
        ConnectivityManager c=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        NetworkCapabilities n=c.getNetworkCapabilities(c.getActiveNetwork());
        return n!=null&&n.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?"اتصال متاح":"الاتصال غير مؤكد";
    }
    private String lastNote="الحفظ متوقف";
    private void note(String s){boolean changed=!s.equals(lastNote);lastNote=s;refreshPortalStatus();if(changed&&status!=null&&!s.startsWith("محفوظ محلياً:"))Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void disarm(){activeId=null;activeUrl=null;lastSaved=null;generation++;busy=false;}
    private Button button(String label, Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(0xffffffff);b.setBackgroundColor(0xff006c63);b.setPadding(24,8,24,8);b.setOnClickListener(v->action.run());return b;}
    private void toolbarButton(LinearLayout row,String title,Runnable task,boolean primary){
        Button b=button(title,task);b.setTextSize(13);b.setTypeface(null,1);b.setMinimumWidth(0);b.setMinWidth(0);b.setMinHeight(dp(46));b.setPadding(dp(5),dp(6),dp(5),dp(6));b.setTextColor(primary?0xffffffff:ModernDialog.TEAL);
        b.setBackground(ModernDialog.shape(this,primary?ModernDialog.TEAL:ModernDialog.PALE,0,12));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(b,p);
    }
    private void webLibrary(){
        records(-1);
    }
    private void webTools(){
        if(localMode){
            ModernDialog.choose(this,"أدوات النسخة المحفوظة","صفحة الوزارة على الهاتف",
                new String[]{"دعوى جديدة","إضافة مدعٍ","إضافة مدعى عليه","عودة للموقع"},
                new String[]{"فتح نموذج فارغ","طرف جديد","طرف جديد","فتح الصفحة المتصلة"},
                new String[]{"+","+","+","↗"},(d,i)->{
                    if(i==0)offlineBrowser(null);
                    else if(i==3)returnOnline();
                    else if(!store.locked(localId))appendLocal(i-1);
                });
            return;
        }
        ModernDialog.choose(this,"أدوات الموقع","إدارة النموذج والاتصال",
            new String[]{"إنشاء دعوى","نسخ للتحرير","نتيجة الحفظ","تسجيل الدخول / الرئيسية","إعادة التحميل","إيقاف الحفظ","فحص الحقول"},
            new String[]{"فتح نموذج جديد","حفظ بنية النموذج محلياً","تسجيل نتيجة الرفع","فتح الصفحة الرئيسية للوزارة","تحديث الصفحة الحالية","إيقاف الحفظ التلقائي","عرض بنية الحقول"},
            new String[]{"+","⇩","✓","↗","↻","Ⅱ","≡"},(d,i)->{
                switch(i){
                    case 0: Runnable next=()->{disarm();source=null;tracking=null;nonce=null;candidate=null;autoPaused=false;routing=true;step=0;offered=true;web.loadUrl(FORM);};if(activeId!=null)capture(true,next);else next.run();break;
                    case 1: offlineCopy();break;
                    case 2: record();break;
                    case 3: routing=true;step=0;web.loadUrl(HOME);break;
                    case 4: reloadCurrent();break;
                    case 5: autoPaused=true;disarm();note("الحفظ متوقف");break;
                    case 6: schema();break;
                }
            });
    }
    private void openSavedPage(){
        if(localMode){note("الصفحة المحفوظة مفتوحة");return;}
        if(!archiveFile().isFile()){note("نزّل الصفحة أولاً");return;}
        preserveNewBeforeOpen(()->offlineBrowser(source!=null&&!store.locked(source)?source:null));
    }
    private void downloadArchive(){
            if(localMode||physicallyOffline()){note("اتصل بالإنترنت وافتح نموذج الوزارة لتنزيل الصفحة");return;}
            if(!usable()||!isMinistryForm(web.getUrl())){note("افتح نموذج الدعوى أولاً");return;}
            archiveStatus.setText("جارٍ تجهيز الصفحة للحفظ…");
            final long visit=pageVisit;
            evaluate("layout",null,j->{
                if(visit!=pageVisit||localMode||!j.optBoolean("lawsuit")){note("لم يكتمل نموذج الوزارة");return;}
                evaluate("offline",null,snapshot->{
                    if(visit!=pageVisit||localMode)return;
                    try{
                        if(snapshot.has("error")||snapshot.optJSONArray("fields")==null)throw new IllegalStateException();
                        cacheBrowserTemplate(snapshot);store.cacheOptions(snapshot);
                        archiveVisit=-1;checkArchive(visit,15);
                    }catch(Exception e){note("تعذر حفظ بيانات الصفحة؛ أعد المحاولة");}
                });
            });
    }

    private void openLocalEditor(String key){
        android.content.Intent i=new android.content.Intent(this,OfflineActivity.class);
        i.putExtra("editorDraft",key==null?"":key);startActivity(i);
    }
    private void saveCurrentDraft(){
        if(localMode){saveLocal();return;}
        if(activeId==null)newDraft();else capture(true);
    }
    private void showPortalOptions(android.view.View anchor){
        android.widget.PopupMenu menu=new android.widget.PopupMenu(this,anchor);
        String[] names={"المحرر المحلي","حفظ المسودة","تعبئة المسودة","أدوات الموقع","تبديل الاتصال","فتح الصفحة المحفوظة (بدون نت)","تنزيل / تحديث صفحة الوزارة"};
        for(int i=0;i<names.length;i++)menu.getMenu().add(0,i, i,names[i]);
        menu.setOnMenuItemClickListener(item->{
            switch(item.getItemId()){
                case 0: if(localMode){if(saveLocal())openLocalEditor(localId);}else preserveNewBeforeOpen(()->openLocalEditor(source));break;
                case 1: saveCurrentDraft();break;
                case 2: if(localMode)records(0);else if(source!=null)restore(source);else records(0);break;
                case 3: webTools();break;
                case 4: if(localMode)returnOnline();else openSavedPage();break;
                case 5: openSavedPage();break;
                case 6: downloadArchive();break;
            }
            return true;
        });menu.show();
    }
    private void refreshPortalStatus(){
        if(status==null)return;
        boolean offline=localMode||physicallyOffline();
        status.setText(offline?"● بدون نت":"● متصل");
        status.setTextColor(offline?0xffff8585:0xffb9ebe1);
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        store=new DraftStore(this);
        try(InputStream in=getAssets().open("archive.js");java.util.Scanner reader=new java.util.Scanner(in,"UTF-8")){archiveScript=reader.useDelimiter("\\A").next();}catch(Exception ex){finish();return;}
        try(InputStream in=getAssets().open("forms.js"); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
            script=new String(out.toByteArray(),StandardCharsets.UTF_8);
        }catch(Exception e){finish();return;}
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        getWindow().setStatusBarColor(0xff15344b);
        LinearLayout bar=new LinearLayout(this);bar.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_RTL);
        bar.setBackgroundColor(ModernDialog.INK);bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12),dp(3),dp(8),dp(3));
        LinearLayout info=ModernDialog.column(this);
        info.addView(ModernDialog.text(this,"بوابة الوزارة • v26",15,0xffffffff,true));
        status=ModernDialog.text(this,"",12,0xffb9ebe1,false);status.setSingleLine(true);info.addView(status,-1,-2);
        archiveStatus=ModernDialog.text(this,"",11,0xffffffff,false);archiveStatus.setSingleLine(true);
        archiveStatus.setEllipsize(android.text.TextUtils.TruncateAt.END);
        archiveStatus.setVisibility(android.view.View.GONE);
        info.addView(archiveStatus,-1,-2);
        bar.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        Button options=new Button(this);options.setText("⋮");options.setTextSize(26);options.setTextColor(0xffffffff);
        options.setPadding(0,0,0,0);options.setMinWidth(0);options.setMinimumWidth(0);options.setMinHeight(0);options.setMinimumHeight(0);
        options.setContentDescription("خيارات بوابة الوزارة");options.setBackground(ModernDialog.shape(this,0xff28495e,0,12));
        options.setOnClickListener(v->showPortalOptions(options));
        bar.addView(options,new LinearLayout.LayoutParams(dp(44),dp(44)));root.addView(bar,-1,-2);
        source=getIntent().getStringExtra("draft");
        if(source==null&&!getIntent().getBooleanExtra("newCase",false)){String recent=getSharedPreferences("editor",0).getString("lastDraft",null);if(recent!=null&&!store.locked(recent)){try{store.load(recent);source=recent;}catch(Exception ignored){}}}
        progress=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        ModernDialog.progress(progress);root.addView(progress,new LinearLayout.LayoutParams(-1,-2));
        addRecovery(root);web=new WebView(this);root.addView(web,new LinearLayout.LayoutParams(-1,0,1));localForm=archiveView();localForm.setVisibility(android.view.View.GONE);root.addView(localForm,new LinearLayout.LayoutParams(-1,0,1));LinearLayout footer=new LinearLayout(this);footer.setPadding(dp(10),dp(3),dp(10),dp(3));footer.setBackgroundColor(0xfff2f6fa);
        Button recordsButton=button("سجل الدعاوى",this::webLibrary);recordsButton.setTextSize(14);recordsButton.setPadding(0,0,0,0);
        recordsButton.setMinHeight(0);recordsButton.setMinimumHeight(0);recordsButton.setBackground(ModernDialog.shape(this,ModernDialog.TEAL,0,12));
        footer.addView(recordsButton,new LinearLayout.LayoutParams(-1,dp(40)));root.addView(footer,-1,-2);
        setContentView(root);refreshPortalStatus();
        WebSettings s=web.getSettings();
        s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);
        WebView.setWebContentsDebuggingEnabled(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> cb,FileChooserParams params){
                if(!usable()||fileCallback!=null){cb.onReceiveValue(null);return true;}
                fileCallback=cb;
                fileUrl=web.getUrl();
                fileGeneration=generation;
                multipleFiles=params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE;
                new AlertDialog.Builder(MainActivity.this).setTitle("اختيار مرفق للموقع")
                    .setMessage("سيتمكن الموقع من قراءة الملف فور اختياره. لا تُحفظ الملفات في المسودة. أعد اختيارها عند الاستعادة.")
                    .setNegativeButton("إلغاء",(d,i)->finishFiles(null))
                    .setOnCancelListener(d->finishFiles(null))
                    .setPositiveButton("اختيار",(d,i)->{
                        if(!validPicker()){finishFiles(null);return;}
                        android.content.Intent pick=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                        pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                        pick.setType("*/*");
                        pick.putExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE,multipleFiles);
                        try{startActivityForResult(pick,PICK_FILES);}
                        catch(Exception ex){finishFiles(null);note("تعذر فتح منتقي الملفات");}
                    }).show();
                return true;
            }
            @Override public void onProgressChanged(WebView w,int p){progress.setProgress(p);progress.setVisibility(p<100&&!pageFailed?android.view.View.VISIBLE:android.view.View.GONE);}
        });
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){
                if(trusted(r.getUrl().toString()))return false;
                if(r.isForMainFrame())failPage("تم منع تحويل خارج عنوان الموقع الموثوق");
                return true;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView w,String u){
                if(trusted(u))return false;
                failPage("تم منع تحويل خارج عنوان الموقع الموثوق");return true;
            }
            @Override public void onPageStarted(WebView w,String u,android.graphics.Bitmap i){
                pageVisit++;
                archiveStatus.setText(archiveFile().isFile()?"نسخة صفحة الوزارة محفوظة على الهاتف":"افتح نموذج الدعوى لحفظ الصفحة على الهاتف");
                checking=false;linked=false;disarm();ready=false;pageFailed=false;blockedResource=false;
                loadingUrl=u;
                recovery.setVisibility(android.view.View.GONE);
                if(!localMode)w.setVisibility(android.view.View.VISIBLE);
                if(!trusted(u)){w.stopLoading();failPage("عنوان غير مسموح");return;}
                progress.setVisibility(android.view.View.VISIBLE);note("جارٍ فتح الموقع...");
            }
            @Override public void onPageFinished(WebView w,String u){
                progress.setVisibility(android.view.View.GONE);
                if(pageFailed||localMode)return;
                ready=trusted(u);
                if(ready&&u.equals(w.getUrl())){
                    layoutPage();checkResult();
                    long t=generation;handler.postDelayed(()->{if(usable()&&generation==t&&!isDestroyed())layoutPage();},1600);
                }
                if(ready&&blockedResource){note("حُجب مورد غير موثوق. راجع اكتمال النموذج");return;}
                note(ready?"تم فتح الموقع • أكمل تسجيل الدخول عند الحاجة":"عنوان غير مسموح");
            }
            @Override public void onReceivedSslError(WebView w,SslErrorHandler h,android.net.http.SslError e){
                h.cancel();
                String failed=e.getUrl();
                if(failed!=null && !sameDocument(failed,loadingUrl) && !sameDocument(failed,w.getUrl())){
                    blockedResource=true;
                    if(!pageFailed)note("حُجب مورد غير موثوق. راجع اكتمال النموذج");
                    return;
                }
                String reason=e.getPrimaryError()==android.net.http.SslError.SSL_UNTRUSTED
                    ?"تعذر التحقق من الجهة المصدرة لشهادة الموقع":"تعذر التحقق من شهادة الموقع";
                failPage(reason+" (رمز "+e.getPrimaryError()+")");
                String issuer=e.getCertificate()==null||e.getCertificate().getIssuedBy()==null?"":e.getCertificate().getIssuedBy().getDName();
                explanation.append("\n\nالجهة المصدرة كما وردت في الشهادة\n"+issuer+
                    "\n\nتحقق من ضبط الوقت تلقائياً وجرّب شبكة أخرى. إذا استمر الخطأ أرسل صورة هذه الشاشة للدعم.");
            }
            @Override public void onReceivedError(WebView w,WebResourceRequest r,WebResourceError e){
                if(r.isForMainFrame()&&!pageFailed)failPage("تعذر فتح الصفحة: "+e.getErrorCode()+" — "+e.getDescription());
            }
            @Override public void onReceivedHttpError(WebView w,WebResourceRequest r,WebResourceResponse e){
                if(r.isForMainFrame())failPage("خطأ استجابة الخادم HTTP "+e.getStatusCode());
            }
        });
        note("الحفظ متوقف");
        if(source!=null&&store.locked(source)){offlineBrowser(source);if(!localMode)openRecord(source);}
        else if(physicallyOffline())offlineBrowser(source);
        if(!localMode&&(source==null||!store.locked(source)))openEntry();
    }
    private void failPage(String message){
        if(tracking!=null){store.mark(tracking,"unknown");message+=" • تحقق من قائمة الدعاوى قبل إعادة الإرسال";}
        pageFailed=true;ready=false;disarm();
        progress.setVisibility(android.view.View.GONE);
        web.setVisibility(android.view.View.GONE);
        explanation.setText(message+"\n"+HOME);
        recovery.setVisibility(android.view.View.VISIBLE);
        recovery.scrollTo(0,0);
        note(message);
        if(!network().equals("اتصال متاح")&&tracking==null)offlineBrowser(source!=null&&!store.locked(source)?source:null);
    }
    private boolean usable(){return !localMode&&ready&&trusted(web.getUrl());}
    private interface Result {void accept(JSONObject j);}
    private void evaluate(String mode,JSONObject data,Result cb){
        if(!usable()){note("افتح صفحة الموقع أولاً");return;}
        final long g=generation;final String url=web.getUrl();
        web.evaluateJavascript(script+"("+JSONObject.quote(mode)+","+(data==null?"null":data.toString())+")",raw->{
            if(g!=generation||!url.equals(web.getUrl())||isFinishing())return;
            try{cb.accept(new JSONObject(raw));}catch(Exception e){busy=false;note("تعذر قراءة الحقول");}
        });
    }
    private void offlineCopy(){
        new AlertDialog.Builder(this).setTitle("نسخ نموذج الدعوى للجهاز")
            .setMessage("ستُحفظ نسخة مشفّرة من الحقول الظاهرة وقيمها وخياراتها دون الملفات. افتح الأقسام المطلوبة أولاً. إذا كتبت بيانات محلية، استخدم تعبئة المسودة قبل النسخ.")
            .setNegativeButton("إلغاء",null).setPositiveButton("نسخ",(d,w)->evaluate("offline",null,j->{
                try{
                    org.json.JSONArray rows=j.optJSONArray("rows");
                    if(rows==null||rows.optInt(0)<1||rows.optInt(1)<1){note("افتح نموذج إنشاء الدعوى وأظهر بيانات الطرفين");return;}
                    j.put("offline",true);
                    if(j.toString().length()>480000){note("الخيارات كثيرة جداً. استخدم الحفظ العادي");return;}
                    if((linked&&store.locked(source))||store.duplicate(j)){note("راجع المحفوظات قبل تكرار النسخ");return;}
                    String id=activeId!=null?activeId:source!=null?source:UUID.randomUUID().toString();
                     if(store.locked(id)){note("السجل المرفوع محمي");return;}
                    if(id.equals(source)){String notes=store.load(id).optString("notes");if(!notes.isEmpty())j.put("notes",notes);}
                    disarm();store.save(id,j);
                    setResult(RESULT_OK,new android.content.Intent().putExtra("draft",id));finish();
                }catch(Exception ex){note("تعذر حفظ النموذج على الجهاز");}
            })).show();
    }
    private void newDraft(){
        if(!usable()||!Uri.parse(FORM).getPath().equals(Uri.parse(web.getUrl()).getPath())){note("افتح نموذج الدعوى أولاً");return;}
        new AlertDialog.Builder(this).setTitle("بدء مسودة محلية").setMessage("فعّل الحفظ فقط في نموذج دعوى مصرح لك بإدخالها، وليس في صفحات الدخول أو التسجيل. يبدأ الحفظ الدوري الآن. تُحفظ النصوص دون تنسيق ولا تُنسخ الملفات. لا يوجد إرسال آلي.").setNegativeButton("إلغاء",null).setPositiveButton("بدء",(d,w)->{
            String existing=activeId!=null?activeId:source;
             if(existing!=null&&store.locked(existing)){note("السجل المرفوع محمي");return;}
             disarm();autoPaused=false;linked=existing!=null;nonce=null;tracking=null;activeId=existing!=null?existing:UUID.randomUUID().toString();activeUrl=web.getUrl();
            final String current=activeId;
            capture(true,()->{
                source=current;nonce=UUID.randomUUID().toString();tracking=current;
                evaluate("arm",object(nonce),a->{if(!a.optBoolean("armed")){tracking=null;nonce=null;}});
            });
        }).show();
    }
    private void reloadCurrent(){
        final String url=web.getUrl();
        if(!trusted(url)){note("انتظر فتح صفحة الموقع");return;}
        if(pageFailed){web.reload();return;}
        if(!ready||busy){note("انتظر اكتمال التحميل أو الحفظ ثم أعد المحاولة");return;}
        final long g=generation;
        final String message=activeId==null
            ?"قد تفقد البيانات غير المحفوظة. يمكنك إلغاء التحديث وحفظ مسودة أولاً."
            :"سنحفظ المسودة المحلية قبل التحديث. استعدها من المسودات بعد فتح النموذج وأعد إرفاق الملفات.";
        new AlertDialog.Builder(this).setTitle("تحديث الصفحة الحالية؟").setMessage(message)
            .setNegativeButton("إلغاء",null).setPositiveButton("إعادة التحميل",(d,w)->{
                if(g!=generation||!usable()||!url.equals(web.getUrl()))return;
                if(activeId==null)web.reload();
                else if(busy)note("الحفظ جارٍ، أعد المحاولة");
                else capture(true,web::reload);
            }).show();
    }
    private void autoCapture(){
        if(autoPaused||!usable()||busy||candidate!=null||tracking!=null&&activeId==null||!Uri.parse(FORM).getPath().equals(Uri.parse(web.getUrl()).getPath()))return;
        if(activeId!=null){capture(false);return;}
        if(source!=null&&!offered)return;
        final long token=generation;
        busy=true;
        evaluate("capture",null,j->{
            busy=false;
            if(token!=generation||autoPaused||activeId!=null||j.has("error")||!hasTypedContent(j))return;
            if(source!=null&&store.locked(source)){autoPaused=true;return;}
             activeId=source!=null?source:UUID.randomUUID().toString();activeUrl=web.getUrl();linked=source!=null;
            final String id=activeId;
            capture(false,()->{source=id;tracking=id;nonce=UUID.randomUUID().toString();evaluate("arm",object(nonce),a->{if(!a.optBoolean("armed")){tracking=null;nonce=null;}});});
        });
    }
    private boolean hasTypedContent(JSONObject j){
        org.json.JSONArray a=j.optJSONArray("fields");if(a==null)return false;
        for(int i=0;i<a.length();i++){JSONObject f=a.optJSONObject(i);if(f==null)continue;
            try{org.json.JSONArray k=new org.json.JSONArray(f.getString("key"));String type=k.optString(2);
                if(("rich-text".equals(k.optString(0))||java.util.Arrays.asList("text","textarea","tel","email","number","search").contains(type))&&!f.optString("value").trim().isEmpty())return true;
            }catch(Exception ignored){}
        }return false;
    }
    private void capture(boolean manual){capture(manual,null);}
    private void capture(boolean manual,Runnable afterSave){
        if(store.locked(activeId)){autoPaused=true;disarm();return;}
        if(activeId==null){if(manual)note("اختر مسودة جديدة أو استعد مسودة");return;}
        if(!usable()||!activeUrl.equals(web.getUrl())){disarm();note("تغيرت الصفحة؛ الحفظ متوقف");return;}
        if(busy)return;busy=true;
        final String id=activeId;
        evaluate("offline",null,j->{
            jSafe(j);
            busy=false;
            if(j.has("error")||j.optJSONArray("rows")==null||j.optJSONArray("rows").optInt(0)<1||j.optJSONArray("rows").optInt(1)<1){disarm();note("افتح نموذج الدعوى وأظهر بيانات الطرفين");return;}
            if(j.optJSONArray("fields")==null||j.optJSONArray("fields").length()==0){note("لم توجد حقول مدعومة");return;}
            // Dependent options are learned only from stable browser snapshots.
            String current=j.toString();
            if(lastSaved!=null && !hasValues(j)){note("النموذج فارغ؛ احتفظنا بآخر مسودة");return;}
            if(current.equals(lastSaved)){if(manual)note("لا تغييرات؛ المسودة محفوظة");if(afterSave!=null)afterSave.run();return;}
            if(current.length()>500000){note("المسودة كبيرة؛ لم تحفظ التغييرات");return;}
            try{
                if(linked&&id.equals(source)){
                    JSONObject root=store.load(id);
                    root.put("webBackup",j);
                    store.save(id,root);
                }else store.save(id,j);
                getSharedPreferences("editor",0).edit().putString("lastDraft",id).commit();
                lastSaved=current;note("محفوظ محلياً: "+DateFormat.getTimeInstance().format(new Date()));}
            catch(Exception e){note("فشل الحفظ المحلي");return;}
            if(afterSave!=null)afterSave.run();
        });
    }
    private void jSafe(JSONObject j){
        try{
            if(!j.has("error")&&j.has("fields"))j.put("offline",true);
        }catch(Exception ignored){}
    }
    private boolean hasValues(JSONObject j){
        org.json.JSONArray a=j.optJSONArray("fields");
        if(a==null)return false;
        for(int i=0;i<a.length();i++){
            JSONObject f=a.optJSONObject(i);if(f==null)continue;
            Object v=f.opt("value");
            if(Boolean.TRUE.equals(v)||(v instanceof String&&!((String)v).trim().isEmpty())||(v instanceof org.json.JSONArray&&((org.json.JSONArray)v).length()>0))return true;
        }return false;
    }
    private static final int EXPORT_SCHEMA=201, PICK_FILES=202;
    private ValueCallback<Uri[]> fileCallback;
    private String fileUrl;
    private boolean multipleFiles;
    private long fileGeneration;
    private boolean validPicker(){
        return fileCallback!=null && generation==fileGeneration && usable() && fileUrl.equals(web.getUrl());
    }
    private void finishFiles(Uri[] files){
        ValueCallback<Uri[]> cb=fileCallback;
        fileCallback=null;
        if(cb!=null)cb.onReceiveValue(files);
    }
    private void receiveFiles(int result,android.content.Intent data){
        if(!validPicker()||result!=RESULT_OK||data==null){finishFiles(null);return;}
        android.content.ClipData clip=data.getClipData();
        int n=clip==null?1:clip.getItemCount();
        if(n<1||(!multipleFiles&&n>1)){finishFiles(null);return;}
        Uri[] files=new Uri[n];
        for(int i=0;i<n;i++){
            Uri u=clip==null?data.getData():clip.getItemAt(i).getUri();
            if(u==null||!"content".equals(u.getScheme())||u.getAuthority()==null||
                checkUriPermission(u,android.os.Process.myPid(),android.os.Process.myUid(),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                finishFiles(null);note("تعذرت قراءة المرفق المحدد");return;
            }
            files[i]=u;
        }
        finishFiles(files);
    }
    private void schema(){
        evaluate("schema",null,j->{
            TextView report=new TextView(this);report.setText(j.toString());report.setTextIsSelectable(true);report.setPadding(16,16,16,16);
            ScrollView scroll=new ScrollView(this);scroll.addView(report);
            new AlertDialog.Builder(this).setTitle("بنية الحقول دون القيم — راجع قبل المشاركة").setView(scroll)
                .setPositiveButton("إغلاق",null).setNeutralButton("تصدير التقرير",(d,w)->{
                    if(j.has("error")){note("التقرير غير متاح");return;}
                    pendingSchema=j.toString();
                    android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                    intent.setType("application/json");
                    intent.putExtra(android.content.Intent.EXTRA_TITLE,"field-schema.json");
                    try{startActivityForResult(intent,EXPORT_SCHEMA);}catch(Exception e){pendingSchema=null;note("تعذر فتح أداة التصدير");}
                }).show();
        });
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK_FILES){receiveFiles(result,data);return;}
        if(request!=EXPORT_SCHEMA)return;
        String report=pendingSchema;pendingSchema=null;
        if(result!=RESULT_OK||data==null||data.getData()==null||report==null)return;
        try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
            if(out==null)throw new java.io.IOException("No stream");
            out.write(report.getBytes(StandardCharsets.UTF_8));note("تم تصدير تقرير الحقول");
        }catch(Exception e){note("فشل تصدير التقرير");}
    }
    private void showDrafts(){
        List<DraftStore.Entry> list=store.list();
        for(int k=list.size()-1;k>=0;k--)if(store.locked(list.get(k).id))list.remove(k);
        if(list.isEmpty()){note("لا توجد مسودات");return;}
        String[] labels=new String[list.size()];
        for(int i=0;i<list.size();i++)labels[i]=DateFormat.getDateTimeInstance().format(new Date(list.get(i).updated))+" — "+list.get(i).id.substring(0,8)+" • "+store.outcome(list.get(i).id);
        new AlertDialog.Builder(this).setTitle("المسودات المحلية").setItems(labels,(d,i)->{
            DraftStore.Entry entry=list.get(i);
            new AlertDialog.Builder(this).setTitle(labels[i]).setItems(new String[]{"استعادة على الصفحة الحالية","سجل النسخ السابقة","حذف بعد التأكد من حفظ الموقع"},(a,choice)->{
                if(choice==0)restore(entry.id);
                else if(choice==1)showHistory(entry.id);
                else new AlertDialog.Builder(this).setMessage("حذف نهائي من هذا الجهاز؟").setNegativeButton("إلغاء",null)
                    .setPositiveButton("حذف",(x,y)->{if(entry.id.equals(activeId))disarm();store.delete(entry.id);note("حذفت المسودة");}).show();
            }).show();
        }).show();
    }
    private void showHistory(String id){
        List<DraftStore.Version> versions=store.history(id);
        if(versions.isEmpty()){note("لا توجد نسخ أقدم");return;}
        String[] labels=new String[versions.size()];
        for(int i=0;i<versions.size();i++)labels[i]=DateFormat.getDateTimeInstance().format(new Date(versions.get(i).updated));
        new AlertDialog.Builder(this).setTitle("النسخ السابقة").setItems(labels,(d,i)->{
            try{restoreSnapshot(store.loadVersion(id,versions.get(i).id),id);}
            catch(Exception e){note("تعذر قراءة النسخة");}
        }).setNegativeButton("إغلاق",null).show();
    }
    private void restore(String id){
        try{JSONObject item=store.load(id);restoreSnapshot(item.optJSONObject("webBackup")==null?item:item.getJSONObject("webBackup"),id);}catch(Exception e){note("تعذر فك المسودة");}
    }
    private String rowHint(JSONObject draft){
        org.json.JSONArray r=draft.optJSONArray("rows");
        return r==null?"":"\nالمدعون "+r.optInt(0)+" • المدعى عليهم "+r.optInt(1)+" • المرفقات "+r.optInt(2);
    }
    private void restoreStep(JSONObject draft,String mode,int tries,long token){
        if(token!=generation||isFinishing()||isDestroyed()||!usable())return;
        evaluate(mode,draft,j->{
            if("rows".equals(j.optString("error"))){
                note("طابق عدد الصفوف أولاً ثم أعد الاستعادة"+rowHint(draft));return;
            }
            if(j.has("error")){
                if("parents".equals(mode)&&tries>0&&"schema_changed".equals(j.optString("error"))){
                    handler.postDelayed(()->restoreStep(draft,mode,tries-1,token),600);return;
                }
                note("تأكد من الصفحة وأظهر جميع الحقول ثم أعد الاستعادة");return;
            }
            if("parents".equals(mode)){
                if(j.optBoolean("pending")){
                    if(tries<=0){note("لم تكتمل خيارات القوائم. تحقق من الاتصال وأعد الاستعادة");return;}
                    handler.postDelayed(()->restoreStep(draft,mode,tries-1,token),600);
                }else restoreStep(draft,"restore",0,token);
                return;
            }
            if("restore".equals(mode)){
                handler.postDelayed(()->restoreStep(draft,"verify",0,token),800);return;
            }
            int missing=j.optInt("skipped"),count=j.optInt("restored");
            if(missing!=0||count==0){
                note("تطابق "+count+" وتعذر التحقق من "+missing+". الحفظ متوقف والمسودة الأصلية محفوظة");return;
            }
            autoPaused=false;linked=candidate!=null;source=candidate;
            activeId=linked?candidate:UUID.randomUUID().toString();activeUrl=web.getUrl();capture(true);
            if(candidate!=null){
                String key=candidate;source=key;candidate=null;
                if(store.outcome(key).equals("محلية")||store.outcome(key).startsWith("لم تكتمل"))store.mark(key,"filled");
                nonce=UUID.randomUUID().toString();tracking=key;
                evaluate("arm",object(nonce),a->{if(!a.optBoolean("armed")){store.mark(key,"unknown");note("راجع نتيجة الحفظ يدوياً");}});
            }
            Toast.makeText(this,"تطابق "+count+" حقلاً. راجع النصوص وأعد اختيار الملفات",Toast.LENGTH_LONG).show();
        });
    }
    private void restoreSnapshot(JSONObject draft,String key){
        if(!usable()){note("افتح نموذج الدعوى المطابق أولاً");return;}
        try{
            if(store.locked(key)||store.duplicate(draft)){note("الرفع محظور • راجع المحفوظات أو نتيجة الدعوى");return;}
        }catch(Exception ex){note("تعذر التحقق من المحفوظات");return;}
        draft.remove("webBackup");
        draft.remove("notes");
        org.json.JSONArray items=draft.optJSONArray("fields");
        if(items!=null)for(int i=0;i<items.length();i++)items.optJSONObject(i).remove("meta");
        new AlertDialog.Builder(this).setTitle("تعبئة حقول الوزارة").setMessage((key==null?"":store.outcome(key)+"\n")+"تأكد أنك في نفس الحساب ونفس النموذج. قد تستبدل الاستعادة القيم الحالية. الملاحظات المحلية لا تنتقل. سيحاول التطبيق إضافة الصفوف الناقصة. راجع الأعداد وأعد إرفاق الملفات يدوياً."+rowHint(draft)).setNegativeButton("إلغاء",null).setPositiveButton("تعبئة",(d,w)->{
                disarm();
                nonce=null;tracking=null;candidate=key;offered=true;
                if(key!=null&&store.outcome(key).equals("محلية"))store.mark(key,"incomplete");
                note("جارٍ استعادة الحقول. انتظر حتى ينتهي التحقق");
                expand(draft,generation,8);
            }).show();
    }
    @Override protected void onResume(){super.onResume();resumed=true;handler.post(tick);}
    @Override protected void onPause(){resumed=false;handler.removeCallbacks(tick);if(localMode)saveLocal();else capture(false);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacks(tick);handler.removeCallbacks(localSave);if(localMode)saveLocal();finishFiles(null);disarm();if(localForm!=null)localForm.destroy();if(web!=null)web.destroy();if(store!=null){synchronized(store){store.close();}}super.onDestroy();}
}
