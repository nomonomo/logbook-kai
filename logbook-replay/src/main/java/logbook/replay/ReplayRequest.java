package logbook.replay;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import logbook.capture.ApiCaptureEncoding;
import logbook.capture.ApiCaptureEnvelope;
import logbook.internal.proxy.UriPaths;
import logbook.proxy.RequestMetaData;

/**
 * キャプチャ 1 行から作るリクエスト。
 * <p>
 * {@code getRequestURI()} はエンベロープの {@code uri} をそのまま返す。
 * POST ボディがある行は Content-Type を
 * {@link ReplayParameters#FORM} とみなしてパラメータを解析する。
 * </p>
 */
final class ReplayRequest implements RequestMetaData {

    private final String method;
    private final String requestUri;
    private final String uriPath;
    private final String queryString;
    private final String requestId;
    private final String contentType;
    private final byte[] body;
    private final Map<String, List<String>> parameterMap;

    private ReplayRequest(
            String method,
            String requestUri,
            String uriPath,
            String queryString,
            String requestId,
            String contentType,
            byte[] body) {
        this.method = method;
        this.requestUri = requestUri;
        this.uriPath = uriPath;
        this.queryString = queryString;
        this.requestId = requestId;
        this.contentType = contentType;
        this.body = body;
        this.parameterMap = ReplayParameters.parse(method, contentType, queryString, body);
    }

    /**
     * エンベロープからリクエストを作る。
     *
     * @param envelope キャプチャ 1 行
     * @return リクエスト
     */
    static ReplayRequest from(ApiCaptureEnvelope envelope) {
        String uri = envelope.uri() != null ? envelope.uri() : "";
        String method = envelope.method() != null ? envelope.method() : "";
        byte[] body = ApiCaptureEncoding.decode(envelope.request(), envelope.requestEncoding());
        String contentType = null;
        if ("POST".equalsIgnoreCase(method) && body.length > 0) {
            contentType = ReplayParameters.FORM;
        }
        String queryString = null;
        int queryIndex = uri.indexOf('?');
        if (queryIndex >= 0) {
            queryString = uri.substring(queryIndex + 1);
        }
        String path = envelope.uriPath();
        if (path == null || path.isBlank()) {
            path = UriPaths.normalize(uri);
        }
        String requestId = envelope.requestId() != null ? envelope.requestId() : "";
        return new ReplayRequest(method, uri, path, queryString, requestId, contentType, body);
    }

    @Override
    public String getContentType() {
        return this.contentType;
    }

    @Override
    public String getMethod() {
        return this.method;
    }

    @Override
    public Map<String, List<String>> getParameterMap() {
        return this.parameterMap;
    }

    @Override
    public String getQueryString() {
        return this.queryString;
    }

    @Override
    public String getRequestURI() {
        return this.requestUri;
    }

    @Override
    public String getUriPath() {
        return this.uriPath;
    }

    @Override
    public String getRequestId() {
        return this.requestId;
    }

    @Override
    public Optional<InputStream> getRequestBody() {
        if (this.body.length == 0) {
            return Optional.empty();
        }
        return Optional.of(new ByteArrayInputStream(this.body));
    }
}
