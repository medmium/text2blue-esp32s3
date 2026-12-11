package androidx.cardview.widget;
import android.content.Context;
import android.widget.FrameLayout;
public abstract class CardView extends FrameLayout {
    public CardView(Context context) { super(context); }
    public abstract void setCardBackgroundColor(int color);
    public abstract void setCardElevation(float pixels);
    public abstract void setRadius(float pixels);
}
