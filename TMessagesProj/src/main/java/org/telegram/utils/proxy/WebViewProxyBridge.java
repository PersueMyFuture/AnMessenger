package org.telegram.utils.proxy;

import android.net.Uri;
import android.text.TextUtils;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Local HTTP CONNECT proxy that forwards WebView traffic through the app's active
 * SOCKS5 or WEB proxy. WebView cannot speak the app's native proxy protocols directly,
 * so we expose a loopback HTTP proxy and point AndroidX WebKit at it.
 */
public final class WebViewProxyBridge {
    private static ServerSocket serverSocket;
    private static Thread acceptThread;
    private static volatile boolean running;

    private static volatile String upstreamHost = "";
    private static volatile int upstreamPort;
    private static volatile String upstreamUser = "";
    private static volatile String upstreamPass = "";
    private static volatile boolean upstreamWeb;

    private WebViewProxyBridge() {}

    public static synchronized void update(boolean enabled, ProxySettings settings) {
        if (!enabled || settings == null || !settings.isValid()) {
            stopAndClear();
            return;
        }
        if (settings.getType() != ProxySettings.Type.SOCKS5) {
            // MTProto/WEB proxies only carry the Telegram protocol; arbitrary WebView TCP cannot use them.
            stopAndClear();
            return;
        }
        synchronized (WebViewProxyBridge.class) {
            upstreamUser = "";
            upstreamPass = "";
            upstreamWeb = false;
            upstreamHost = settings.getAddress();
            upstreamPort = settings.getPort();
            upstreamUser = settings.getUser();
            upstreamPass = settings.getPassword();
            try {
                if (serverSocket == null || serverSocket.isClosed()) {
                    serverSocket = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
                    running = true;
                    acceptThread = new Thread(WebViewProxyBridge::acceptLoop, "WebViewProxyBridge");
                    acceptThread.setDaemon(true);
                    acceptThread.start();
                }
                int localPort = serverSocket.getLocalPort();
                applyProxy(localPort);
            } catch (Throwable e) {
                FileLog.e(e);
                stopInternal();
                applyProxy(0);
            }
        }
    }

    public static synchronized void stop() {
        stopInternal();
        applyProxy(0);
    }

    private static void stopAndClear() {
        stopInternal();
        applyProxy(0);
    }

    private static void stopInternal() {
        running = false;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Throwable ignore) {}
        serverSocket = null;
        upstreamHost = "";
        upstreamPort = 0;
        upstreamUser = "";
        upstreamPass = "";
    }

    private static void applyProxy(int port) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                    return;
                }
                ProxyController controller = ProxyController.getInstance();
                if (port > 0) {
                    ProxyConfig.Builder builder = new ProxyConfig.Builder()
                            .addProxyRule("127.0.0.1:" + port)
                            .addBypassRule("localhost")
                            .addBypassRule("127.0.0.1")
                            .addBypassRule("<local>");
                    controller.setProxyOverride(builder.build(), Runnable::run, () -> {});
                } else {
                    controller.clearProxyOverride(Runnable::run, () -> {});
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    private static void acceptLoop() {
        while (running) {
            try {
                Socket client = serverSocket.accept();
                Thread t = new Thread(() -> handleClient(client), "WebViewProxyClient");
                t.setDaemon(true);
                t.start();
            } catch (Throwable e) {
                if (running) {
                    FileLog.e(e);
                }
                return;
            }
        }
    }

    private static void handleClient(Socket client) {
        Socket upstream = null;
        try {
            client.setTcpNoDelay(true);
            InputStream in = client.getInputStream();
            OutputStream out = client.getOutputStream();
            byte[] head = readHeader(in);
            if (head == null) return;
            String text = new String(head, StandardCharsets.ISO_8859_1);
            int lineEnd = text.indexOf("\r\n");
            String requestLine = lineEnd < 0 ? text : text.substring(0, lineEnd);
            String[] parts = requestLine.split(" ");
            if (parts.length < 3) return;
            String method = parts[0];
            String target = parts[1];
            if ("CONNECT".equalsIgnoreCase(method)) {
                String[] hp = splitHostPort(target, 443);
                int port = Integer.parseInt(hp[1]);
                upstream = openUpstream(hp[0], port);
                if (upstream == null) {
                    out.write("HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                    out.flush();
                    return;
                }
                out.write("HTTP/1.1 200 Connection Established\r\nProxy-Agent: Telegram\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
                relay(in, out, upstream);
                return;
            }
            String host = null;
            int port = 80;
            String path = target;
            if (target.regionMatches(true, 0, "http://", 0, 7) || target.regionMatches(true, 0, "https://", 0, 8)) {
                Uri uri = Uri.parse(target);
                host = uri.getHost();
                port = uri.getPort() > 0 ? uri.getPort() : (target.regionMatches(true, 0, "https://", 0, 8) ? 443 : 80);
                path = uri.getEncodedPath();
                if (TextUtils.isEmpty(path)) path = "/";
                if (uri.getEncodedQuery() != null) path += "?" + uri.getEncodedQuery();
            } else {
                int hostIdx = text.toLowerCase(Locale.US).indexOf("\r\nhost:");
                if (hostIdx >= 0) {
                    int startIdx = hostIdx + 7;
                    int endIdx = text.indexOf("\r\n", startIdx);
                    String hostHeader = (endIdx < 0 ? text.substring(startIdx) : text.substring(startIdx, endIdx)).trim();
                    String[] hp = splitHostPort(hostHeader, 80);
                    host = hp[0];
                    port = Integer.parseInt(hp[1]);
                }
            }
            if (TextUtils.isEmpty(host)) {
                out.write("HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
                return;
            }
            upstream = openUpstream(host, port);
            if (upstream == null) {
                out.write("HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
                return;
            }
            String first = method + " " + path + " " + parts[2] + "\r\n";
            String rest = text.substring(lineEnd + 2);
            OutputStream upOut = upstream.getOutputStream();
            upOut.write((first + rest).getBytes(StandardCharsets.ISO_8859_1));
            upOut.flush();
            relay(in, out, upstream);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            close(client);
            close(upstream);
        }
    }

    private static void relay(InputStream clientIn, OutputStream clientOut, Socket upstream) throws IOException {
        InputStream upIn = upstream.getInputStream();
        OutputStream upOut = upstream.getOutputStream();
        Thread writer = new Thread(() -> pump(clientIn, upOut, upstream), "WebViewProxyUp");
        writer.setDaemon(true);
        writer.start();
        pump(upIn, clientOut, upstream);
    }

    private static void pump(InputStream in, OutputStream out, Socket peer) {
        try {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                out.flush();
            }
        } catch (Throwable ignore) {
        } finally {
            close(peer);
        }
    }

    private static byte[] readHeader(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        int state = 0;
        int b;
        while ((b = in.read()) != -1) {
            bos.write(b);
            if (b == '\r') {
                state = (state == 1 || state == 3) ? state + 1 : 1;
            } else if (b == '\n') {
                state = (state == 2 || state == 4) ? state + 1 : 0;
                if (state == 5) break;
            } else {
                state = 0;
            }
            if (bos.size() > 128 * 1024) return null;
        }
        return bos.size() == 0 ? null : bos.toByteArray();
    }

    private static String[] splitHostPort(String value, int defaultPort) {
        value = value.trim();
        String host = value;
        int port = defaultPort;
        if (value.startsWith("[")) {
            int end = value.indexOf(']');
            if (end > 0) {
                host = value.substring(1, end);
                if (value.length() > end + 2 && value.charAt(end + 1) == ':') {
                    try { port = Integer.parseInt(value.substring(end + 2)); } catch (Throwable ignore) {}
                }
            }
        } else {
            int idx = value.lastIndexOf(':');
            if (idx > 0 && value.indexOf(':') == idx) {
                host = value.substring(0, idx);
                try { port = Integer.parseInt(value.substring(idx + 1)); } catch (Throwable ignore) {}
            }
        }
        return new String[]{host, String.valueOf(port)};
    }

    private static Socket openUpstream(String host, int port) {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(upstreamHost, upstreamPort), 10000);
            socket.setTcpNoDelay(true);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();
            boolean auth = !TextUtils.isEmpty(upstreamUser) || !TextUtils.isEmpty(upstreamPass);
            if (auth) out.write(new byte[]{5, 2, 0, 2}); else out.write(new byte[]{5, 1, 0});
            out.flush();
            int ver = in.read();
            int method = in.read();
            if (ver != 5) throw new IOException("SOCKS5 version " + ver);
            if (method == 2) {
                if (!auth) throw new IOException("SOCKS5 auth required");
                byte[] u = upstreamUser == null ? new byte[0] : upstreamUser.getBytes(StandardCharsets.UTF_8);
                byte[] p = upstreamPass == null ? new byte[0] : upstreamPass.getBytes(StandardCharsets.UTF_8);
                out.write(new byte[]{1, (byte) u.length});
                out.write(u);
                out.write((byte) p.length);
                out.write(p);
                out.flush();
                int av = in.read();
                int ar = in.read();
                if (av != 1 || ar != 0) throw new IOException("SOCKS5 auth failed");
            } else if (method != 0) {
                throw new IOException("SOCKS5 method " + method);
            }
            // CONNECT request
            out.write(new byte[]{5, 1, 0});
            if (host.matches("[0-9.]+")) {
                String[] parts = host.split("\\.");
                out.write(1);
                if (parts.length == 4) {
                    for (String p : parts) out.write(Integer.parseInt(p) & 0xff);
                } else {
                    out.write(new byte[]{0, 0, 0, 0});
                }
            } else if (host.indexOf(':') >= 0) {
                InetAddress addr = InetAddress.getByName(host);
                out.write(4);
                out.write(addr.getAddress());
            } else {
                byte[] h = host.getBytes(StandardCharsets.UTF_8);
                if (h.length > 255) throw new IOException("host too long");
                out.write(3);
                out.write((byte) h.length);
                out.write(h);
            }
            out.write((port >> 8) & 0xff);
            out.write(port & 0xff);
            out.flush();
            int rv = in.read();
            int rep = in.read();
            int rsv = in.read();
            int atyp = in.read();
            if (rv != 5 || rep != 0) throw new IOException("SOCKS5 connect failed " + rep);
            if (atyp == 1) {
                skip(in, 4 + 2);
            } else if (atyp == 4) {
                skip(in, 16 + 2);
            } else if (atyp == 3) {
                int len = in.read();
                skip(in, len + 2);
            } else {
                throw new IOException("SOCKS5 atyp " + atyp);
            }
            return socket;
        } catch (Throwable e) {
            close(socket);
            FileLog.e(e);
            return null;
        }
    }

    private static void skip(InputStream in, int n) throws IOException {
        for (int i = 0; i < n; i++) {
            if (in.read() < 0) throw new IOException("EOF");
        }
    }

    private static void close(Socket socket) {
        if (socket != null) {
            try { socket.close(); } catch (Throwable ignore) {}
        }
    }
}
