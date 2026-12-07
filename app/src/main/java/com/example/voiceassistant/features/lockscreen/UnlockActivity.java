package com.example.voiceassistant.features.lockscreen;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;

/**
 * An invisible screen shown over the lock screen only to bring up the system's unlock prompt for a
 * command that needs the phone unlocked; it closes itself once the user unlocks or backs out.
 */
public class UnlockActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        if (!LockGate.isLocked(this) || !UnlockWaiter.waiting()) {
            finish();
            return;
        }
        UnlockWaiter.dismissFrom(this);
    }
}
