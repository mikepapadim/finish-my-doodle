package demo.finish;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import ai.beestream.jitnn.Grad;
import ai.beestream.jitnn.Tensor;
import ai.beestream.jitnn.io.StateDict;

/** Finishes a drawing in several ways at once: starts from noise and walks where the network points, step by step. */
final class Painter implements AutoCloseable {

    static final int PICTURES = 12;
    private static final float INSIST = 5f; // how much to exaggerate what the name changes

    private final Network network;
    private final int anything;
    /** jitNN records what a thread computes, so the network has a thread of its own. */
    private final ExecutorService gpu = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("painter").daemon().factory());

    /** @param weights a file of the program, made by {@link Training} */
    Painter(int names, String weights) throws IOException {
        network = new Network(names);
        network.train(false);
        anything = names;
        Path file = Files.createTempFile("finish", ".safetensors");
        try (var in = Painter.class.getResourceAsStream(weights)) {
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            load(file);
        } finally {
            Files.delete(file);
        }
    }

    Painter(int names, Path weights) throws IOException {
        network = new Network(names);
        network.train(false);
        anything = names;
        load(weights);
    }

    private void load(Path file) throws IOException {
        var state = StateDict.load(file);
        var weights = network.parameters();
        for (int i = 0; i < weights.size(); i++) {
            weights.get(i).copyFrom(state.tensor("weights." + i).toFloatArray());
        }
    }

    /**
     * @param lines the drawing so far, as {@link Strokes} draws it
     * @param name what it shall become, or a negative number for anything
     * @param seed the same seed gives the same pictures
     * @param steps from noise to drawing; more are slower and cleaner
     * @param look sees the pictures after every step, one behind the other, from -1 for paper to 1 for ink; false stops
     */
    void finish(float[] lines, int name, long seed, int steps, Predicate<float[]> look) {
        CompletableFuture.runAsync(() -> paint(lines, name < 0 ? anything : name, seed, steps, look), gpu).join();
    }

    private void paint(float[] drawn, int name, long seed, int steps, Predicate<float[]> look) {
        int dots = Strokes.DOTS;
        int both = 2 * PICTURES; // each picture twice: with the name and without it
        var pictures = new float[PICTURES * dots];
        var lines = new float[both * dots];
        var names = new int[both];
        Arrays.fill(names, anything);
        IntStream.range(0, PICTURES).parallel().forEach(i -> {
            var random = new SplittableRandom(seed * 1000 + i);
            for (int k = 0; k < dots; k++) {
                pictures[i * dots + k] = (float) random.nextGaussian();
            }
            System.arraycopy(drawn, 0, lines, i * dots, dots);
            System.arraycopy(drawn, 0, lines, (PICTURES + i) * dots, dots);
            names[i] = name;
        });
        // tag::painting[]
        for (int step = 0; step < steps; step++) {
            float time = (float) step / steps;
            var noisy = Arrays.copyOf(pictures, 2 * pictures.length);
            System.arraycopy(pictures, 0, noisy, pictures.length, pictures.length);
            float[] direction = Grad.inference(() -> network.forward(picture(noisy), picture(lines), times(time, both), Tensor.of(names, both))).toFloatArray();
            for (int i = 0; i < pictures.length; i++) {
                float without = direction[pictures.length + i];
                pictures[i] += (without + INSIST * (direction[i] - without)) / steps;
            }
            if (!look.test(pictures)) {
                return;
            }
        }
        // end::painting[]
    }

    private static Tensor picture(float[] dots) {
        return Tensor.of(dots, dots.length / Strokes.DOTS, 1, Strokes.SIDE, Strokes.SIDE);
    }

    private static Tensor times(float time, int count) {
        var times = new float[count * Network.TIMES];
        for (int i = 0; i < count; i++) {
            Network.describe(time, times, i * Network.TIMES);
        }
        return Tensor.of(times, count, Network.TIMES);
    }

    @Override
    public void close() {
        CompletableFuture.runAsync(network::close, gpu).join();
        gpu.shutdown();
    }
}
