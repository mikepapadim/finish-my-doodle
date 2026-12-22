package demo.finish;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** What a drawing can become. */
final class Names {

    private Names() {
    }

    static List<String> all() throws IOException {
        try (var in = Names.class.getResourceAsStream("/categories.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(line -> !line.isBlank()).toList();
        }
    }
}
