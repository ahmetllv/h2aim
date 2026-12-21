package com.arwen.h2rootless;

import android.content.Context;
import android.graphics.*;
import android.view.View;

public class EspView extends View {
    Paint box = new Paint(Paint.ANTI_ALIAS_FLAG);

    public EspView(Context c) {
        super(c);
        box.setStyle(Paint.Style.STROKE);
        box.setStrokeWidth(4f);
        box.setColor(Color.rgb(255, 60, 60));
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float[][] b = ((OverlayService) getContext()).boxes.get();
        for (float[] r : b) c.drawRect(r[0], r[1], r[2], r[3], box);
    }
}
