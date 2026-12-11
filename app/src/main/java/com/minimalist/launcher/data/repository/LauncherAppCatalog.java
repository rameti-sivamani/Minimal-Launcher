package com.minimalist.launcher.data.repository;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;

import com.minimalist.launcher.data.model.AppInfo;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Process-wide installed apps. User preferences and usage never enter this cache. */
public final class LauncherAppCatalog extends LiveData<List<AppInfo>> {
    private static LauncherAppCatalog instance;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final AppRepository repository;
    private boolean wantIcons;
    private boolean wantInstallTimes;
    private boolean haveIcons;
    private boolean haveInstallTimes;
    private boolean loading;
    private int generation;

    @MainThread
    public static LauncherAppCatalog get(Context context) {
        if (instance == null) {
            instance = new LauncherAppCatalog(context.getApplicationContext());
        }
        return instance;
    }

    private LauncherAppCatalog(Context app) {
        repository = new AppRepository(app);
        // Keep invalidations alive between drawer instances; only scan while observed.
        BroadcastReceiver changes = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                generation++;
                haveIcons = false;
                haveInstallTimes = false;
                setValue(null);
                loadIfNeeded();
            }
        };
        IntentFilter packages = new IntentFilter();
        packages.addAction(Intent.ACTION_PACKAGE_ADDED);
        packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
        packages.addDataScheme("package");
        ContextCompat.registerReceiver(app, changes, packages, ContextCompat.RECEIVER_NOT_EXPORTED);
        IntentFilter config = new IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED);
        config.addAction(Intent.ACTION_LOCALE_CHANGED);
        config.addAction(Intent.ACTION_EXTERNAL_APPLICATIONS_AVAILABLE);
        config.addAction(Intent.ACTION_EXTERNAL_APPLICATIONS_UNAVAILABLE);
        ContextCompat.registerReceiver(app, changes, config, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @MainThread
    public void requestDetails(boolean icons, boolean installTimes) {
        wantIcons = icons;
        wantInstallTimes = installTimes;
        loadIfNeeded();
    }

    @Override
    protected void onActive() {
        loadIfNeeded();
    }

    private void loadIfNeeded() {
        if (loading || !hasActiveObservers()) {
            return;
        }
        boolean first = getValue() == null;
        if (!first && (!wantIcons || haveIcons) && (!wantInstallTimes || haveInstallTimes)) {
            return;
        }
        // Present labels first. Extra PackageManager calls are needed only for the
        // icon setting or recently installed order, and their results are reusable.
        boolean icons = !first && (wantIcons || haveIcons);
        boolean times = !first && (wantInstallTimes || haveInstallTimes);
        int requested = generation;
        loading = true;
        loader.execute(() -> {
            List<AppInfo> rows = repository.readLaunchableApps(Collections.emptySet(), icons, times);
            main.post(() -> {
                loading = false;
                if (requested == generation) {
                    haveIcons = icons;
                    haveInstallTimes = times;
                    setValue(Collections.unmodifiableList(rows));
                }
                loadIfNeeded();
            });
        });
    }
}
