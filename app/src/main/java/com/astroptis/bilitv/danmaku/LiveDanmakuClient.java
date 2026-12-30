package com.astroptis.bilitv.danmaku;

import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.HeaderInterceptor;
import com.astroptis.bilitv.net.Session;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.InflaterInputStream;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * 直播弹幕：接口 + 弹幕服务器长连接。
 *
 * B 站直播弹幕走自建 TCP/WebSocket 二进制协议，不是普通 HTTP 拉取：
 * 每个包 16 字节头（总长 / 头长 / 协议版本 / 操作码 / 序号）+ 正文。
 * 连上后先发 op=7 的认证包（带 token），之后服务端用 op=5 推消息，
 * 部分消息体是 zlib 压缩（protover=2），需要解压后再次按包解析。
 */
public final class LiveDanmakuClient {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int OP_HEARTBEAT = 2;
    private static final int OP_HEARTBEAT_REPLY = 3;
    private static final int OP_MESSAGE = 5;
    private static final int OP_AUTH = 7;
    private static final int OP_AUTH_REPLY = 8;

    public interface Listener {
        /** 收到一条普通弹幕。 */
        void onDanmaku(String text, int color);
        /** 连接状态变化（用于界面提示）。 */
        void onState(String state);
    }

    private final android.os.Handler handler = new android.os.Handler();
    private WebSocket socket;
    private Listener listener;
    private volatile boolean closed;
    private String hostPort = "";
    private long uid;
    private int received;

    /** 弹幕服务器地址与 token。 */
    public static final class DanmuInfo {
        public String token = "";
        public final List<String> hosts = new ArrayList<>();
    }

    /**
     * 拉取弹幕服务器地址和 token。
     *
     * 这个接口现在要求 WBI 签名（`w_rid`/`wts`）+ 直播域头，只带 cookie 会直接
     * 返回 -352 风控。另外 web 端会带 `web_location`，缺了也容易被判异常。
     */
    public static DanmuInfo danmuInfo(long roomId) throws IOException {
        HttpUrl url = HttpUrl.parse(
                "https://api.live.bilibili.com/xlive/web-room/v1/index/getDanmuInfo")
                .newBuilder()
                .addQueryParameter("id", String.valueOf(roomId))
                .addQueryParameter("type", "0")
                .addQueryParameter("web_location", "444.8")
                .build();
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_LIVE_WEB, "1")
                .header(HeaderInterceptor.MARK_WBI, "1")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code != 0) {
            throw new IOException("danmuinfo code=" + code
                    + " msg=" + (root.has("message") ? root.get("message") : ""));
        }
        DanmuInfo info = new DanmuInfo();
        JsonObject data = root.getAsJsonObject("data");
        if (data != null) {
            if (data.has("token")) info.token = data.get("token").getAsString();
            if (data.has("host_list") && data.get("host_list").isJsonArray()) {
                JsonArray hosts = data.getAsJsonArray("host_list");
                for (int i = 0; i < hosts.size(); i++) {
                    JsonObject h = hosts.get(i).getAsJsonObject();
                    String host = h.has("host") ? h.get("host").getAsString() : "";
                    int port = h.has("wss_port") ? h.get("wss_port").getAsInt() : 443;
                    if (!host.isEmpty()) info.hosts.add(host + ":" + port);
                }
            }
        }
        android.util.Log.i("BiliTV", "live danmuinfo hosts=" + info.hosts.size()
                + " token=" + (info.token.isEmpty() ? "empty" : info.token.length()));
        return info;
    }

    /** 直播发弹幕（自己的弹幕会通过长连接回推，不需要本地手动上屏）。 */
    public static com.astroptis.bilitv.api.TaskOutcome send(long roomId, String text)
            throws IOException {
        FormBody body = new FormBody.Builder()
                .add("roomid", String.valueOf(roomId))
                .add("msg", text)
                .add("color", "16777215")
                .add("fontsize", "25")
                .add("mode", "1")
                .add("bubble", "0")
                .add("rnd", String.valueOf(System.currentTimeMillis() / 1000))
                .add("csrf", Session.csrf() == null ? "" : Session.csrf())
                .add("csrf_token", Session.csrf() == null ? "" : Session.csrf())
                .add("plat", "2")
                .build();
        Request req = new Request.Builder()
                .url("https://api.live.bilibili.com/msg/send")
                .post(body)
                .header(HeaderInterceptor.MARK_LIVE_WEB, "1")
                .build();
        String resp;
        try (Response r = ApiClient.get().newCall(req).execute()) {
            resp = r.body().string();
        }
        JsonObject root = JsonParser.parseString(resp).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        String msg = root.has("message") ? root.get("message").getAsString() : "";
        android.util.Log.i("BiliTV", "live send danmaku room=" + roomId
                + " -> code=" + code + " " + msg);
        return com.astroptis.bilitv.api.TaskOutcome.of(code, msg);
    }

    /** 建立连接。失败会通过 onState 汇报。 */
    public void connect(final long roomId, final long uid, final DanmuInfo info, Listener l) {
        this.listener = l;
        this.uid = uid;
        if (info == null || info.hosts.isEmpty() || info.token.isEmpty()) {
            if (l != null) l.onState("弹幕服务器信息为空");
            return;
        }
        hostPort = info.hosts.get(0);
        String url = "wss://" + hostPort + "/sub";
        Request req = new Request.Builder().url(url).build();
        state("连接弹幕服务器…");
        socket = ApiClient.get().newWebSocket(req, new WebSocketListener() {
            @Override public void onOpen(WebSocket webSocket, Response response) {
                android.util.Log.i("BiliTV", "live danmu ws open " + hostPort);
                webSocket.send(authPacket(roomId, uid, info.token));
                handler.post(heartbeat);
            }

            @Override public void onMessage(WebSocket webSocket, ByteString bytes) {
                handlePacket(bytes.toByteArray());
            }

            @Override public void onMessage(WebSocket webSocket, String text) {
                // 协议上是二进制，纯文本少见；忽略即可
            }

            @Override public void onFailure(WebSocket webSocket, Throwable t, Response response) {
                android.util.Log.i("BiliTV", "live danmu ws failure: " + t);
                state("弹幕连接失败");
                stopHeartbeat();
            }

            @Override public void onClosed(WebSocket webSocket, int code, String reason) {
                android.util.Log.i("BiliTV", "live danmu ws closed " + code + " " + reason);
                stopHeartbeat();
            }
        });
    }

    public void close() {
        closed = true;
        stopHeartbeat();
        if (socket != null) {
            try {
                socket.close(1000, "bye");
            } catch (Exception ignored) {
            }
            socket = null;
        }
    }

    // ───────── 协议实现 ─────────

    private final Runnable heartbeat = new Runnable() {
        @Override public void run() {
            if (closed || socket == null) return;
            socket.send(ByteString.of(packet(OP_HEARTBEAT, new byte[0])));
            handler.postDelayed(this, 30000);
        }
    };

    private void stopHeartbeat() {
        handler.removeCallbacks(heartbeat);
    }

    private ByteString authPacket(long roomId, long uid, String token) {
        JsonObject o = new JsonObject();
        o.addProperty("uid", uid);
        o.addProperty("roomid", roomId);
        o.addProperty("protover", 2);
        o.addProperty("platform", "web");
        o.addProperty("type", 2);
        o.addProperty("key", token);
        return ByteString.of(packet(OP_AUTH, o.toString().getBytes(UTF8)));
    }

    /** 组包：16 字节头 + 正文。 */
    static byte[] packet(int op, byte[] body) {
        int total = 16 + body.length;
        ByteBuffer bb = ByteBuffer.allocate(total).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(total);
        bb.putShort((short) 16);
        bb.putShort((short) 1);
        bb.putInt(op);
        bb.putInt(1);
        bb.put(body);
        return bb.array();
    }

    private void handlePacket(byte[] data) {
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN);
        while (bb.remaining() >= 16) {
            int len = bb.getInt();
            short headerLen = bb.getShort();
            short ver = bb.getShort();
            int op = bb.getInt();
            bb.getInt();                       // 序号，用不到
            int bodyLen = len - headerLen;
            if (bodyLen <= 0 || bodyLen > bb.remaining()) break;
            byte[] body = new byte[bodyLen];
            bb.get(body);

            if (ver == 2) {
                // zlib 压缩包：解压后是若干个完整包，递归处理
                try {
                    handlePacket(inflate(body));
                } catch (Exception e) {
                    android.util.Log.i("BiliTV", "live danmu inflate failed: " + e);
                }
            } else if (op == OP_MESSAGE) {
                parseMessages(new String(body, UTF8));
            } else if (op == OP_AUTH_REPLY) {
                android.util.Log.i("BiliTV", "live danmu auth reply: " + new String(body, UTF8));
                state("弹幕已连接");
            } else if (op == OP_HEARTBEAT_REPLY) {
                // 人气值，忽略
            }
        }
    }

    private void parseMessages(String json) {
        try {
            // 一个包里可能是多行 JSON（每个 JSON 之间用换行分隔）
            String[] lines = json.split("\n");
            for (String line : lines) {
                String t = line.trim();
                if (t.isEmpty() || t.charAt(0) != '{') continue;
                JsonObject o = JsonParser.parseString(t).getAsJsonObject();
                String cmd = o.has("cmd") ? o.get("cmd").getAsString() : "";
                if (!cmd.startsWith("DANMU_MSG")) continue;
                JsonArray info = o.has("info") ? o.getAsJsonArray("info") : null;
                if (info == null || info.size() < 2) continue;
                String text = info.get(1).isJsonPrimitive()
                        ? info.get(1).getAsString() : "";
                int color = 0xFFFFFFFF;
                try {
                    JsonArray meta = info.get(0).getAsJsonArray();
                    if (meta.size() > 3 && meta.get(3).isJsonPrimitive()) {
                        color = 0xFF000000 | (meta.get(3).getAsInt() & 0xFFFFFF);
                    }
                } catch (Exception ignored) {
                }
                if (text.isEmpty()) continue;
                received++;
                if (received % 20 == 1) {
                    android.util.Log.i("BiliTV", "live danmaku recv=" + received
                            + " last=" + text);
                }
                final String ft = text;
                final int fc = color;
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (listener != null && !closed) listener.onDanmaku(ft, fc);
                    }
                });
            }
        } catch (Exception e) {
            android.util.Log.i("BiliTV", "live danmu parse failed: " + e);
        }
    }

    private static byte[] inflate(byte[] data) throws IOException {
        InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(data));
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, data.length * 4));
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toByteArray();
    }

    private void state(final String s) {
        if (listener == null) return;
        handler.post(new Runnable() {
            @Override public void run() {
                if (!closed) listener.onState(s);
            }
        });
    }
}
