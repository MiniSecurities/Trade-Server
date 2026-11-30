import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public class SlowQuoteClient {

    private static final SecureRandom RANDOM = new SecureRandom();

    public static void main(String[] args) throws Exception {
        int count = intArg(args, "--count", 1);
        String host = stringArg(args, "--host", "localhost");
        int port = intArg(args, "--port", 8080);
        String symbol = stringArg(args, "--symbol", "035720");
        int receiveBufferSize = intArg(args, "--rcvbuf", 0);

        List<Socket> clients = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            clients.add(openSlowClient(host, port, symbol, receiveBufferSize));
        }

        String now = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        System.out.printf("%s 안 읽는 고객 %d명 연결·구독 완료. 이제 아무것도 읽지 않음 (Ctrl+C로 종료)%n", now, clients.size());

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            for (Socket socket : clients) {
                try {
                    socket.close();
                } catch (Exception ignored) {
                }
            }
            System.out.println("종료");
        }));

        Thread.sleep(Long.MAX_VALUE);
    }

    private static Socket openSlowClient(String host, int port, String symbol, int receiveBufferSize) throws Exception {
        Socket socket = new Socket();
        if (receiveBufferSize > 0) {
            socket.setReceiveBufferSize(receiveBufferSize);
        }
        socket.connect(new InetSocketAddress(host, port));

        OutputStream out = socket.getOutputStream();
        InputStream in = socket.getInputStream();

        byte[] keyBytes = new byte[16];
        RANDOM.nextBytes(keyBytes);
        String key = Base64.getEncoder().encodeToString(keyBytes);
        String handshake = "GET /ws HTTP/1.1\r\n"
                + "Host: " + host + ":" + port + "\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + key + "\r\n"
                + "Sec-WebSocket-Version: 13\r\n"
                + "Sec-WebSocket-Protocol: v12.stomp\r\n\r\n";
        out.write(handshake.getBytes(StandardCharsets.US_ASCII));
        out.flush();

        String statusLine = readHandshakeResponse(in);
        if (!statusLine.contains(" 101 ")) {
            throw new IllegalStateException("핸드셰이크 실패: " + statusLine);
        }

        sendFrame(out, "CONNECT\naccept-version:1.2\nhost:" + host + "\nheart-beat:0,0\n\n\u0000");
        sendFrame(out, "SUBSCRIBE\nid:sub-0\ndestination:/topic/quotes/" + symbol + "\n\n\u0000");
        return socket;
    }

    private static String readHandshakeResponse(InputStream in) throws Exception {
        StringBuilder response = new StringBuilder();
        while (!response.toString().endsWith("\r\n\r\n")) {
            int b = in.read();
            if (b == -1) {
                throw new IllegalStateException("핸드셰이크 중 연결이 닫힘");
            }
            response.append((char) b);
        }
        return response.substring(0, response.indexOf("\r\n"));
    }

    private static void sendFrame(OutputStream out, String text) throws Exception {
        byte[] payload = text.getBytes(StandardCharsets.UTF_8);
        byte[] mask = new byte[4];
        RANDOM.nextBytes(mask);

        out.write(0x81);
        if (payload.length < 126) {
            out.write(0x80 | payload.length);
        } else {
            out.write(0x80 | 126);
            out.write((payload.length >> 8) & 0xFF);
            out.write(payload.length & 0xFF);
        }
        out.write(mask);
        for (int i = 0; i < payload.length; i++) {
            out.write(payload[i] ^ mask[i % 4]);
        }
        out.flush();
    }

    private static int intArg(String[] args, String name, int defaultValue) {
        String value = stringArg(args, name, null);
        return value == null ? defaultValue : Integer.parseInt(value);
    }

    private static String stringArg(String[] args, String name, String defaultValue) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(name)) {
                return args[i + 1];
            }
        }
        return defaultValue;
    }
}
