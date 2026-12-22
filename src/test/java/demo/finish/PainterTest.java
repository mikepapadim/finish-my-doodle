package demo.finish;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Needs the GPU. */
class PainterTest {

    private static Painter painter;
    private static int cat;

    @BeforeAll
    static void load() throws Exception {
        var names = Names.all();
        cat = names.indexOf("cat");
        painter = new Painter(names.size(), "/finish.safetensors");
    }

    @AfterAll
    static void close() {
        painter.close();
    }

    private static float[] finish(float[] lines, long seed) {
        var last = new float[1][];
        painter.finish(lines, cat, seed, Studio.STEPS, pictures -> {
            last[0] = pictures;
            return true;
        });
        return last[0].clone();
    }

    private static float[] circle() {
        var line = new float[60];
        for (int i = 0; i < 30; i++) {
            line[2 * i] = 32 + 16 * (float) Math.cos(i * 2 * Math.PI / 29);
            line[2 * i + 1] = 36 + 14 * (float) Math.sin(i * 2 * Math.PI / 29);
        }
        var dots = new float[Strokes.DOTS];
        new Strokes().draw(new float[][] {line}, 30, 1, 0, 0, dots, 0);
        return dots;
    }

    @Test
    void keepsTheLinesAndAddsSome() {
        float[] lines = circle();
        float[] pictures = finish(lines, 1);
        int kept = 0;
        int ink = 0;
        int added = 0;
        for (int i = 0; i < pictures.length; i++) {
            if (lines[i % Strokes.DOTS] > 0.5f) {
                ink++;
                kept += pictures[i] > 0 ? 1 : 0;
            } else if (lines[i % Strokes.DOTS] == -1 && pictures[i] > 0.5f) {
                added++;
            }
        }
        assertTrue(kept > 0.9 * ink, kept + " of " + ink + " dots of the lines are kept");
        assertTrue(added / Painter.PICTURES > 40, added / Painter.PICTURES + " dots added to each picture");
    }

    @Test
    void theSameSeedGivesTheSamePictures() {
        assertArrayEquals(finish(circle(), 5), finish(circle(), 5), 1e-3f);
    }

    @Test
    void stopsWhenAsked() {
        var steps = new int[1];
        painter.finish(circle(), cat, 1, Studio.STEPS, pictures -> ++steps[0] < 3);
        assertEquals(3, steps[0]);
    }
}
