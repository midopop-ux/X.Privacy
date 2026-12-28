package eu.faircode.xlua.x.ui.dialogs;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import eu.faircode.xlua.R;
import eu.faircode.xlua.x.xlua.commands.call.GetSettingExCommand;
import eu.faircode.xlua.x.xlua.commands.call.PutSettingExCommand;
import eu.faircode.xlua.x.xlua.database.A_CODE;
import eu.faircode.xlua.x.xlua.hook.GlobalScopeFilter;
import eu.faircode.xlua.x.xlua.settings.data.SettingPacket;

/**
 * Dialog that lets the user choose whether Global settings apply only to selected apps
 * (blacklist mode) or to all apps except excluded ones (whitelist mode).
 */
public final class GlobalScopeDialog {
    private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "XPrivacy-GlobalScope");
        thread.setDaemon(true);
        return thread;
    });

    private GlobalScopeDialog() { }

    public static void show(Activity activity) {
        if (isActivityGone(activity))
            return;

        WeakReference<Activity> activityRef = new WeakReference<>(activity);
        Context appContext = activity.getApplicationContext();

        IO_EXECUTOR.execute(() -> {
            SettingPacket modePacket = null;
            SettingPacket appsPacket = null;
            try {
                int myUid = android.os.Process.myUid();
                modePacket = GetSettingExCommand.get(appContext, GlobalScopeFilter.SETTING_MODE, myUid, SettingPacket.GLOBAL_CATEGORY);
                appsPacket = GetSettingExCommand.get(appContext, GlobalScopeFilter.SETTING_APPS, myUid, SettingPacket.GLOBAL_CATEGORY);
            } catch (Throwable ignored) {
                // Fall back to default whitelist with an empty list if bridge is not ready.
            }

            String currentMode = GlobalScopeFilter.normalizeMode(modePacket == null ? null : modePacket.value);
            Set<String> selectedPackages = new LinkedHashSet<>(
                    GlobalScopeFilter.parsePackageSet(appsPacket == null ? null : appsPacket.value));

            PackageManager pm = appContext.getPackageManager();
            List<ApplicationInfo> installed = pm.getInstalledApplications(0);
            List<AppEntry> entries = new ArrayList<>(installed.size());
            String selfPkg = appContext.getPackageName();
            for (ApplicationInfo info : installed) {
                if (info == null || info.packageName == null || selfPkg.equals(info.packageName))
                    continue;
                CharSequence rawLabel = info.loadLabel(pm);
                String label = rawLabel == null ? info.packageName : rawLabel.toString();
                boolean isSystem = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                entries.add(new AppEntry(info.packageName, label, isSystem));
            }
            Collections.sort(entries, Comparator
                    .comparing((AppEntry e) -> e.isSystem)
                    .thenComparing(e -> e.label.toLowerCase(Locale.ROOT)));

            Activity ui = activityRef.get();
            if (isActivityGone(ui))
                return;

            ui.runOnUiThread(() -> showLoadedDialog(activityRef, currentMode, selectedPackages, entries));
        });
    }

    private static void showLoadedDialog(WeakReference<Activity> activityRef,
                                         String initialMode,
                                         Set<String> selectedPackages,
                                         List<AppEntry> allApps) {
        Activity activity = activityRef.get();
        if (isActivityGone(activity))
            return;

        float density = activity.getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * density);
        int smallPad = Math.round(8 * density);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, smallPad, pad, 0);

        RadioGroup modeGroup = new RadioGroup(activity);
        modeGroup.setOrientation(RadioGroup.VERTICAL);

        RadioButton rbWhitelist = new RadioButton(activity);
        rbWhitelist.setId(View.generateViewId());
        rbWhitelist.setText(R.string.global_scope_mode_whitelist);

        RadioButton rbBlacklist = new RadioButton(activity);
        rbBlacklist.setId(View.generateViewId());
        rbBlacklist.setText(R.string.global_scope_mode_blacklist);

        modeGroup.addView(rbWhitelist);
        modeGroup.addView(rbBlacklist);
        root.addView(modeGroup);

        TextView modeHint = new TextView(activity);
        modeHint.setPadding(smallPad, smallPad, smallPad, smallPad);
        modeHint.setTextSize(13f);
        root.addView(modeHint);

        TextView selectedCount = new TextView(activity);
        selectedCount.setPadding(smallPad, 0, smallPad, smallPad);
        selectedCount.setTextSize(13f);
        root.addView(selectedCount);

        EditText searchInput = new EditText(activity);
        searchInput.setSingleLine(true);
        searchInput.setHint(R.string.global_scope_search_hint);
        root.addView(searchInput);

        List<AppEntry> filtered = new ArrayList<>(allApps);
        ListView listView = new ListView(activity);
        int listHeight = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.42f);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listHeight);
        listParams.topMargin = smallPad;
        root.addView(listView, listParams);

        Runnable updateMeta = () -> {
            boolean blacklist = modeGroup.getCheckedRadioButtonId() == rbBlacklist.getId();
            modeHint.setText(blacklist
                    ? R.string.global_scope_hint_blacklist
                    : R.string.global_scope_hint_whitelist);
            selectedCount.setText(activity.getString(R.string.global_scope_selected_count, selectedPackages.size()));
        };

        ArrayAdapter<AppEntry> adapter = new ArrayAdapter<AppEntry>(activity, android.R.layout.simple_list_item_2, android.R.id.text1, filtered) {
            @NonNull
            @Override
            public View getView(int position, View convertView, @NonNull ViewGroup parent) {
                LinearLayout row;
                CheckBox checkBox;
                TextView pkgView;
                if (convertView instanceof LinearLayout && convertView.getTag() instanceof RowHolder) {
                    row = (LinearLayout) convertView;
                    RowHolder holder = (RowHolder) row.getTag();
                    checkBox = holder.checkBox;
                    pkgView = holder.pkgView;
                } else {
                    row = new LinearLayout(activity);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(smallPad, smallPad, smallPad, smallPad);

                    checkBox = new CheckBox(activity);
                    checkBox.setClickable(false);
                    checkBox.setFocusable(false);
                    row.addView(checkBox);

                    pkgView = new TextView(activity);
                    pkgView.setTextSize(12f);
                    pkgView.setPadding(Math.round(32 * density), 0, 0, 0);
                    pkgView.setAlpha(0.75f);
                    row.addView(pkgView);

                    row.setTag(new RowHolder(checkBox, pkgView));
                }

                AppEntry item = getItem(position);
                if (item != null) {
                    String key = item.packageName.toLowerCase(Locale.ROOT);
                    checkBox.setText(item.label);
                    checkBox.setChecked(selectedPackages.contains(key));
                    pkgView.setText(item.packageName);
                }
                return row;
            }
        };
        listView.setAdapter(adapter);

        listView.setOnItemClickListener((parent, view, position, id) -> {
            AppEntry item = adapter.getItem(position);
            if (item == null)
                return;
            String key = item.packageName.toLowerCase(Locale.ROOT);
            if (selectedPackages.contains(key))
                selectedPackages.remove(key);
            else
                selectedPackages.add(key);
            adapter.notifyDataSetChanged();
            updateMeta.run();
        });

        modeGroup.setOnCheckedChangeListener((group, checkedId) -> updateMeta.run());
        if (GlobalScopeFilter.MODE_BLACKLIST.equals(initialMode))
            modeGroup.check(rbBlacklist.getId());
        else
            modeGroup.check(rbWhitelist.getId());
        updateMeta.run();

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                filtered.clear();
                for (AppEntry entry : allApps) {
                    if (q.isEmpty()
                            || entry.label.toLowerCase(Locale.ROOT).contains(q)
                            || entry.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                        filtered.add(entry);
                    }
                }
                adapter.notifyDataSetChanged();
            }
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.menu_global_scope)
                .setView(root)
                .setNeutralButton(R.string.global_scope_clear, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.global_scope_save, (d, which) -> {
                    String chosenMode = modeGroup.getCheckedRadioButtonId() == rbBlacklist.getId()
                            ? GlobalScopeFilter.MODE_BLACKLIST
                            : GlobalScopeFilter.MODE_WHITELIST;
                    String formattedApps = GlobalScopeFilter.formatPackageList(selectedPackages);
                    Context appContext = activity.getApplicationContext();
                    IO_EXECUTOR.execute(() -> {
                        boolean ok = false;
                        try {
                            A_CODE modeCode = PutSettingExCommand.putGen(appContext, GlobalScopeFilter.SETTING_MODE, chosenMode);
                            A_CODE appsCode = PutSettingExCommand.putGen(appContext, GlobalScopeFilter.SETTING_APPS, formattedApps);
                            ok = A_CODE.isSuccessful(modeCode) && A_CODE.isSuccessful(appsCode);
                        } catch (Throwable ignored) {
                            ok = false;
                        }
                        final boolean saved = ok;
                        Activity ui = activityRef.get();
                        if (!isActivityGone(ui)) {
                            ui.runOnUiThread(() -> {
                                View anchor = ui.findViewById(android.R.id.content);
                                if (anchor != null) {
                                    Snackbar.make(
                                            anchor,
                                            saved ? R.string.global_scope_saved : R.string.save_setting_error,
                                            Snackbar.LENGTH_LONG).show();
                                }
                            });
                        }
                    });
                })
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            selectedPackages.clear();
            adapter.notifyDataSetChanged();
            updateMeta.run();
        }));
        dialog.show();
    }

    private static boolean isActivityGone(Activity activity) {
        return activity == null
                || activity.isFinishing()
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && activity.isDestroyed());
    }

    private static final class AppEntry {
        final String packageName;
        final String label;
        final boolean isSystem;

        AppEntry(String packageName, String label, boolean isSystem) {
            this.packageName = packageName;
            this.label = label;
            this.isSystem = isSystem;
        }
    }

    private static final class RowHolder {
        final CheckBox checkBox;
        final TextView pkgView;

        RowHolder(CheckBox checkBox, TextView pkgView) {
            this.checkBox = checkBox;
            this.pkgView = pkgView;
        }
    }
}
