package demo.finish;

import java.nio.file.Path;
import java.util.List;

import io.quarkus.runtime.Quarkus;
import io.quarkus.runtime.annotations.QuarkusMain;

@QuarkusMain
public class Main {

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        boolean train = List.of(args).contains("--train");
        System.setProperty("tornado.device.memory", System.getenv().getOrDefault("GPU_MEMORY", train ? "20GB" : "3GB"));
        if (train) {
            int steps = Integer.parseInt(System.getenv().getOrDefault("STEPS", "40000"));
            double megabytes = Double.parseDouble(System.getenv().getOrDefault("MEGABYTES", "0.2")); // of drawings, from each category
            var names = Names.all();
            Training.run(names, new Drawings(names, Path.of(System.getProperty("user.home"), ".cache", "finish-my-doodle"), megabytes), steps, Path.of("finish.safetensors"));
            System.exit(0);
        }
        Quarkus.run(args);
    }
}
