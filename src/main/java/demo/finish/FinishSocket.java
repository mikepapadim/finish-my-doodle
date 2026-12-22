package demo.finish;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.vertx.core.buffer.Buffer;
import jakarta.inject.Inject;

/** Takes a drawing with every stroke and sends back its endings while they take shape. */
@WebSocket(path = "/finish")
public class FinishSocket {

    private static final int LIMIT = 60_000; // characters in a drawing

    /** One page. Only its newest drawing counts: it stops the one being painted. */
    private static final class Page {
        final AtomicReference<String> waiting = new AtomicReference<>();
        volatile boolean open = true;
    }

    private static final Map<String, Page> PAGES = new ConcurrentHashMap<>();

    @Inject
    Studio studio;

    @OnOpen
    void open(WebSocketConnection connection) {
        var page = new Page();
        PAGES.put(connection.id(), page);
        Thread.startVirtualThread(() -> work(page, connection));
    }

    /** A number, a seed and a name, then the lines, all apart by |. A line is x y x y ... in dots from 0 to 64. */
    @OnTextMessage
    void draw(String message, WebSocketConnection connection) {
        Page page = PAGES.get(connection.id());
        if (page != null && message.length() < LIMIT) {
            page.waiting.set(message);
            synchronized (page) {
                page.notifyAll();
            }
        }
    }

    @OnClose
    void close(WebSocketConnection connection) {
        Page page = PAGES.remove(connection.id());
        if (page != null) {
            page.open = false;
            synchronized (page) {
                page.notifyAll();
            }
        }
    }

    private void work(Page page, WebSocketConnection connection) {
        try {
            while (page.open) {
                String message = page.waiting.getAndSet(null);
                if (message == null) {
                    synchronized (page) {
                        if (page.open && page.waiting.get() == null) {
                            page.wait();
                        }
                    }
                    continue;
                }
                try {
                    paint(message, page, connection);
                } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                    // not a drawing
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            // the page was closed
        }
    }

    private void paint(String message, Page page, WebSocketConnection connection) {
        String[] part = message.split("\\|");
        int number = Integer.parseInt(part[0]);
        long seed = Long.parseLong(part[1]);
        var lines = new float[part.length - 3][];
        for (int i = 0; i < lines.length; i++) {
            lines[i] = line(part[i + 3]);
        }
        var step = new int[1];
        studio.finish(lines, part[2], seed, pictures -> {
            step[0]++;
            // 4 bytes that say which drawing this belongs to, 1 for the step, then the dots
            var bytes = new byte[5 + pictures.length];
            for (int i = 0; i < 4; i++) {
                bytes[i] = (byte) (number >>> 8 * i);
            }
            bytes[4] = (byte) step[0];
            for (int i = 0; i < pictures.length; i++) {
                bytes[5 + i] = (byte) Math.clamp((int) ((pictures[i] + 1) * 127.5f), 0, 255);
            }
            connection.sendBinaryAndAwait(Buffer.buffer(bytes));
            return page.open && page.waiting.get() == null;
        });
    }

    static float[] line(String text) {
        String[] numbers = text.trim().split(" ");
        var line = new float[Math.max(2, numbers.length / 2 * 2)];
        for (int i = 0; i < line.length; i++) {
            line[i] = Float.parseFloat(numbers[i]);
            if (!(Math.abs(line[i]) <= 1000)) {
                throw new NumberFormatException(numbers[i]);
            }
        }
        return line;
    }
}
