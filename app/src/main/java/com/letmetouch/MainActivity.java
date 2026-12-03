package com.letmetouch;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String[] MODE_ENTRIES = {
            "Precise（推荐）", "Compat（实验性）"
    };

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<AppInfo> allApps = new ArrayList<>();
    private final List<AppInfo> visibleApps = new ArrayList<>();

    private ModuleConfig config;
    private AppAdapter appAdapter;
    private TextView selectedCount;
    private TextView statusView;
    private String query = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ConfigPublisher.register();
        config = ModuleConfig.load(this);

        ListView listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.addHeaderView(buildHeader(), null, false);
        appAdapter = new AppAdapter();
        listView.setAdapter(appAdapter);
        setContentView(listView);

        executor.execute(this::loadApps);
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private LinearLayout buildHeader() {
        LinearLayout root = vertical();
        root.setPadding(dp(16), dp(14), dp(16), dp(20));

        TextView title = text("Let-Me-Touch", 26, true);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView subtitle = text("按 App 放行被遮挡的触摸事件 · LSPosed / Android 16", 13, false);
        subtitle.setAlpha(0.72f);
        root.addView(subtitle);
        root.addView(space(14));

        TextView warning = text(
                "本模块会关闭所选 App 的防点击劫持保护（filterTouchesWhenObscured）。"
                        + "请仅对你信任的 App 开启：被恶意悬浮窗覆盖时，该 App 将无法辨别真假点击，"
                        + "可能被诱导完成授权、转账或删除等操作。",
                13, false);
        warning.setTextColor(0xFFFFD9D9);
        warning.setBackgroundColor(0x33FF5252);
        warning.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(warning);
        root.addView(space(6));

        TextView warning2 = text(
                "不建议对银行、支付、密码管理器类 App 开启。模块默认关闭，白名单为空，"
                        + "不联网、不上传任何数据。",
                12, false);
        warning2.setAlpha(0.72f);
        root.addView(warning2);

        root.addView(space(10));
        root.addView(section("开关与模式"));
        root.addView(switchRow("启用模块（默认关闭）", config.enabled, checked -> {
            config.enabled = checked;
            persist();
            setStatus(checked
                    ? "已开启。仅对白名单内的 App 生效，未勾选的应用不受影响。"
                    : "已关闭。所有 App 恢复系统原始的遮挡过滤行为。");
        }));

        root.addView(spinnerRow("放行模式", MODE_ENTRIES, config.mode,
                position -> {
                    config.mode = position;
                    persist();
                    setStatus(position == ModuleConfig.MODE_COMPAT
                            ? "Compat 模式：同时抹掉 MotionEvent 的遮挡标志，影响面更大，仅供排查使用。"
                            : "Precise 模式：只让框架的过滤决策失效，事件标志保持真实。");
                }));

        TextView modeHint = text(
                "Precise 只改框架的过滤决策（View.onFilterTouchEventForSecurity），事件本身不变；"
                        + "Compat 还会抹掉 MotionEvent.getFlags() 里的 FLAG_WINDOW_IS_OBSCURED，"
                        + "连 App 自己的二次判断也一并绕过。切换模式无需重启目标 App。",
                12, false);
        modeHint.setAlpha(0.68f);
        root.addView(modeHint);

        root.addView(switchRow("详细日志（adb logcat -s LMT）", config.verboseLog,
                checked -> {
                    config.verboseLog = checked;
                    persist();
                    setStatus(checked
                            ? "已开启详细日志：每次放行都会记录 action 与累计计数。"
                            : "已关闭详细日志：只保留安装与跳过日志。");
                }));

        root.addView(space(12));
        root.addView(section("目标应用"));
        selectedCount = text("已选择 0 个应用", 14, true);
        root.addView(selectedCount);

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("搜索应用名称或包名");
        search.setContentDescription("搜索目标应用");
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        root.addView(search);

        statusView = text("正在读取已安装应用…", 13, false);
        statusView.setAlpha(0.78f);
        root.addView(statusView);

        Button saveButton = new Button(this);
        saveButton.setText("保存配置");
        saveButton.setOnClickListener(view -> {
            persist();
            setStatus("配置已保存。已在运行且已勾选的目标 App 约 2 秒内生效；"
                    + "新勾选的应用需要重启一次才会注入。");
        });
        root.addView(saveButton);

        Button scopeButton = new Button(this);
        scopeButton.setText("同步已选应用到 LSPosed 作用域");
        scopeButton.setOnClickListener(view -> {
            if (config.packages.isEmpty()) {
                setStatus("请先勾选至少一个目标应用。");
                return;
            }
            ConfigPublisher.requestScope(config.packages,
                    new io.github.libxposed.service.XposedService.OnScopeEventListener() {
                        @Override
                        public void onScopeRequestApproved(List<String> approved) {
                            runOnUiThread(() -> setStatus("作用域已同步："
                                    + approved.size() + " 个应用。仍需在 LSPosed 中确认，"
                                    + "并重启目标 App。"));
                        }

                        @Override
                        public void onScopeRequestFailed(String message) {
                            runOnUiThread(() -> setStatus(message));
                        }
                    });
        });
        root.addView(scopeButton);

        TextView hint = text(
                "验证顺序：先用 ObscureTester 开启全屏悬浮窗复现“点哪都没反应”，"
                        + "再勾选目标 App、同步作用域并重启该 App，确认点击恢复。",
                12, false);
        hint.setAlpha(0.68f);
        root.addView(hint);
        return root;
    }

    private void loadApps() {
        PackageManager packageManager = getPackageManager();
        Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
        launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<AppInfo> loaded = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (android.content.pm.ResolveInfo info : packageManager.queryIntentActivities(
                launcherIntent, 0)) {
            if (info.activityInfo == null) {
                continue;
            }
            String packageName = info.activityInfo.packageName;
            if (packageName == null || packageName.equals(getPackageName())
                    || !seen.add(packageName)) {
                continue;
            }
            CharSequence label = info.loadLabel(packageManager);
            loaded.add(new AppInfo(packageName,
                    label == null || label.length() == 0 ? packageName : label));
        }
        Collections.sort(loaded, (left, right) ->
                left.label.toString().compareToIgnoreCase(right.label.toString()));

        runOnUiThread(() -> {
            allApps.clear();
            allApps.addAll(loaded);
            applyFilter();
            setStatus("共 " + loaded.size() + " 个可启动应用"
                    + (ConfigPublisher.isConnected() ? "" : "（LSPosed 服务未连接）"));
        });
    }

    private void applyFilter() {
        visibleApps.clear();
        for (AppInfo app : allApps) {
            if (query.isEmpty()
                    || app.label.toString().toLowerCase(Locale.ROOT).contains(query)
                    || app.packageName.toLowerCase(Locale.ROOT).contains(query)) {
                visibleApps.add(app);
            }
        }
        if (appAdapter != null) {
            appAdapter.notifyDataSetChanged();
        }
        updateSelectedCount();
    }

    private void updateSelectedCount() {
        if (selectedCount != null) {
            selectedCount.setText("已选择 " + config.packages.size() + " 个应用"
                    + (config.packages.isEmpty() ? "（未选择时模块不生效）" : ""));
        }
    }

    private void persist() {
        ConfigPublisher.publish(this, config);
        updateSelectedCount();
    }

    private void setStatus(String message) {
        if (statusView != null) {
            statusView.setText(message);
        }
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView section(String value) {
        TextView textView = text(value, 17, true);
        textView.setTextColor(0xFF4C9AFF);
        textView.setPadding(0, dp(10), 0, dp(4));
        return textView;
    }

    private TextView text(String value, int sizeSp, boolean bold) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(sizeSp);
        if (bold) {
            textView.setTypeface(textView.getTypeface(), Typeface.BOLD);
        }
        textView.setPadding(0, dp(5), 0, dp(5));
        return textView;
    }

    private View space(int heightDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return view;
    }

    private LinearLayout switchRow(String label, boolean checked, SwitchListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(50));
        TextView textView = text(label, 15, false);
        textView.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(textView);

        CheckBox checkBox = new CheckBox(this);
        checkBox.setChecked(checked);
        checkBox.setContentDescription(label);
        checkBox.setOnCheckedChangeListener((button, value) -> listener.onChanged(value));
        row.addView(checkBox);
        return row;
    }

    private LinearLayout spinnerRow(String label, String[] entries, int selected,
                                    ItemSelected listener) {
        LinearLayout row = vertical();
        row.addView(text(label, 15, true));
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, entries);
        spinner.setAdapter(adapter);
        spinner.setContentDescription(label);
        spinner.setSelection(Math.max(0, Math.min(selected, entries.length - 1)));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position != config.mode) {
                    listener.onSelected(position);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        row.addView(spinner);
        return row;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private interface SwitchListener {
        void onChanged(boolean checked);
    }

    private interface ItemSelected {
        void onSelected(int position);
    }

    private final class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return visibleApps.size();
        }

        @Override
        public AppInfo getItem(int position) {
            return visibleApps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            AppInfo app = getItem(position);
            LinearLayout row;
            CheckBox checkBox;
            if (convertView instanceof LinearLayout) {
                row = (LinearLayout) convertView;
                checkBox = row.findViewById(R.id.app_check);
            } else {
                row = vertical();
                row.setPadding(dp(8), dp(4), dp(8), dp(4));
                checkBox = new CheckBox(MainActivity.this);
                checkBox.setId(R.id.app_check);
                row.addView(checkBox);
            }

            checkBox.setOnCheckedChangeListener(null);
            checkBox.setText(app.label + "\n" + app.packageName);
            checkBox.setTextSize(15);
            checkBox.setChecked(config.packages.contains(app.packageName));
            checkBox.setOnCheckedChangeListener((button, checked) -> {
                if (checked) {
                    config.packages.add(app.packageName);
                } else {
                    config.packages.remove(app.packageName);
                }
                persist();
                setStatus(checked
                        ? "已加入白名单：" + app.packageName + "（需重启该 App 才会注入模块）"
                        : "已移出白名单：" + app.packageName);
            });
            return row;
        }
    }
}
