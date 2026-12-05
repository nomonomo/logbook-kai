package logbook.plugin.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import logbook.internal.DevMode;
import logbook.internal.Version;
import logbook.internal.gui.Main;

/**
 * メインウィンドウタイトルの追加表示。
 * <p>
 * 先頭の「航海日誌」とバージョンは固定する。登録した文言は番号の小さい順、同じ番号は id の辞書順に、空白 1 つで繋ぐ。
 * 番号が小さいほど先頭、大きいほど末尾に出る。
 * </p>
 */
public final class MainWindowTitles {

    private static final Map<String, Segment> SEGMENTS = new HashMap<>();

    private MainWindowTitles() {
    }

    /**
     * 文言を登録し、メインステージがあればタイトルを更新する。
     * <p>
     * 空文字または null はその id を外す。ステージがまだ無いときは保持し、最初の表示で見える。
     * </p>
     *
     * @param id 登録の識別子
     * @param order 表示順。小さいほど先頭
     * @param text 表示する文言。空または null で削除
     */
    public static void set(String id, int order, String text) {
        store(id, order, text);
        if (Main.getPrimaryStage() != null) {
            Main.refreshMainWindowTitle();
        }
    }

    /**
     * 文言を保持する。タイトルの再描画はしない。
     * <p>
     * 再描画の途中から呼ぶ。{@link #set} は再描画するため、そこから呼ぶと循環する。
     * </p>
     *
     * @param id 登録の識別子
     * @param order 表示順。小さいほど先頭
     * @param text 表示する文言。空または null で削除
     */
    public static void store(String id, int order, String text) {
        Objects.requireNonNull(id, "id");
        String shown = text == null ? "" : text.strip();
        synchronized (SEGMENTS) {
            if (shown.isEmpty()) {
                SEGMENTS.remove(id);
            } else {
                SEGMENTS.put(id, new Segment(order, shown));
            }
        }
    }

    /**
     * 現在のメインウィンドウタイトルを返す。
     *
     * @return 航海日誌、バージョン、登録された文言
     */
    public static String text() {
        List<Map.Entry<String, Segment>> entries;
        synchronized (SEGMENTS) {
            entries = new ArrayList<>(SEGMENTS.entrySet());
        }
        entries.sort(Comparator.<Map.Entry<String, Segment>>comparingInt(entry -> entry.getValue().order())
                .thenComparing(Map.Entry::getKey));
        String title = "航海日誌 " + DevMode.formatVersionDisplay(Version.getCurrent());
        for (Map.Entry<String, Segment> entry : entries) {
            title = title + " " + entry.getValue().text();
        }
        return title;
    }

    private record Segment(int order, String text) {
    }
}
