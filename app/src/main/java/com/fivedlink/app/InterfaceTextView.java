package com.fivedlink.app;
import android.content.Context;
import android.widget.TextView;
final class InterfaceTextView extends TextView {
    InterfaceTextView(Context context) { super(context); }
    @Override public void setText(CharSequence text, BufferType type) { super.setText(AppText.ui(getContext(),text),type); }
}
