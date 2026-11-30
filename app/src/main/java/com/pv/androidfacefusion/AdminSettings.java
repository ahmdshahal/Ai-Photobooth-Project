package com.pv.androidfacefusion;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persisted admin/kiosk settings (SharedPreferences "AdminPrefs").
 * Note: PrintManager uses the same prefs file for its own keys (print_method, pc_bridge_url).
 */
public class AdminSettings {

    private static final String PREFS_NAME = "AdminPrefs";

    private static final String KEY_FACESWAP_MODE = "is_faceswap_mode";
    private static final String KEY_ONLINE_MODE = "is_online_mode";
    private static final String KEY_CAMERA_MODE = "is_front_camera";
    private static final String KEY_FILTER = "selected_filter";
    private static final String KEY_LAYOUT = "selected_layout";
    private static final String KEY_OVERLAY = "selected_overlay";

    private final SharedPreferences prefs;

    public AdminSettings(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean isFaceSwapMode() {
        return prefs.getBoolean(KEY_FACESWAP_MODE, true);
    }

    public void setFaceSwapMode(boolean value) {
        prefs.edit().putBoolean(KEY_FACESWAP_MODE, value).apply();
    }

    public boolean isOnlineMode() {
        return prefs.getBoolean(KEY_ONLINE_MODE, false);
    }

    public void setOnlineMode(boolean value) {
        prefs.edit().putBoolean(KEY_ONLINE_MODE, value).apply();
    }

    public boolean isFrontCamera() {
        return prefs.getBoolean(KEY_CAMERA_MODE, false);
    }

    public void setFrontCamera(boolean value) {
        prefs.edit().putBoolean(KEY_CAMERA_MODE, value).apply();
    }

    public MainActivity.FilterType getFilter() {
        try {
            return MainActivity.FilterType.valueOf(
                    prefs.getString(KEY_FILTER, MainActivity.FilterType.NORMAL.name()));
        } catch (IllegalArgumentException e) {
            return MainActivity.FilterType.NORMAL; // stale value from an older app version
        }
    }

    public void setFilter(MainActivity.FilterType filter) {
        prefs.edit().putString(KEY_FILTER, filter.name()).apply();
    }

    public MainActivity.LayoutType getLayout() {
        try {
            return MainActivity.LayoutType.valueOf(
                    prefs.getString(KEY_LAYOUT, MainActivity.LayoutType.NONE.name()));
        } catch (IllegalArgumentException e) {
            return MainActivity.LayoutType.NONE;
        }
    }

    public void setLayout(MainActivity.LayoutType layout) {
        prefs.edit().putString(KEY_LAYOUT, layout.name()).apply();
    }

    public int getOverlayResource() {
        return prefs.getInt(KEY_OVERLAY, 0);
    }

    public void setOverlayResource(int resId) {
        prefs.edit().putInt(KEY_OVERLAY, resId).apply();
    }
}