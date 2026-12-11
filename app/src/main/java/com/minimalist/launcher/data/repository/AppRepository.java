package com.minimalist.launcher.data.repository;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;

import com.minimalist.launcher.data.database.AppDatabase;
import com.minimalist.launcher.data.database.dao.AppLaunchCounterDao;
import com.minimalist.launcher.data.database.entities.AppLaunchCounter;
import com.minimalist.launcher.data.model.AppInfo;
import com.minimalist.launcher.data.model.AppSorter;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Repository for installed applications and their daily launch counters
 */
public class AppRepository {

    private static final String TAG = "AppRepository";

    // Shared so every screen serialises counter updates on one thread
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private final Context context;
    private final PackageManager packageManager;
    private final AppLaunchCounterDao launchCounterDao;

    public AppRepository(Context context) {
        this.context = context.getApplicationContext();
        this.packageManager = this.context.getPackageManager();
        this.launchCounterDao = AppDatabase.getInstance(context).appLaunchCounterDao();
    }

    /**
     * Get all launchable apps, sorted alphabetically.
     *
     * @param excludedPackages packages to leave out (e.g. hidden apps)
     * @param loadIcons        icons are only loaded when they will be shown
     */
    @WorkerThread
    public List<AppInfo> getLaunchableApps(Collection<String> excludedPackages, boolean loadIcons) {
        return readLaunchableApps(excludedPackages, loadIcons, true);
    }

    @WorkerThread
    List<AppInfo> readLaunchableApps(Collection<String> excludedPackages, boolean loadIcons,
            boolean loadInstallTimes) {
        List<AppInfo> apps = new ArrayList<>();
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>(excludedPackages);
        seen.add(context.getPackageName());
        for (ResolveInfo activity : packageManager.queryIntentActivities(intent, 0)) {
            String pkg = activity.activityInfo.packageName;
            if (!seen.add(pkg)) {
                continue;
            }
            boolean system = (activity.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            AppInfo app = new AppInfo(activity.loadLabel(packageManager).toString(), pkg,
                    loadIcons ? activity.loadIcon(packageManager) : null, system);
            if (loadInstallTimes) {
                app.setInstallTime(getInstallTime(pkg));
            }
            apps.add(app);
        }
        AppSorter.sort(apps, AppSorter.ALPHABETICAL);
        return apps;
    }

    /**
     * Load a single app by package name, or null if it is not installed / launchable
     */
    @WorkerThread
    public AppInfo getApp(String packageName, boolean loadIcon) {
        if (packageManager.getLaunchIntentForPackage(packageName) == null) {
            return null;
        }
        try {
            ApplicationInfo appInfo = packageManager.getApplicationInfo(packageName, 0);
            boolean isSystemApp = (appInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            return new AppInfo(
                    packageManager.getApplicationLabel(appInfo).toString(),
                    packageName,
                    loadIcon ? packageManager.getApplicationIcon(appInfo) : null,
                    isSystemApp);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    public boolean isLaunchable(String packageName) {
        return packageManager.getLaunchIntentForPackage(packageName) != null;
    }

    /**
     * Launch an app the same way Android's own launchers do, and count the launch.
     * <p>
     * The launch intent must match the one other launchers, Recents and the system use
     * (ACTION_MAIN + CATEGORY_LAUNCHER + component, no package). If it differs, Android
     * treats it as a different request and stacks a second copy of the app's start screen
     * on top of its existing task instead of bringing the task back. Apps with their own
     * lock screen (e.g. WhatsApp's fingerprint lock) then get stuck on that second start
     * screen after unlocking. {@link PackageManager#getLaunchIntentForPackage} sets the
     * package, so it is not used for launching.
     *
     * @return true if the app was started
     */
    public boolean launchApp(android.app.Activity source, String packageName) {
        ComponentName component = resolveLauncherActivity(packageName);
        if (component == null) {
            return false;
        }

        boolean started = false;
        LauncherApps launcherApps = context.getSystemService(LauncherApps.class);
        if (launcherApps != null) {
            try {
                launcherApps.startMainActivity(component, Process.myUserHandle(), null, null);
                started = true;
            } catch (ActivityNotFoundException | SecurityException | IllegalStateException e) {
                Log.w(TAG, "LauncherApps could not start " + component, e);
            }
        }
        if (!started) {
            try {
                source.startActivity(createLaunchIntent(component));
                started = true;
            } catch (ActivityNotFoundException | SecurityException e) {
                Log.w(TAG, "Unable to launch " + packageName, e);
            }
        }
        if (started) {
            incrementLaunchCounter(packageName);
        }
        return started;
    }

    /**
     * The same intent Android's launchers use: no package, only the component
     */
    public static Intent createLaunchIntent(ComponentName component) {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        intent.setComponent(component);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return intent;
    }

    /**
     * The app's home-screen (CATEGORY_LAUNCHER) activity, or null if it has none
     */
    @Nullable
    public ComponentName resolveLauncherActivity(String packageName) {
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        query.setPackage(packageName);
        List<ResolveInfo> matches = packageManager.queryIntentActivities(query, 0);
        if (matches.isEmpty()) {
            return null;
        }
        ResolveInfo first = matches.get(0);
        return new ComponentName(first.activityInfo.packageName, first.activityInfo.name);
    }

    private void incrementLaunchCounter(String packageName) {
        EXECUTOR.execute(() -> {
            String today = getTodayDate();
            AppLaunchCounter counter = launchCounterDao.getCounter(packageName, today);

            if (counter == null) {
                String appName = packageName;
                try {
                    ApplicationInfo appInfo = packageManager.getApplicationInfo(packageName, 0);
                    appName = packageManager.getApplicationLabel(appInfo).toString();
                } catch (PackageManager.NameNotFoundException ignored) {
                    // Fall back to the package name
                }
                // REPLACE also overwrites yesterday's row for this package (packageName is the key)
                counter = new AppLaunchCounter(packageName, appName, today);
                counter.incrementLaunchCount();
                launchCounterDao.insert(counter);
            } else {
                counter.incrementLaunchCount();
                launchCounterDao.update(counter);
            }
        });
    }

    /**
     * Today's launch count for one app
     */
    @WorkerThread
    public int getTodayLaunchCountSync(String packageName) {
        AppLaunchCounter counter = launchCounterDao.getCounter(packageName, getTodayDate());
        return counter != null ? counter.getLaunchCount() : 0;
    }

    /**
     * Get all launch counters for today
     */
    public LiveData<List<AppLaunchCounter>> getAllLaunchCounters() {
        return getLaunchCounters(getTodayDate());
    }

    public LiveData<List<AppLaunchCounter>> getLaunchCounters(String date) {
        return launchCounterDao.getAllCounters(date);
    }

    /**
     * Remove counters from previous days (called by the daily worker)
     */
    @WorkerThread
    public void resetDailyCountersSync() {
        launchCounterDao.deleteOldCounters(getTodayDate());
    }

    private long getInstallTime(String packageName) {
        try {
            PackageInfo info = packageManager.getPackageInfo(packageName, 0);
            return info.firstInstallTime;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    /**
     * Today's date in yyyy-MM-dd (fixed locale so stored keys never change with language)
     */
    public static String getTodayDate() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }
}
