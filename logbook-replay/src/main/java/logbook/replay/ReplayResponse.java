package logbook.replay;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Optional;

import logbook.capture.ApiCaptureEncoding;
import logbook.capture.ApiCaptureEnvelope;
import logbook.proxy.ResponseMetaData;

/**
 * キャプチャ 1 行から作るレスポンス。
 * <p>
 * ステータスは 200。304 はキャプチャされない。ボディは記録時点で解凍済み。
 * </p>
 */
final class ReplayResponse implements ResponseMetaData {

    private static final int STATUS_OK = 200;

    private final String contentType;
    private final byte[] body;

    private ReplayResponse(String contentType, byte[] body) {
        this.contentType = contentType;
        this.body = body;
    }

    /**
     * エンベロープからレスポンスを作る。
     *
     * @param envelope キャプチャ 1 行
     * @return レスポンス
     */
    static ReplayResponse from(ApiCaptureEnvelope envelope) {
        return new ReplayResponse(
                envelope.contentType(),
                ApiCaptureEncoding.decode(envelope.response(), envelope.responseEncoding()));
    }

    @Override
    public int getStatus() {
        return STATUS_OK;
    }

    @Override
    public String getContentType() {
        return this.contentType;
    }

    @Override
    public Optional<InputStream> getResponseBody() {
        if (this.body.length == 0) {
            return Optional.empty();
        }
        return Optional.of(new ByteArrayInputStream(this.body));
    }
}
