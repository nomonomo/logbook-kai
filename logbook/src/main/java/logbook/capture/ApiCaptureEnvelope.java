package logbook.capture;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * API キャプチャ JSONL 1 行分のエンベロープ。
 * <p>
 * キュー投入用のレコードとは分離し、永続形式のみを表す。
 * {@code capturedAt} は {@link Instant} のまま渡し、Jackson 3 のデフォルト
 * （ISO-8601 文字列）で書き出す。数値タイムスタンプ化しないことは
 * {@code JsonMappersTest#mapperWritesInstantAsIso8601String} で固定する。
 * </p>
 * <p>
 * {@link #VERSION} は書き出す版。{@link #readable(int)} は 1 以上その版までを、
 * 同じ型の欠損フィールドとして読めるとみなす。項目を足すときは版を上げ、既存項目は残す。
 * </p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiCaptureEnvelope(
        int v,
        String requestId,
        Instant capturedAt,
        String method,
        String uriPath,
        String uri,
        String contentType,
        String requestEncoding,
        @JsonProperty("request") String request,
        String responseEncoding,
        @JsonProperty("response") String response) {

    /** 書き出すスキーマ版。 */
    public static final int VERSION = 3;

    /**
     * この本体が読める版か。
     *
     * @param version 行の {@code v}。欠落は 0
     * @return 1 以上 {@link #VERSION} 以下のとき true
     */
    public static boolean readable(int version) {
        return version >= 1 && version <= VERSION;
    }
}
