package io.github.h1ddenadm1n.obscuretester;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Single-screen control panel for the overlay harness.
 */
public final class MainActivity extends Activity {
    private static final int REQ_OVERLAY = 1001;
    private static final int REQ_NOTIFICATIONS = 1002;
    private static final int MIN_ALPHA_PERCENT = 5;

    private static final int COLOR_RED = 0xFFFF3333;
    private static final int COLOR_GREEN = 0xFF33DD66;
    private static final int COLOR_BLUE = 0xFF3388FF;
    private static final int COLOR_YELLOW = 0xFFFFCC33;
    private static final int[] PRESET_COLORS = {COLOR_RED, COLOR_GREEN, COLOR_BLUE, COLOR_YELLOW};
    private static final int[] PRESET_LABELS = {
            R.string.color_red, R.string.color_green, R.string.color_blue, R.string.color_yellow
    };

    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView permissionView;
    private TextView alphaLabel;
    private TextView alphaWarning;
    private TextView statusView;
    private Button toggleButton;
    private SeekBar alphaBar;
    private Spinner coverageSpinner;
    private Button[] colorButtons;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        permissionView = findViewById(R.id.tv_permission);
        alphaLabel = findViewById(R.id.tv_alpha);
        alphaWarning = findViewById(R.id.tv_alpha_warning);
        statusView = findViewById(R.id.tv_status);
        toggleButton = findViewById(R.id.btn_toggle);
        alphaBar = findViewById(R.id.seek_alpha);
        coverageSpinner = findViewById(R.id.spinner_coverage);

        colorButtons = new Button[]{
                findViewById(R.id.btn_color_red),
                findViewById(R.id.btn_color_green),
                findViewById(R.id.btn_color_blue),
                findViewById(R.id.btn_color_yellow)
        };

        findViewById(R.id.btn_permission).setOnClickListener(view -> requestOverlayPermission());
        toggleButton.setOnClickListener(view -> toggleOverlay());
        findViewById(R.id.btn_github).setOnClickListener(view -> launch("com.github.android"));
        findViewById(R.id.btn_settings).setOnClickListener(view -> launch("com.android.settings"));

        alphaBar.setMax(100);
        alphaBar.setProgress(Math.round(OverlayState.alpha * 100));
        alphaBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (progress < MIN_ALPHA_PERCENT) {
                    bar.setProgress(MIN_ALPHA_PERCENT);
                    return;
                }
                OverlayState.alpha = progress / 100f;
                refreshAlphaLabel();
                refreshStatus();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                if (OverlayState.showing) {
                    sendAction(OverlayState.ACTION_UPDATE);
                }
            }
        });

        coverageSpinner.setSelection(OverlayState.coverage);
        coverageSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == OverlayState.coverage) {
                    return;
                }
                OverlayState.coverage = position;
                if (OverlayState.showing) {
                    sendAction(OverlayState.ACTION_UPDATE);
                }
                refreshStatus();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        for (int index = 0; index < colorButtons.length; index++) {
            final int color = PRESET_COLORS[index];
            colorButtons[index].setOnClickListener(view -> {
                OverlayState.color = color;
                refreshColorButtons();
                if (OverlayState.showing) {
                    sendAction(OverlayState.ACTION_UPDATE);
                }
            });
        }

        requestNotificationPermissionIfNeeded();
        refreshAlphaLabel();
        refreshColorButtons();
        refreshUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        refreshUi();
        refreshStatus();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATIONS) {
            refreshStatus();
        }
    }

    private void toggleOverlay() {
        if (OverlayState.showing) {
            sendAction(OverlayState.ACTION_HIDE);
        } else {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, R.string.permission_missing, Toast.LENGTH_SHORT).show();
                requestOverlayPermission();
                return;
            }
            sendAction(OverlayState.ACTION_SHOW);
        }
        handler.postDelayed(() -> {
            refreshUi();
            refreshStatus();
        }, 250);
    }

    private void sendAction(String action) {
        Intent intent = new Intent(this, ObscureOverlayService.class).setAction(action);
        intent.putExtra(OverlayState.EXTRA_ALPHA, OverlayState.alpha);
        intent.putExtra(OverlayState.EXTRA_COLOR, OverlayState.color);
        intent.putExtra(OverlayState.EXTRA_COVERAGE, OverlayState.coverage);
        startForegroundService(intent);
    }

    private void requestOverlayPermission() {
        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()));
        startActivityForResult(intent, REQ_OVERLAY);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATIONS);
        }
    }

    private void launch(String packageName) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(packageName);
        if (intent == null) {
            Toast.makeText(this, "未安装或不可见：" + packageName, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            startActivity(intent);
        } catch (Throwable error) {
            Toast.makeText(this, "无法启动 " + packageName, Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshUi() {
        boolean granted = Settings.canDrawOverlays(this);
        permissionView.setText(granted ? R.string.permission_granted : R.string.permission_missing);
        permissionView.setTextColor(granted ? 0xFF7CD992 : 0xFFFF8A80);
        toggleButton.setText(OverlayState.showing ? R.string.btn_hide : R.string.btn_show);
    }

    private void refreshAlphaLabel() {
        alphaLabel.setText(getString(R.string.label_alpha, OverlayState.alpha));
        alphaWarning.setText(OverlayState.alpha > 0.8f
                ? R.string.alpha_warning : R.string.alpha_normal);
        alphaWarning.setTextColor(OverlayState.alpha > 0.8f ? 0xFFFFB74D : 0xFF9E9E9E);
    }

    private void refreshColorButtons() {
        for (int index = 0; index < colorButtons.length; index++) {
            Button button = colorButtons[index];
            int color = PRESET_COLORS[index];
            boolean selected = OverlayState.color == color;
            button.setBackgroundColor(color);
            button.setText(getString(PRESET_LABELS[index]) + (selected ? " ✓" : ""));
            int luminance = (Color.red(color) * 299 + Color.green(color) * 587
                    + Color.blue(color) * 114) / 1000;
            button.setTextColor(luminance > 160 ? Color.BLACK : Color.WHITE);
        }
    }

    private void refreshStatus() {
        String coverage;
        switch (OverlayState.coverage) {
            case OverlayState.COVERAGE_TOP:
                coverage = "上半屏";
                break;
            case OverlayState.COVERAGE_BOTTOM:
                coverage = "下半屏";
                break;
            default:
                coverage = "全屏（MATCH_PARENT）";
                break;
        }
        String status = "状态：" + (OverlayState.showing ? "悬浮窗显示中" : "悬浮窗已关闭")
                + "\n窗口类型：TYPE_APPLICATION_OVERLAY"
                + "\n标志：FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE | FLAG_NOT_TOUCH_MODAL"
                + " | FLAG_LAYOUT_IN_SCREEN"
                + "\n覆盖范围：" + coverage
                + "\nAlpha：" + String.format(Locale.US, "%.2f", OverlayState.alpha);
        statusView.setText(status);
    }
}
