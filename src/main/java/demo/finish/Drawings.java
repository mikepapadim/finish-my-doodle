package demo.finish;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Drawings from Google's Quick, Draw! game, stroke by stroke, in 345 categories. Published by Google under CC BY 4.0.
 * Only the training needs them.
 */
final class Drawings {

    private static final String SOURCE = "https://storage.googleapis.com/quickdraw_dataset/full/binary/";
    private static final int HEADER = 15; // key, country, recognised, time

    private final ByteBuffer[] files;
    private final int[][] starts; // where each drawing begins

    /** @param megabytes to use from the start of each category's file */
    Drawings(List<String> categories, Path folder, double megabytes) throws Exception {
        Files.createDirectories(folder);
        files = new ByteBuffer[categories.size()];
        starts = new int[files.length][];
        int bytes = (int) (megabytes * 1_000_000);
        try (var pool = Executors.newFixedThreadPool(16); var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            var loads = new ArrayList<Callable<Void>>();
            for (int i = 0; i < files.length; i++) {
                int category = i;
                loads.add(() -> {
                    load(client, category, categories.get(category), folder, bytes);
                    return null;
                });
            }
            for (var load : pool.invokeAll(loads)) {
                load.get();
            }
        }
    }

    private void load(HttpClient client, int category, String name, Path folder, int bytes) throws IOException {
        Path file = folder.resolve(name + ".strokes");
        if (!Files.exists(file) || Files.size(file) < bytes) {
            var uri = URI.create(SOURCE + URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20") + ".bin");
            var response = client.sendAsync(HttpRequest.newBuilder(uri).header("Range", "bytes=0-" + (bytes - 1)).build(), HttpResponse.BodyHandlers.ofByteArray())
                    .orTimeout(5, TimeUnit.MINUTES).join(); // what was downloaded by then stays: the next run continues
            if (response.statusCode() != 206) {
                throw new IOException("HTTP " + response.statusCode() + " for " + uri);
            }
            Files.write(file, response.body());
        }
        var data = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
        int end = Math.min(bytes, data.limit());
        var found = new ArrayList<Integer>();
        int at = 0;
        while (at + HEADER + 2 <= end) {
            int start = at;
            int lines = data.getShort(at + HEADER) & 0xffff;
            at += HEADER + 2;
            int line = 0;
            for (; line < lines && at + 2 <= end; line++) {
                at += 2 + 2 * (data.getShort(at) & 0xffff);
            }
            if (line == lines && at <= end && data.get(start + 10) == 1) { // the game recognised it
                found.add(start);
            }
        }
        files[category] = data;
        starts[category] = found.stream().mapToInt(Integer::intValue).toArray();
    }

    int count(int category) {
        return starts[category].length;
    }

    /** Each line as x, y, x, y, ... from 0 to 255; the drawing touches the left and the top. */
    float[][] get(int category, int drawing) {
        ByteBuffer data = files[category];
        int at = starts[category][drawing] + HEADER;
        var lines = new float[data.getShort(at) & 0xffff][];
        at += 2;
        for (int i = 0; i < lines.length; i++) {
            int points = data.getShort(at) & 0xffff;
            at += 2;
            lines[i] = new float[2 * points];
            for (int k = 0; k < points; k++) {
                lines[i][2 * k] = data.get(at + k) & 255;
                lines[i][2 * k + 1] = data.get(at + points + k) & 255;
            }
            at += 2 * points;
        }
        return lines;
    }
}
