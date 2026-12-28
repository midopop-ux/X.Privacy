package eu.faircode.xlua.x.xlua.hook;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Decides whether Global namespace settings apply to a given package based on
 * user-selected whitelist (exclude listed) or blacklist (target listed only) mode.
 */
public final class GlobalScopeFilter {
    public static final String SETTING_MODE = "xplex.global.scope.mode";
    public static final String SETTING_APPS = "xplex.global.scope.apps";

    public static final String MODE_WHITELIST = "whitelist";
    public static final String MODE_BLACKLIST = "blacklist";

    private GlobalScopeFilter() { }

    public static String normalizeMode(String rawMode) {
        if (rawMode == null)
            return MODE_WHITELIST;
        String trimmed = rawMode.trim().toLowerCase(Locale.ROOT);
        return MODE_BLACKLIST.equals(trimmed) ? MODE_BLACKLIST : MODE_WHITELIST;
    }

    public static boolean isControlSetting(String settingName) {
        return SETTING_MODE.equalsIgnoreCase(settingName)
                || SETTING_APPS.equalsIgnoreCase(settingName);
    }

    /**
     * In whitelist mode (default), global settings apply to every package except those listed.
     * In blacklist mode, global settings apply only to packages explicitly listed.
     */
    public static boolean shouldApplyGlobal(String packageName, String rawMode, String rawAppsList) {
        String mode = normalizeMode(rawMode);
        if (packageName == null || packageName.trim().isEmpty())
            return MODE_WHITELIST.equals(mode);

        String target = packageName.trim().toLowerCase(Locale.ROOT);
        Set<String> listed = parsePackageSet(rawAppsList);
        if (MODE_BLACKLIST.equals(mode))
            return listed.contains(target);
        return !listed.contains(target);
    }

    public static Set<String> parsePackageSet(String rawAppsList) {
        if (rawAppsList == null || rawAppsList.trim().isEmpty())
            return Collections.emptySet();

        Set<String> result = new LinkedHashSet<>();
        String[] tokens = rawAppsList.split("[\\s,;]+");
        for (String token : tokens) {
            if (token == null)
                continue;
            String cleaned = token.trim().toLowerCase(Locale.ROOT);
            if (!cleaned.isEmpty())
                result.add(cleaned);
        }
        return result;
    }

    public static String formatPackageList(Collection<String> packages) {
        if (packages == null || packages.isEmpty())
            return "";
        Set<String> sorted = new TreeSet<>();
        for (String pkg : packages) {
            if (pkg == null)
                continue;
            String cleaned = pkg.trim().toLowerCase(Locale.ROOT);
            if (!cleaned.isEmpty())
                sorted.add(cleaned);
        }
        StringBuilder out = new StringBuilder();
        for (String pkg : sorted) {
            if (out.length() > 0)
                out.append('\n');
            out.append(pkg);
        }
        return out.toString();
    }
}
