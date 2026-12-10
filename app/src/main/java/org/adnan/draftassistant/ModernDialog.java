package org.adnan.draftassistant;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

final class ModernDialog {
    static final int INK=0xff17334a, TEAL=0xff00796d, MUTED=0xff526779, PALE=0xffedf6f4, BORDER=0xffd9e5e8;
    static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable shape(Context c,int color,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));
        if(stroke!=0)d.setStroke(dp(c,1),stroke);return d;
    }
    static LinearLayout column(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);return l;}
    static TextView text(Context c,String value,int size,int color,boolean bold){
        TextView t=new TextView(c);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.START);t.setLineSpacing(dp(c,3),1f);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    static LinearLayout header(Context c,String title,String subtitle){
        LinearLayout h=column(c);h.setPadding(dp(c,20),dp(c,14),dp(c,20),dp(c,14));
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TR_BL,new int[]{0xff102b42,0xff00796d});g.setCornerRadii(new float[]{dp(c,24),dp(c,24),dp(c,24),dp(c,24),0,0,0,0});h.setBackground(g);
        TextView t=text(c,title,20,Color.WHITE,true);h.addView(t);
        if(subtitle!=null&&!subtitle.isEmpty()){TextView sub=text(c,subtitle,13,0xffd7e8ed,false);sub.setPadding(0,dp(c,5),0,0);h.addView(sub);}
        return h;
    }
    static AlertDialog.Builder builder(Activity a,String title,String subtitle){
        return new AlertDialog.Builder(a).setCustomTitle(header(a,title,subtitle));
    }
    static void style(AlertDialog d){
        if(d.getWindow()==null)return;
        Context c=d.getContext();Window w=d.getWindow();
        w.setBackgroundDrawable(shape(c,Color.WHITE,0,24));
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams p=w.getAttributes();p.dimAmount=.48f;w.setAttributes(p);
        int width=Math.min(c.getResources().getDisplayMetrics().widthPixels-dp(c,28),dp(c,520));
        w.setLayout(width,WindowManager.LayoutParams.WRAP_CONTENT);
        w.getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        for(int which:new int[]{DialogInterface.BUTTON_POSITIVE,DialogInterface.BUTTON_NEGATIVE,DialogInterface.BUTTON_NEUTRAL}){
            Button b=d.getButton(which);if(b==null)continue;
            boolean primary=which==DialogInterface.BUTTON_POSITIVE;
            b.setAllCaps(false);b.setTextSize(14);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            b.setTextColor(primary?Color.WHITE:TEAL);b.setBackground(shape(c,primary?TEAL:PALE,0,13));
            b.setMinHeight(dp(c,48));b.setPadding(dp(c,12),0,dp(c,12),0);
            if(b.getLayoutParams() instanceof ViewGroup.MarginLayoutParams){ViewGroup.MarginLayoutParams m=(ViewGroup.MarginLayoutParams)b.getLayoutParams();m.setMargins(dp(c,4),dp(c,6),dp(c,4),dp(c,8));b.setLayoutParams(m);}
        }
    }
    static AlertDialog show(AlertDialog.Builder b){AlertDialog d=b.create();d.show();style(d);return d;}
    static void field(EditText e){
        Context c=e.getContext();StateListDrawable states=new StateListDrawable();
        GradientDrawable focused=shape(c,0xfff4fcfa,0,12);focused.setStroke(dp(c,2),TEAL);
        states.addState(new int[]{android.R.attr.state_focused},focused);
        states.addState(new int[]{},shape(c,0xfff8fafc,0xffc6d5de,12));
        e.setBackground(states);e.setPadding(dp(c,12),dp(c,10),dp(c,12),dp(c,10));
        e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(16);
        if(e.getLayoutParams() instanceof ViewGroup.MarginLayoutParams){ViewGroup.MarginLayoutParams p=(ViewGroup.MarginLayoutParams)e.getLayoutParams();p.setMargins(0,dp(c,3),0,dp(c,6));e.setLayoutParams(p);}
    }
    static void progress(ProgressBar p){p.setProgressTintList(ColorStateList.valueOf(TEAL));p.setProgressBackgroundTintList(ColorStateList.valueOf(0xffdfeeea));}
    static void choose(Activity a,String title,String subtitle,String[] names,String[] descriptions,String[] icons,DialogInterface.OnClickListener listener){
        LinearLayout panel=column(a);panel.setPadding(dp(a,16),dp(a,14),dp(a,16),dp(a,5));
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(false);scroll.addView(panel);
        AlertDialog d=builder(a,title,subtitle).setView(scroll).setNegativeButton("إلغاء",null).create();
        for(int i=0;i<names.length;i++){
            final int index=i;
            LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(a,12),dp(a,12),dp(a,12),dp(a,12));row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x2200796d),shape(a,0xffffffff,BORDER,15),null));
            TextView icon=text(a,icons[i],21,TEAL,true);icon.setGravity(Gravity.CENTER);icon.setTextColor(TEAL);icon.setBackground(shape(a,PALE,0,13));row.addView(icon,dp(a,46),dp(a,46));
            LinearLayout copy=column(a);copy.setPadding(dp(a,11),0,dp(a,11),0);copy.addView(text(a,names[i],16,INK,true));copy.addView(text(a,descriptions[i],13,MUTED,false));row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
            TextView arrow=text(a,"‹",24,TEAL,true);row.addView(arrow,dp(a,18),-2);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(a,9);panel.addView(row,lp);
            row.setClickable(true);row.setFocusable(true);row.setOnClickListener(v->{d.dismiss();listener.onClick(d,index);});
        }
        d.show();style(d);
    }
    static final class AnalysisProgress {
        final AlertDialog dialog;final TextView percent,message;final ProgressBar bar;
        AnalysisProgress(Activity a,Runnable cancel){
            LinearLayout p=column(a);p.setPadding(dp(a,22),dp(a,20),dp(a,22),dp(a,12));
            percent=text(a,"0%",36,TEAL,true);percent.setGravity(Gravity.CENTER);p.addView(percent,-1,-2);
            message=text(a,"تهيئة المحرك…",14,MUTED,false);message.setGravity(Gravity.CENTER);p.addView(message,-1,-2);
            bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);progress(bar);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(a,12));lp.topMargin=dp(a,18);lp.bottomMargin=dp(a,12);p.addView(bar,lp);
            p.addView(text(a,"تظل الحقول دون تغيير حتى مراجعة النتيجة واعتمادها.",13,MUTED,false));
            dialog=builder(a,"تحليل الدعوى","معالجة محلية • Qwen").setView(p).setCancelable(false).setNegativeButton("إلغاء التحليل",(d,w)->cancel.run()).create();
        }
        void show(){dialog.show();style(dialog);}
        boolean isShowing(){return dialog.isShowing();}
        void dismiss(){dialog.dismiss();}
        void setProgress(int value){bar.setProgress(value);percent.setText(value+"%");}
        void setMessage(String value){message.setText(value);}
    }
}
