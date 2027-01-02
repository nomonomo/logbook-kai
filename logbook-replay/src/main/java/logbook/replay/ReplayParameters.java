package logbook.replay;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;

/**
 * クエリ文字列と POST ボディからリクエストパラメータを作る。
 * <p>
 * 本体の {@code FormParameters} と同じ規則。
 * POST ボディを読むのは Content-Type が {@link #FORM} を含むときだけ。
 * </p>
 */
@Slf4j
final class ReplayParameters {

    /** 艦これ API の POST でパラメータ解析に使う Content-Type */
    static final String FORM = "application/x-www-form-urlencoded";

    private ReplayParameters() {
    }

    /**
     * パラメータを解析する。
     *
     * @param method HTTP メソッド
     * @param contentType リクエストの Content-Type。無い場合は null
     * @param queryString クエリ文字列。無い場合は null
     * @param body リクエストボディ。無い場合は null
     * @return 出現順のパラメータ
     */
    static Map<String, List<String>> parse(String method, String contentType, String queryString, byte[] body) {
        Map<String, List<String>> params = new LinkedHashMap<>();
        if (queryString != null && !queryString.isEmpty()) {
            parseParameterString(queryString, params);
        }
        if ("POST".equalsIgnoreCase(method) && body != null && body.length > 0) {
            String bodyContentType = contentType != null ? contentType.toLowerCase() : "";
            if (bodyContentType.contains(FORM)) {
                try {
                    parseParameterString(new String(body, StandardCharsets.UTF_8), params);
                } catch (RuntimeException e) {
                    log.warn("POSTボディのパラメータを読めませんでした");
                }
            }
        }
        return params;
    }

    private static void parseParameterString(String paramString, Map<String, List<String>> params) {
        if (paramString == null || paramString.isEmpty()) {
            return;
        }
        String[] pairs = paramString.split("&");
        for (String pair : pairs) {
            int idx = pair.indexOf('=');
            String key;
            String value;
            if (idx > 0) {
                key = urlDecode(pair.substring(0, idx));
                value = urlDecode(pair.substring(idx + 1));
            } else if (idx == 0) {
                continue;
            } else {
                key = urlDecode(pair);
                value = "";
            }
            params.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
        }
    }

    private static String urlDecode(String encoded) {
        try {
            return URLDecoder.decode(encoded, StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            log.warn("URLデコードに失敗しました");
            return encoded;
        }
    }
}
