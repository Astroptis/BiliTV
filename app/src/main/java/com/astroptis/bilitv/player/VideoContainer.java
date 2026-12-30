package com.astroptis.bilitv.player;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

/** 按视频宽高比等比测量并居中子视图（SurfaceView），不依赖 ExoPlayer 的布局实现。 */
public class VideoContainer extends FrameLayout {
    private float aspectRatio;

    public VideoContainer(Context c) { super(c); }
    public VideoContainer(Context c, AttributeSet a) { super(c, a); }
    public VideoContainer(Context c, AttributeSet a, int s) { super(c, a, s); }

    public void setAspectRatio(float ratio) {
        if (ratio > 0f && Math.abs(ratio - aspectRatio) > 0.0001f) {
            aspectRatio = ratio;
            requestLayout();
        }
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        int childWidth = width;
        int childHeight = height;
        if (aspectRatio > 0f && width > 0 && height > 0) {
            float viewAspect = (float) width / (float) height;
            if (aspectRatio > viewAspect) {
                childWidth = width;
                childHeight = Math.max(1, Math.round(width / aspectRatio));
            } else {
                childHeight = height;
                childWidth = Math.max(1, Math.round(height * aspectRatio));
            }
        }
        int cw = MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY);
        int ch = MeasureSpec.makeMeasureSpec(childHeight, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(cw, ch);
        }
        setMeasuredDimension(width, height);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = right - left;
        int height = bottom - top;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            int childLeft = (width - cw) / 2;
            int childTop = (height - ch) / 2;
            child.layout(childLeft, childTop, childLeft + cw, childTop + ch);
        }
    }
}
