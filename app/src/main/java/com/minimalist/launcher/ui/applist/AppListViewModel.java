package com.minimalist.launcher.ui.applist;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import com.minimalist.launcher.data.database.AppDatabase;
import com.minimalist.launcher.data.database.entities.AppLaunchCounter;
import com.minimalist.launcher.data.database.entities.FocusMode;
import com.minimalist.launcher.data.model.AppInfo;
import com.minimalist.launcher.data.model.AppSorter;
import com.minimalist.launcher.data.repository.AppRepository;
import com.minimalist.launcher.data.repository.LauncherAppCatalog;
import com.minimalist.launcher.data.repository.UsageRepository;
import com.minimalist.launcher.utils.AppFilterHelper;
import com.minimalist.launcher.utils.AppLimitsManager;
import com.minimalist.launcher.utils.HiddenAppsManager;
import com.minimalist.launcher.utils.LockInManager;
import com.minimalist.launcher.utils.PermissionHelper;
import com.minimalist.launcher.utils.Prefs;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Names, eligibility and search are independent of the background usage scan. */
public class AppListViewModel extends AndroidViewModel {
    private final AppRepository appRepository;
    private final LauncherAppCatalog catalog;
    private final UsageRepository usageRepository;
    private final AppLimitsManager limitsManager;
    private final HiddenAppsManager hiddenManager;
    private final LockInManager lockIn;
    private final MediatorLiveData<List<AppInfo>> results = new MediatorLiveData<>();
    private final ExecutorService usageWorker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, String> searchableLabels = new HashMap<>();

    // Published row objects and lists are snapshots. All display state belongs to the main thread.
    private List<AppInfo> sortedRows = Collections.emptyList();
    private List<FocusMode> modes;
    private Set<String> hidden;
    private Set<String> allowed; // null means all apps are allowed
    private Map<String, Integer> limits;
    private Map<String, Integer> counts = Collections.emptyMap();
    private Map<String, Long> usage = Collections.emptyMap();
    /** Screen time over the last {@link #MOST_USED_DAYS} days, used by the Most used order. */
    private Map<String, Long> recentUsage = Collections.emptyMap();
    private LiveData<List<AppLaunchCounter>> counters;
    private String countDate;
    private String query = "";
    private int sortOrder;
    /** "Most used" looks at a week, so a busy morning doesn't reshuffle the whole list. */
    static final int MOST_USED_DAYS = 7;
    private int usageRequest;

    public AppListViewModel(@NonNull Application application) {
        super(application);
        appRepository = new AppRepository(application);
        catalog = LauncherAppCatalog.get(application);
        usageRepository = new UsageRepository(application);
        limitsManager = new AppLimitsManager(application);
        hiddenManager = new HiddenAppsManager(application);
        lockIn = new LockInManager(application);
        readPreferences();

        results.addSource(catalog, apps -> {
            searchableLabels.clear();
            if (apps != null) {
                Locale locale = Locale.getDefault();
                for (AppInfo app : apps) {
                    searchableLabels.put(app.getPackageName(), app.getAppName().toLowerCase(locale));
                }
            }
            rebuildRows();
        });
        results.addSource(AppDatabase.getInstance(application).focusModeDao().getAllFocusModes(), values -> {
            modes = values;
            updateAllowedApps();
            publishMatches();
        });
    }

    public void loadApps() {
        readPreferences();
        updateAllowedApps();
        observeToday();
        refreshUsage();
        rebuildRows();
    }

    private void readPreferences() {
        hidden = new HashSet<>(hiddenManager.getHiddenApps());
        limits = limitsManager.getAllLimits();
        sortOrder = Prefs.sortOrder(getApplication());
        catalog.requestDetails(Prefs.showIcons(getApplication()), sortOrder == Prefs.SORT_RECENTLY_INSTALLED);
    }

    /** Date and schedule changes while the drawer remains visible. */
    public void refreshTime() {
        if (observeToday()) {
            refreshUsage();
            rebuildRows();
        }
        if (updateAllowedApps()) {
            publishMatches();
        }
    }

    private boolean observeToday() {
        String today = AppRepository.getTodayDate();
        if (today.equals(countDate)) {
            return false;
        }
        countDate = today;
        counts = Collections.emptyMap();
        usage = Collections.emptyMap();
        if (counters != null) {
            results.removeSource(counters);
        }
        counters = appRepository.getLaunchCounters(today);
        results.addSource(counters, values -> {
            Map<String, Integer> next = new HashMap<>();
            if (values != null) {
                for (AppLaunchCounter counter : values) {
                    next.put(counter.getPackageName(), counter.getLaunchCount());
                }
            }
            if (!counts.equals(next)) {
                counts = next;
                rebuildRows();
            }
        });
        return true;
    }

    private void refreshUsage() {
        int request = ++usageRequest;
        if (!PermissionHelper.hasUsageStatsPermission(getApplication())) {
            usage = Collections.emptyMap();
            recentUsage = Collections.emptyMap();
            return;
        }
        boolean wantRecent = sortOrder == Prefs.SORT_MOST_USED;
        usageWorker.execute(() -> {
            Map<String, Long> totals = usageRepository.getTodayUsagePerApp();
            Map<String, Long> recent = wantRecent
                    ? usageRepository.getUsagePerApp(UsageRepository.startOfDay(MOST_USED_DAYS - 1),
                            System.currentTimeMillis())
                    : null;
            main.post(() -> {
                if (usageRequest != request) {
                    return;
                }
                boolean allowed = PermissionHelper.hasUsageStatsPermission(getApplication());
                usage = totals != null && allowed ? totals : Collections.emptyMap();
                recentUsage = recent != null && allowed ? recent : Collections.emptyMap();
                rebuildRows();
            });
        });
    }

    private boolean updateAllowedApps() {
        FocusMode active = AppFilterHelper.resolveActive(modes, Calendar.getInstance());
        Set<String> next = active == null ? null : AppFilterHelper.stringToPackageSet(active.getAllowedApps());
        if (lockIn.isActive()) {
            Set<String> session = lockIn.getAllowedApps();
            if (next == null) {
                next = session;
            } else {
                next.retainAll(session);
            }
        }
        if (java.util.Objects.equals(next, allowed)) {
            return false;
        }
        allowed = next;
        return true;
    }

    /** Rebuild sorted snapshots only when the catalog, settings, or badges change. */
    private void rebuildRows() {
        List<AppInfo> entries = catalog.getValue();
        List<AppInfo> next = new ArrayList<>();
        if (entries != null) {
            for (AppInfo entry : entries) {
                String pkg = entry.getPackageName();
                AppInfo row = new AppInfo(entry.getAppName(), pkg, entry.getIcon(), entry.isSystemApp());
                row.setInstallTime(entry.getInstallTime());
                row.setUsageMillis(usage.getOrDefault(pkg, 0L));
                row.setRecentUsageMillis(recentUsage.getOrDefault(pkg, 0L));
                row.setLaunchCount(counts.getOrDefault(pkg, 0));
                row.setLimitMinutes(limits.getOrDefault(pkg, 0));
                next.add(row);
            }
        }
        // Every order ends with the same locale-aware name order, so ties never shuffle.
        AppSorter.sort(next, sortOrder);
        sortedRows = next;
        publishMatches();
    }

    private void publishMatches() {
        if (modes == null || catalog.getValue() == null) {
            results.setValue(null);
            return;
        }
        List<AppInfo> matches = new ArrayList<>();
        for (AppInfo app : sortedRows) {
            String pkg = app.getPackageName();
            String name = searchableLabels.get(pkg);
            if (!hidden.contains(pkg) && (allowed == null || allowed.contains(pkg))
                    && name != null && name.contains(query)) {
                matches.add(app);
            }
        }
        results.setValue(Collections.unmodifiableList(matches));
    }

    public void setSearchQuery(String text) {
        String next = text == null ? "" : text.trim().toLowerCase(Locale.getDefault());
        if (!next.equals(query)) {
            query = next;
            publishMatches();
        }
    }

    /** A RecyclerView may still display an older list while its diff is applied. */
    public boolean canSelect(AppInfo app) {
        if (updateAllowedApps()) {
            publishMatches();
        }
        List<AppInfo> matches = results.getValue();
        return matches != null && matches.contains(app);
    }

    public void hideApp(String packageName) {
        hiddenManager.hideApp(packageName);
        hidden.add(packageName);
        publishMatches();
    }

    public AppRepository getAppRepository() {
        return appRepository;
    }

    public LiveData<List<AppInfo>> getFilteredApps() {
        return results;
    }

    @Override
    protected void onCleared() {
        usageRequest++;
        usageWorker.shutdownNow();
        main.removeCallbacksAndMessages(null);
    }
}
