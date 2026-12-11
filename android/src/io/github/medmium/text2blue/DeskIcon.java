package io.github.medmium.text2blue;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Line icons drawn on a 24-unit grid, scaled to the density of the host view. */
final class DeskIcon extends Drawable {
    enum Shape { SCREENS, LIBRARY, FOLDER, OPEN_FOLDER, DOCUMENT, DOWN, UP, BLUETOOTH, MORE, HISTORY }
    private final Shape shape;
    private final int size, ink, accent;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int opacity=255;

    DeskIcon(Shape shape, int size, int ink, int accent) {
        this.shape=shape; this.size=size; this.ink=ink; this.accent=accent;
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
    }
    private void pen(int color, float width) {
        p.setColor(color);p.setAlpha(opacity);
        p.setStyle(width == 0 ? Paint.Style.FILL : Paint.Style.STROKE);
        p.setStrokeWidth(width);
    }
    private void line(Canvas c, float... xy) {
        path.reset(); path.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]);
        c.drawPath(path,p);
    }
    @Override public void draw(Canvas c) {
        Rect b=getBounds(); int saved=c.save();
        c.translate(b.left,b.top); c.scale(b.width()/24f,b.height()/24f);
        pen(ink,1.65f);
        switch(shape) {
        case SCREENS:
            c.drawRoundRect(2,4,17,15,2,2,p); line(c,6,18,11,18);
            pen(accent,0); c.drawRoundRect(13,9,22,21,2.1f,2.1f,p);
            pen(ink,1.4f); line(c,16,17.8f,19,17.8f);
            break;
        case LIBRARY:
            c.drawRoundRect(3,4,8,20,1,1,p); c.drawRoundRect(9,4,13.5f,20,1,1,p);
            line(c,15,6,18.6f,5,22,18.9f,18.4f,20,15,6); break;
        case FOLDER:
            line(c,3,8,3,6,9,6,11,8,20,8,21,9,21,18,20,19,4,19,3,18,3,8);
            line(c,4,10,19,10);break;
        case OPEN_FOLDER:
            line(c,3,17,3,6,9,6,11,8,18,8,18,10);
            line(c,3,18,6,11,22,11,19,19,4,19,3,18);break;
        case DOCUMENT:
            line(c,6,3,14,3,18,7,18,21,6,21,6,3);line(c,14,3,14,8,18,8);
            line(c,9,12,15,12);line(c,9,16,13,16);break;
        case DOWN:line(c,6,9,12,15,18,9);break;
        case UP:line(c,6,15,12,9,18,15);break;
        case BLUETOOTH:line(c,7,7,17,16,12,21,12,3,17,8,7,17);break;
        case MORE:
            pen(ink,0);for(int y=5;y<=19;y+=7)c.drawCircle(12,y,1.65f,p);break;
        case HISTORY:
            pen(accent,0); c.drawRoundRect(2,4,20,19,3,3,p);
            pen(ink,.65f); c.drawRoundRect(6.2f,6.5f,21,19.5f,2,2,p);
            line(c,9,10.5f,17.5f,10.5f);line(c,9,13.1f,15.3f,13.1f);
            line(c,9,15.7f,12.2f,15.7f);break;
        }
        c.restoreToCount(saved);
    }
    @Override public int getIntrinsicWidth(){return size;}
    @Override public int getIntrinsicHeight(){return size;}
    @Override public void setAlpha(int alpha){opacity=alpha;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
