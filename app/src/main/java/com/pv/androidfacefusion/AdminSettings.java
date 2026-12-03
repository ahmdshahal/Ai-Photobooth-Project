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

    // What a fresh install starts with. Already-saved values are kept: to apply a changed default
    // to a tablet that has run the app before, clear the app data or flip the switch in the admin dialog.
    private static final boolean DEFAULT_FACESWAP_MODE = true;
    private static final boolean DEFAULT_ONLINE_MODE = true;

    private final SharedPreferences prefs;

    public AdminSettings(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean isFaceSwapMode() {
        return prefs.getBoolean(KEY_FACESWAP_MODE, DEFAULT_FACESWAP_MODE);
    }

    public void setFaceSwapMode(boolean value) {
        prefs.edit().putBoolean(KEY_FACESWAP_MODE, value).apply();
    }

    public boolean isOnlineMode() {
        return prefs.getBoolean(KEY_ONLINE_MODE, DEFAULT_ONLINE_MODE);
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

    public FilterType getFilter() {
        try {
            return FilterType.valueOf(
                    prefs.getString(KEY_FILTER, FilterType.NORMAL.name()));
        } catch (IllegalArgumentException e) {
            return FilterType.NORMAL; // stale value from an older app version
        }
    }

    public void setFilter(FilterType filter) {
        prefs.edit().putString(KEY_FILTER, filter.name()).apply();
    }

    public LayoutType getLayout() {
        try {
            return LayoutType.valueOf(
                    prefs.getString(KEY_LAYOUT, LayoutType.NONE.name()));
        } catch (IllegalArgumentException e) {
            return LayoutType.NONE;
        }
    }

    public void setLayout(LayoutType layout) {
        prefs.edit().putString(KEY_LAYOUT, layout.name()).apply();
    }
}