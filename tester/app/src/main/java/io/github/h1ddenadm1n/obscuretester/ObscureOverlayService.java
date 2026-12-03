package io.github.h1ddenadm1n.obscuretester;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;

/**
 * Holds the full-screen overlay window.
 *
 * <p>The window is {@code MATCH_PARENT} + {@code FLAG_NOT_TOUCHABLE} so touches pass through to
 * the app underneath, while {@code InputDispatcher} still marks that app's window as
 * {@code WINDOW_IS_OBSCURED} because a visible, non-trusted, cross-UID window covers the touch
 * point.</p>
 */
public final class ObscureOverlayService extends Service {
    private static final String TAG = "ObscureTester";
    private static final String CHANNEL_ID = "overlay";
    private static final int NOTIFICATION_ID = 1;

    private WindowManager windowManager;
    private View overlay;
    private WindowManager.LayoutParams params;

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createChannel();
        startForegroundCompat(buildNotification());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? OverlayState.ACTION_SHOW : intent.getAction();
        if (action == null) {
            action = OverlayState.ACTION_SHOW;
        }
        if (intent != null) {
            OverlayState.alpha = intent.getFloatExtra(
                    OverlayState.EXTRA_ALPHA, OverlayState.alpha);
            OverlayState.color = intent.getIntExtra(
                    OverlayState.EXTRA_COLOR, OverlayState.color);
            OverlayState.coverage = intent.getIntExtra(
                    OverlayState.EXTRA_COVERAGE, OverlayState.coverage);
        }

        switch (action) {
            case OverlayState.ACTION_SHOW:
                showOverlay();
                break;
            case OverlayState.ACTION_UPDATE:
                updateOverlay();
                break;
            case OverlayState.ACTION_HIDE:
                hideOverlay();
                stopSelf();
                break;
            default:
                Log.w(TAG, "unknown action: " + action);
                break;
        }
        return START_NOT_STICKY;
    }

    private void showOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "overlay permission missing");
            OverlayState.showing = false;
            stopSelf();
            return;
        }
        if (overlay != null) {
            updateOverlay();
            return;
        }

        overlay = new View(this);
        overlay.setBackgroundColor(OverlayState.color);
        params = buildParams();
        try {
            windowManager.addView(overlay, params);
            OverlayState.showing = true;
            Log.i(TAG, "overlay added: alpha=" + params.alpha
                    + " coverage=" + OverlayState.coverage
                    + " size=" + params.width + "x" + params.height
                    + " flags=NOT_TOUCHABLE");
        } catch (Throwable error) {
            overlay = null;
            OverlayState.showing = false;
            Log.w(TAG, "addView failed", error);
            stopSelf();
        }
    }

    private void updateOverlay() {
        if (overlay == null) {
            return;
        }
        overlay.setBackgroundColor(OverlayState.color);
        params = buildParams();
        try {
            windowManager.updateViewLayout(overlay, params);
            Log.i(TAG, "overlay updated: alpha=" + params.alpha
                    + " coverage=" + OverlayState.coverage);
        } catch (Throwable error) {
            Log.w(TAG, "updateViewLayout failed", error);
        }
    }

    private void hideOverlay() {
        OverlayState.showing = false;
        if (overlay == null) {
            return;
        }
        try {
            windowManager.removeViewImmediate(overlay);
        } catch (Throwable ignored) {
        }
        overlay = null;
        Log.i(TAG, "overlay removed");
    }

    private WindowManager.LayoutParams buildParams() {
        int height = OverlayState.coverage == OverlayState.COVERAGE_FULL
                ? WindowManager.LayoutParams.MATCH_PARENT
                : Math.max(1, screenHeight() / 2);
        int gravity = OverlayState.coverage == OverlayState.COVERAGE_BOTTOM
                ? (Gravity.BOTTOM | Gravity.START)
                : (Gravity.TOP | Gravity.START);

        WindowManager.LayoutParams layoutParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        layoutParams.gravity = gravity;
        layoutParams.alpha = OverlayState.alpha;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutParams.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutParams.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return layoutParams;
    }

    private int screenHeight() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager wm = getSystemService(WindowManager.class);
            if (wm != null) {
                WindowInsets insets = wm.getCurrentWindowMetrics().getWindowInsets();
                Insets bars = insets.getInsetsIgnoringVisibility(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int full = wm.getCurrentWindowMetrics().getBounds().height();
                return Math.max(1, full - bars.top - bars.bottom);
            }
        }
        DisplayMetrics metrics = new DisplayMetrics();
        windowManager.getDefaultDisplay().getRealMetrics(metrics);
        return metrics.heightPixels;
    }

    private void createChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent contentIntent = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent hideIntent = new Intent(this, ObscureOverlayService.class)
                .setAction(OverlayState.ACTION_HIDE);
        PendingIntent hidePendingIntent = PendingIntent.getService(this, 1, hideIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_touch)
                .setContentTitle(getString(R.string.notification_title))
                .setContentText(getString(R.string.notification_text))
                .setColor(Color.RED)
                .setOngoing(true)
                .setContentIntent(contentIntent)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_stat_touch),
                        getString(R.string.notification_action_hide),
                        hidePendingIntent).build())
                .build();
    }

    private void startForegroundCompat(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    @Override
    public void onDestroy() {
        hideOverlay();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
