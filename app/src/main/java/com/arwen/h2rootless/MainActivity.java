package com.arwen.h2rootless;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    static final int REQ_PROJ = 1001;
    MediaProjectionManager mpm;
    TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);

        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(40, 80, 40, 40);

        status = new TextView(this);
        status.setTextSize(18);
        ll.addView(status);

        Button b1 = new Button(this);
        b1.setText("1. Overlay izni ver");
        b1.setOnClickListener(v -> startActivity(new Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:" + getPackageName()))));
        ll.addView(b1);

        Button b2 = new Button(this);
        b2.setText("2. Erişilebilirlik servisini aç");
        b2.setOnClickListener(v -> startActivity(new Intent(
            Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        ll.addView(b2);

        Button b3 = new Button(this);
        b3.setText("3. Başlat");
        b3.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(this)) { status.setText("önce overlay izni"); return; }
            if (!AutoTouchService.isRunning) { status.setText("önce erişilebilirlik"); return; }
            startActivityForResult(mpm.createScreenCaptureIntent(), REQ_PROJ);
        });
        ll.addView(b3);

        setContentView(ll);
    }

    @Override protected void onResume() {
        super.onResume();
        status.setText(
            "overlay: " + (Settings.canDrawOverlays(this) ? "OK" : "yok")
            + "\nerişilebilirlik: " + (AutoTouchService.isRunning ? "OK" : "yok"));
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PROJ && res == RESULT_OK) {
            Intent svc = new Intent(this, OverlayService.class);
            svc.putExtra("code", res);
            svc.putExtra("data", data);
            startForegroundService(svc);
            status.setText("servis başladı, oyuna geç");
        }
    }
}
