package com.letmetouch;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Local (module UI side) configuration. Mirrors what {@link HookConfig} sees inside the
 * target process through the remote preferences / properties file.
 */
public final class ModuleConfig {
    public static final String PREFS = "let_me_touch";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_PACKAGES = "packages";
    public static final String KEY_MODE = "mode";
    public static final String KEY_VERBOSE_LOG = "verbose_log";

    /** Bypass only {@code View.onFilterTouchEventForSecurity}. */
    public static final int MODE_PRECISE = 0;
    /** Additionally strip {@code FLAG_WINDOW_IS_OBSCURED} from {@code MotionEvent.getFlags}. */
    public static final int MODE_COMPAT = 1;

    public boolean enabled = false;
    public final Set<String> packages = new HashSet<>();
    public int mode = MODE_PRECISE;
    public boolean verboseLog = false;

    public static ModuleConfig load(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        ModuleConfig config = new ModuleConfig();
        config.enabled = preferences.getBoolean(KEY_ENABLED, false);
        config.packages.addAll(preferences.getStringSet(KEY_PACKAGES, Collections.emptySet()));
        config.mode = preferences.getInt(KEY_MODE, MODE_PRECISE);
        config.verboseLog = preferences.getBoolean(KEY_VERBOSE_LOG, false);
        return config;
    }

    public void save(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putStringSet(KEY_PACKAGES, new HashSet<>(packages))
                .putInt(KEY_MODE, mode)
                .putBoolean(KEY_VERBOSE_LOG, verboseLog)
                .apply();
    }

    public boolean protects(String packageName) {
        return enabled && packageName != null && packages.contains(packageName);
    }
}
