package com.example.voiceassistant.activities;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;

import androidx.appcompat.app.AppCompatActivity;

import com.example.voiceassistant.R;
import com.example.voiceassistant.services.VoiceAssistantService;

/** Explains and requests the "display over other apps" permission for the floating bubble. */
public class PermissionActivity extends AppCompatActivity {
    private boolean openedSettings;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) openedSettings = savedInstanceState.getBoolean("opened_settings");
        setContentView(R.layout.activity_permission);

        findViewById(R.id.grant_permission_button).setOnClickListener(v -> {
            if (Settings.canDrawOverlays(this)) {
                done();
                return;
            }
            openedSettings = true;
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (ActivityNotFoundException e) {
                // Some phones have no per-app overlay screen: the app's own settings page instead.
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
            }
        });
        findViewById(R.id.skip_button).setOnClickListener(v -> finish());
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("opened_settings", openedSettings);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // The overlay settings screen returns no result, so check when the user comes back.
        if (openedSettings && Settings.canDrawOverlays(this)) done();
    }

    private void done() {
        if (VoiceAssistantService.isRunning()) {
            VoiceAssistantService.start(this, VoiceAssistantService.ACTION_REFRESH);
        }
        finish();
    }
}
