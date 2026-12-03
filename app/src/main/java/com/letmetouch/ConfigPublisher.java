package com.letmetouch;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/**
 * Bridges the module UI to LSPosed: remote preferences, remote properties file and scope
 * requests.
 */
public final class ConfigPublisher {
    private static XposedService service;
    private static boolean registered;
    private static ModuleConfig pending;

    private ConfigPublisher() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService bound) {
                service = bound;
                // The service may bind after the first edit; flush whatever the UI holds.
                ModuleConfig latest = pending;
                if (latest != null) {
                    push(bound, latest);
                }
            }

            @Override
            public void onServiceDied(XposedService dead) {
                if (service == dead) {
                    service = null;
                }
            }
        });
    }

    public static boolean isConnected() {
        return service != null;
    }

    public static void publish(Context context, ModuleConfig config) {
        config.save(context);
        pending = config;
        XposedService current = service;
        if (current == null) {
            return;
        }
        push(current, config);
    }

    private static void push(XposedService current, ModuleConfig config) {
        try {
            SharedPreferences preferences = current.getRemotePreferences(ModuleConfig.PREFS);
            preferences.edit()
                    .putBoolean(ModuleConfig.KEY_ENABLED, config.enabled)
                    .putStringSet(ModuleConfig.KEY_PACKAGES, new HashSet<>(config.packages))
                    .putInt(ModuleConfig.KEY_MODE, config.mode)
                    .putBoolean(ModuleConfig.KEY_VERBOSE_LOG, config.verboseLog)
                    .apply();
        } catch (Throwable error) {
            android.util.Log.w("LMT-Config", "Unable to write remote preferences", error);
        }
        RemoteConfigStore.publish(current, config);
    }

    public static void requestScope(Set<String> packages,
                                    XposedService.OnScopeEventListener callback) {
        XposedService current = service;
        if (current == null) {
            callback.onScopeRequestFailed("LSPosed 服务未连接，请重新打开模块界面。");
            return;
        }
        current.requestScope(new ArrayList<>(packages), callback);
    }
}
