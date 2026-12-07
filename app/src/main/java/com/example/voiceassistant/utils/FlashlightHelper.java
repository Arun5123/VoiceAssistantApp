package com.example.voiceassistant.utils;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.util.Log;

public class FlashlightHelper {
    private static final String TAG = "FlashlightHelper";

    /** Torch mode needs no CAMERA permission; picks the first camera that actually has a flash. */
    public static boolean setFlashlight(Context context, boolean turnOn) {
        CameraManager cameraManager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        if (cameraManager == null) return false;
        try {
            for (String id : cameraManager.getCameraIdList()) {
                Boolean hasFlash = cameraManager.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(hasFlash)) {
                    cameraManager.setTorchMode(id, turnOn);
                    return true;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Torch error: " + e.getMessage());
        }
        return false;
    }
}
