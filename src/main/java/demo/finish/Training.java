package demo.finish;

import java.nio.file.Path;
import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.stream.IntStream;

import ai.beestream.jitnn.F;
import ai.beestream.jitnn.Tensor;
import ai.beestream.jitnn.io.StateDict;
import ai.beestream.jitnn.nn.optim.Adam;
import ai.beestream.jitnn.nn.optim.LRScheduler;

/** Trains the network on the GPU, from random weights to finish.safetensors. Not needed to run the demo. */
final class Training {

    private static final int BATCH = 256;
    private static final int EVERY = 25; // steps between looks at the weights, for their average

    private Training() {
    }

    /** What the network sees in one step, and what it should answer. */
    private record Batch(float[] noisy, float[] lines, float[] times, int[] names, float[] direction) {
    }

    static void run(List<String> categories, Drawings drawings, int steps, Path result) throws Exception {
        var network = new Network(categories.size());
        var weights = network.parameters();
        var optimizer = Adam.adamW(weights, 4e-4f, 0.01f);
        var rate = LRScheduler.warmupCosine(optimizer, Math.min(1000, steps / 10), steps, 0.02f);
        long all = IntStream.range(0, categories.size()).mapToLong(drawings::count).sum();
        System.out.printf("%,d parameters, %,d drawings, %,d steps%n", network.parameterCount(), all, steps);

        var ready = new ArrayBlockingQueue<Batch>(16);
        for (int thread = 0; thread < 10; thread++) {
            var random = new SplittableRandom(42 + thread);
            Thread.ofPlatform().daemon().start(() -> {
                var pen = new Strokes();
                while (true) {
                    try {
                        ready.put(batch(drawings, categories.size(), random, pen));
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            });
        }

        float[][] average = null; // of the weights over the last steps: steadier than the last ones
        double sum = 0;
        long start = System.nanoTime();
        for (int step = 1; step <= steps; step++) {
            Batch batch = ready.take();
            // tag::training[]
            Tensor guess = network.forward(picture(batch.noisy), picture(batch.lines), Tensor.of(batch.times, BATCH, Network.TIMES), Tensor.of(batch.names, BATCH));
            Tensor loss = F.mseLoss(guess, picture(batch.direction));
            loss.backward();
            optimizer.clipGradNorm(1f);
            optimizer.step();
            sum += loss.item(); // the first time compiles forward, backward and AdamW into one GPU plan; later steps replay it
            optimizer.zeroGrad();
            rate.step();
            // end::training[]
            if (step % EVERY == 0 && step >= steps / 4) {
                average = blend(average, weights, 0.99f);
            }
            int report = Math.max(1, Math.min(1000, steps / 5));
            if (step % report == 0) {
                System.out.printf("step %,d: loss %.4f, %.1f ms a step%n", step, sum / report, (System.nanoTime() - start) / 1e6 / report);
                sum = 0;
                start = System.nanoTime();
                if (step % 10_000 == 0) {
                    save(average, weights, result);
                }
            }
        }
        save(average, weights, result);
        System.out.println("saved " + result.toAbsolutePath());
    }

    private static Tensor picture(float[] dots) {
        return Tensor.of(dots, BATCH, 1, Strokes.SIDE, Strokes.SIDE);
    }

    private static Batch batch(Drawings drawings, int categories, SplittableRandom random, Strokes pen) {
        int dots = Strokes.DOTS;
        var batch = new Batch(new float[BATCH * dots], new float[BATCH * dots], new float[BATCH * Network.TIMES], new int[BATCH], new float[BATCH * dots]);
        var drawing = new float[dots];
        for (int i = 0; i < BATCH; i++) {
            int category = random.nextInt(categories);
            float[][] lines = drawings.get(category, random.nextInt(drawings.count(category)));
            batch.names[i] = random.nextInt(8) == 0 ? categories : category; // sometimes it must do without the name
            float width = 1;
            float height = 1;
            int points = 0;
            for (float[] line : lines) {
                points += line.length / 2;
                for (int k = 0; k < line.length; k += 2) {
                    width = Math.max(width, line[k]);
                    height = Math.max(height, line[k + 1]);
                }
            }
            // somewhere on the paper, in some size
            float scale = (float) random.nextDouble(0.62, 0.92) * Strokes.SIDE / Math.max(width, height);
            float left = 3 + (float) random.nextDouble() * (Strokes.SIDE - 6 - width * scale);
            float top = 3 + (float) random.nextDouble() * (Strokes.SIDE - 6 - height * scale);
            pen.draw(lines, points, scale, left, top, drawing, 0);
            int begun = random.nextInt(6) == 0 ? 0 : (int) (points * Math.pow(random.nextDouble(), 1.3)); // the lines drawn so far
            pen.draw(lines, begun, scale, left, top, batch.lines, i * dots);
            // a point on the straight way from noise to the drawing; the network learns the direction
            float time = (float) (1 / (1 + Math.exp(-random.nextGaussian())));
            Network.describe(time, batch.times, i * Network.TIMES);
            for (int k = 0; k < dots; k++) {
                float noise = (float) random.nextGaussian();
                batch.noisy[i * dots + k] = (1 - time) * noise + time * drawing[k];
                batch.direction[i * dots + k] = drawing[k] - noise;
            }
        }
        return batch;
    }

    private static float[][] blend(float[][] average, List<Tensor> weights, float keep) {
        var now = weights.stream().map(Tensor::toFloatArray).toArray(float[][]::new);
        if (average == null) {
            return now;
        }
        IntStream.range(0, now.length).parallel().forEach(i -> {
            for (int k = 0; k < now[i].length; k++) {
                average[i][k] = keep * average[i][k] + (1 - keep) * now[i][k];
            }
        });
        return average;
    }

    /** In half precision: half the size, and no visible difference. */
    private static void save(float[][] average, List<Tensor> weights, Path file) throws java.io.IOException {
        var state = new StateDict();
        for (int i = 0; i < weights.size(); i++) {
            float[] values = average == null ? weights.get(i).toFloatArray() : average[i];
            state.put("weights." + i, Tensor.of(values.clone(), weights.get(i).shape().dims()).half());
        }
        state.save(file);
    }
}
