package org.adnan.draftassistant;
import android.app.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import android.graphics.drawable.GradientDrawable;
import java.util.Date;
import org.json.JSONObject;

final class RecordDialog {
    interface Action {void run(String id);}
    private final Activity host;
    private final DraftStore store;
    private final Action open,deleted;
    private static final int INK=0xff18334a;
    RecordDialog(Activity host,DraftStore store,Action open,Action deleted){
        this.host=host;this.store=store;this.open=open;this.deleted=deleted;
    }
    private int dp(int n){return Math.round(host.getResources().getDisplayMetrics().density*n);}
    private GradientDrawable bg(int color,int border){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(14));
        if(border!=0)g.setStroke(dp(1),border);
        return g;
    }
    private LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(host);l.setOrientation(horizontal?0:1);return l;
    }
    private TextView label(LinearLayout l,String caption,int size,int color){
        TextView t=new TextView(host);t.setText(caption);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(4),dp(7),dp(4),dp(5));l.addView(t,-1,-2);return t;
    }
    private static final String[] titles={"المسودات","الدعاوى المرفوعة","الفاشلة","للمراجعة"};
    private static final int[] hues={0xff3259a8,0xff00796d,0xffb13939,0xff985c0b};
    void browse(int bucket){

        LinearLayout panel=box(false);panel.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        panel.setPadding(dp(14),dp(10),dp(14),dp(6));panel.setBackground(bg(0xfff3f7fa,0));
        TextView head=label(panel,"السجلات",16,hues[bucket]);head.setTypeface(null,1);
        label(panel,new String[]{"اختر مسودة لمتابعة إدخال البيانات","سجلات هذا الجهاز المؤكدة فقط","اختر دعوى لمراجعتها قبل إعادة المحاولة","راجع النتيجة قبل إعادة الرفع"}[bucket],13,INK);
        
        EditText search=new EditText(host);search.setHint("بحث باسم المدعي أو المدعى عليه");search.setSingleLine(true);
        search.setSaveEnabled(false);search.setCompoundDrawablesRelativeWithIntrinsicBounds(android.R.drawable.ic_menu_search,0,0,0);search.setCompoundDrawablePadding(dp(6));search.setTextSize(15);search.setPadding(dp(12),dp(10),dp(12),dp(10));search.setBackground(bg(0xffffffff,0xffccdbe2));panel.addView(search,-1,-2);ModernDialog.field(search);
        ScrollView list=new ScrollView(host);LinearLayout cards=box(false);list.addView(cards);
        panel.addView(list,-1,(int)(host.getResources().getDisplayMetrics().heightPixels*.46));
        AlertDialog dialog=ModernDialog.builder(host,titles[bucket],"البحث وإدارة السجلات المحلية").setView(panel).setNegativeButton("إغلاق",null).create();
        java.util.ArrayList<String[]> data=new java.util.ArrayList<>();
        Runnable draw=()->{
            cards.removeAllViews();String q=Cases.query(search.getText().toString());int count=0;
            for(String[] row:data){
                if(!Cases.query(row[1]+" "+row[2]).contains(q))continue;
                count++;LinearLayout tile=box(false);tile.setPadding(dp(10),dp(4),dp(10),dp(9));
                tile.setBackground(bg(0xffffffff,0xffdfe8ef));
                TextView badge=label(tile,new String[]{"مسودة","مرفوعة","فشل الحفظ","بانتظار التحقق"}[bucket]+"   •   "+row[3],12,hues[bucket]);
                badge.setBackground(bg(new int[]{0xffeaf1ff,0xffdcf5ed,0xffffeeee,0xfffff3d9}[bucket],0));badge.setPadding(dp(9),dp(4),dp(9),dp(4));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);cards.addView(tile,p);
                label(tile,row[1].isEmpty()?"بدون اسم مدعٍ":row[1],18,hues[bucket]).setTypeface(null,1);
                label(tile,"المدعى عليه • "+(row[2].isEmpty()?"غير محدد":row[2]),14,INK);
                label(tile,row[4]+"   •   "+row[0].substring(0,8),12,0xff52657b);
                tile.setFocusable(true);tile.setOnClickListener(v->{
                    dialog.dismiss();
                    if(bucket==3){
                        new AlertDialog.Builder(host).setTitle("تحقق من قائمة الدعاوى أولاً")
                            .setMessage("هل تأكدت من النتيجة في حساب الوزارة؟ لن تُرسل بيانات من هنا.")
                            .setPositiveButton("تأكدت من الحفظ",(a,b)->{store.mark(row[0],"manualYes");open.run(row[0]);})
                            .setNegativeButton("تأكدت من الفشل",(a,b)->{store.mark(row[0],"manualNo");open.run(row[0]);})
                            .setNeutralButton("عرض فقط",(a,b)->open.run(row[0])).show();
                    }else open.run(row[0]);
                });
                if(bucket==0||bucket==2)tile.setOnLongClickListener(v->{
                    new AlertDialog.Builder(host).setMessage("حذف المسودة وكل نسخها؟").setNegativeButton("إلغاء",null)
                      .setPositiveButton("حذف",(a,b)->{store.delete(row[0]);dialog.dismiss();deleted.run(row[0]);}).show();
                    return true;
                });
            }
            head.setText("عدد النتائج: "+count);
            if(count==0)label(cards,q.isEmpty()?"لا توجد سجلات في هذه القائمة بعد":"لم نجد اسمًا مطابقًا",15,INK).setGravity(Gravity.CENTER);list.scrollTo(0,0);
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int n){}
            public void onTextChanged(CharSequence s,int a,int b,int n){}
            public void afterTextChanged(Editable s){draw.run();}
        });
        label(cards,"جارٍ قراءة الأسماء…",15,INK);search.setEnabled(false);dialog.show();ModernDialog.style(dialog);
        Window window=dialog.getWindow();
        if(window!=null){window.setLayout((int)(host.getResources().getDisplayMetrics().widthPixels*.94),-2);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
        new Thread(()->{
            synchronized(store){
                if(host.isDestroyed())return;
                for(DraftStore.Entry e:store.list()){
                    if(store.bucket(e.id)!=bucket)continue;
                    try{
                        JSONObject item=store.load(e.id);if(item.optJSONObject("webBackup")!=null)item=item.optJSONObject("webBackup");
                        data.add(new String[]{e.id,Cases.names(item,0),Cases.names(item,1),java.text.DateFormat.getDateInstance().format(new Date(e.updated)),store.outcome(e.id)});
                    }catch(Exception ignored){}
                }
            }
            host.runOnUiThread(()->{if(dialog.isShowing()&&!host.isDestroyed()){search.setEnabled(true);draw.run();}});
        }).start();
    }
}
