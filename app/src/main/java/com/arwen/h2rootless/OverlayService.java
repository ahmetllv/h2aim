package com.arwen.h2rootless;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.TextView;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

public class OverlayService extends Service {
    WindowManager wm;
    EspView esp;
    TextView aimBtn;
    volatile boolean aimActive = false;

    int sw, sh;
    MediaProjection mp;
    VirtualDisplay vd;
    ImageReader reader;

    final AtomicReference<float[][]> boxes = new AtomicReference<>(new float[0][]);

    @Override public void onCreate() {
        super.onCreate();
        startForeground(1, notif());

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        sw = dm.widthPixels; sh = dm.heightPixels;

        esp = new EspView(this);
        WindowManager.LayoutParams ep = new WindowManager.LayoutParams(
            sw, sh,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        ep.gravity = Gravity.TOP | Gravity.START;
        wm.addView(esp, ep);

        aimBtn = new TextView(this);
        aimBtn.setText("AIM");
        aimBtn.setTextColor(Color.WHITE);
        aimBtn.setTextSize(16);
        aimBtn.setBackgroundColor(Color.argb(180, 220, 0, 0));
        WindowManager.LayoutParams bp = new WindowManager.LayoutParams(
            160, 160,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        bp.x = 30;
        aimBtn.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                aimActive = true;
                aimBtn.setBackgroundColor(Color.argb(220, 0, 200, 0));
            } else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                aimActive = false;
                aimBtn.setBackgroundColor(Color.argb(180, 220, 0, 0));
            }
            return true;
        });
        wm.addView(aimBtn, bp);

        startAimLoop();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.hasExtra("data")) {
            int code = intent.getIntExtra("code", 0);
            Intent data = intent.getParcelableExtra("data");
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            mp = mpm.getMediaProjection(code, data);
            if (mp != null) startCapture();
        }
        return START_STICKY;
    }

    void startCapture() {
        int w = sw / 2, h = sh / 2;
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
        vd = mp.createVirtualDisplay("h2", w, h,
            getResources().getDisplayMetrics().densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.getSurface(), null, null);

        reader.setOnImageAvailableListener(r -> {
            Image img = r.acquireLatestImage();
            if (img == null) return;
            try { processFrame(img, w, h); } catch (Exception e) {}
            img.close();
        }, null);
    }

    void processFrame(Image img, int w, int h) {
        Image.Plane p = img.getPlanes()[0];
        ByteBuffer buf = p.getBuffer();
        int rs = p.getRowStride();
        int ps = p.getPixelStride();

        final int cell = 32;
        int cw = (w + cell - 1) / cell;
        int ch = (h + cell - 1) / cell;
        int[] counts = new int[cw * ch];

        int step = 4;
        for (int y = 0; y < h; y += step) {
            int rowBase = y * rs;
            for (int x = 0; x < w; x += step) {
                int off = rowBase + x * ps;
                if (off + 2 >= buf.limit()) continue;
                int R = buf.get(off) & 0xFF;
                int G = buf.get(off + 1) & 0xFF;
                int B = buf.get(off + 2) & 0xFF;
                if (R > 150 && G < 80 && B < 80) counts[(y/cell)*cw + (x/cell)]++;
            }
        }

        boolean[] vis = new boolean[counts.length];
        List<float[]> list = new ArrayList<>();
        int threshold = 15;

        for (int i = 0; i < counts.length; i++) {
            if (vis[i] || counts[i] < threshold) continue;
            int minx = Integer.MAX_VALUE, miny = Integer.MAX_VALUE, maxx = 0, maxy = 0;
            ArrayDeque<int[]> q = new ArrayDeque<>();
            q.add(new int[]{ i % cw, i / cw });
            vis[i] = true;
            while (!q.isEmpty()) {
                int[] cur = q.poll();
                int cx0 = cur[0], cy0 = cur[1];
                minx = Math.min(minx, cx0); miny = Math.min(miny, cy0);
                maxx = Math.max(maxx, cx0); maxy = Math.max(maxy, cy0);
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                    int nx = cx0 + dx, ny = cy0 + dy;
                    if (nx < 0 || ny < 0 || nx >= cw || ny >= ch) continue;
                    int ni = ny * cw + nx;
                    if (vis[ni] || counts[ni] < threshold) continue;
                    vis[ni] = true;
                    q.add(new int[]{ nx, ny });
                }
            }
            float sx = (float) sw / w, sy = (float) sh / h;
            float bx1 = minx * cell * sx, by1 = miny * cell * sy;
            float bx2 = (maxx + 1) * cell * sx, by2 = (maxy + 1) * cell * sy;
            float bw = bx2 - bx1, bh = by2 - by1;
            if (bw > 30 && bh > 30 && bw < 900 && bh < 900) {
                list.add(new float[]{ bx1, by1, bx2, by2 });
            }
        }
        boxes.set(list.toArray(new float[0][]));
        esp.invalidate();
    }

    void startAimLoop() {
        new Thread(() -> {
            while (true) {
                try {
                    if (aimActive) {
                        float[][] b = boxes.get();
                        float cx = sw / 2f, cy = sh / 2f;
                        float best = 1e9f; float[] target = null;
                        for (float[] r : b) {
                            float bx = (r[0] + r[2]) / 2f;
                            float by = (r[1] + r[3]) / 2f;
                            float d = (float) Math.hypot(bx - cx, by - cy);
                            if (d < best && d < 400f) { best = d; target = r; }
                        }
                        if (target != null) {
                            float tx = (target[0] + target[2]) / 2f;
                            float ty = (target[1] + target[3]) / 2f;
                            float dx = tx - cx, dy = ty - cy;
                            if (Math.abs(dx) > 8 || Math.abs(dy) > 8) {
                                float k = 0.35f;
                                AutoTouchService.swipe(cx, cy, cx + dx * k, cy + dy * k, 40);
                            }
                        }
                    }
                    Thread.sleep(30);
                } catch (Exception e) {}
            }
        }).start();
    }

    Notification notif() {
        NotificationChannel ch = new NotificationChannel("h2", "h2", NotificationManager.IMPORTANCE_LOW);
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        return new Notification.Builder(this, "h2")
            .setContentTitle("harekat 2 aimbot (rootsuz)")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onDestroy() {
        super.onDestroy();
        try { if (vd != null) vd.release(); if (mp != null) mp.stop(); if (reader != null) reader.close(); } catch (Exception e) {}
        try { wm.removeView(esp); wm.removeView(aimBtn); } catch (Exception e) {}
    }
}
