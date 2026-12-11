package com.minimalist.launcher.ui.applist;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.minimalist.launcher.R;
import com.minimalist.launcher.data.model.AppInfo;
import com.minimalist.launcher.data.usage.ScreenTimeCalculator;

import java.util.Objects;
import java.util.List;

/**
 * Adapter for displaying apps in RecyclerView
 * Shows app name (text-based) with optional icon and launch counter
 */
public class AppAdapter extends ListAdapter<AppInfo, AppAdapter.AppViewHolder> {

    private static final DiffUtil.ItemCallback<AppInfo> ROWS = new DiffUtil.ItemCallback<AppInfo>() {
        @Override
        public boolean areItemsTheSame(@NonNull AppInfo old, @NonNull AppInfo next) {
            return old.getPackageName().equals(next.getPackageName());
        }

        @Override
        public boolean areContentsTheSame(@NonNull AppInfo old, @NonNull AppInfo next) {
            return old.getAppName().equals(next.getAppName()) && Objects.equals(old.getIcon(), next.getIcon())
                    && old.getLaunchCount() == next.getLaunchCount()
                    && old.getUsageMillis() == next.getUsageMillis()
                    && old.getLimitMinutes() == next.getLimitMinutes()
                    && old.isSystemApp() == next.isSystemApp();
        }
    };

    private final OnAppClickListener clickListener;
    private final OnAppLongClickListener longClickListener;
    private boolean showIcons = false;
    private int textColor = 0xFFE8E8E8;
    private int secondaryTextColor = 0xFF9B9B9B;
    private float nameSizeSp = 19f;
    private float badgeSizeSp = 14f;
    private android.graphics.Typeface typeface = android.graphics.Typeface.DEFAULT;
    private boolean lowercase = false;

    public interface OnAppClickListener {
        void onAppClick(AppInfo app);
    }

    public interface OnAppLongClickListener {
        void onAppLongClick(AppInfo app);
    }

    public AppAdapter(OnAppClickListener clickListener, OnAppLongClickListener longClickListener) {
        super(ROWS);
        this.clickListener = clickListener;
        this.longClickListener = longClickListener;
    }

    @NonNull
    @Override
    public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app, parent, false);
        return new AppViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AppViewHolder holder, int position) {
        AppInfo app = getItem(position);
        holder.bind(app);
    }


    /**
     * Update app list
     */
    public void setApps(List<AppInfo> apps) {
        submitList(apps);
    }

    /** Update app list and run {@code onCommitted} once the new rows are laid out. */
    public void setApps(List<AppInfo> apps, Runnable onCommitted) {
        submitList(apps, onCommitted);
    }

    /**
     * Update icon visibility and theme colors in one pass
     */
    public void setAppearance(boolean showIcons, int textColor, int secondaryTextColor,
            float nameSizeSp, float badgeSizeSp, android.graphics.Typeface typeface, boolean lowercase) {
        if (this.showIcons == showIcons && this.textColor == textColor
                && this.secondaryTextColor == secondaryTextColor && this.nameSizeSp == nameSizeSp
                && this.badgeSizeSp == badgeSizeSp && this.lowercase == lowercase
                && Objects.equals(this.typeface, typeface)) {
            return;
        }
        this.typeface = typeface;
        this.lowercase = lowercase;
        this.showIcons = showIcons;
        this.textColor = textColor;
        this.secondaryTextColor = secondaryTextColor;
        this.nameSizeSp = nameSizeSp;
        this.badgeSizeSp = badgeSizeSp;
        notifyDataSetChanged();
    }

    /**
     * e.g. "25m / 30m · 3×", "1h 5m", "2×"; empty when there is nothing to show
     */
    static String buildBadge(AppInfo app) {
        StringBuilder badge = new StringBuilder();
        if (app.getUsageMillis() >= 60_000 || app.getLimitMinutes() > 0) {
            badge.append(ScreenTimeCalculator.format(app.getUsageMillis()));
            if (app.getLimitMinutes() > 0) {
                badge.append(" / ").append(ScreenTimeCalculator.format(app.getLimitMinutes() * 60_000L));
            }
        }
        if (app.getLaunchCount() > 0) {
            if (badge.length() > 0) {
                badge.append(" · ");
            }
            badge.append(app.getLaunchCount()).append('×');
        }
        return badge.toString();
    }

    /**
     * ViewHolder for app items
     */
    class AppViewHolder extends RecyclerView.ViewHolder {

        private final TextView appName;
        private final ImageView appIcon;
        private final TextView launchCounter;

        public AppViewHolder(@NonNull View itemView) {
            super(itemView);
            appName = itemView.findViewById(R.id.app_name);
            appIcon = itemView.findViewById(R.id.app_icon);
            launchCounter = itemView.findViewById(R.id.launch_counter);
        }

        public void bind(AppInfo app) {
            appName.setText(lowercase ? app.getAppName().toLowerCase(java.util.Locale.getDefault()) : app.getAppName());
            appName.setTypeface(typeface);
            launchCounter.setTypeface(typeface);
            appName.setTextColor(textColor);
            appName.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, nameSizeSp);
            launchCounter.setTextColor(secondaryTextColor);
            launchCounter.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, badgeSizeSp);

            // Show/hide icon based on settings
            if (showIcons && app.getIcon() != null) {
                appIcon.setImageDrawable(app.getIcon());
                appIcon.setVisibility(View.VISIBLE);
            } else {
                appIcon.setImageDrawable(null);
                appIcon.setVisibility(View.GONE);
            }

            // Badge: today's time (and limit), launch count
            String badge = buildBadge(app);
            if (badge.isEmpty()) {
                launchCounter.setVisibility(View.GONE);
            } else {
                launchCounter.setText(badge);
                launchCounter.setVisibility(View.VISIBLE);
            }

            // Click listener
            itemView.setOnClickListener(v -> {
                if (clickListener != null) {
                    clickListener.onAppClick(app);
                }
            });

            // Long-press listener for adding to favorites
            itemView.setOnLongClickListener(v -> {
                if (longClickListener != null) {
                    longClickListener.onAppLongClick(app);
                    return true;
                }
                return false;
            });
        }
    }
}
