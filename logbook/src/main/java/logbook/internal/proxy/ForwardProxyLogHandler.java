package logbook.internal.proxy;

import org.eclipse.jetty.http.HttpFields;
import org.eclipse.jetty.http.HttpURI;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.handler.EventsHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 平文 HTTP の転送完了を専用ロガーへ 1 件出す。
 * <p>
 * クエリ、ヘッダ、本文は出さない。PAC と CONNECT はこのハンドラに入らない。
 */
final class ForwardProxyLogHandler extends EventsHandler
{
    /** 開発用 logback で有効にするロガー名 */
    static final String LOGGER_NAME = "logbook.internal.proxy.ForwardLog";

    private static final Logger log = LoggerFactory.getLogger(LOGGER_NAME);

    ForwardProxyLogHandler(Handler handler)
    {
        super(handler);
    }

    @Override
    protected void onComplete(Request request, int status, HttpFields headers, Throwable failure)
    {
        HttpURI uri = request.getHttpURI();
        String host = uri.getHost() == null ? "" : uri.getHost();
        if (status <= 0)
        {
            log.debug("平文HTTP転送: {} {} 未完了", request.getMethod(), host);
            return;
        }
        log.debug("平文HTTP転送: {} {} {}", request.getMethod(), host, status);
    }
}
