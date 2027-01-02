package logbook.internal.proxy;

import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.HttpProxy;
import org.eclipse.jetty.proxy.ProxyHandler;

import logbook.bean.AppConfig;

/**
 * 平文 HTTP の転送専用。
 * <p>
 * リクエストとレスポンスの解析、{@code ContentListenerSpi} の呼び出しは行わない。
 * 解析は {@link ReverseConnectHandler} だけが行う。
 */
final class ForwardProxyHandler extends ProxyHandler.Forward
{
    @Override
    protected void configureHttpClient(HttpClient httpClient)
    {
        super.configureHttpClient(httpClient);
        AppConfig config = AppConfig.get();
        if (config.isUseProxy())
        {
            httpClient.getProxyConfiguration().addProxy(
                    new HttpProxy(config.getProxyHost(), config.getProxyPort()));
        }
    }
}
