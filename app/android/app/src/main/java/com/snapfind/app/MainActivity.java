package com.snapfind.app;

import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import androidx.activity.EdgeToEdge;
import com.getcapacitor.BridgeActivity;

/** Shows the web app. Your computer does the reading and searching, so we need to reach it over Wi-Fi. */
public class MainActivity extends BridgeActivity {
    private static final String LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK";
    private static final int ANDROID_17 = 37;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        registerPlugin(SharedPlugin.class);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        if (Build.VERSION.SDK_INT >= ANDROID_17 && checkSelfPermission(LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[] { LOCAL_NETWORK }, 1);
    }
}
