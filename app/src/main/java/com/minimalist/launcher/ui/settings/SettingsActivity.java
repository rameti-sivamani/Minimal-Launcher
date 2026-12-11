package com.minimalist.launcher.ui.settings;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.annotation.StringRes;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.minimalist.launcher.BuildConfig;
import com.minimalist.launcher.R;
import com.minimalist.launcher.data.gestures.Gesture;
import com.minimalist.launcher.data.gestures.GestureAction;
import com.minimalist.launcher.data.model.AppInfo;
import com.minimalist.launcher.data.repository.AppRepository;
import com.minimalist.launcher.data.usage.ScreenTimeCalculator;
import com.minimalist.launcher.data.wellbeing.WellbeingStore;
import com.minimalist.launcher.service.LauncherAccessibilityService;
import com.minimalist.launcher.ui.focus.FocusModeActivity;
import com.minimalist.launcher.ui.usage.UsageActivity;
import com.minimalist.launcher.utils.AccessibilityDisclosure;
import com.minimalist.launcher.utils.AppLimitsManager;
import com.minimalist.launcher.utils.CrashLog;
import com.minimalist.launcher.utils.FavoritesHelper;
import com.minimalist.launcher.utils.HiddenAppsManager;
import com.minimalist.launcher.utils.PermissionHelper;
import com.minimalist.launcher.utils.Prefs;
import com.minimalist.launcher.utils.SystemBars;
import com.minimalist.launcher.utils.ThemeManager;
import com.minimalist.launcher.utils.ThemeStyler;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings for appearance, usage awareness, apps and system integration.
 * Every change is saved immediately; other screens pick it up in onResume.
 */
public class SettingsActivity extends AppCompatActivity {

    private static final int[] THRESHOLD_OPTIONS = { 3, 5, 10, 15, 20, 30 };

    private SharedPreferences prefs;
    private ThemeManager themeManager;
    private HiddenAppsManager hiddenAppsManager;
    private AppLimitsManager limitsManager;
    private ActivityResultLauncher<Intent> defaultLauncherRequest;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        prefs = Prefs.get(this);
        themeManager = new ThemeManager(this);
        hiddenAppsManager = new HiddenAppsManager(this);
        limitsManager = new AppLimitsManager(this);
        defaultLauncherRequest = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> refreshSummaries());

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        SystemBars.padForInsets(findViewById(R.id.app_bar_layout), true, false);
        SystemBars.padForInsets(findViewById(R.id.settings_scroll_view), false, true);

        setupClickListeners();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyTheme();
        refreshSummaries();
    }

    private void setupClickListeners() {
        // Appearance
        onClick(R.id.theme_setting, this::showThemeDialog);
        onClick(R.id.font_size_setting, this::showFontSizeDialog);
        onClick(R.id.accent_setting, this::showAccentDialog);
        onClick(R.id.goal_setting, this::showGoalDialog);
        onClick(R.id.show_icons_setting, () -> toggle(Prefs.KEY_SHOW_ICONS, false));
        onClick(R.id.show_day_toggle, () -> toggle(Prefs.KEY_SHOW_DAY_OF_WEEK, true));
        onClick(R.id.quick_info_toggle, () -> toggle(Prefs.KEY_SHOW_QUICK_INFO, false));

        // Usage awareness
        onClick(R.id.show_screen_time_setting, () -> toggle(Prefs.KEY_SHOW_SCREEN_TIME, true));
        onClick(R.id.usage_report_setting,
                () -> startActivity(new Intent(this, UsageActivity.class)));
        onClick(R.id.usage_access_setting, this::showUsageAccessDialog);
        onClick(R.id.app_limits_setting, this::showAppLimitsDialog);
        onClick(R.id.warnings_setting, () -> toggle(Prefs.KEY_WARNINGS_ENABLED, true));
        onClick(R.id.threshold_setting, this::showThresholdDialog);
        onClick(R.id.focus_modes_setting,
                () -> startActivity(new Intent(this, FocusModeActivity.class)));

        // Gestures
        onClick(R.id.gesture_swipe_up_setting, () -> showGestureDialog(Gesture.SWIPE_UP, R.string.gesture_swipe_up));
        onClick(R.id.gesture_swipe_down_setting, () -> showGestureDialog(Gesture.SWIPE_DOWN, R.string.gesture_swipe_down));
        onClick(R.id.gesture_swipe_left_setting, () -> showGestureDialog(Gesture.SWIPE_LEFT, R.string.gesture_swipe_left));
        onClick(R.id.gesture_swipe_right_setting, () -> showGestureDialog(Gesture.SWIPE_RIGHT, R.string.gesture_swipe_right));
        onClick(R.id.gesture_double_tap_setting, () -> showGestureDialog(Gesture.DOUBLE_TAP, R.string.gesture_double_tap));
        onClick(R.id.gesture_access_setting, () -> AccessibilityDisclosure.show(this));

        // Apps
        onClick(R.id.app_sorting_setting, this::showSortingDialog);
        onClick(R.id.hidden_apps_setting, this::showHiddenAppsDialog);
        onClick(R.id.reset_favorites_setting, this::showResetFavoritesDialog);

        // System
        onClick(R.id.set_default_launcher, this::setAsDefaultLauncher);
        onClick(R.id.battery_setting, () -> PermissionHelper.openBatterySettings(this));
        onClick(R.id.crash_report_setting, this::shareCrashReport);
        onClick(R.id.privacy_policy_setting, this::openPrivacyPolicy);
    }

    private void onClick(int viewId, Runnable action) {
        findViewById(viewId).setOnClickListener(v -> action.run());
    }

    private void toggle(String key, boolean defaultValue) {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, defaultValue)).apply();
        refreshSummaries();
    }

    // ---------------------------------------------------------------------
    // Summaries
    // ---------------------------------------------------------------------

    private void refreshSummaries() {
        setSummary(R.id.theme_summary, themeManager.getThemeName(themeManager.getCurrentTheme()));
        setSummary(R.id.accent_summary, themeManager.getAccentName(themeManager.getAccentIndex()));
        setSummary(R.id.goal_summary, getString(R.string.daily_goal_summary,
                ScreenTimeCalculator.format(new WellbeingStore(this).getGoalMillis())));
        setSummary(R.id.font_size_summary, getResources().getStringArray(R.array.font_sizes)[Prefs.fontSize(this)]);
        setSummary(R.id.show_icons_summary, onOff(Prefs.showIcons(this)));
        setSummary(R.id.show_day_status, onOff(Prefs.showDayOfWeek(this)));
        setSummary(R.id.quick_info_status, onOff(Prefs.showQuickInfo(this)));

        setSummary(R.id.show_screen_time_summary, onOff(Prefs.showScreenTime(this)));
        setSummary(R.id.usage_access_summary, getString(PermissionHelper.hasUsageStatsPermission(this)
                ? R.string.permission_granted : R.string.permission_not_granted));
        setSummary(R.id.warnings_summary, onOff(Prefs.warningsEnabled(this)));
        setSummary(R.id.threshold_summary,
                getString(R.string.launch_warning_threshold_summary, Prefs.warningThreshold(this)));
        findViewById(R.id.threshold_setting).setEnabled(Prefs.warningsEnabled(this));
        findViewById(R.id.threshold_setting).setAlpha(Prefs.warningsEnabled(this) ? 1f : 0.5f);
        setSummary(R.id.focus_modes_summary, getString(R.string.focus_modes_summary));
        setSummary(R.id.usage_report_summary, getString(R.string.usage_report_summary));
        int limited = limitsManager.getLimitedAppCount();
        setSummary(R.id.app_limits_summary, limited == 0 ? getString(R.string.app_limits_none)
                : getResources().getQuantityString(R.plurals.apps_limited, limited, limited));

        setSummary(R.id.gesture_swipe_up_summary, gestureSummary(Gesture.SWIPE_UP));
        setSummary(R.id.gesture_swipe_down_summary, gestureSummary(Gesture.SWIPE_DOWN));
        setSummary(R.id.gesture_swipe_left_summary, gestureSummary(Gesture.SWIPE_LEFT));
        setSummary(R.id.gesture_swipe_right_summary, gestureSummary(Gesture.SWIPE_RIGHT));
        setSummary(R.id.gesture_double_tap_summary, gestureSummary(Gesture.DOUBLE_TAP));
        setSummary(R.id.gesture_access_summary, getString(LauncherAccessibilityService.isRunning()
                ? R.string.gesture_access_on : R.string.gesture_access_off));

        setSummary(R.id.app_sorting_summary, getResources().getStringArray(R.array.sort_orders)[Prefs.sortOrder(this)]);
        int hidden = hiddenAppsManager.getHiddenCount();
        setSummary(R.id.hidden_apps_summary, getResources().getQuantityString(R.plurals.apps_hidden, hidden, hidden));
        setSummary(R.id.reset_favorites_summary, getString(R.string.reset_favorites_summary));

        setSummary(R.id.default_launcher_summary, getString(PermissionHelper.isDefaultLauncher(this)
                ? R.string.already_default : R.string.set_as_default_desc));
        setSummary(R.id.battery_summary, getString(R.string.keep_launcher_running_summary));
        setSummary(R.id.crash_report_summary, getString(CrashLog.read(this) != null
                ? R.string.report_problem_has_crash : R.string.report_problem_no_crash));
        setSummary(R.id.privacy_policy_summary, getString(R.string.privacy_policy_summary));
        setSummary(R.id.version_summary, BuildConfig.VERSION_NAME);
    }

    private void setSummary(int viewId, String text) {
        ((TextView) findViewById(viewId)).setText(text);
    }

    private String onOff(boolean value) {
        return getString(value ? R.string.on : R.string.off);
    }

    // ---------------------------------------------------------------------
    // Dialogs
    // ---------------------------------------------------------------------

    private void showSingleChoice(@StringRes int title, String[] options, int checked, OnChoice onChoice) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setSingleChoiceItems(options, checked, (dialog, which) -> {
                    onChoice.onChoice(which);
                    refreshSummaries();
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private interface OnChoice {
        void onChoice(int which);
    }

    private void showThemeDialog() {
        showSingleChoice(R.string.select_theme, getResources().getStringArray(R.array.themes),
                themeManager.getCurrentTheme(), which -> {
                    themeManager.setTheme(which);
                    applyTheme();
                });
    }

    private void showAccentDialog() {
        String[] names = new String[4];
        for (int i = 0; i < names.length; i++) {
            names[i] = themeManager.getAccentName(i);
        }
        showSingleChoice(R.string.accent_colour, names, themeManager.getAccentIndex(), which -> {
            themeManager.setAccentIndex(which);
            applyTheme();
        });
    }

    private void showGoalDialog() {
        WellbeingStore store = new WellbeingStore(this);
        int[] options = WellbeingStore.GOAL_OPTIONS_MINUTES;
        String[] labels = new String[options.length];
        int checked = -1;
        for (int i = 0; i < options.length; i++) {
            labels[i] = ScreenTimeCalculator.format(options[i] * 60_000L);
            if (options[i] == store.getGoalMinutes()) {
                checked = i;
            }
        }
        showSingleChoice(R.string.daily_goal, labels, checked, which -> store.setGoalMinutes(options[which]));
    }

    private void showFontSizeDialog() {
        showSingleChoice(R.string.select_font_size, getResources().getStringArray(R.array.font_sizes),
                Prefs.fontSize(this), which -> prefs.edit().putInt(Prefs.KEY_FONT_SIZE, which).apply());
    }

    private void showSortingDialog() {
        showSingleChoice(R.string.app_sorting, getResources().getStringArray(R.array.sort_orders),
                Prefs.sortOrder(this), which -> prefs.edit().putInt(Prefs.KEY_APP_SORT_ORDER, which).apply());
    }

    // ---------------------------------------------------------------------
    // Gestures
    // ---------------------------------------------------------------------

    private String gestureSummary(Gesture gesture) {
        GestureAction action = Prefs.gestureAction(this, gesture);
        String label;
        if (action == GestureAction.OPEN_APP) {
            String packageName = Prefs.gestureApp(this, gesture);
            label = getString(R.string.gesture_open_app_summary, appLabel(packageName));
        } else {
            label = getResources().getStringArray(R.array.gesture_actions)[action.ordinal()];
        }
        if (action.needsAccessibility() && !LauncherAccessibilityService.isRunning()) {
            return getString(R.string.gesture_needs_access, label);
        }
        return label;
    }

    private String appLabel(String packageName) {
        if (packageName == null) {
            return "";
        }
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    /** Options follow GestureAction's order, which matches R.array.gesture_actions */
    private void showGestureDialog(Gesture gesture, @StringRes int title) {
        GestureAction current = Prefs.gestureAction(this, gesture);
        showSingleChoice(title, getResources().getStringArray(R.array.gesture_actions), current.ordinal(), which -> {
            GestureAction chosen = GestureAction.values()[which];
            if (chosen == GestureAction.OPEN_APP) {
                showGestureAppPicker(gesture);
                return;
            }
            Prefs.setGestureAction(this, gesture, chosen, null);
            if (chosen.needsAccessibility() && !LauncherAccessibilityService.isRunning()) {
                AccessibilityDisclosure.show(this);
            }
        });
    }

    private void showGestureAppPicker(Gesture gesture) {
        new Thread(() -> {
            List<AppInfo> apps = new AppRepository(this).getLaunchableApps(new ArrayList<>(), false);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                String[] names = new String[apps.size()];
                for (int i = 0; i < apps.size(); i++) {
                    names[i] = apps.get(i).getAppName();
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.gesture_pick_app)
                        .setItems(names, (dialog, which) -> {
                            Prefs.setGestureAction(this, gesture, GestureAction.OPEN_APP,
                                    apps.get(which).getPackageName());
                            refreshSummaries();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show();
            });
        }, "gesture-app-picker").start();
    }

    private void showThresholdDialog() {
        String[] labels = new String[THRESHOLD_OPTIONS.length];
        int checked = -1;
        int current = Prefs.warningThreshold(this);
        for (int i = 0; i < THRESHOLD_OPTIONS.length; i++) {
            labels[i] = getString(R.string.launch_warning_threshold_summary, THRESHOLD_OPTIONS[i]);
            if (THRESHOLD_OPTIONS[i] == current) {
                checked = i;
            }
        }
        showSingleChoice(R.string.launch_warning_threshold, labels, checked,
                which -> prefs.edit().putInt(Prefs.KEY_WARNING_THRESHOLD, THRESHOLD_OPTIONS[which]).apply());
    }

    private void showUsageAccessDialog() {
        boolean granted = PermissionHelper.hasUsageStatsPermission(this);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.usage_access_title)
                .setMessage(granted ? R.string.usage_access_revoke_info : R.string.usage_access_disclosure)
                .setPositiveButton(granted ? R.string.open_settings : R.string.grant_permission,
                        (dialog, which) -> PermissionHelper.requestUsageStatsPermission(this))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showHiddenAppsDialog() {
        PackageManager pm = getPackageManager();
        final List<String> appNames = new ArrayList<>();
        final List<String> packageNames = new ArrayList<>();

        for (String packageName : hiddenAppsManager.getHiddenApps()) {
            try {
                ApplicationInfo appInfo = pm.getApplicationInfo(packageName, 0);
                appNames.add(pm.getApplicationLabel(appInfo).toString());
                packageNames.add(packageName);
            } catch (PackageManager.NameNotFoundException e) {
                // Uninstalled while hidden: forget it
                hiddenAppsManager.unhideApp(packageName);
            }
        }

        if (appNames.isEmpty()) {
            refreshSummaries();
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.hidden_apps)
                    .setMessage(R.string.no_hidden_apps)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }

        boolean[] checked = new boolean[appNames.size()];
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.unhide_apps)
                .setMultiChoiceItems(appNames.toArray(new String[0]), checked,
                        (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.unhide_selected, (dialog, which) -> {
                    for (int i = 0; i < checked.length; i++) {
                        if (checked[i]) {
                            hiddenAppsManager.unhideApp(packageNames.get(i));
                        }
                    }
                    refreshSummaries();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showAppLimitsDialog() {
        PackageManager pm = getPackageManager();
        final List<String> labels = new ArrayList<>();
        final List<String> packages = new ArrayList<>();
        for (java.util.Map.Entry<String, Integer> entry : limitsManager.getAllLimits().entrySet()) {
            String label = entry.getKey();
            try {
                label = pm.getApplicationLabel(pm.getApplicationInfo(entry.getKey(), 0)).toString();
            } catch (PackageManager.NameNotFoundException e) {
                // Uninstalled: drop its limit
                limitsManager.setLimitMinutes(entry.getKey(), 0);
                continue;
            }
            labels.add(label + " — " + ScreenTimeCalculator.format(entry.getValue() * 60_000L));
            packages.add(entry.getKey());
        }

        if (labels.isEmpty()) {
            refreshSummaries();
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.app_time_limits)
                    .setMessage(R.string.app_limits_none)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }

        boolean[] checked = new boolean[labels.size()];
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.remove_limits)
                .setMultiChoiceItems(labels.toArray(new String[0]), checked,
                        (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.remove_selected, (dialog, which) -> {
                    for (int i = 0; i < checked.length; i++) {
                        if (checked[i]) {
                            limitsManager.setLimitMinutes(packages.get(i), 0);
                        }
                    }
                    refreshSummaries();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showResetFavoritesDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reset_favorites)
                .setMessage(R.string.reset_favorites_confirm)
                .setPositiveButton(R.string.reset, (dialog, which) -> {
                    new FavoritesHelper(this).clearAll();
                    Toast.makeText(this, R.string.favorites_cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void setAsDefaultLauncher() {
        try {
            defaultLauncherRequest.launch(PermissionHelper.createDefaultLauncherIntent(this));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.set_default_manually, Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Share the last crash report through any app the user picks (email, chat...).
     * Nothing is sent automatically.
     */
    private void shareCrashReport() {
        String report = CrashLog.read(this);
        if (report == null) {
            Toast.makeText(this, R.string.report_problem_no_crash, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.crash_report_subject));
        send.putExtra(Intent.EXTRA_TEXT, report);
        try {
            startActivity(Intent.createChooser(send, getString(R.string.report_problem)));
            CrashLog.clear(this);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_SHORT).show();
        }
    }

    private void openPrivacyPolicy() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_policy_url))));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------------------------------------------------------------
    // Theme
    // ---------------------------------------------------------------------

    private void applyTheme() {
        int textColor = themeManager.getTextColor();
        int secondaryTextColor = themeManager.getSecondaryTextColor();

        ThemeStyler.applyScreen(this, themeManager, findViewById(R.id.settings_root), findViewById(R.id.toolbar));
        findViewById(R.id.app_bar_layout).setBackgroundColor(themeManager.getBackgroundColor());
        ThemeStyler.applyBodyTypeface(findViewById(R.id.settings_content), themeManager);
        tintTexts(findViewById(R.id.settings_content), textColor, secondaryTextColor, themeManager.getAccentColor());
    }

    /**
     * Color text by the tag set in the settings styles: title = primary, others = secondary
     */
    private void tintTexts(View view, int primary, int secondary, int accent) {
        if (view instanceof TextView) {
            Object tag = view.getTag();
            ((TextView) view).setTextColor("title".equals(tag) ? primary : "header".equals(tag) ? accent : secondary);
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                tintTexts(group.getChildAt(i), primary, secondary, accent);
            }
        }
    }
}
