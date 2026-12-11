package com.minimalist.launcher.data.model;

import java.text.Collator;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Sort orders for the app list. Kept free of Android types so it can be unit tested.
 * <p>
 * Alphabetical order compares names the way people read them: case and accents are
 * ignored, invisible direction marks, leading spaces and symbols/emoji that some apps put
 * in front of their name are skipped, and the device language's collation rules apply.
 * Ties fall back to the package name so the order never jumps between loads.
 */
public final class AppSorter {

    public static final int ALPHABETICAL = 0;
    public static final int MOST_USED = 1;
    public static final int RECENTLY_INSTALLED = 2;

    private AppSorter() {
    }

    public static void sort(List<AppInfo> apps, int order) {
        sort(apps, order, Locale.getDefault());
    }

    public static void sort(List<AppInfo> apps, int order, Locale locale) {
        Comparator<AppInfo> byName = byName(locale);
        if (order == MOST_USED) {
            apps.sort(Comparator
                    .comparingLong(AppInfo::getRecentUsageMillis).reversed()
                    .thenComparing(Comparator.comparingInt(AppInfo::getLaunchCount).reversed())
                    .thenComparing(byName));
        } else if (order == RECENTLY_INSTALLED) {
            apps.sort(Comparator
                    .comparingLong(AppInfo::getInstallTime).reversed()
                    .thenComparing(byName));
        } else {
            apps.sort(byName);
        }
    }

    /**
     * Locale-aware, case- and accent-insensitive name order with stable tie-breaks.
     * Collator is not thread-safe, so each comparator gets its own instance.
     */
    public static Comparator<AppInfo> byName(Locale locale) {
        final Collator collator = Collator.getInstance(locale);
        collator.setStrength(Collator.PRIMARY);
        return (a, b) -> {
            int result = collator.compare(sortKey(a.getAppName()), sortKey(b.getAppName()));
            if (result != 0) {
                return result;
            }
            result = a.getAppName().compareTo(b.getAppName());
            if (result != 0) {
                return result;
            }
            return a.getPackageName().compareTo(b.getPackageName());
        };
    }

    /**
     * The part of an app name that should decide its place: leading whitespace, invisible
     * formatting characters (e.g. U+200E left-to-right mark) and symbols are dropped.
     * A name made only of symbols is kept as it is.
     */
    public static String sortKey(String name) {
        if (name == null) {
            return "";
        }
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFKC);
        int i = 0;
        while (i < normalized.length()) {
            int codePoint = normalized.codePointAt(i);
            if (Character.isLetterOrDigit(codePoint)) {
                break;
            }
            i += Character.charCount(codePoint);
        }
        String key = i < normalized.length() ? normalized.substring(i) : normalized.trim();
        return key.toLowerCase(Locale.ROOT);
    }
}
