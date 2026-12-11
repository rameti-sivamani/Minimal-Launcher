package com.minimalist.launcher.data.model;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class AppSorterTest {

    private static AppInfo app(String name, String pkg) {
        return new AppInfo(name, pkg, null, false);
    }

    private static List<String> names(List<AppInfo> apps) {
        List<String> names = new ArrayList<>();
        for (AppInfo app : apps) {
            names.add(app.getAppName());
        }
        return names;
    }

    @Test
    public void alphabeticalIgnoresCaseAccentsAndInvisibleMarks() {
        List<AppInfo> apps = new ArrayList<>(Arrays.asList(
                app("‎WhatsApp", "com.whatsapp"),
                app("zomato", "com.zomato"),
                app("  Amazon", "in.amazon"),
                app("Éclair", "com.eclair"),
                app("bank", "com.bank"),
                app("★ Calendar", "com.cal")));
        AppSorter.sort(apps, AppSorter.ALPHABETICAL, Locale.ENGLISH);
        assertEquals(Arrays.asList("  Amazon", "bank", "★ Calendar", "Éclair", "‎WhatsApp", "zomato"),
                names(apps));
    }

    @Test
    public void alphabeticalTiesAreStableByPackage() {
        List<AppInfo> apps = new ArrayList<>(Arrays.asList(
                app("Notes", "com.b.notes"),
                app("Notes", "com.a.notes")));
        AppSorter.sort(apps, AppSorter.ALPHABETICAL, Locale.ENGLISH);
        assertEquals("com.a.notes", apps.get(0).getPackageName());
    }

    @Test
    public void mostUsedOrdersByRecentUsageThenLaunchesThenName() {
        AppInfo maps = app("Maps", "maps");
        AppInfo chat = app("Chat", "chat");
        AppInfo bank = app("Bank", "bank");
        AppInfo alarm = app("Alarm", "alarm");
        maps.setRecentUsageMillis(10_000);
        chat.setRecentUsageMillis(90_000);
        bank.setLaunchCount(3);
        List<AppInfo> apps = new ArrayList<>(Arrays.asList(maps, alarm, bank, chat));
        AppSorter.sort(apps, AppSorter.MOST_USED, Locale.ENGLISH);
        assertEquals(Arrays.asList("Chat", "Maps", "Bank", "Alarm"), names(apps));
    }

    @Test
    public void recentlyInstalledNewestFirst() {
        AppInfo old = app("Old", "old");
        AppInfo fresh = app("Fresh", "fresh");
        old.setInstallTime(1_000);
        fresh.setInstallTime(5_000);
        List<AppInfo> apps = new ArrayList<>(Arrays.asList(old, fresh));
        AppSorter.sort(apps, AppSorter.RECENTLY_INSTALLED, Locale.ENGLISH);
        assertEquals(Arrays.asList("Fresh", "Old"), names(apps));
    }

    @Test
    public void sortKeyKeepsSymbolOnlyNames() {
        assertEquals("@@", AppSorter.sortKey("@@"));
        assertEquals("whatsapp", AppSorter.sortKey("‎ WhatsApp"));
    }
}
