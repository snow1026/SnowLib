package io.github.lumpq.snowlib.core.network;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/** 필요한 명령만 쓰는 작은 Redis 클라이언트(RESP2). 명령을 보내는 연결 하나와 알림을 받는 연결 하나를 가짐 */
final class Redis implements AutoCloseable {
    private static final int TIMEOUT = 3000;
    private static final int SILENCE = 10_000; // 이 서버가 2초마다 보내는 알림도 돌아오지 않으면 끊어진 것으로 봄
    private static final int LIMIT = 64 << 20; // 잘못된 길이를 믿고 메모리를 잡지 않게 함

    /** @param user, password 쓰지 않으면 빈 글 */
    record Address(String host, int port, String user, String password, int database, boolean ssl) {}

    /** Redis가 명령을 거절함. 연결은 그대로 쓸 수 있음 */
    static final class RedisException extends IOException {
        RedisException(String message) { super(message); }
    }

    /** 알림을 받는 스레드에서 호출됨 */
    interface Listener {
        void message(String text);

        /** @param error 끊어진 이유. 연결되었거나 닫는 중이면 null */
        void state(boolean up, IOException error);
    }

    private static final class Link implements AutoCloseable {
        private final Socket socket;
        private final InputStream in;
        private final OutputStream out;

        Link(Address address) throws IOException {
            Socket plain = new Socket();
            try {
                plain.connect(new InetSocketAddress(address.host(), address.port()), TIMEOUT);
                plain.setTcpNoDelay(true);
                plain.setSoTimeout(TIMEOUT);
                if (address.ssl()) {
                    SSLSocket secure = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(plain, address.host(), address.port(), true);
                    SSLParameters parameters = secure.getSSLParameters();
                    parameters.setEndpointIdentificationAlgorithm("HTTPS"); // 인증서의 이름까지 확인
                    secure.setSSLParameters(parameters);
                    secure.startHandshake();
                    socket = secure;
                } else {
                    socket = plain;
                }
                in = new BufferedInputStream(socket.getInputStream());
                out = new BufferedOutputStream(socket.getOutputStream());
                if (!address.password().isEmpty()) {
                    if (address.user().isEmpty()) call("AUTH", address.password());
                    else call("AUTH", address.user(), address.password());
                }
                if (address.database() != 0) call("SELECT", String.valueOf(address.database()));
            } catch (IOException | RuntimeException e) {
                plain.close();
                throw e;
            }
        }

        Object call(String... words) throws IOException {
            send(words);
            return read();
        }

        void send(String... words) throws IOException {
            out.write(("*" + words.length + "\r\n").getBytes(StandardCharsets.US_ASCII));
            for (String word : words) {
                byte[] bytes = word.getBytes(StandardCharsets.UTF_8);
                out.write(("$" + bytes.length + "\r\n").getBytes(StandardCharsets.US_ASCII));
                out.write(bytes);
                out.write('\r');
                out.write('\n');
            }
            out.flush();
        }

        /** String, Long, List 또는 null */
        Object read() throws IOException {
            int kind = in.read();
            if (kind < 0) throw new EOFException("Redis가 연결을 끊었습니다.");
            String line = line();
            return switch (kind) {
                case '+' -> line;
                case '-' -> throw new RedisException(line);
                case ':' -> Long.parseLong(line);
                case '$' -> {
                    int length = length(line);
                    if (length < 0) yield null;
                    byte[] bytes = in.readNBytes(length);
                    if (bytes.length < length || in.read() != '\r' || in.read() != '\n') throw new EOFException("Redis의 답이 중간에 끊겼습니다.");
                    yield new String(bytes, StandardCharsets.UTF_8);
                }
                case '*' -> {
                    int length = length(line);
                    if (length < 0) yield null;
                    List<Object> list = new ArrayList<>(Math.min(length, 1024));
                    for (int i = 0; i < length; i++) list.add(read());
                    yield list;
                }
                default -> throw new IOException("Redis가 아닌 곳에 연결했습니다. host와 port를 확인하세요.");
            };
        }

        private static int length(String line) throws IOException {
            int length = Integer.parseInt(line);
            if (length > LIMIT) throw new IOException("Redis의 답이 너무 큽니다: " + length);
            return length;
        }

        private String line() throws IOException {
            StringBuilder text = new StringBuilder();
            for (int next = in.read(); next != '\r'; next = in.read()) {
                if (next < 0) throw new EOFException("Redis가 연결을 끊었습니다.");
                if (text.length() > 64 * 1024) throw new IOException("Redis의 답이 너무 큽니다.");
                text.append((char) next);
            }
            in.read();
            return text.toString();
        }

        @Override
        public void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
                // 이미 끊어진 연결
            }
        }
    }

    private final Address address;
    private final String[] channels;
    private final Listener listener;
    private final ExecutorService commands = Executors.newSingleThreadExecutor(task -> thread(task, "SnowLibrary Redis"));
    private final Thread subscriber;
    private volatile Link reading;
    private volatile boolean closed;
    private Link writing; // commands 스레드에서만 씀
    private long retryAt;

    Redis(Address address, List<String> channels, Listener listener) {
        this.address = address;
        this.channels = channels.toArray(String[]::new);
        this.listener = listener;
        this.subscriber = thread(this::listen, "SnowLibrary Redis 알림");
        subscriber.start();
    }

    private static Thread thread(Runnable task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        return thread;
    }

    // ---- 명령 ----
    /** 보낸 순서대로 실행함 */
    CompletableFuture<Object> call(String... words) {
        CompletableFuture<Object> result = new CompletableFuture<>();
        try {
            commands.execute(() -> {
                try {
                    if (writing == null) {
                        if (System.nanoTime() < retryAt) throw new IOException("Redis에 연결할 수 없습니다.");
                        try {
                            writing = new Link(address);
                        } catch (IOException e) { // 쌓인 명령마다 3초씩 기다리지 않게 함
                            retryAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
                            throw e;
                        }
                    }
                    result.complete(writing.call(words));
                } catch (Throwable e) {
                    if (!(e instanceof RedisException) && writing != null) {
                        writing.close();
                        writing = null;
                    }
                    result.completeExceptionally(e);
                }
            });
        } catch (RejectedExecutionException e) {
            result.completeExceptionally(new IOException("이미 닫힌 연결입니다."));
        }
        return result;
    }

    /** 다른 명령이 끼어들지 못하는 Lua 스크립트 */
    CompletableFuture<Object> script(String script, List<String> keys, String... args) {
        List<String> words = new ArrayList<>(List.of("EVAL", script, String.valueOf(keys.size())));
        words.addAll(keys);
        words.addAll(List.of(args));
        return call(words.toArray(String[]::new));
    }

    // ---- 알림 ----
    private void listen() {
        long wait = 1000;
        while (!closed) {
            boolean up = false;
            IOException reason = null;
            try (Link link = new Link(address)) {
                reading = link;
                String[] words = new String[channels.length + 1];
                words[0] = "SUBSCRIBE";
                System.arraycopy(channels, 0, words, 1, channels.length);
                link.send(words);
                for (int i = 0; i < channels.length; i++) link.read();
                link.socket.setSoTimeout(SILENCE);
                up = true;
                wait = 1000;
                listener.state(true, null);
                while (!closed) if (link.read() instanceof List<?> part && part.size() == 3 && "message".equals(part.get(0))) listener.message((String) part.get(2));
            } catch (IOException e) {
                reason = e;
            } catch (RuntimeException e) {
                reason = new IOException("Redis의 답을 읽을 수 없습니다.", e);
            }
            if (closed) return;
            listener.state(false, reason);
            try {
                Thread.sleep(up ? 200 : wait); // 잘 되다가 끊어졌으면 바로 다시 연결
            } catch (InterruptedException e) {
                return;
            }
            wait = Math.min(wait * 2, 15_000);
        }
    }

    @Override
    public void close() {
        closed = true;
        subscriber.interrupt();
        Link link = reading;
        if (link != null) link.close();
        commands.execute(() -> {
            if (writing != null) writing.close();
        });
        commands.shutdown();
        try {
            if (!commands.awaitTermination(5, TimeUnit.SECONDS)) commands.shutdownNow();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
