package com.letmetouch;

import android.os.Build;
import android.util.Log;
import android.view.MotionEvent;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * Installs the touch-filter bypass inside a single target process.
 *
 * <p>Two independent hooks are installed once, and both consult {@link HookConfig#mode()} on
 * every call. That way switching between Precise and Compat in the UI takes effect without
 * restarting the target app, while only one of them is ever active.</p>
 *
 * <ul>
 *   <li><b>Precise</b>: {@code View.onFilterTouchEventForSecurity(MotionEvent)} returns
 *       {@code true} for obscured events, so the framework filter stops dropping them. The
 *       event itself keeps its flags.</li>
 *   <li><b>Compat</b>: {@code MotionEvent.getFlags()} has
 *       both direct and partial obscuration flags masked out for app-level checks.</li>
 * </ul>
 */
final class TouchHooks {
    static final long REFRESH_INTERVAL_MS = 2000L;

    private static final String TAG = "LMT";

    private static final int COMPAT_MASK = MotionEvent.FLAG_WINDOW_IS_OBSCURED
            | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    ? MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED : 0);

    private final XposedModule module;
    private final String packageName;
    private final HookConfig config;

    private final AtomicInteger bypassed = new AtomicInteger();
    private final AtomicInteger masked = new AtomicInteger();

    private TouchHooks(XposedModule module, String packageName, HookConfig config) {
        this.module = module;
        this.packageName = packageName;
        this.config = config;
    }

    static void install(XposedModule module, ClassLoader loader,
                        String packageName, HookConfig config) {
        new TouchHooks(module, packageName, config).installInternal(loader);
    }

    private void installInternal(ClassLoader loader) {
        boolean filterHooked = installFilterHook(loader);
        boolean flagsHooked = installFlagsHook(loader);
        log("hooks installed for " + packageName
                + " (filter=" + filterHooked + ", flags=" + flagsHooked + ")"
                + ", mode=" + (config.isCompatMode() ? "compat" : "precise")
                + ", enabled=" + config.enabled());
        startWatchdog();
    }

    /**
     * Mode A: make the framework's own tapjacking filter return {@code true}.
     */
    private boolean installFilterHook(ClassLoader loader) {
        Class<?> view = Reflect.findClass("android.view.View", loader);
        Method method = Reflect.findMethod(view, "onFilterTouchEventForSecurity", 1);
        if (method == null || method.getReturnType() != boolean.class) {
            log("View#onFilterTouchEventForSecurity unavailable, precise mode disabled");
            return false;
        }
        Class<?>[] parameters = method.getParameterTypes();
        if (parameters.length != 1 || parameters[0] != MotionEvent.class) {
            log("Unexpected onFilterTouchEventForSecurity signature: " + parameters[0]);
            return false;
        }
        try {
            module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        try {
                            if (!config.protects(packageName) || config.isCompatMode()) {
                                return chain.proceed();
                            }
                            MotionEvent event = (MotionEvent) chain.getArg(0);
                            if (event == null) {
                                return chain.proceed();
                            }
                            if ((event.getFlags() & MotionEvent.FLAG_WINDOW_IS_OBSCURED) == 0) {
                                return chain.proceed();
                            }
                            int count = bypassed.incrementAndGet();
                            if (config.verboseLog()) {
                                log("precise bypass action=" + event.getActionMasked()
                                        + " count=" + count);
                            }
                            // Do not proceed: the original would return false and drop the event.
                            return Boolean.TRUE;
                        } catch (Throwable error) {
                            log("precise hook error: " + error);
                            return chain.proceed();
                        }
                    });
            return true;
        } catch (Throwable error) {
            log("Unable to hook onFilterTouchEventForSecurity: " + error);
            return false;
        }
    }

    /**
     * Mode B: hide both kinds of obscuration while preserving unrelated flags.
     */
    private boolean installFlagsHook(ClassLoader loader) {
        Class<?> motionEvent = Reflect.findClass("android.view.MotionEvent", loader);
        Method method = Reflect.findMethod(motionEvent, "getFlags", 0);
        if (method == null || method.getReturnType() != int.class) {
            log("MotionEvent#getFlags unavailable, compat mode disabled");
            return false;
        }
        try {
            module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        try {
                            if (!config.protects(packageName) || !config.isCompatMode()) {
                                return chain.proceed();
                            }
                            int flags = (Integer) chain.proceed();
                            if ((flags & COMPAT_MASK) == 0) {
                                return flags;
                            }
                            int count = masked.incrementAndGet();
                            if (config.verboseLog() && count % 50 == 1) {
                                log("compat mask count=" + count + " flags=0x"
                                        + Integer.toHexString(flags));
                            }
                            return flags & ~COMPAT_MASK;
                        } catch (Throwable error) {
                            log("compat hook error: " + error);
                            return chain.proceed();
                        }
                    });
            return true;
        } catch (Throwable error) {
            log("Unable to hook MotionEvent#getFlags: " + error);
            return false;
        }
    }

    /**
     * Polls the remote properties file so the master switch and the package whitelist can change
     * at runtime. A plain daemon thread is used instead of a {@code Handler} so the hook never
     * depends on the target process having prepared a {@code Looper}.
     */
    private void startWatchdog() {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(REFRESH_INTERVAL_MS);
                } catch (InterruptedException interrupted) {
                    return;
                }
                try {
                    config.refresh(module);
                } catch (Throwable error) {
                    log("watchdog error: " + error);
                }
            }
        }, "LMT-watchdog");
        thread.setDaemon(true);
        thread.start();
    }

    private void log(String message) {
        Log.i(TAG, packageName + ": " + message);
        try {
            module.log(Log.INFO, TAG, packageName + ": " + message);
        } catch (Throwable ignored) {
        }
    }
}
