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
        panel.setFocusableInTouchMode(true);
        LinearLayout header=box(true);header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8),dp(4),dp(8),dp(4));header.setBackground(bg(0xff17334a,0));
        LinearLayout heading=box(false);
        label(heading,bucket<0?"سجل الدعاوى":titles[bucket],18,0xffffffff).setTypeface(null,1);
        TextView head=label(heading,"السجلات • الأحدث أولاً",12,0xffd7e8ed);
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        Button close=new Button(host);close.setText("إغلاق");close.setTextSize(13);close.setAllCaps(false);close.setTextColor(0xffffffff);close.setBackground(bg(0xff28495e,0));close.setContentDescription("إغلاق سجل الدعاوى");
        header.addView(close,new LinearLayout.LayoutParams(dp(76),dp(44)));panel.addView(header,-1,-2);
        final int[] selected={bucket};
        
        EditText search=new EditText(host);search.setHint("بحث باسم المدعي أو المدعى عليه");search.setSingleLine(true);
        search.setSaveEnabled(false);search.setCompoundDrawablesRelativeWithIntrinsicBounds(android.R.drawable.ic_menu_search,0,0,0);search.setCompoundDrawablePadding(dp(6));search.setTextSize(15);search.setPadding(dp(12),dp(10),dp(12),dp(10));search.setBackground(bg(0xffffffff,0xffccdbe2));ModernDialog.field(search);
        ScrollView list=new ScrollView(host);LinearLayout cards=box(false);list.addView(cards);
        list.setFillViewport(true);
        panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout filters=box(true);
        panel.addView(filters,-1,-2);
        panel.addView(search,-1,-2);
        Dialog dialog=new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(panel);
        close.setOnClickListener(v->dialog.dismiss());
        dialog.setCanceledOnTouchOutside(false);
        java.util.ArrayList<String[]> data=new java.util.ArrayList<>();
        Runnable draw=()->{
            cards.removeAllViews();String q=Cases.query(search.getText().toString());int count=0;
            for(String[] row:data){
                int kind=Integer.parseInt(row[5]);
                if(selected[0]>=0&&kind!=selected[0])continue;
                if(!Cases.query(row[1]+" "+row[2]+" "+row[3]).contains(q))continue;
                count++;LinearLayout tile=box(false);tile.setPadding(dp(10),dp(4),dp(10),dp(9));
                tile.setBackground(bg(0xffffffff,hues[kind]));
                TextView badge=label(tile,new String[]{"مسودة","مرفوعة","فشل الحفظ","بانتظار التحقق"}[kind]+"   •   "+row[3],12,hues[kind]);
                badge.setBackground(bg(new int[]{0xffeaf1ff,0xffdcf5ed,0xffffeeee,0xfffff3d9}[kind],0));badge.setPadding(dp(9),dp(4),dp(9),dp(4));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);cards.addView(tile,p);
                label(tile,row[1].isEmpty()?"بدون اسم مدعٍ":row[1],21,INK).setTypeface(null,1);
                label(tile,"المدعى عليه • "+(row[2].isEmpty()?"غير محدد":row[2]),14,INK);
                label(tile,row[4]+"   •   "+row[0].substring(0,8),12,0xff52657b);
                tile.setFocusable(true);tile.setOnClickListener(v->{
                    new AlertDialog.Builder(host).setTitle("تأكيد فتح الدعوى")
                    .setMessage("فتح دعوى "+row[1]+"؟ سيتم الاحتفاظ بالبيانات الجديدة غير المحفوظة قبل الانتقال.")
                    .setNegativeButton("إلغاء",null).setPositiveButton("فتح",(confirm,which)->{
                    dialog.dismiss();
                    if(kind==3){
                        new AlertDialog.Builder(host).setTitle("تحقق من قائمة الدعاوى أولاً")
                            .setMessage("هل تأكدت من النتيجة في حساب الوزارة؟ لن تُرسل بيانات من هنا.")
                            .setPositiveButton("تأكدت من الحفظ",(a,b)->{store.mark(row[0],"manualYes");open.run(row[0]);})
                            .setNegativeButton("تأكدت من الفشل",(a,b)->{store.mark(row[0],"manualNo");open.run(row[0]);})
                            .setNeutralButton("عرض فقط",(a,b)->open.run(row[0])).show();
                    }else open.run(row[0]);
                    }).show();
                });
                tile.setOnLongClickListener(v->{
                    new AlertDialog.Builder(host).setTitle("تأكيد الحذف")
                      .setMessage(kind==1||kind==3?"إزالة الدعوى من العرض المحلي فقط؟ سيبقى سجل الحماية لمنع إعادة الرفع.":"حذف الدعوى المحلية وكل نسخها؟ لا يؤثر ذلك على موقع الوزارة.")
                      .setNegativeButton("إلغاء",null)
                      .setPositiveButton("حذف",(a,b)->{
                          if(kind==1||kind==3)host.getSharedPreferences("hiddenWebRecords",0).edit().putBoolean(row[0],true).apply();
                          else store.delete(row[0]);
                          data.remove(row);deleted.run(row[0]);search.setText(search.getText().toString());
                      }).show();
                    return true;
                });
            }
            head.setText("عدد النتائج: "+count);
            if(count==0)label(cards,q.isEmpty()?"لا توجد سجلات في هذه القائمة بعد":"لم نجد اسمًا مطابقًا",15,INK).setGravity(Gravity.CENTER);list.scrollTo(0,0);
        };
        if(bucket<0){
            String[] names={"الكل","مسودة","ناجحة","فاشلة","للمراجعة"};
            for(int i=0;i<names.length;i++){
                final int value=i-1;
                Button filter=new Button(host);filter.setText(names[i]);filter.setTextSize(11);filter.setMinWidth(0);filter.setMinimumWidth(0);filter.setPadding(0,0,0,0);
                filters.addView(filter,new LinearLayout.LayoutParams(0,dp(42),1));
                filter.setTextColor(value==selected[0]?0xff00796d:INK);
                filter.setOnClickListener(v->{selected[0]=value;for(int k=0;k<filters.getChildCount();k++)((Button)filters.getChildAt(k)).setTextColor(k-1==value?0xff00796d:INK);draw.run();});
            }
        }
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int n){}
            public void onTextChanged(CharSequence s,int a,int b,int n){}
            public void afterTextChanged(Editable s){draw.run();}
        });
        label(cards,"جارٍ قراءة الأسماء…",15,INK);search.setEnabled(false);panel.requestFocus();
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(bg(0xfff3f7fa,0));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM|WindowManager.LayoutParams.FLAG_FULLSCREEN);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
        dialog.show();
        if(window!=null){
            window.setLayout(Math.min((int)(host.getResources().getDisplayMetrics().widthPixels*.96),dp(560)),WindowManager.LayoutParams.MATCH_PARENT);
            window.setGravity(Gravity.CENTER);
        }
        new Thread(()->{
            synchronized(store){
                if(host.isDestroyed())return;
                for(DraftStore.Entry e:store.list()){
                    if(bucket>=0&&store.bucket(e.id)!=bucket)continue;
                    if(bucket<0&&host.getSharedPreferences("hiddenWebRecords",0).getBoolean(e.id,false))continue;
                    try{
                        JSONObject item=store.load(e.id);if(item.optJSONObject("webBackup")!=null)item=item.optJSONObject("webBackup");
                        data.add(new String[]{e.id,Cases.names(item,0),Cases.names(item,1),java.text.DateFormat.getDateTimeInstance().format(new Date(e.updated)),store.outcome(e.id),Integer.toString(store.bucket(e.id))});
                    }catch(Exception ignored){}
                }
            }
            host.runOnUiThread(()->{if(dialog.isShowing()&&!host.isDestroyed()){search.setEnabled(true);draw.run();}});
        }).start();
    }
}
