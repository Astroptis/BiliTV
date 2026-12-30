package com.astroptis.bilitv.ui.widget;

import android.content.Context;
import android.util.AttributeSet;

/**
 * 固定 16:9 的封面 ImageView。
 *
 * 老盒子（API 19）没有 ConstraintLayout 的 dimensionRatio，也不支持 aspect-ratio，
 * 所以这里按宽度自己算高度：保证封面永远是 16:9，不会因为列宽变化被拉伸，
 * 也不会像之前那样因为比例不匹配被 centerCrop 撑出边界压到标题上。
 */
public class AspectImageView extends androidx.appcompat.widget.AppCompatImageView {
    private float ratio = 9f / 16f;   // height / width

    public AspectImageView(Context context) {
        super(context);
    }

    public AspectImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public AspectImageView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        if (width <= 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        int height = Math.round(width * ratio);
        setMeasuredDimension(width, height);
    }
}
