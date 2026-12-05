package logbook.internal.capture;

import java.time.Instant;

import logbook.capture.ApiCaptureEncoding;
import logbook.capture.ApiCaptureEnvelope;

/**
 * キュー上のレコードを JSONL 1 行へ詰める。
 * <p>
 * 空文字へ揃える処理は書き込み方針であり、公開する形式には含めない。
 * </p>
 */
final class ApiCaptureEnvelopes {

    private ApiCaptureEnvelopes() {
    }

    /**
     * レコードを現行版のエンベロープにする。
     *
     * @param record キュー上の 1 件
     * @param capturedAt 記録時刻
     * @return 書き出す 1 行
     */
    static ApiCaptureEnvelope from(ApiCaptureRecord record, Instant capturedAt) {
        String requestBody = record.requestBody();
        return new ApiCaptureEnvelope(
                ApiCaptureEnvelope.VERSION,
                nullToEmpty(record.requestId()),
                capturedAt,
                nullToEmpty(record.method()),
                nullToEmpty(record.uriPath()),
                nullToEmpty(record.uri()),
                blankToNull(record.contentType()),
                requestBody == null ? null : defaultEncoding(record.requestEncoding()),
                requestBody,
                defaultEncoding(record.responseEncoding()),
                nullToEmpty(record.responseBody()));
    }

    private static String nullToEmpty(String value) {
        return value != null ? value : "";
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    private static String defaultEncoding(String encoding) {
        if (encoding == null || encoding.isBlank()) {
            return ApiCaptureEncoding.UTF8;
        }
        return encoding;
    }
}
