package logbook.replay;

import java.io.File;
import java.nio.file.Path;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.FileChooser.ExtensionFilter;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import lombok.extern.slf4j.Slf4j;
import logbook.bean.AppConfig;
import logbook.internal.ThreadManager;

/**
 * JSONL の指定と開始を行う画面。起動時には再生しない。
 */
@Slf4j
public final class ReplayWindow {

    private ReplayWindow() {
    }

    /**
     * 再生画面を開く。
     *
     * @param owner 親ウィンドウ。無ければ null
     */
    public static void open(Window owner) {
        ReplayConfig config = ReplayConfig.get();
        TextField path = new TextField(config.getSourcePath() == null ? "" : config.getSourcePath());
        path.setPrefColumnCount(36);

        Label report = new Label(reportPath());
        report.setWrapText(true);
        Label notice = new Label("開始すると、この保存先へ報告書を書き、通知や音声も実行します。");
        notice.setWrapText(true);
        Label status = new Label("");

        Button chooseFile = new Button("ファイル");
        chooseFile.setMnemonicParsing(false);
        Button chooseDirectory = new Button("フォルダ");
        chooseDirectory.setMnemonicParsing(false);
        Button start = new Button("開始");
        start.setMnemonicParsing(false);

        Stage stage = new Stage();
        stage.initModality(Modality.WINDOW_MODAL);
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.setTitle("JSONL再生");

        chooseFile.setOnAction(event -> chooseFile(stage, path));
        chooseDirectory.setOnAction(event -> chooseDirectory(stage, path));
        start.setOnAction(event -> start(path, start, status));

        HBox chooser = new HBox(8, path, chooseFile, chooseDirectory);
        VBox root = new VBox(12,
                new Label("JSONL"),
                chooser,
                new Label("報告書の保存先"),
                report,
                notice,
                start,
                status);
        root.setPadding(new Insets(12));
        stage.setScene(new Scene(root));
        stage.show();
    }

    private static void chooseFile(Stage stage, TextField path) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("JSONL");
        chooser.getExtensionFilters().add(new ExtensionFilter("JSONL", "*.jsonl"));
        File initial = initialDirectory(path.getText());
        if (initial != null) {
            chooser.setInitialDirectory(initial.isDirectory() ? initial : initial.getParentFile());
        }
        File selected = chooser.showOpenDialog(stage);
        if (selected != null) {
            remember(path, selected);
        }
    }

    private static void chooseDirectory(Stage stage, TextField path) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("JSONLのフォルダ");
        File initial = initialDirectory(path.getText());
        if (initial != null) {
            chooser.setInitialDirectory(initial.isDirectory() ? initial : initial.getParentFile());
        }
        File selected = chooser.showDialog(stage);
        if (selected != null) {
            remember(path, selected);
        }
    }

    private static void remember(TextField path, File selected) {
        path.setText(selected.getAbsolutePath());
        ReplayConfig config = ReplayConfig.get();
        config.setSourcePath(selected.getAbsolutePath());
        ReplayConfig.store();
    }

    private static void start(TextField path, Button start, Label status) {
        String selected = path.getText() == null ? "" : path.getText().trim();
        if (selected.isEmpty()) {
            status.setText("JSONLを指定してください");
            return;
        }
        start.setDisable(true);
        status.setText("再生しています");
        ReplayConfig config = ReplayConfig.get();
        config.setSourcePath(selected);
        ReplayConfig.store();
        ThreadManager.getExecutorService().submit(() -> runPlay(selected, start, status));
    }

    private static void runPlay(String selected, Button start, Label status) {
        try {
            int count = new ReplayPlayer().play(Path.of(selected));
            Platform.runLater(() -> {
                status.setText(count + " 件を再生しました");
                start.setDisable(false);
            });
        } catch (Exception e) {
            log.error("JSONL再生に失敗しました", e);
            Platform.runLater(() -> {
                status.setText("再生に失敗しました");
                start.setDisable(false);
            });
        }
    }

    private static String reportPath() {
        String report = AppConfig.get().getReportPath();
        if (report == null || report.isBlank()) {
            return "（未設定）";
        }
        return report;
    }

    private static File initialDirectory(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        File file = new File(text.trim());
        File directory = file.isDirectory() ? file : file.getParentFile();
        if (directory != null && directory.isDirectory()) {
            return directory;
        }
        return null;
    }
}
