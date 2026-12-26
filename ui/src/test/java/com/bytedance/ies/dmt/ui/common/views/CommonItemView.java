package com.bytedance.ies.dmt.ui.common.views;

import android.content.Context;
import android.widget.LinearLayout;

/** Stands in for Douyin's row of the settings page. */
public class CommonItemView extends LinearLayout {
    public CharSequence text;

    public CommonItemView(Context context) {
        super(context);
    }

    public void setLeftText(CharSequence text) {
        this.text = text;
    }
}
