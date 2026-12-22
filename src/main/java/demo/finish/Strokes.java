package demo.finish;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;

/** Turns pen strokes into the dots the network sees: 64 x 64, from -1 for paper to 1 for ink. */
final class Strokes {

    static final int SIDE = 64;
    static final int DOTS = SIDE * SIDE;
    private static final float WIDTH = 2.6f; // of a line, in dots

    private final BufferedImage image = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_BYTE_GRAY);
    private final byte[] grey = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
    private final Graphics2D pen = image.createGraphics();

    Strokes() {
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        pen.setStroke(new BasicStroke(WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    }

    /**
     * Draws the beginning of a drawing.
     *
     * @param lines each line as x, y, x, y, ...
     * @param points how many points to draw, counted over all lines
     * @param scale from the lines' unit to dots
     */
    void draw(float[][] lines, int points, float scale, float left, float top, float[] to, int at) {
        pen.setColor(Color.BLACK);
        pen.fillRect(0, 0, SIDE, SIDE);
        pen.setColor(Color.WHITE);
        for (float[] line : lines) {
            int count = Math.min(points, line.length / 2);
            points -= count;
            if (count == 0) {
                continue;
            }
            var path = new Path2D.Float();
            path.moveTo(left + line[0] * scale, top + line[1] * scale);
            path.lineTo(left + line[0] * scale, top + line[1] * scale); // a single point is a dot
            for (int i = 1; i < count; i++) {
                path.lineTo(left + line[2 * i] * scale, top + line[2 * i + 1] * scale);
            }
            pen.draw(path);
        }
        for (int i = 0; i < DOTS; i++) {
            to[at + i] = (grey[i] & 255) / 127.5f - 1;
        }
    }
}
