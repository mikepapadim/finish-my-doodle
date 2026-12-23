package demo.finish;

import java.io.IOException;
import java.util.List;
import java.util.function.Predicate;

import ai.beestream.jitnn.Backend;
import ai.beestream.jitnn.JitnnRuntime;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.jboss.logging.Logger;

/** Loads the painter and keeps count of what it paints. */
@ApplicationScoped
public class Studio {

    /** Few enough to follow the pen, enough for clean lines. */
    static final int STEPS = 16;
    private static final Logger LOG = Logger.getLogger("Painter");

    /** @param millis for one set of pictures, from noise to drawing. 0: not measured yet */
    public record Status(boolean ready, String problem, double millis, long pictures) {
    }

    private final List<String> names;
    private volatile Painter painter;
    private volatile String problem = "";
    private volatile double millis;
    private volatile long pictures;

    Studio() throws IOException {
        names = Names.all();
    }

    void start(@Observes StartupEvent event) {
        Thread.ofPlatform().name("loading").daemon().start(() -> {
            try {
                long start = System.nanoTime();
                var loaded = new Painter(names.size(), "/finish.safetensors");
                loaded.finish(new float[Strokes.DOTS], -1, 0, 1, pictures -> true); // compiles the network for the GPU; later runs replay it
                painter = loaded;
                LOG.infof("the network is on the %s after %d ms", device(), (System.nanoTime() - start) / 1_000_000);
            } catch (Throwable e) { // TornadoVM reports a missing GPU as an Error
                LOG.error("cannot paint", e);
                problem = String.valueOf(e.getMessage());
            }
        });
    }

    private static String device() {
        if (JitnnRuntime.backend() != Backend.TORNADO) {
            return "CPU, which is slow: jitNN found no GPU,";
        }
        return JitnnRuntime.onMetal() ? "GPU (Metal)" : JitnnRuntime.onCuda() ? "GPU (CUDA)" : "GPU";
    }

    void stop(@Observes ShutdownEvent event) {
        if (painter != null) {
            painter.close();
        }
    }

    List<String> names() {
        return names;
    }

    Status status() {
        return new Status(painter != null, problem, millis, pictures);
    }

    /** One set of pictures at a time. False while the network loads, or when it was stopped on the way. */
    synchronized boolean finish(float[][] lines, String name, long seed, Predicate<float[]> look) {
        Painter now = painter;
        if (now == null) {
            return false;
        }
        var dots = new float[Strokes.DOTS];
        new Strokes().draw(lines, Integer.MAX_VALUE, 1, 0, 0, dots, 0);
        var seen = new int[1];
        long start = System.nanoTime();
        now.finish(dots, names.indexOf(name), seed, STEPS, pictures -> {
            seen[0]++;
            return look.test(pictures);
        });
        if (seen[0] < STEPS) {
            return false;
        }
        double took = (System.nanoTime() - start) / 1e6;
        millis = millis == 0 ? took : millis + 0.2 * (took - millis);
        pictures += Painter.PICTURES;
        return true;
    }
}
