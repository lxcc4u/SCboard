package com.scboard;

import android.app.Activity;
import android.os.Bundle;

public class permissionactivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null) requestPermissions(android.os.Build.VERSION.SDK_INT >= 33 ? new String[]{"android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO"} : new String[]{"android.permission.READ_EXTERNAL_STORAGE"}, 7);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        finish();
    }
}
