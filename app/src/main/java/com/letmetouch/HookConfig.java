package com.letmetouch;

import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

import io.github.libxposed.api.XposedModule;

/**
 * Live configuration snapshot inside the hooked process.
 *
 * <p>Fields are volatile and refreshed by a watchdog so that toggling the master switch or
 * removing a package takes effect within {@link TouchHooks#REFRESH_INTERVAL_MS} without
 * restarting the target app.</p>
 */
public final class HookConfig {
    private volatile boolean enabled;
    private volatile Set<String> packages;
    private volatile int mode;
    private volatile boolean verboseLog;

    private HookConfig(SharedPreferences preferences) {
        this.enabled = preferences.getBoolean(ModuleConfig.KEY_ENABLED, false);
        this.packages = new HashSet<>(preferences.getStringSet(
                ModuleConfig.KEY_PACKAGES, Collections.emptySet()));
        this.mode = preferences.getInt(ModuleConfig.KEY_MODE, ModuleConfig.MODE_PRECISE);
        this.verboseLog = preferences.getBoolean(ModuleConfig.KEY_VERBOSE_LOG, false);
    }

    public static HookConfig from(SharedPreferences preferences) {
        return new HookConfig(preferences);
    }

    public void refresh(XposedModule module) {
        Properties values = RemoteConfigStore.read(module);
        if (values == null) {
            return;
        }
        try {
            boolean nextEnabled = Boolean.parseBoolean(values.getProperty(
                    ModuleConfig.KEY_ENABLED, Boolean.toString(enabled)));
            String packageList = values.getProperty(ModuleConfig.KEY_PACKAGES, "");
            Set<String> nextPackages = new HashSet<>();
            for (String entry : packageList.split("\n")) {
                String trimmed = entry.trim();
                if (!trimmed.isEmpty()) {
                    nextPackages.add(trimmed);
                }
            }
            int nextMode = Integer.parseInt(values.getProperty(
                    ModuleConfig.KEY_MODE, Integer.toString(mode)));
            boolean nextVerbose = Boolean.parseBoolean(values.getProperty(
                    ModuleConfig.KEY_VERBOSE_LOG, Boolean.toString(verboseLog)));

            enabled = nextEnabled;
            packages = Collections.unmodifiableSet(nextPackages);
            mode = nextMode;
            verboseLog = nextVerbose;
        } catch (RuntimeException ignored) {
            // Keep the previous snapshot when the file is partially written.
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public Set<String> packages() {
        return packages;
    }

    public boolean protects(String packageName) {
        return enabled && packageName != null && packages.contains(packageName);
    }

    public int mode() {
        return mode;
    }

    public boolean isCompatMode() {
        return mode == ModuleConfig.MODE_COMPAT;
    }

    public boolean verboseLog() {
        return verboseLog;
    }

    @Override
    public String toString() {
        return "enabled=" + enabled + ", mode=" + mode
                + ", packages=" + Arrays.toString(packages.toArray());
    }
}
