package com.fivedlink.app;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
final class InterfaceDialog extends AlertDialog.Builder {
    private final Context languageContext;
    InterfaceDialog(Context context) { super(context); languageContext=context; }
    @Override public AlertDialog.Builder setTitle(CharSequence title) { return super.setTitle(AppText.ui(languageContext,title)); }
    @Override public AlertDialog.Builder setMessage(CharSequence text) { return super.setMessage(AppText.ui(languageContext,text)); }
    @Override public AlertDialog.Builder setPositiveButton(CharSequence text,DialogInterface.OnClickListener listener) { return super.setPositiveButton(AppText.ui(languageContext,text),listener); }
    @Override public AlertDialog.Builder setNegativeButton(CharSequence text,DialogInterface.OnClickListener listener) { return super.setNegativeButton(AppText.ui(languageContext,text),listener); }
    @Override public AlertDialog.Builder setNeutralButton(CharSequence text,DialogInterface.OnClickListener listener) { return super.setNeutralButton(AppText.ui(languageContext,text),listener); }
    @Override public AlertDialog.Builder setSingleChoiceItems(CharSequence[] items,int selected,DialogInterface.OnClickListener listener) {
        CharSequence[] translated=new CharSequence[items.length];for(int i=0;i<items.length;i++)translated[i]=AppText.ui(languageContext,items[i]);
        return super.setSingleChoiceItems(translated,selected,listener);
    }
}
