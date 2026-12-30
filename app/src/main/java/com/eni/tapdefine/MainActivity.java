package com.eni.tapdefine;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Setup screen. Two things must be on for TapDefine to work:
 *  1. Overlay permission (SYSTEM_ALERT_WINDOW) — to draw the chip/card.
 *  2. Accessibility service — to see the text selection.
 * This screen guides the user through both.
 */
public class MainActivity extends AppCompatActivity {

    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        status = findViewById(R.id.status);
        Button overlayBtn = findViewById(R.id.btn_overlay);
        Button accessBtn = findViewById(R.id.btn_access);

        overlayBtn.setOnClickListener(v -> {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        });

        accessBtn.setOnClickListener(v -> {
            // Deep-link to the accessibility settings page where the user can
            // enable TapDefine. Exact screen varies by OEM, so fall back gracefully.
            Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            startActivity(i);
        });

        // Warm up the dictionaries in the background on first launch so the
        // first lookup is instant.
        new Thread(() -> {
            LearnerDictionary.get(this).ensureLoaded();
            OfflineDictionary.get(this).ensureLoaded();
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        boolean overlay = canDrawOverlays();
        boolean access = isAccessibilityEnabled();
        boolean dict = OfflineDictionary.get(this).isLoaded();
        boolean learner = LearnerDictionary.get(this).isLoaded();
        status.setText(
                (overlay ? "\u2705" : "\u2b55") + "  Overlay permission\n\n" +
                (access ? "\u2705" : "\u2b55") + "  Accessibility service\n\n" +
                (learner ? "\u2705" : "\u23f3") + "  Learner dictionary" +
                (learner ? "" : " (loading\u2026)") + "\n\n" +
                (dict ? "\u2705" : "\u23f3") + "  Offline dictionary" +
                (dict ? "" : " (loading\u2026)"));
    }

    private boolean canDrawOverlays() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(this);
        }
        return true; // pre-M grants at install time
    }

    private boolean isAccessibilityEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        return enabled.contains(getPackageName() + "/" + DefineAccessibilityService.class.getName());
    }
}
