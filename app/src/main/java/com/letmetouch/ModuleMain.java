package com.letmetouch;

import android.content.SharedPreferences;
import android.util.Log;

import io.github.libxposed.api.XposedModule;

/**
 * libxposed entry point.
 *
 * <p>There is deliberately no {@code onSystemServerStarting}: the tapjacking filter lives in
 * each app process, so hooking system_server would be both useless and invasive.</p>
 */
public final class ModuleMain extends XposedModule {
    private static final String TAG = "LMT";

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        log("loaded in " + param.getProcessName()
                + ", system_server=" + param.isSystemServer());
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!param.isFirstPackage()) {
            return;
        }
        String packageName = param.getPackageName();
        SharedPreferences preferences = remotePreferences();
        if (preferences == null) {
            log("remote preferences unavailable for " + packageName);
            return;
        }
        HookConfig config = HookConfig.from(preferences);
        if (!config.protects(packageName)) {
            log("skip " + packageName + " (module off or app not selected)");
            return;
        }
        TouchHooks.install(this, param.getClassLoader(), packageName, config);
    }

    private SharedPreferences remotePreferences() {
        try {
            return getRemotePreferences(ModuleConfig.PREFS);
        } catch (Throwable error) {
            log("Remote preferences unavailable: " + error);
            return null;
        }
    }

    private void log(String message) {
        Log.i(TAG, message);
        try {
            log(Log.INFO, TAG, message);
        } catch (Throwable ignored) {
        }
    }
}
