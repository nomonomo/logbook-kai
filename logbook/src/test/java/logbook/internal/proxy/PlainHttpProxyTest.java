package logbook.internal.proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import org.eclipse.jetty.io.Content;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.util.Callback;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import logbook.bean.AppConfig;

/**
 * 平文 HTTP で自前の分岐だけを確認する。
 * <p>
 * CONNECT、圧縮、リダイレクトは Jetty の既定であり、ここでは起動しない。
 */
@Timeout(20)
class PlainHttpProxyTest
{
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

    private AppConfig config;
    private boolean previousUseProxy;
    private String previousProxyHost;
    private int previousProxyPort;
    private int previousListenPort;

    @BeforeEach
    void saveConfig()
    {
        this.config = AppConfig.get();
        this.previousUseProxy = this.config.isUseProxy();
        this.previousProxyHost = this.config.getProxyHost();
        this.previousProxyPort = this.config.getProxyPort();
        this.previousListenPort = this.config.getListenPort();
        this.config.setUseProxy(false);
        // PAC が設定上のポートではなく、実際の待受ポートを使うことを確認する。
        this.config.setListenPort(0);
    }

    @AfterEach
    void restoreConfig()
    {
        this.config.setUseProxy(this.previousUseProxy);
        this.config.setProxyHost(this.previousProxyHost);
        this.config.setProxyPort(this.previousProxyPort);
        this.config.setListenPort(this.previousListenPort);
    }

    @Test
    void ownPacAndDirectForward() throws Exception
    {
        Logger logger = (Logger) LoggerFactory.getLogger(ForwardProxyLogHandler.LOGGER_NAME);
        Level previousLevel = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        try (LoopbackServer origin = new LoopbackServer(new MarkerHandler("origin-pac"));
                LoopbackServer proxy = proxyServer();
                HttpClient direct = client(HttpClient.Builder.NO_PROXY);
                HttpClient viaProxy = client(ProxySelector.of(new InetSocketAddress("127.0.0.1", proxy.port()))))
        {
            int proxyPort = proxy.port();
            // ブラウザが PAC URL を直接開く経路。
            HttpResponse<byte[]> pac = send(direct, "GET",
                    "http://127.0.0.1:" + proxyPort + "/proxy.pac", null);
            assertEquals(200, pac.statusCode());
            assertEquals("application/x-ns-proxy-autoconfig", header(pac, "Content-Type"));
            String pacBody = text(pac);
            assertTrue(pacBody.contains("PROXY 127.0.0.1:" + proxyPort));

            HttpResponse<byte[]> ipv6 = send(viaProxy, "GET",
                    "http://[::1]:" + proxyPort + "/proxy.pac", null);
            assertEquals(pacBody, text(ipv6));

            HttpResponse<byte[]> head = send(viaProxy, "HEAD",
                    "http://localhost:" + proxyPort + "/proxy.pac?v=1", null);
            assertEquals(200, head.statusCode());
            assertEquals(0, head.body().length);
            assertEquals(header(pac, "Content-Type"), header(head, "Content-Type"));
            assertEquals(pac.body().length, Long.parseLong(header(head, "Content-Length")));

            HttpResponse<byte[]> options = send(direct, "OPTIONS",
                    "http://127.0.0.1:" + proxyPort + "/proxy.pac", null);
            assertEquals(200, options.statusCode());
            assertEquals("GET, HEAD, OPTIONS", header(options, "Allow"));

            HttpResponse<byte[]> rejected = send(direct, "POST",
                    "http://127.0.0.1:" + proxyPort + "/proxy.pac", "nope");
            assertEquals(405, rejected.statusCode());
            assertEquals("GET, HEAD, OPTIONS", header(rejected, "Allow"));
            assertTrue(messages(logs).isEmpty());

            HttpResponse<byte[]> forwarded = send(viaProxy, "POST",
                    "http://127.0.0.1:" + origin.port() + "/proxy.pac?secret=1", "hello");
            assertEquals(200, forwarded.statusCode());
            assertEquals("hello", text(forwarded));
            List<String> forwardedLogs = messages(logs);
            assertTrue(forwardedLogs.contains("平文HTTP転送: POST 127.0.0.1 200"));
            assertTrue(forwardedLogs.stream().noneMatch(line -> line.contains("secret")));
        }
        finally
        {
            logger.detachAppender(logs);
            logger.setLevel(previousLevel);
        }
    }

    @Test
    void otherHostOnSamePortUsesConfiguredUpstream() throws Exception
    {
        try (LoopbackServer upstream = new LoopbackServer(new MarkerHandler("upstream-pac")))
        {
            this.config.setUseProxy(true);
            this.config.setProxyHost("127.0.0.1");
            this.config.setProxyPort(upstream.port());
            try (LoopbackServer proxy = proxyServer();
                    HttpClient client = client(ProxySelector.of(new InetSocketAddress("127.0.0.1", proxy.port()))))
            {
                // ホスト名は解決せず、設定済みの上流プロキシへ渡す。
                HttpResponse<byte[]> response = send(client, "GET",
                        "http://other.test:" + proxy.port() + "/proxy.pac", null);
                assertEquals(200, response.statusCode());
                assertEquals("upstream-pac", text(response));
            }
        }
    }

    private static HttpClient client(ProxySelector proxy)
    {
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .proxy(proxy)
                .connectTimeout(REQUEST_TIMEOUT)
                .build();
    }

    private static HttpResponse<byte[]> send(HttpClient client, String method, String uri, String body)
            throws Exception
    {
        HttpRequest.BodyPublisher publisher = body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body);
        HttpRequest request = HttpRequest.newBuilder(URI.create(uri))
                .timeout(REQUEST_TIMEOUT)
                .method(method, publisher)
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private static String header(HttpResponse<?> response, String name)
    {
        return response.headers().firstValue(name).orElseThrow();
    }

    private static String text(HttpResponse<byte[]> response)
    {
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    private static List<String> messages(ListAppender<ILoggingEvent> logs)
    {
        return logs.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static LoopbackServer proxyServer() throws Exception
    {
        ForwardProxyHandler forward = new ForwardProxyHandler();
        return new LoopbackServer(new ProxyPacHandler(new ForwardProxyLogHandler(forward)));
    }

    private static final class LoopbackServer implements AutoCloseable
    {
        private final Server server;

        private LoopbackServer(Handler handler) throws Exception
        {
            this.server = new Server();
            ServerConnector connector = new ServerConnector(this.server);
            connector.setHost("127.0.0.1");
            connector.setPort(0);
            this.server.addConnector(connector);
            this.server.setHandler(handler);
            try
            {
                this.server.start();
            }
            catch (Exception e)
            {
                try
                {
                    this.server.stop();
                }
                catch (Exception stopFailure)
                {
                    e.addSuppressed(stopFailure);
                }
                throw e;
            }
        }

        private int port()
        {
            return ((ServerConnector) this.server.getConnectors()[0]).getLocalPort();
        }

        @Override
        public void close()
        {
            try
            {
                this.server.stop();
            }
            catch (Exception e)
            {
                throw new IllegalStateException(e);
            }
        }
    }

    private static final class MarkerHandler extends Handler.Abstract
    {
        private final String marker;

        private MarkerHandler(String marker)
        {
            this.marker = marker;
        }

        @Override
        public boolean handle(Request request, Response response, Callback callback) throws Exception
        {
            ByteBuffer body = Content.Source.asByteBuffer(request);
            String path = request.getHttpURI().getCanonicalPath();
            if (!"/proxy.pac".equals(path))
            {
                response.setStatus(404);
                callback.succeeded();
                return true;
            }
            response.setStatus(200);
            if (body.hasRemaining())
            {
                response.write(true, body, callback);
            }
            else
            {
                response.write(true, ByteBuffer.wrap(this.marker.getBytes(StandardCharsets.US_ASCII)), callback);
            }
            return true;
        }
    }
}
