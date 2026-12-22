package demo.finish;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class StrokesTest {

    private final float[][] lines = {{8, 32, 56, 32}, {32, 8, 32, 56}};

    @Test
    void inkIsOneAndPaperMinusOne() {
        var dots = new float[Strokes.DOTS];
        new Strokes().draw(lines, 4, 1, 0, 0, dots, 0);
        assertEquals(-1, dots[0]);
        assertEquals(1, dots[32 * 64 + 20], 0.01);
        assertEquals(1, dots[20 * 64 + 32], 0.01);
    }

    @Test
    void drawsOnlyTheFirstPoints() {
        var begun = new float[Strokes.DOTS];
        new Strokes().draw(lines, 2, 1, 0, 0, begun, 0);
        assertEquals(1, begun[32 * 64 + 20], 0.01);
        assertEquals(-1, begun[20 * 64 + 32]);
    }

    @Test
    void readsALineFromThePage() {
        assertArrayEquals(new float[] {1.5f, 2, 3, 4}, FinishSocket.line("1.5 2 3 4"));
        assertThrows(NumberFormatException.class, () -> FinishSocket.line("NaN 2"));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> FinishSocket.line("7"));
    }
}
