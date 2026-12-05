package logbook.replay;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import lombok.extern.slf4j.Slf4j;
import logbook.capture.ApiCaptureEnvelope;
import logbook.internal.JsonMappers;

/**
 * JSONL をキャプチャ行へ読む。
 */
@Slf4j
final class ReplayReader {

    /**
     * 読み込んだ行。
     *
     * @param records 再生できる行。{@code capturedAt} の昇順
     * @param invalid 読み飛ばした行数
     */
    record Loaded(List<ApiCaptureEnvelope> records, int invalid) {
    }

    private ReplayReader() {
    }

    /**
     * ファイルまたはディレクトリを読む。
     * ディレクトリは日付、part 番号の順に連結してから {@code capturedAt} で安定ソートする。
     *
     * @param path {@code .jsonl}、またはそれらを含むディレクトリ
     * @return 読み込み結果
     * @throws IOException パスを開けないとき
     */
    static Loaded load(Path path) throws IOException {
        if (!Files.exists(path)) {
            throw new IOException("再生ファイルがありません: " + path);
        }
        List<ApiCaptureEnvelope> records = new ArrayList<>();
        int invalid = 0;
        for (Path file : listInputs(path)) {
            invalid += readFile(file, records);
        }
        records.sort(Comparator.comparing(
                ApiCaptureEnvelope::capturedAt,
                Comparator.nullsLast(Comparator.<Instant>naturalOrder())));
        return new Loaded(List.copyOf(records), invalid);
    }

    private static List<Path> listInputs(Path path) throws IOException {
        if (!Files.isDirectory(path)) {
            return List.of(path);
        }
        try (Stream<Path> stream = Files.list(path)) {
            return stream
                    .filter(file -> {
                        String name = file.getFileName().toString();
                        return name.endsWith(".jsonl");
                    })
                    .sorted(ReplayReader::compareFiles)
                    .toList();
        }
    }

    private static int compareFiles(Path left, Path right) {
        String leftName = left.getFileName().toString();
        String rightName = right.getFileName().toString();
        int byDate = datePrefix(leftName).compareTo(datePrefix(rightName));
        if (byDate != 0) {
            return byDate;
        }
        return Integer.compare(partNumber(leftName), partNumber(rightName));
    }

    private static int readFile(Path file, List<ApiCaptureEnvelope> records) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return readLines(in, records);
        }
    }

    private static int readLines(InputStream in, List<ApiCaptureEnvelope> records) throws IOException {
        int invalid = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                try {
                    ApiCaptureEnvelope envelope = JsonMappers.LENIENT_READER
                            .forType(ApiCaptureEnvelope.class)
                            .readValue(line);
                    if (!ApiCaptureEnvelope.readable(envelope.v())) {
                        invalid++;
                        log.warn("JSONLの行を読み飛ばします: 未対応の版です");
                        continue;
                    }
                    if (envelope.uri() == null || envelope.uri().isBlank()) {
                        invalid++;
                        log.warn("JSONLの行を読み飛ばします: uri がありません");
                        continue;
                    }
                    records.add(envelope);
                } catch (RuntimeException e) {
                    invalid++;
                    log.warn("JSONLの行を読み飛ばします");
                }
            }
        }
        return invalid;
    }

    private static String datePrefix(String name) {
        if (name.length() >= 10 && name.charAt(4) == '-' && name.charAt(7) == '-') {
            return name.substring(0, 10);
        }
        return name;
    }

    private static int partNumber(String name) {
        int marker = name.indexOf(".part");
        if (marker < 0) {
            return 1;
        }
        int start = marker + ".part".length();
        int end = start;
        while (end < name.length() && Character.isDigit(name.charAt(end))) {
            end++;
        }
        if (end == start) {
            return 1;
        }
        return Integer.parseInt(name.substring(start, end));
    }
}
