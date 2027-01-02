package logbook.capture;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * JSONL のボディ文字列をバイト列へ戻す。
 * <p>
 * {@code utf8} は原文、{@code base64} は標準 Base64。エンコーディングが無いときは UTF-8 とみなす。
 * </p>
 */
public final class ApiCaptureEncoding {

    /** テキスト原文。 */
    public static final String UTF8 = "utf8";

    /** 標準 Base64（改行なし）。 */
    public static final String BASE64 = "base64";

    private ApiCaptureEncoding() {
    }

    /**
     * エンコーディングに従ってボディを戻す。空や null は空配列。
     *
     * @param content JSONL の request または response
     * @param encoding {@code utf8} / {@code base64}。無い場合は null
     * @return ボディのバイト列
     */
    public static byte[] decode(String content, String encoding) {
        if (content == null || content.isEmpty()) {
            return new byte[0];
        }
        if (BASE64.equalsIgnoreCase(encoding)) {
            return Base64.getDecoder().decode(content);
        }
        return content.getBytes(StandardCharsets.UTF_8);
    }
}
