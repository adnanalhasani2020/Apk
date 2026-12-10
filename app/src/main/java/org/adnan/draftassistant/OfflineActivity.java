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
    private LinearLayout body;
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
        LinearLayout top=box(true);action(top,"جديدة",false,()->{if(save())fresh();});
        action(top,"مسوداتي",false,this::list);
        action(top,"حفظ الآن",true,()->{dirty=true;save();});root.addView(top,-1,-2);
        scroll=new ScrollView(this);body=box(false);body.setPadding(dp(12),dp(8),dp(12),dp(10));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout foot=box(true);action(foot,"فتح موقع الوزارة",true,()->{
            if(!save())return;
            Intent i=new Intent(this,MainActivity.class);
            if(doc.optBoolean("offline"))i.putExtra("page",doc.optString("page"));
            if(!doc.optBoolean("starter")||hasText())i.putExtra("draft",id);
            startActivityForResult(i,10);
        });root.addView(foot,-1,-2);setContentView(root);
        String last=getSharedPreferences("editor",0).getString("last",null);
        if(last==null||!open(last))fresh();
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
            doc.getJSONArray("fields").put(new JSONObject().put("key",key).put("value","").put("meta",new JSONObject().put("label",labels[i])));
        }
        rows.put(group,n+1);
    }
    private boolean open(String key){
        try{
            JSONObject next=store.load(key);
            if(!next.optBoolean("offline")&&!next.optBoolean("starter"))return false;
            doc=next;id=key;dirty=false;render();remember();return true;
        }catch(Exception e){Toast.makeText(this,"تعذّر فتح المسودة",1).show();return false;}
    }
    private void remember(){getSharedPreferences("editor",0).edit().putString("last",id).apply();}
    private void list(){
        if(!save())return;
        List<DraftStore.Entry> entries=store.list();
        String[] labels=new String[entries.size()];
        for(int i=0;i<labels.length;i++){
            DraftStore.Entry e=entries.get(i);
            labels[i]=java.text.DateFormat.getDateTimeInstance().format(new Date(e.updated))+"  •  "+e.id.substring(0,8);
        }
        if(labels.length==0){status.setText("لا توجد مسودات بعد");return;}
        new AlertDialog.Builder(this).setTitle("مسودات الجهاز").setItems(labels,(dialog,index)->{
            String key=entries.get(index).id;
            new AlertDialog.Builder(this).setTitle(labels[index]).setItems(new String[]{"تحرير محلي","حذف"},(d,k)->{
                if(k==0){if(!open(key))status.setText("مسودة موقع • استعدها من داخل الموقع");return;}
                new AlertDialog.Builder(this).setMessage("حذف المسودة وسجلها نهائياً؟").setNegativeButton("إلغاء",null)
                    .setPositiveButton("حذف",(a,b)->{store.delete(key);if(key.equals(id)){getSharedPreferences("editor",0).edit().remove("last").apply();fresh();}}).show();
            }).show();
        }).show();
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
            store.save(id,doc);remember();dirty=false;status.setText("محفوظ على الجهاز فقط  •  "+id.substring(0,8));return true;
        }catch(Exception e){status.setText("فشل الحفظ • لا تغلق الشاشة");return false;}
    }
    @Override protected void onPause(){save();super.onPause();}
    @Override protected void onDestroy(){timer.removeCallbacks(auto);store.close();super.onDestroy();}

    private void render()throws Exception{
        body.removeAllViews();scroll.scrollTo(0,0);
        boolean starter=doc.optBoolean("starter");
        status.setText((starter?"نموذج أساسي":"نسخة من الموقع")+"  •  يعمل دون إنترنت");
        label(body,starter?"أدخل بيانات الأطراف الآن. لبقية الحقول افتح نموذج إنشاء دعوى في الموقع واختر «نسخ للتحرير».":"راجع القوائم المرتبطة في الموقع بعد الاتصال. أعد إرفاق الملفات يدوياً.",14,INK);
        JSONArray fields=doc.getJSONArray("fields");String section="";LinearLayout c=null;
        for(int i=0;i<fields.length();i++){
            JSONObject field=fields.getJSONObject(i);JSONArray key=new JSONArray(field.getString("key"));
            String name=key.optString(1),type="rich-text".equals(key.optString(0))?"textarea":key.optString(2);
            String next="تفاصيل الدعوى";
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("^(Plaintiffs|Defendants|Attachments)\\[(\\d+)\\]").matcher(name);
            if(m.find())next=(name.startsWith("Plaintiffs")?"المدعي":name.startsWith("Defendants")?"المدعى عليه":"المرفق")+"  "+(1+Integer.parseInt(m.group(2)));
            if(!section.equals(next)){section=next;c=card(section);}
            JSONObject meta=field.getJSONObject("meta");
            String title=meta.optString("label");if(title.equals("lawsDetlsEditor"))title="تفاصيل الدعوى";if(title.equals("lawsResEditor"))title="أسباب الدعوى";if(title.equals("plaReqEditor"))title="طلبات المدعي";if(title.isEmpty())title=name;
            label(c,title,15,INK);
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
                label(c,"راجع الاختيار في الموقع • "+field.optString("value"),14,TEAL);
            }else input(c,field,"value",name,type);
        }
        if(starter){
            LinearLayout buttons=box(true);body.addView(buttons,-1,-2);
            for(int i=0;i<2;i++){
                final int group=i;
                action(buttons,i==0?"+ مدعٍ":"+ مدعى عليه",false,()->{
                    try{addParty(group);dirty=true;save();render();scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}
                    catch(Exception e){status.setText("تعذرت الإضافة");}
                });
            }
        }
        LinearLayout notes=card("ملاحظات محلية");
        label(notes,"لصياغة الموضوع والطلبات • انسخها يدوياً إلى الموقع",14,INK);
        input(notes,doc,"notes","","textarea");
    }
    private void input(LinearLayout c,JSONObject f,String key,String name,String type){
        EditText e=new EditText(this);e.setSaveEnabled(false);e.setTextSize(16);e.setTextColor(INK);
        e.setBackground(bg(0xfff7fafc,0xffcbdce6));e.setPadding(dp(12),dp(10),dp(12),dp(10));
        e.setMinHeight(dp(50));
        if(type.equals("textarea")){e.setMinLines(4);e.setGravity(Gravity.TOP|Gravity.START);}
        else e.setSingleLine(true);
        if(name.endsWith("LitPhone")||type.equals("tel"))e.setInputType(InputType.TYPE_CLASS_PHONE);
        if(name.endsWith("LitEmail")||type.equals("email"))e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        e.setText(f.optString(key,""));e.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int n){}
            public void onTextChanged(CharSequence s,int a,int b,int n){}
            public void afterTextChanged(Editable s){change(f,key,s.toString());}
        });c.addView(e,-1,-2);
    }
}
