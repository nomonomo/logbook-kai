package logbook.proxy;

import java.util.List;

import lombok.extern.slf4j.Slf4j;
import logbook.plugin.PluginServices;

/**
 * {@link ContentListenerSpi} の一覧。
 * <p>
 * クラスの初回使用で一度だけ読む。待受は起動時に {@link #get()} を呼ぶ。
 * JSONL 再生は開始までこのクラスに触れない。
 * </p>
 */
@Slf4j
public final class ContentListeners {

    private static final List<ContentListenerSpi> LISTENERS = read();

    private ContentListeners() {
    }

    /**
     * 読み込み済みのリスナーを返す。
     *
     * @return リスナー。無いときや失敗したときは空
     */
    public static List<ContentListenerSpi> get() {
        return LISTENERS;
    }

    private static List<ContentListenerSpi> read() {
        try {
            List<ContentListenerSpi> loaded = PluginServices.instances(ContentListenerSpi.class).toList();
            log.trace("コンテンツリスナーを初期化しました（{}個）", loaded.size());
            if (loaded.isEmpty()) {
                log.warn("ContentListenerSpi がありません");
            }
            return loaded;
        } catch (Exception e) {
            log.error("Failed to initialize content listeners", e);
            return List.of();
        }
    }
}
