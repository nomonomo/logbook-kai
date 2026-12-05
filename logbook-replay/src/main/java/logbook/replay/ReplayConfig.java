package logbook.replay;

import logbook.bean.ConfigDefaults;
import logbook.internal.Config;

import lombok.Data;

/**
 * JSONL 再生で前回選んだパス。
 */
@Data
public class ReplayConfig implements ConfigDefaults {

    /** 前回選んだファイルまたはディレクトリ */
    private String sourcePath = "";

    /**
     * 未設定の項目へ初期値を入れる。
     */
    @Override
    public void applyDefaults() {
        if (this.sourcePath == null) {
            this.sourcePath = "";
        }
    }

    /**
     * 設定を読む。
     *
     * @return 設定
     */
    public static ReplayConfig get() {
        return Config.getDefault().get(ReplayConfig.class, ReplayConfig::new);
    }

    /**
     * 読み込み済みの設定を書き込む。
     */
    public static void store() {
        Config.getDefault().store(ReplayConfig.class);
    }
}
