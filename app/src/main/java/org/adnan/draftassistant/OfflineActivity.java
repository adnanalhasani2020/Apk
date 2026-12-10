package org.adnan.draftassistant;

import android.app.*;
import android.content.Intent;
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
        b.setTextColor(primary?0xffffffff:TEAL);b.setBackground(bg(primary?TEAL:LIGHT,0));
        b.setOnClickListener(v->task.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(5),dp(3),dp(5));l.addView(b,p);
    }
    private LinearLayout card(String title){
        LinearLayout c=box(false);c.setPadding(dp(14),dp(8),dp(14),dp(16));c.setBackground(bg(0xffffffff,0xffdce6ec));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);body.addView(c,p);
        label(c,title,18,TEAL).setTypeface(null,1);return c;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);store=new DraftStore(this);
        getWindow().setStatusBarColor(INK);
        LinearLayout root=box(false);root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);root.setBackgroundColor(0xfff3f7fa);
        LinearLayout header=box(false);header.setBackgroundColor(INK);header.setPadding(dp(14),dp(6),dp(14),dp(10));
        label(header,"تحرير الدعوى",23,0xffffffff).setTypeface(null,1);
        status=label(header,"",14,0xffa6eee1);root.addView(header,-1,-2);
        LinearLayout top=box(true);action(top,"جديد",false,this::newCase);
        action(top,"للمراجعة",false,()->browse(3));
        action(top,"حفظ الآن",true,()->{if(!store.locked(id)){dirty=true;save();}});root.addView(top,-1,-2);
        LinearLayout tabs=box(true);
        action(tabs,"المحفوظات",true,()->browse(1));action(tabs,"المسودات",false,()->browse(0));action(tabs,"الفاشلة",false,()->browse(2));
        root.addView(tabs,-1,-2);
        scroll=new ScrollView(this);body=box(false);body.setPadding(dp(12),dp(8),dp(12),dp(10));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        foot=box(true);action(foot,"رفع الدعوى إلى الوزارة",true,()->{
            if(!save())return;
            try{
                if(store.locked(id)||store.duplicate(doc)){status.setText("توقف الرفع • راجع المحفوظات أو نتيجة الدعوى");return;}
                if(!doc.optBoolean("starter")&&!getSharedPreferences("editor",0).getString("last","").equals(id)){dirty=true;if(!save())return;}
            }catch(Exception ex){status.setText("تعذر التحقق من المحفوظات");return;}
            Intent i=new Intent(this,MainActivity.class);
            if(doc.optBoolean("offline"))i.putExtra("page",doc.optString("page"));
            if(!doc.optBoolean("starter")||hasText())i.putExtra("draft",id);
            startActivityForResult(i,10);
        });root.addView(foot,-1,-2);setContentView(root);
        String last=getSharedPreferences("editor",0).getString("last",null);
        if(last==null||!open(last))fresh();
    }
    @Override protected void onResume(){
        super.onResume();syncLock();
        if(id!=null&&!dirty)status.setText("على الجهاز • "+store.outcome(id));
    }
    private boolean hasText(){
        JSONArray a=doc.optJSONArray("fields");
        for(int i=0;i<a.length();i++)if(!a.optJSONObject(i).optString("value").isEmpty())return true;
        return false;
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==10&&result==RESULT_OK&&data!=null)open(data.getStringExtra("draft"));
        else if(request==10&&id.equals(getSharedPreferences("editor",0).getString("last",""))){
            for(DraftStore.Entry e:store.list())if(e.id.equals(id))return;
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
    private void remember(){getSharedPreferences("editor",0).edit().putString("last",id).apply();}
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
        Button send=(Button)foot.getChildAt(0);send.setEnabled(!locked);
        send.setText(!locked?"رفع الدعوى إلى الوزارة":store.bucket(id)==1?"محفوظة بالوزارة • للقراءة فقط":"تحقق من النتيجة قبل الرفع");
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
    private static final String[] titles={"المسودات","المحفوظات","الفاشلة","للمراجعة"};
    private static final int[] hues={0xff3259a8,0xff00796d,0xffb13939,0xff985c0b};
    private void browse(int bucket){
        if(!save())return;
        LinearLayout panel=box(false);panel.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        panel.setPadding(dp(14),dp(10),dp(14),dp(6));panel.setBackgroundColor(0xfff3f7fa);
        TextView head=label(panel,titles[bucket],21,hues[bucket]);head.setTypeface(null,1);
        EditText search=new EditText(this);search.setHint("بحث باسم المدعي أو المدعى عليه");search.setSingleLine(true);
        search.setTextSize(15);search.setPadding(dp(12),dp(10),dp(12),dp(10));search.setBackground(bg(0xffffffff,0xffccdbe2));panel.addView(search,-1,-2);
        ScrollView list=new ScrollView(this);LinearLayout cards=box(false);list.addView(cards);
        panel.addView(list,-1,(int)(getResources().getDisplayMetrics().heightPixels*.46));
        AlertDialog dialog=new AlertDialog.Builder(this).setView(panel).setNegativeButton("إغلاق",null).create();
        java.util.ArrayList<String[]> data=new java.util.ArrayList<>();
        Runnable draw=()->{
            cards.removeAllViews();String q=Cases.query(search.getText().toString());int count=0;
            for(String[] row:data){
                if(!Cases.query(row[1]+" "+row[2]).contains(q))continue;
                count++;LinearLayout tile=box(false);tile.setPadding(dp(10),dp(4),dp(10),dp(9));
                tile.setBackground(bg(bucket==1?0xffe3f6ef:bucket==2?0xffffeeee:0xffffffff,hues[bucket]));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);cards.addView(tile,p);
                label(tile,row[1].isEmpty()?"بدون اسم مدعٍ":row[1],18,hues[bucket]).setTypeface(null,1);
                label(tile,"المدعى عليه • "+(row[2].isEmpty()?"غير محدد":row[2]),14,INK);
                label(tile,row[3]+"  •  "+row[4],12,0xff52657b);
                tile.setOnClickListener(v->{
                    dialog.dismiss();
                    if(bucket==3){
                        new AlertDialog.Builder(this).setTitle("تحقق من قائمة الدعاوى أولاً")
                            .setMessage("هل تأكدت من النتيجة في حساب الوزارة؟ لن تُرسل بيانات من هنا.")
                            .setPositiveButton("تأكدت من الحفظ",(a,b)->{store.mark(row[0],"manualYes");open(row[0]);})
                            .setNegativeButton("تأكدت من الفشل",(a,b)->{store.mark(row[0],"manualNo");open(row[0]);})
                            .setNeutralButton("عرض فقط",(a,b)->open(row[0])).show();
                    }else if(!open(row[0]))status.setText("تعذر فتح السجل");
                });
                if(bucket==0||bucket==2)tile.setOnLongClickListener(v->{
                    new AlertDialog.Builder(this).setMessage("حذف المسودة وكل نسخها؟").setNegativeButton("إلغاء",null)
                      .setPositiveButton("حذف",(a,b)->{store.delete(row[0]);dialog.dismiss();if(row[0].equals(id)){getSharedPreferences("editor",0).edit().remove("last").apply();fresh();}}).show();
                    return true;
                });
            }
            head.setText(titles[bucket]+"   •   "+count);
            if(count==0)label(cards,"لا توجد نتائج",15,INK);list.scrollTo(0,0);
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int n){}
            public void onTextChanged(CharSequence s,int a,int b,int n){}
            public void afterTextChanged(Editable s){draw.run();}
        });
        label(cards,"جارٍ قراءة الأسماء…",15,INK);search.setEnabled(false);dialog.show();
        new Thread(()->{
            synchronized(store){
                if(isDestroyed())return;
                for(DraftStore.Entry e:store.list()){
                    if(store.bucket(e.id)!=bucket)continue;
                    try{
                        JSONObject item=store.load(e.id);
                        data.add(new String[]{e.id,Cases.names(item,0),Cases.names(item,1),java.text.DateFormat.getDateInstance().format(new Date(e.updated)),store.outcome(e.id)});
                    }catch(Exception ignored){}
                }
            }
            runOnUiThread(()->{if(dialog.isShowing()&&!isDestroyed()){search.setEnabled(true);draw.run();}});
        }).start();
    }
    private final Runnable auto=()->save();
    private void change(JSONObject f,String key,Object value){
        try{f.put(key,value);}catch(Exception e){status.setText("تعذر تعديل الحقل");return;}
        dirty=true;status.setText("تعديلات محلية • جارٍ الحفظ");timer.removeCallbacks(auto);timer.postDelayed(auto,550);
    }
    private boolean save(){
        timer.removeCallbacks(auto);if(!dirty)return true;
        try{
            if(doc.toString().length()>480000)throw new IllegalArgumentException();
            if(store.locked(id)){status.setText(store.outcome(id));return false;}
            store.save(id,doc);remember();dirty=false;status.setText("محفوظ على الجهاز فقط  •  "+id.substring(0,8));return true;
        }catch(Exception e){status.setText("فشل الحفظ • لا تغلق الشاشة");return false;}
    }
    @Override protected void onPause(){save();super.onPause();}
    @Override protected void onDestroy(){timer.removeCallbacks(auto);synchronized(store){store.close();}super.onDestroy();}

    private void render()throws Exception{
        body.removeAllViews();scroll.scrollTo(0,0);
        boolean starter=doc.optBoolean("starter");
        status.setText((starter?"نموذج أساسي":"نسخة من الموقع")+"  •  "+store.outcome(id));
        label(body,starter?"أدخل بيانات الأطراف الآن. لبقية الحقول افتح نموذج إنشاء دعوى في الموقع واختر «نسخ للتحرير».":"راجع القوائم المرتبطة في الموقع بعد الاتصال. أعد إرفاق الملفات يدوياً.",14,INK);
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
                JSONArray options=meta.optJSONArray("options");Button pick=new Button(this);
                pick.setBackground(bg(LIGHT,0));pick.setTextColor(TEAL);pick.setText("اختر من القائمة");
                String[] labels=new String[options.length()],values=new String[options.length()];
                for(int j=0;j<values.length;j++){
                    JSONArray pair=options.getJSONArray(j);labels[j]=pair.getString(1);values[j]=pair.getString(0);
                    if(values[j].equals(field.optString("value")))pick.setText(labels[j]);
                }
                pick.setOnClickListener(v->new AlertDialog.Builder(this).setItems(labels,(d,k)->{
                    pick.setText(labels[k]);change(field,"value",values[k]);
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
        c.addView(e,-1,-2);
        TextView hint=label(c,"",13,TEAL);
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
            hint.setText("المكتوب "+n+(max>=0?"   •   المتبقي "+(max-n):"")+(err.isEmpty()?"":"   •   "+err));
            hint.setTextColor(err.isEmpty()?TEAL:0xffaf3232);
        };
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
