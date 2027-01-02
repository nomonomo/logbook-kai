package logbook.internal.proxy;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.http.HttpMethod;
import org.eclipse.jetty.http.HttpStatus;
import org.eclipse.jetty.http.HttpURI;
import org.eclipse.jetty.io.Content;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.util.Callback;
import org.eclipse.jetty.util.URIUtil;

import logbook.plugin.PluginServices;

/**
 * 自プロキシ宛ての {@code /proxy.pac} を返す。
 * <p>
 * 他の宛先の同じパスは子ハンドラへ転送する。
 */
final class ProxyPacHandler extends Handler.Wrapper
{
    private static final String PAC_PATH = "/proxy.pac";

    private static final String CONTENT_TYPE = "application/x-ns-proxy-autoconfig";

    private static final String ALLOW = "GET, HEAD, OPTIONS";

    private static final String PLACEHOLDER_PORT = "{port}";

    private String template;

    ProxyPacHandler(Handler handler)
    {
        super(handler);
    }

    @Override
    protected void doStart() throws Exception
    {
        this.template = loadTemplate();
        super.doStart();
    }

    @Override
    public boolean handle(Request request, Response response, Callback callback) throws Exception
    {
        if (!(request.getConnectionMetaData().getLocalSocketAddress() instanceof InetSocketAddress local)
                || !isOwnPac(request.getHttpURI(), local))
        {
            return super.handle(request, response, callback);
        }
        // 応答後に未読ボディが残ると接続が止まる
        Content.Source.consumeAll(request);
        String method = request.getMethod();
        if (HttpMethod.GET.is(method) || HttpMethod.HEAD.is(method))
        {
            writePac(response, callback, HttpMethod.HEAD.is(method), local.getPort());
            return true;
        }
        if (HttpMethod.OPTIONS.is(method))
        {
            response.setStatus(HttpStatus.OK_200);
            response.getHeaders().put(HttpHeader.ALLOW, ALLOW);
            callback.succeeded();
            return true;
        }
        response.setStatus(HttpStatus.METHOD_NOT_ALLOWED_405);
        response.getHeaders().put(HttpHeader.ALLOW, ALLOW);
        callback.succeeded();
        return true;
    }

    private void writePac(Response response, Callback callback, boolean head, int port)
    {
        byte[] body = this.template.replace(PLACEHOLDER_PORT, String.valueOf(port))
                .getBytes(StandardCharsets.UTF_8);
        response.setStatus(HttpStatus.OK_200);
        response.getHeaders().put(HttpHeader.CONTENT_TYPE, CONTENT_TYPE);
        response.getHeaders().put(HttpHeader.CONTENT_LENGTH, body.length);
        if (head)
        {
            callback.succeeded();
            return;
        }
        response.write(true, ByteBuffer.wrap(body), callback);
    }

    private static boolean isOwnPac(HttpURI uri, InetSocketAddress local)
    {
        String path = uri.getCanonicalPath();
        if (path == null)
        {
            path = uri.getPath();
        }
        if (!PAC_PATH.equals(path))
        {
            return false;
        }
        int port = uri.getPort();
        if (port < 0)
        {
            port = URIUtil.getDefaultPortForScheme(uri.getScheme());
        }
        // 設定変更後も、稼働中のコネクタが実際に受け付けたポートに合わせる。
        return port == local.getPort() && isOwnHost(uri.getHost(), local.getAddress());
    }

    private static boolean isOwnHost(String host, InetAddress local)
    {
        if ("localhost".equalsIgnoreCase(host))
        {
            return true;
        }
        // インターフェースを指定した IPv6 アドレスは、従来どおり対象外とする。
        if (host == null || host.indexOf('%') >= 0)
        {
            return false;
        }
        try
        {
            // 数値 IP だけを解釈し、ホスト名は DNS に問い合わせない。
            InetAddress literal = InetAddress.ofLiteral(host);
            return literal.isLoopbackAddress() || literal.equals(local);
        }
        catch (IllegalArgumentException e)
        {
            return false;
        }
    }

    private static String loadTemplate() throws IOException
    {
        try (InputStream in = PluginServices.getResourceAsStream("logbook/proxy.pac"))
        {
            if (in == null)
            {
                throw new IOException("リソース 'logbook/proxy.pac' が見つかりません");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
