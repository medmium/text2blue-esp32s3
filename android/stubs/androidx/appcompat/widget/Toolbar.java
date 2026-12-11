package androidx.appcompat.widget;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.ViewGroup;
/** Compile-time signatures from the pinned base APK. */
public abstract class Toolbar extends ViewGroup {
    public Toolbar(Context context) { super(context); }
    public abstract void setLogo(Drawable icon);
    public abstract void setOverflowIcon(Drawable icon);
    public abstract void setTitleMarginStart(int pixels);
    public abstract void setTitle(CharSequence title);
    public abstract void setTitleTextColor(int color);
}
