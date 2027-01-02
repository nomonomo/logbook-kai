package logbook.replay;

import logbook.bean.AppConfig;
import logbook.internal.gui.Main;
import logbook.plugin.gui.MainWindowTitles;
import logbook.proxy.ConfigReloadResult;
import logbook.proxy.ProxyServerSpi;

import lombok.extern.slf4j.Slf4j;

/**
 * 待受を行わないプロキシ実装。
 * <p>
 * 再生は「その他」メニューの開始ボタンだけで始める。ファイルが保存されていても起動時には流さない。
 * </p>
 */
@Slf4j
public final class ReplayProxy implements ProxyServerSpi {

    /**
     * 再生モードをタイトルへ出す。
     */
    public ReplayProxy() {
        MainWindowTitles.set("jsonl-replay", 200, "[JSONL再生]");
    }

    /**
     * ポートを開かず、割り込みまで待つ。
     */
    @Override
    public void run() {
        log.info("JSONL再生モードで起動しました。待受は行いません。");
        Main.refreshMainWindowTitle();
        try {
            Thread.currentThread().join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 再生中はプロキシ設定を反映しない。
     *
     * @param config 適用しようとした設定
     * @return 失敗
     */
    @Override
    public ConfigReloadResult reloadConfig(AppConfig config) {
        return ConfigReloadResult.failure("JSONL再生中はプロキシ設定を反映しません");
    }
}
