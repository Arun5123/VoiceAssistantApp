package com.example.voiceassistant.activities;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

import com.example.voiceassistant.services.VoiceAssistantService;

/**
 * Opened by the phone's assistant gesture (long-press of the side key or home button) once Jarvis
 * is chosen as the digital assistant app. It starts listening and closes at once. Started from a
 * visible activity, the microphone service may start even when Jarvis was asleep.
 */
public class AssistActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                && VoiceAssistantService.start(this, VoiceAssistantService.ACTION_TOGGLE)) {
            finish();
            return;
        }
        // No microphone permission yet: the main screen asks for it.
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
}
