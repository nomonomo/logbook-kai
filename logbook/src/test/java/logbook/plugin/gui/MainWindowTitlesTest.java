package logbook.plugin.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import logbook.internal.DevMode;
import logbook.internal.Version;

/**
 * メインウィンドウタイトルの追加表示順を確認する。
 */
class MainWindowTitlesTest {

    @AfterEach
    void clearSegments() {
        MainWindowTitles.store("earlier", 0, null);
        MainWindowTitles.store("tie-a", 0, null);
        MainWindowTitles.store("tie-b", 0, null);
        MainWindowTitles.store("later", 0, null);
        MainWindowTitles.store("gone", 0, null);
    }

    @Test
    void ordersByNumberThenId() {
        MainWindowTitles.set("later", 200, "[後]");
        MainWindowTitles.set("tie-b", 100, "[B]");
        MainWindowTitles.set("earlier", 50, "[先]");
        MainWindowTitles.set("tie-a", 100, "[A]");

        String title = MainWindowTitles.text();

        assertTrue(title.startsWith("航海日誌 " + DevMode.formatVersionDisplay(Version.getCurrent())));
        int first = title.indexOf("[先]");
        int a = title.indexOf("[A]");
        int b = title.indexOf("[B]");
        int last = title.indexOf("[後]");
        assertTrue(first < a && a < b && b < last);
        assertTrue(title.contains(" [先] [A] [B]"));
    }

    @Test
    void blankRemovesSegmentAndKeepsPrefix() {
        MainWindowTitles.set("gone", 100, "[消す]");
        MainWindowTitles.set("gone", 100, "  ");
        assertFalse(MainWindowTitles.text().contains("[消す]"));

        MainWindowTitles.set("gone", 100, "[消す]");
        MainWindowTitles.set("gone", 100, null);

        String title = MainWindowTitles.text();
        assertFalse(title.contains("[消す]"));
        assertTrue(title.startsWith("航海日誌 " + DevMode.formatVersionDisplay(Version.getCurrent())));
    }
}
