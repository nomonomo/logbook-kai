package logbook.replay;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import logbook.capture.ApiCaptureEnvelope;
import logbook.internal.JsonMappers;
import logbook.internal.ThreadManager;
import logbook.proxy.ContentListenerSpi;
import logbook.proxy.RequestMetaData;
import logbook.proxy.ResponseMetaData;

/**
 * JSONL の読み込み、パラメータ復元、レコード間の完了待ちを検証する。
 */
class ReplayTest {

    @TempDir
    Path tempDir;

    @Test
    void postBodyBecomesParameters() {
        ReplayRequest request = ReplayRequest.from(envelope(
                "req-1",
                "2026-07-11T00:00:00Z",
                "/kcsapi/api_req_mission/start",
                "/kcsapi/api_req_mission/start",
                "api_deck_id=2&api_mission_id=5&api_token=a%3Db",
                "svdata={\"api_result\":1}"));

        assertEquals("2", request.getParameter("api_deck_id"));
        assertEquals("5", request.getParameter("api_mission_id"));
        assertEquals("a=b", request.getParameter("api_token"));
        assertEquals(ReplayParameters.FORM, request.getContentType());
        assertEquals("", request.getHost());
    }

    @Test
    void requestUriIsTheListenerKey() {
        ReplayRequest request = ReplayRequest.from(envelope(
                "req-uri",
                "2026-07-11T00:00:00Z",
                "/kcsapi/api_port/port",
                "/kcsapi/api_port/port",
                null,
                "svdata={\"api_result\":1}"));

        assertEquals("/kcsapi/api_port/port", request.getRequestURI());
    }

    @Test
    void requestUriKeepsQuery() throws IOException {
        ReplayRequest request = ReplayRequest.from(envelope(
                "req-query",
                "2026-07-11T00:00:00Z",
                "/kcs2/js/main.js",
                "/kcs2/js/main.js?version=1",
                null,
                "function main(){}"));
        ReplayResponse response = ReplayResponse.from(envelope(
                "req-query",
                "2026-07-11T00:00:00Z",
                "/kcs2/js/main.js",
                "/kcs2/js/main.js?version=1",
                null,
                "function main(){}"));

        assertEquals("/kcs2/js/main.js?version=1", request.getRequestURI());
        assertEquals("/kcs2/js/main.js", request.getUriPath());
        assertEquals("version=1", request.getQueryString());
        assertEquals(200, response.getStatus());
        assertEquals("function main(){}", new String(response.getResponseBody().orElseThrow().readAllBytes(),
                StandardCharsets.UTF_8));
    }

    @Test
    void decodesBase64Response() throws IOException {
        byte[] png = new byte[] {1, 2, 3, 4};
        ApiCaptureEnvelope captured = new ApiCaptureEnvelope(
                3,
                "img",
                Instant.parse("2026-07-11T00:00:00Z"),
                "GET",
                "/kcs2/resources/map/a.png",
                "/kcs2/resources/map/a.png",
                "image/png",
                null,
                null,
                "base64",
                Base64.getEncoder().encodeToString(png));

        byte[] body = ReplayResponse.from(captured).getResponseBody().orElseThrow().readAllBytes();

        assertArrayEquals(png, body);
    }

    @Test
    void formParametersIgnorePostBodyWithoutFormContentType() {
        Map<String, List<String>> params = ReplayParameters.parse(
                "POST",
                "text/plain",
                null,
                "api_deck_id=2".getBytes(StandardCharsets.UTF_8));

        assertTrue(params.isEmpty());
    }

    @Test
    @Timeout(5)
    void waitsForNestedTasksBeforeTheNextRecord() throws InterruptedException {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        Object gate = new Object();
        boolean[] waiting = { false };
        boolean[] release = { false };
        ContentListenerSpi listener = new ContentListenerSpi() {
            @Override
            public boolean test(RequestMetaData request) {
                events.add("test:" + request.getRequestURI());
                return true;
            }

            @Override
            public void accept(RequestMetaData request, ResponseMetaData response) {
                this.acceptTasks(request, response);
            }

            @Override
            public List<Future<?>> acceptTasks(RequestMetaData request, ResponseMetaData response) {
                events.add("accept:" + request.getRequestURI());
                return List.of(ThreadManager.getExecutorService().submit(() -> {
                    if ("/kcsapi/api_port/port".equals(request.getRequestURI())) {
                        synchronized (gate) {
                            waiting[0] = true;
                            gate.notifyAll();
                            while (!release[0]) {
                                try {
                                    gate.wait();
                                } catch (InterruptedException e) {
                                    Thread.currentThread().interrupt();
                                    return;
                                }
                            }
                        }
                    }
                    events.add("done:" + request.getRequestURI());
                }));
            }
        };
        Thread play = Thread.startVirtualThread(() -> new ReplayPlayer().play(List.of(
                envelope("first", "2026-07-11T00:00:00Z",
                        "/kcsapi/api_port/port", "/kcsapi/api_port/port", null, "svdata={\"api_result\":1}"),
                envelope("second", "2026-07-11T00:00:01Z",
                        "/kcsapi/api_get_member/basic", "/kcsapi/api_get_member/basic",
                        null, "svdata={\"api_result\":1}")),
                List.of(listener)));

        synchronized (gate) {
            while (!waiting[0]) {
                gate.wait(2000);
            }
            assertEquals(List.of("test:/kcsapi/api_port/port", "accept:/kcsapi/api_port/port"), List.copyOf(events));
            release[0] = true;
            gate.notifyAll();
        }
        assertTrue(play.join(java.time.Duration.ofSeconds(2)));
        assertEquals(List.of(
                "test:/kcsapi/api_port/port",
                "accept:/kcsapi/api_port/port",
                "done:/kcsapi/api_port/port",
                "test:/kcsapi/api_get_member/basic",
                "accept:/kcsapi/api_get_member/basic",
                "done:/kcsapi/api_get_member/basic"), List.copyOf(events));
    }

    @Test
    void skipsInvalidLinesAndSortsByCapturedAt() throws IOException {
        Path file = this.tempDir.resolve("replay.jsonl");
        String later = json(envelope(
                "later", "2026-07-11T00:00:02Z",
                "/kcsapi/api_port/port", "/kcsapi/api_port/port", null, "svdata={}"));
        String earlier = json(envelope(
                "earlier", "2026-07-11T00:00:01Z",
                "/kcsapi/api_start2/getData", "/kcsapi/api_start2/getData", null, "svdata={}"));
        Files.writeString(file, later + "\nnot-json\n\n" + earlier + "\n", StandardCharsets.UTF_8);

        ReplayReader.Loaded loaded = ReplayReader.load(file);

        assertEquals(1, loaded.invalid());
        assertEquals(List.of("earlier", "later"),
                loaded.records().stream().map(ApiCaptureEnvelope::requestId).toList());
    }

    @Test
    void skipsUnsupportedVersion() throws IOException {
        Path file = this.tempDir.resolve("future.jsonl");
        String future = json(new ApiCaptureEnvelope(
                ApiCaptureEnvelope.VERSION + 1,
                "future",
                Instant.parse("2026-07-11T00:00:02Z"),
                "POST",
                "/kcsapi/api_port/port",
                "/kcsapi/api_port/port",
                "text/plain",
                null,
                null,
                "utf8",
                "svdata={}"));
        String current = json(envelope(
                "current", "2026-07-11T00:00:01Z",
                "/kcsapi/api_port/port", "/kcsapi/api_port/port", null, "svdata={}"));
        Files.writeString(file, future + "\n" + current + "\n", StandardCharsets.UTF_8);

        ReplayReader.Loaded loaded = ReplayReader.load(file);

        assertEquals(1, loaded.invalid());
        assertEquals(List.of("current"),
                loaded.records().stream().map(ApiCaptureEnvelope::requestId).toList());
    }

    @Test
    void readsPlainJsonlInPartOrder() throws IOException {
        String sameTime = "2026-07-11T00:00:00Z";
        Files.writeString(this.tempDir.resolve("2026-07-11.part10.jsonl"),
                json(envelope("part10", sameTime, "/kcsapi/api_port/port", "/kcsapi/api_port/port",
                        null, "svdata={}")) + "\n",
                StandardCharsets.UTF_8);
        Files.writeString(this.tempDir.resolve("2026-07-11.part2.jsonl"),
                json(envelope("part2", sameTime, "/kcsapi/api_port/port", "/kcsapi/api_port/port",
                        null, "svdata={}")) + "\n",
                StandardCharsets.UTF_8);
        Files.writeString(this.tempDir.resolve("2026-07-11.jsonl"),
                json(envelope("part1a", sameTime, "/kcsapi/api_start2/getData",
                        "/kcsapi/api_start2/getData", null, "svdata={}"))
                        + "\n"
                        + json(envelope("part1b", sameTime, "/kcsapi/api_port/port", "/kcsapi/api_port/port",
                                null, "svdata={}"))
                        + "\n",
                StandardCharsets.UTF_8);
        Files.writeString(this.tempDir.resolve("2026-07-11.jsonl.zst"),
                "not-jsonl", StandardCharsets.UTF_8);

        ReplayReader.Loaded loaded = ReplayReader.load(this.tempDir);

        assertEquals(0, loaded.invalid());
        assertEquals(List.of("part1a", "part1b", "part2", "part10"),
                loaded.records().stream().map(ApiCaptureEnvelope::requestId).toList());
    }

    @Test
    void replayClassesDoNotCapture() throws IOException {
        assertFalse(classUtf8(ReplayPlayer.class).contains("ApiCaptureHook"));
        assertFalse(classUtf8(ReplayProxy.class).contains("ApiCaptureHook"));
    }

    private static ApiCaptureEnvelope envelope(
            String requestId,
            String capturedAt,
            String uriPath,
            String uri,
            String request,
            String response) {
        return new ApiCaptureEnvelope(
                3,
                requestId,
                Instant.parse(capturedAt),
                "POST",
                uriPath,
                uri,
                "text/plain",
                request == null ? null : "utf8",
                request,
                "utf8",
                response);
    }

    private static String json(ApiCaptureEnvelope captured) {
        return JsonMappers.MAPPER.writeValueAsString(captured);
    }

    private static String classUtf8(Class<?> type) throws IOException {
        String resource = type.getName().replace('.', '/') + ".class";
        try (InputStream in = type.getClassLoader().getResourceAsStream(resource)) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }
}
