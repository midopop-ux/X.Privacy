package eu.faircode.xlua.x.xlua.hook;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GlobalScopeFilterTest {
    @Test
    public void defaultsToWhitelistApplyingGloballyWhenEmpty() {
        assertEquals(GlobalScopeFilter.MODE_WHITELIST, GlobalScopeFilter.normalizeMode(null));
        assertEquals(GlobalScopeFilter.MODE_WHITELIST, GlobalScopeFilter.normalizeMode("unknown"));
        assertTrue(GlobalScopeFilter.shouldApplyGlobal("com.example.game", null, null));
        assertTrue(GlobalScopeFilter.shouldApplyGlobal("com.example.game", "whitelist", ""));
    }

    @Test
    public void whitelistExcludesOnlyListedPackages() {
        String list = "com.example.bank, com.example.pay\nCOM.EXAMPLE.WORK ";
        assertFalse(GlobalScopeFilter.shouldApplyGlobal("com.example.bank", "whitelist", list));
        assertFalse(GlobalScopeFilter.shouldApplyGlobal("com.example.work", "whitelist", list));
        assertTrue(GlobalScopeFilter.shouldApplyGlobal("com.example.game", "whitelist", list));
    }

    @Test
    public void blacklistTargetsOnlyListedPackages() {
        String list = "com.example.game\ncom.example.test";
        assertTrue(GlobalScopeFilter.shouldApplyGlobal("COM.EXAMPLE.GAME", "blacklist", list));
        assertTrue(GlobalScopeFilter.shouldApplyGlobal("com.example.test", "blacklist", list));
        assertFalse(GlobalScopeFilter.shouldApplyGlobal("com.example.bank", "blacklist", list));
        assertFalse(GlobalScopeFilter.shouldApplyGlobal("com.example.game", "blacklist", ""));
    }

    @Test
    public void formatsSortedDeduplicatedPackageList() {
        assertEquals("com.a.app\ncom.z.app",
                GlobalScopeFilter.formatPackageList(Arrays.asList("com.z.app", "COM.A.APP", "com.a.app", "  ")));
        assertTrue(GlobalScopeFilter.isControlSetting(GlobalScopeFilter.SETTING_MODE));
        assertTrue(GlobalScopeFilter.isControlSetting(GlobalScopeFilter.SETTING_APPS));
        assertFalse(GlobalScopeFilter.isControlSetting("unique.android.id"));
    }
}
