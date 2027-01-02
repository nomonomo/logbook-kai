package logbook.internal.capture;

import logbook.bean.AppConfig;
import logbook.plugin.gui.MainWindowTitles;

/**
 * メインウィンドウタイトルへの API キャプチャ状態表示。
 */
public final class ApiCaptureTitles {

    /** タイトル登録の識別子。 */
    static final String ID = "api-capture";

    /** 追加表示の順。JSONL 再生より前。 */
    static final int ORDER = 100;

    private static final String RECORDING = "[API記録中]";

    private ApiCaptureTitles() {
    }

    /**
     * 記録が有効なときだけ「API記録中」をタイトルへ保持する。再描画はしない。
     */
    public static void sync() {
        if (ApiCaptureGate.isCaptureActive(AppConfig.get())) {
            MainWindowTitles.store(ID, ORDER, RECORDING);
        } else {
            MainWindowTitles.store(ID, ORDER, null);
        }
    }
}
