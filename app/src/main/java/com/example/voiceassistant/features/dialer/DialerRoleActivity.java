package com.example.voiceassistant.features.dialer;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import com.example.voiceassistant.features.api.Jarvis;

/** Invisible: shows the system's "set as default phone app" screen and closes. */
public class DialerRoleActivity extends Activity {
    private static final int REQ = 0xD1A2;

    public static Intent intent(android.content.Context c) {
        return new Intent(c, DialerRoleActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            if (DialerRole.held(this)) {
                Toast.makeText(this, DialerText.roleAlready(Jarvis.tamil(this)), Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            Intent i = DialerRole.request(this);
            if (i == null) {
                Toast.makeText(this, DialerText.roleUnavailable(Jarvis.tamil(this)), Toast.LENGTH_LONG).show();
                startActivity(DialerRole.switchBack());
                finish();
                return;
            }
            startActivityForResult(i, REQ);
        } catch (RuntimeException e) {
            Log.w("Dialer", "role screen: " + e.getClass().getSimpleName());
            finish();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        finish();
    }
}
