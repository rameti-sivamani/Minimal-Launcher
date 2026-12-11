package com.minimalist.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import androidx.core.graphics.ColorUtils;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.minimalist.launcher.data.repository.AppRepository;
import com.minimalist.launcher.ui.launcher.LauncherActivity;
import com.minimalist.launcher.utils.LaunchGate;
import com.minimalist.launcher.utils.Prefs;
import com.minimalist.launcher.utils.ThemeManager;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AppearanceAndLaunchTest {
    @Test
    public void palettesMeetTextContrastOnCardsAndPage() {
        Context app = ApplicationProvider.getApplicationContext();
        ThemeManager theme = new ThemeManager(app);
        int style = theme.getCurrentTheme();
        int accent = theme.getAccentIndex();
        try {
            for (int s : new int[]{ThemeManager.STYLE_AURA, ThemeManager.STYLE_MONO, ThemeManager.STYLE_PAPER}) {
                theme.setTheme(s);
                for (int i = 0; i < theme.getAccentOptions().length; i++) {
                    theme.setAccentIndex(i);
                    for (int bg : new int[]{theme.getBackgroundColor(), theme.getSurfaceColor()}) {
                        for (int fg : new int[]{theme.getTextColor(), theme.getSecondaryTextColor(), theme.getAccentColor()}) {
                            assertTrue(ColorUtils.calculateContrast(fg, bg) >= 4.5);
                        }
                    }
                    assertTrue(ColorUtils.calculateContrast(theme.getOnAccentColor(), theme.getAccentColor()) >= 4.5);
                }
            }
        } finally {
            theme.setTheme(style);
            theme.setAccentIndex(accent);
        }
    }

    @Test
    public void doubleTapDispatchesOnceAndReturningHomeAllowsAnotherLaunch() {
        Context app = ApplicationProvider.getApplicationContext();
        boolean original = Prefs.warningsEnabled(app);
        app.getSharedPreferences("lock_in_prefs", Context.MODE_PRIVATE).edit().clear().commit();
        app.getSharedPreferences("launcher_prefs", Context.MODE_PRIVATE).edit().putBoolean("onboarding_done", true).commit();
        Prefs.get(app).edit().putBoolean(Prefs.KEY_WARNINGS_ENABLED, false).commit();
        AtomicInteger launches = new AtomicInteger();
        AppRepository recorder = new AppRepository(app) {
            @Override
            public boolean launchApp(Activity source, String pkg) {
                launches.incrementAndGet();
                return true;
            }
        };
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            home.onActivity(activity -> {
                LaunchGate.launch(activity, recorder, "test.locked.app", null);
                LaunchGate.launch(activity, recorder, "test.locked.app", null);
                assertEquals(1, launches.get());
            });
            home.moveToState(Lifecycle.State.CREATED);
            home.moveToState(Lifecycle.State.RESUMED);
            home.onActivity(activity -> LaunchGate.launch(activity, recorder, "test.locked.app", null));
            assertEquals(2, launches.get());
        } finally {
            Prefs.get(app).edit().putBoolean(Prefs.KEY_WARNINGS_ENABLED, original).commit();
        }
    }
}
