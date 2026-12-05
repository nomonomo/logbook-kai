package logbook.replay;

import javafx.scene.control.MenuItem;

import lombok.extern.slf4j.Slf4j;
import logbook.plugin.gui.MainExtMenu;

/**
 * 「その他」メニューから JSONL 再生を開く。
 */
@Slf4j
public final class ReplayMenu implements MainExtMenu {

    /**
     * メニュー項目を返す。選んでも再生は始まらない。
     *
     * @return メニュー項目
     */
    @Override
    public MenuItem getContent() {
        MenuItem item = new MenuItem("JSONL再生");
        item.setMnemonicParsing(false);
        item.setOnAction(event -> {
            try {
                var popup = item.getParentPopup();
                ReplayWindow.open(popup == null ? null : popup.getOwnerWindow());
            } catch (Exception e) {
                log.error("JSONL再生の画面を開けませんでした", e);
            }
        });
        return item;
    }
}
