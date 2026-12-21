package com.arwen.h2rootless;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.view.accessibility.AccessibilityEvent;

public class AutoTouchService extends AccessibilityService {
    static boolean isRunning = false;
    static AutoTouchService instance;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        isRunning = true;
        instance = this;
    }

    @Override public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        instance = null;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() {}

    public static void swipe(float x1, float y1, float x2, float y2, long durationMs) {
        if (instance == null) return;
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        GestureDescription gd = new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p, 0, durationMs))
            .build();
        instance.dispatchGesture(gd, null, null);
    }
}
