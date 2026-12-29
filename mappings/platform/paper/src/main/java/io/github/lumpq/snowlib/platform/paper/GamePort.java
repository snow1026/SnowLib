package io.github.lumpq.snowlib.platform.paper;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.kyori.adventure.key.Key;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;

/** 게임 포트에 들어온 연결이 HTTP 요청이면 파일을 돌려줌. Minecraft의 첫 바이트들은 길이와 0이라 GET이나 HEAD와 겹치지 않음 */
final class GamePort {
    private static final Key KEY = Key.key("snowlib", "http");
    private static final int MAX_REQUEST = 8192;

    private static volatile Function<String, byte[]> files;

    private GamePort() {}

    static synchronized boolean serve(Function<String, byte[]> source) throws ReflectiveOperationException {
        // API에 없는 Paper의 클래스
        Class<?> holder = Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder"), listener = Class.forName("io.papermc.paper.network.ChannelInitializeListener");
        files = source;
        holder.getMethod("removeListener", Key.class).invoke(null, KEY);
        if (source == null) return true;
        Object hook = Proxy.newProxyInstance(GamePort.class.getClassLoader(), new Class<?>[] {listener}, (proxy, method, args) -> switch (method.getName()) {
            case "afterInitChannel" -> {
                ((Channel) args[0]).pipeline().addFirst("snowlib_http", new Handler());
                yield null;
            }
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            default -> "SnowLib HTTP";
        });
        holder.getMethod("addListener", Key.class, listener).invoke(null, KEY, hook);
        return true;
    }

    private static final class Handler extends ChannelInboundHandlerAdapter {
        private ByteBuf request; // 아직 다 받지 못한 요청
        private boolean http;
        private boolean answered;

        @Override
        public void channelRead(ChannelHandlerContext context, Object message) {
            if (!(message instanceof ByteBuf data)) {
                context.fireChannelRead(message);
                return;
            }
            if (answered) {
                data.release();
                return;
            }
            request = request == null ? data : Unpooled.wrappedBuffer(request, data);
            if (!http) {
                String start = request.toString(request.readerIndex(), Math.min(4, request.readableBytes()), StandardCharsets.ISO_8859_1);
                if (start.length() < 4 && ("GET ".startsWith(start) || "HEAD".startsWith(start))) return;
                if (!start.equals("GET ") && !start.equals("HEAD")) { // 게임의 연결
                    ByteBuf all = request;
                    request = null;
                    context.pipeline().remove(this);
                    context.fireChannelRead(all);
                    return;
                }
                http = true;
            }
            String text = request.toString(StandardCharsets.ISO_8859_1);
            if (text.contains("\r\n\r\n") || text.length() > MAX_REQUEST) answer(context, text);
        }

        private void answer(ChannelHandlerContext context, String text) {
            answered = true;
            drop();
            if (context.pipeline().get("timeout") != null) context.pipeline().remove("timeout"); // 느린 연결이 받는 도중에 끊기지 않게 함
            String[] line = text.substring(0, Math.max(0, text.indexOf('\r'))).split(" ");
            Function<String, byte[]> source = files;
            byte[] data = source == null || line.length < 2 ? null : source.apply(line[1]);
            String head = data == null ? "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    : "HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Length: " + data.length + "\r\nConnection: close\r\n\r\n";
            ByteBuf bytes = Unpooled.copiedBuffer(head, StandardCharsets.ISO_8859_1);
            context.writeAndFlush(data == null || line[0].equals("HEAD") ? bytes : Unpooled.wrappedBuffer(bytes, Unpooled.wrappedBuffer(data))).addListener(ChannelFutureListener.CLOSE);
        }

        private void drop() {
            if (request != null) request.release();
            request = null;
        }

        @Override
        public void channelInactive(ChannelHandlerContext context) {
            drop();
            context.fireChannelInactive();
        }
    }
}
