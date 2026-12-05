package logbook.replay;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import lombok.extern.slf4j.Slf4j;
import logbook.capture.ApiCaptureEnvelope;
import logbook.internal.ThreadManager;
import logbook.proxy.ContentListenerSpi;
import logbook.proxy.ContentListeners;
import logbook.proxy.RequestMetaData;
import logbook.proxy.ResponseMetaData;

/**
 * キャプチャ行をリスナーへ順に渡す。キャプチャの再記録はしない。
 * <p>
 * 1 行ごとに開始した処理の Future が終わるまで待ち、その後に次の行へ進む。
 * </p>
 */
@Slf4j
public final class ReplayPlayer {

    /**
     * ファイルまたはディレクトリを読み、アプリのリスナーへ渡す。
     *
     * @param path JSONL、またはそれらを含むディレクトリ
     * @return 渡し終えた行数
     * @throws IOException パスを開けないとき
     */
    public int play(Path path) throws IOException {
        ReplayReader.Loaded loaded = ReplayReader.load(path);
        if (loaded.invalid() > 0) {
            log.warn("JSONLの不正な行を {} 件読み飛ばしました", loaded.invalid());
        }
        log.info("JSONL再生を開始します: {} 件", loaded.records().size());
        int played = play(loaded.records(), ContentListeners.get());
        log.info("JSONL再生が終わりました: {} 件", played);
        return played;
    }

    /**
     * 行を順に渡す。割り込みで残りを止める。
     *
     * @param records 再生する行
     * @param listeners 渡すリスナー
     * @return 渡し終えた行数
     */
    public int play(List<ApiCaptureEnvelope> records, List<ContentListenerSpi> listeners) {
        warnIfPartial(records);
        int played = 0;
        for (ApiCaptureEnvelope envelope : records) {
            if (Thread.currentThread().isInterrupted()) {
                log.info("JSONL再生を中断しました");
                break;
            }
            try {
                dispatch(envelope, listeners);
                played++;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.info("JSONL再生を中断しました");
                break;
            } catch (RuntimeException e) {
                log.warn("JSONLレコードを再生できません: uri={} reason={}",
                        envelope.uri(), e.getClass().getSimpleName());
            }
        }
        return played;
    }

    private static void dispatch(ApiCaptureEnvelope envelope, List<ContentListenerSpi> listeners)
            throws InterruptedException {
        List<Future<List<Future<?>>>> started = new ArrayList<>();
        for (ContentListenerSpi listener : listeners) {
            RequestMetaData request = ReplayRequest.from(envelope);
            ResponseMetaData response = ReplayResponse.from(envelope);
            try {
                if (!listener.test(request)) {
                    continue;
                }
                started.add(ThreadManager.getExecutorService()
                        .submit(() -> listener.acceptTasks(request, response)));
            } catch (Exception e) {
                log.warn("リスナー {} が失敗しました: {}",
                        listener.getClass().getSimpleName(), e.getClass().getSimpleName());
            }
        }
        List<Future<?>> work = new ArrayList<>();
        for (Future<List<Future<?>>> one : started) {
            try {
                List<Future<?>> tasks = one.get();
                if (tasks != null) {
                    work.addAll(tasks);
                }
            } catch (ExecutionException e) {
                log.warn("リスナーの処理が失敗しました: {}", causeName(e));
            }
        }
        for (Future<?> job : work) {
            try {
                job.get();
            } catch (ExecutionException e) {
                log.warn("リスナーの処理が失敗しました: {}", causeName(e));
            }
        }
    }

    private static String causeName(ExecutionException failure) {
        Throwable cause = failure.getCause();
        if (cause == null) {
            return failure.getClass().getSimpleName();
        }
        return cause.getClass().getSimpleName();
    }

    private static void warnIfPartial(List<ApiCaptureEnvelope> records) {
        for (ApiCaptureEnvelope envelope : records) {
            String path = envelope.uriPath();
            if (path == null || path.isBlank()) {
                path = envelope.uri();
            }
            if (path == null || !path.startsWith("/kcsapi/")) {
                continue;
            }
            if (!path.contains("/api_start2") && !path.contains("/api_port/port")) {
                log.warn("最初の /kcsapi/ が api_start2 でも api_port/port でもないため、状態は途中からです: {}", path);
            }
            return;
        }
    }
}
