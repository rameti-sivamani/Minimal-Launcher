package com.minimalist.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withHint;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;

import android.app.Activity;
import android.app.Instrumentation;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.minimalist.launcher.ui.applist.AppListActivity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import androidx.appcompat.widget.SearchView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.minimalist.launcher.ui.launcher.LauncherActivity;
import com.minimalist.launcher.utils.FavoritesHelper;
import com.minimalist.launcher.utils.Prefs;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;
import org.hamcrest.Matcher;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class LauncherFlowTest {
    private static final String NO_MATCH_QUERY = "nonexistent-qa-package";

    @Before
    public void prepareReturningUser() {
        Context context = ApplicationProvider.getApplicationContext();
        context.getSharedPreferences("lock_in_prefs", Context.MODE_PRIVATE).edit().clear().commit();
        context.getSharedPreferences("launcher_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("onboarding_done", true).putBoolean("was_default_launcher", false).commit();
    }

    private void enterIntention(String text, int button) {
        onView(withId(R.id.intention_text)).perform(click());
        onView(withHint(R.string.intention_hint)).perform(replaceText(text), closeSoftKeyboard());
        onView(withText(button)).perform(click());
    }

    // The drawer filters on its own executor. Wait for both the adapter and its empty state.
    private void awaitDrawerRows(boolean expectEmpty) {
        onView(withId(R.id.app_list_root)).perform(new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public String getDescription() {
                return expectEmpty ? "wait for the empty app list" : "wait for visible app rows";
            }

            @Override
            public void perform(UiController controller, View root) {
                RecyclerView list = root.findViewById(R.id.apps_recycler_view);
                View emptyState = root.findViewById(R.id.empty_state_text);
                long deadline = SystemClock.uptimeMillis() + 10_000;
                do {
                    int count = list.getAdapter().getItemCount();
                    if (expectEmpty ? count == 0 && emptyState.isShown()
                            : count > 0 && list.getChildCount() > 0 && !emptyState.isShown()) {
                        return;
                    }
                    controller.loopMainThreadForAtLeast(25);
                } while (SystemClock.uptimeMillis() < deadline);
                throw new AssertionError(getDescription() + "; adapter rows: "
                        + list.getAdapter().getItemCount() + ", empty state visible: " + emptyState.isShown());
            }
        });
    }

    private long queryToRowsMillis(String query, boolean submit) {
        AtomicLong start = new AtomicLong();
        onView(withId(R.id.search_view)).perform(new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public String getDescription() {
                return "enter the drawer query with submit=" + submit;
            }

            @Override
            public void perform(UiController controller, View view) {
                start.set(SystemClock.elapsedRealtime());
                // setQuery(text, true) delivers the edit and Enter in one UI-thread turn.
                ((SearchView) view).setQuery(query, submit);
            }
        });
        awaitDrawerRows(query.equals(NO_MATCH_QUERY));
        return SystemClock.elapsedRealtime() - start.get();
    }

    private void awaitDrawerWindow() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        long deadline = SystemClock.elapsedRealtime() + 10_000;
        while (SystemClock.elapsedRealtime() < deadline) {
            java.util.concurrent.atomic.AtomicBoolean ready = new java.util.concurrent.atomic.AtomicBoolean();
            instrumentation.runOnMainSync(() -> {
                for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)) {
                    if (activity instanceof AppListActivity && activity.hasWindowFocus()) {
                        ready.set(true);
                    }
                }
            });
            if (ready.get()) {
                return;
            }
            SystemClock.sleep(10);
        }
        throw new AssertionError("Drawer did not gain window focus");
    }

    @Test
    public void repeatDrawerOpenAndSearchTimings() {
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            for (int opening = 0; opening < 4; opening++) {
                AtomicLong start = new AtomicLong();
                home.onActivity(activity -> {
                    start.set(SystemClock.elapsedRealtime());
                    activity.findViewById(R.id.all_apps_button).performClick();
                });
                awaitDrawerWindow();
                awaitDrawerRows(false);
                long openMillis = SystemClock.elapsedRealtime() - start.get();
                long noMatchMillis = queryToRowsMillis(NO_MATCH_QUERY, false);
                long clearMillis = queryToRowsMillis("", false);
                Log.i("LauncherTiming", "drawer=" + (opening == 0 ? "first" : "reopen-" + opening)
                        + " open_to_rows_ms=" + openMillis + " query_to_empty_ms=" + noMatchMillis
                        + " clear_to_rows_ms=" + clearMillis);
                onView(withId(androidx.appcompat.R.id.search_src_text)).perform(closeSoftKeyboard());
                pressBack();
                onView(withId(R.id.all_apps_button)).check(matches(isDisplayed()));
            }
        }
    }

    @Test
    public void immediateSubmitWithNoMatchKeepsDrawerOpen() {
        Context context = ApplicationProvider.getApplicationContext();
        SharedPreferences prefs = Prefs.get(context);
        boolean hadWarningSetting = prefs.contains(Prefs.KEY_WARNINGS_ENABLED);
        boolean warnings = Prefs.warningsEnabled(context);
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        IntentFilter launch = new IntentFilter(Intent.ACTION_MAIN);
        launch.addCategory(Intent.CATEGORY_LAUNCHER);
        launch.addCategory(Intent.CATEGORY_INFO);
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            onView(withId(R.id.all_apps_button)).perform(click());
            awaitDrawerRows(false);
            // A mistakenly selected row would launch immediately, without a reminder decision.
            prefs.edit().putBoolean(Prefs.KEY_WARNINGS_ENABLED, false).commit();
            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(launch, null, true);
            try {
                queryToRowsMillis(NO_MATCH_QUERY, true);
                assertEquals("Enter launched an app from the previous results", 0, monitor.getHits());
                onView(withId(androidx.appcompat.R.id.search_src_text)).check(matches(withText(NO_MATCH_QUERY)));
            } finally {
                instrumentation.removeMonitor(monitor);
            }
        } finally {
            SharedPreferences.Editor restore = prefs.edit();
            if (hadWarningSetting) {
                restore.putBoolean(Prefs.KEY_WARNINGS_ENABLED, warnings);
            } else {
                restore.remove(Prefs.KEY_WARNINGS_ENABLED);
            }
            restore.commit();
        }
    }

    @Test
    public void savedIntentionSurvivesRecreationAndCancelledEdit() {
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            enterIntention("  Read today  ", R.string.save);
            home.recreate();
            onView(withId(R.id.intention_text)).check(matches(withText("Read today")));
            enterIntention("Discard this", R.string.cancel);
            onView(withId(R.id.intention_text)).check(matches(withText("Read today")));
            enterIntention("   ", R.string.save);
            onView(withId(R.id.intention_text)).check(matches(withText(R.string.intention_prompt)));
        }
    }

    @Test
    public void activeFocusSessionReopensFromHome() {
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            onView(withId(R.id.lock_in_button)).perform(click());
            onView(withId(R.id.label_input)).perform(replaceText("Read"), closeSoftKeyboard());
            onView(withId(R.id.start_button)).perform(click());
            onView(withId(R.id.session_label)).check(matches(withText("Read")));
            pressBack();
            onView(withId(R.id.lock_in_button)).perform(click());
            onView(withId(R.id.session_label)).check(matches(withText("Read")));
        }
    }

    @Test
    public void unmatchedSearchClearsDrawerAndClearingQueryRestoresApps() {
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            onView(withId(R.id.all_apps_button)).perform(click());
            awaitDrawerRows(false);
            onView(withId(androidx.appcompat.R.id.search_src_text))
                    .perform(replaceText(NO_MATCH_QUERY), closeSoftKeyboard());
            awaitDrawerRows(true);
            onView(withId(androidx.appcompat.R.id.search_src_text)).perform(replaceText(""), closeSoftKeyboard());
            awaitDrawerRows(false);
            pressBack();
            onView(withId(R.id.all_apps_button)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void activeSessionWithNoAllowedAppsEmptiesTheDrawer() {
        FavoritesHelper favorites = new FavoritesHelper(ApplicationProvider.getApplicationContext());
        favorites.applyDefaultsOnce(Collections.emptyList());
        favorites.clearAll();
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            onView(withId(R.id.all_apps_button)).perform(click());
            awaitDrawerRows(false);
            onView(withId(androidx.appcompat.R.id.search_src_text)).perform(closeSoftKeyboard());
            pressBack();
            onView(withId(R.id.lock_in_button)).perform(click());
            onView(withId(R.id.apps_summary)).check(matches(withText(R.string.lock_in_no_apps)));
            onView(withId(R.id.start_button)).perform(click());
            onView(withId(R.id.session_label)).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.all_apps_button)).perform(click());
            awaitDrawerRows(true);
        }
    }
}
