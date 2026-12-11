package com.google.android.material.button;
import android.content.Context;
import android.widget.Button;
public abstract class MaterialButton extends Button {
    public MaterialButton(Context context) { super(context); }
    public abstract void setCornerRadius(int pixels);
}
