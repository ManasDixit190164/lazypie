import javax.imageio.*;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.image.*;
import java.io.File;
import java.util.*;

/**
 * Prepares a rooftop photo for Windward.
 *
 *   java android/tools/LocationTool.java grid in.jpg out.png
 *       Writes a preview with a 10% grid for choosing a crop.
 *
 *   java android/tools/LocationTool.java make in.jpg outDir name cropX cropY cropW cropH outW outH
 *        worldLeft worldTop worldWidth guardY [median] [skyY]
 *       Crops and resizes the photo to outDir/name.jpg, builds a sky mask in outDir/name_sky.png
 *       and writes outDir/name_debug.png with the sky tinted and a 50-unit world grid.
 *       guardY is a world y below which nothing counts as sky (distant haze). median is the
 *       skyline smoothing width in mask pixels; small objects in the sky are filled. skyY is a
 *       world y above which everything is sky, for photos with textured clouds.
 */
class LocationTool {
    public static void main(String[] a) throws Exception {
        System.setProperty("java.awt.headless", "true");
        if (a[0].equals("grid")) { grid(a[1], a[2]); return; }
        BufferedImage src = ImageIO.read(new File(a[1]));
        String dir = a[2], name = a[3];
        int cx = i(a[4]), cy = i(a[5]), cw = i(a[6]), ch = i(a[7]), ow = i(a[8]), oh = i(a[9]);
        float left = f(a[10]), top = f(a[11]), worldW = f(a[12]), guard = f(a[13]);
        int median = a.length > 14 ? i(a[14]) : 5;
        float skyY = a.length > 15 ? f(a[15]) : top;
        float worldH = worldW * oh / ow;
        BufferedImage crop = copy(src.getSubimage(cx, cy, cw, ch));
        BufferedImage out = resize(crop, ow, oh);
        writeJpeg(out, new File(dir, name + ".jpg"), .87f);

        // Analyse at quarter size, store the mask at an eighth.
        int aw = Math.max(64, ow / 4), ah = Math.max(64, oh / 4);
        BufferedImage small = resize(out, aw, ah);
        int guardRow = Math.round((guard - top) / worldH * ah);
        int skyRow = Math.max(0, Math.round((skyY - top) / worldH * ah));
        float[] mask = skyMask(small, guardRow, median, skyRow);
        int mw = aw, mh = ah;
        BufferedImage m = new BufferedImage(mw, mh, BufferedImage.TYPE_BYTE_GRAY);
        float[] soft = blur(mask, mw, mh, 1);
        for (int y = 0; y < mh; y++) for (int x = 0; x < mw; x++) {
            int v = Math.round(255 * soft[y * mw + x]);
            m.getRaster().setSample(x, y, 0, v);
        }
        ImageIO.write(m, "png", new File(dir, name + "_sky.png"));

        // Colors for the game: the sky near the top and near the skyline.
        double[] topSky = new double[3], lowSky = new double[3];
        int nTop = 0, nLow = 0;
        int[] skyline = new int[aw];
        for (int x = 0; x < aw; x++) {
            int y = 0;
            while (y < ah && mask[y * aw + x] > .5f) y++;
            skyline[x] = y;
            for (int yy = 0; yy < Math.min(y, ah / 20); yy++) { add(topSky, small.getRGB(x, yy)); nTop++; }
            for (int yy = Math.max(0, y - 6); yy < y - 2; yy++) { add(lowSky, small.getRGB(x, yy)); nLow++; }
        }
        int[] sorted = skyline.clone();
        Arrays.sort(sorted);
        float skyWorld = top + sorted[aw / 2] * worldH / ah;
        System.out.printf(Locale.US, "%s: %dx%d  world left %.0f top %.0f size %.0f x %.0f  (%.2f px per unit)%n",
            name, ow, oh, left, top, worldW, worldH, ow / worldW);
        System.out.printf(Locale.US, "  median skyline y %.0f  (lowest %.0f, highest %.0f)%n", skyWorld,
            top + sorted[aw - 1] * worldH / ah, top + sorted[0] * worldH / ah);
        System.out.printf(Locale.US, "  top sky rgb %s   low sky rgb %s%n", rgb(topSky, nTop), rgb(lowSky, nLow));

        // Debug view: tinted sky and a world grid.
        int dw = 520, dh = Math.round(520f * oh / ow);
        BufferedImage dbg = resize(out, dw, dh);
        Graphics2D g = dbg.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int y = 0; y < dh; y++) for (int x = 0; x < dw; x++) {
            float s = mask[Math.min(ah - 1, y * ah / dh) * aw + Math.min(aw - 1, x * aw / dw)];
            if (s > .5f) {
                int c = dbg.getRGB(x, y);
                int r = ((c >> 16) & 255) / 2 + 110, gg = ((c >> 8) & 255) / 2, b = (c & 255) / 2 + 110;
                dbg.setRGB(x, y, (Math.min(255, r) << 16) | (gg << 8) | Math.min(255, b));
            }
        }
        float scale = dw / worldW;
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        for (int u = (int) Math.ceil(left / 50) * 50; u <= left + worldW; u += 50) {
            int px = Math.round((u - left) * scale);
            g.setColor(u % 100 == 0 ? new Color(255, 255, 0, 200) : new Color(255, 255, 255, 90));
            g.drawLine(px, 0, px, dh);
            if (u % 100 == 0) g.drawString(String.valueOf(u), px + 2, 12);
        }
        for (int v = (int) Math.ceil(top / 50) * 50; v <= top + worldH; v += 50) {
            int py = Math.round((v - top) * scale);
            g.setColor(v % 100 == 0 ? new Color(0, 255, 255, 200) : new Color(255, 255, 255, 90));
            g.drawLine(0, py, dw, py);
            if (v % 100 == 0) g.drawString(String.valueOf(v), 2, py - 2);
        }
        // The phone's view at rest: world x 0..400, y -44..844.
        g.setColor(new Color(255, 80, 80, 220));
        g.setStroke(new BasicStroke(2));
        g.drawRect(Math.round((0 - left) * scale), Math.round((-44 - top) * scale),
            Math.round(400 * scale), Math.round(888 * scale));
        g.dispose();
        ImageIO.write(dbg, "png", new File(dir, name + "_debug.png"));
    }

    static int i(String s) { return Integer.parseInt(s); }
    static float f(String s) { return Float.parseFloat(s); }
    static void add(double[] acc, int c) { acc[0] += (c >> 16) & 255; acc[1] += (c >> 8) & 255; acc[2] += c & 255; }
    static String rgb(double[] acc, int n) {
        if (n == 0) return "-";
        return String.format(Locale.US, "(%.3f, %.3f, %.3f)", acc[0] / n / 255, acc[1] / n / 255, acc[2] / n / 255);
    }

    /** Column scan from the top: sky continues while the color changes slowly and the image is smooth. */
    static float[] skyMask(BufferedImage img, int guardRow, int median, int skyRow) {
        int w = img.getWidth(), h = img.getHeight();
        float[] r = new float[w * h], gr = new float[w * h], b = new float[w * h], l = new float[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = img.getRGB(x, y), k = y * w + x;
            r[k] = ((c >> 16) & 255) / 255f; gr[k] = ((c >> 8) & 255) / 255f; b[k] = (c & 255) / 255f;
            l[k] = .2126f * r[k] + .7152f * gr[k] + .0722f * b[k];
        }
        float[] grad = new float[w * h];
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) {
            int k = y * w + x;
            float gx = (l[k - w + 1] + 2 * l[k + 1] + l[k + w + 1]) - (l[k - w - 1] + 2 * l[k - 1] + l[k + w - 1]);
            float gy = (l[k + w - 1] + 2 * l[k + w] + l[k + w + 1]) - (l[k - w - 1] + 2 * l[k - w] + l[k - w + 1]);
            grad[k] = (float) Math.sqrt(gx * gx + gy * gy) / 4f;
        }
        int[] line = new int[w];
        int limit = Math.max(1, Math.min(h, guardRow));
        for (int x = 0; x < w; x++) {
            // Sky changes slowly from one row to the next, even through sunset gradients and
            // soft clouds. Rooftops, domes and hills start with a sharp step or a textured edge.
            int y = Math.max(1, skyRow);
            int k0 = (y - 1) * w + x;
            float pr = r[k0], pg = gr[k0], pb = b[k0];
            while (y < limit) {
                int k = y * w + x;
                if (sky(r[k], gr[k], b[k], grad[k], pr, pg, pb)) {
                    pr = r[k]; pg = gr[k]; pb = b[k];
                    y++;
                    continue;
                }
                // Skip birds, wires and kite strings: sky that resumes within a few pixels.
                int gap = 1;
                boolean resumes = false;
                while (gap <= 5 && y + gap + 2 < limit) {
                    int q = (y + gap) * w + x, q2 = (y + gap + 2) * w + x;
                    if (sky(r[q], gr[q], b[q], grad[q], pr, pg, pb) && sky(r[q2], gr[q2], b[q2], grad[q2], pr, pg, pb)) {
                        resumes = true;
                        break;
                    }
                    gap++;
                }
                if (!resumes) break;
                y += gap;
            }
            line[x] = y;
        }
        // Remove thin spikes (poles, antennas) but keep towers and minarets wider than [median].
        int[] smooth = new int[w];
        int half = median / 2;
        int[] window = new int[median];
        for (int x = 0; x < w; x++) {
            int n = 0;
            for (int d = -half; d <= half; d++) window[n++] = line[Math.max(0, Math.min(w - 1, x + d))];
            Arrays.sort(window, 0, n);
            smooth[x] = window[n / 2];
        }
        float[] mask = new float[w * h];
        for (int x = 0; x < w; x++) for (int y = 0; y < smooth[x]; y++) mask[y * w + x] = 1f;
        // Bridge narrow strips that stopped at a faint cloud: sky on both sides and the same
        // color as that sky. Towers and minarets differ in color, so they stay.
        for (int y = 0; y < h; y++) {
            int x = 0;
            while (x < w) {
                if (mask[y * w + x] > .5f) { x++; continue; }
                int x0 = x;
                while (x < w && mask[y * w + x] < .5f) x++;
                if (x0 == 0 || x >= w || x - x0 > 4) continue;
                int ia = y * w + x0 - 1, ib = y * w + x;
                boolean same = true;
                for (int xx = x0; xx < x && same; xx++) {
                    float t = (xx - x0 + 1f) / (x - x0 + 1f);
                    int k = y * w + xx;
                    float d = Math.abs(r[k] - (r[ia] + (r[ib] - r[ia]) * t))
                        + Math.abs(gr[k] - (gr[ia] + (gr[ib] - gr[ia]) * t))
                        + Math.abs(b[k] - (b[ia] + (b[ib] - b[ia]) * t));
                    same = d < .06f && grad[k] < .06f;
                }
                if (same) for (int xx = x0; xx < x; xx++) mask[y * w + xx] = 1f;
            }
        }
        return mask;
    }

    static boolean sky(float r, float g, float b, float grad, float pr, float pg, float pb) {
        float d = Math.abs(r - pr) + Math.abs(g - pg) + Math.abs(b - pb);
        return d < .05f && grad < .05f;
    }

    static float[] downsample(float[] m, int w, int h, int ow, int oh) {
        float[] out = new float[ow * oh];
        for (int y = 0; y < oh; y++) for (int x = 0; x < ow; x++) {
            int x0 = x * w / ow, x1 = Math.max(x0 + 1, (x + 1) * w / ow);
            int y0 = y * h / oh, y1 = Math.max(y0 + 1, (y + 1) * h / oh);
            float s = 0; int n = 0;
            for (int yy = y0; yy < y1; yy++) for (int xx = x0; xx < x1; xx++) { s += m[yy * w + xx]; n++; }
            out[y * ow + x] = s / n;
        }
        return out;
    }

    static float[] blur(float[] m, int w, int h, int radius) {
        float[] out = new float[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float s = 0; int n = 0;
            for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++) {
                int xx = Math.max(0, Math.min(w - 1, x + dx)), yy = Math.max(0, Math.min(h - 1, y + dy));
                s += m[yy * w + xx]; n++;
            }
            out[y * w + x] = s / n;
        }
        return out;
    }

    static BufferedImage copy(BufferedImage in) {
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(in, 0, 0, null);
        g.dispose();
        return out;
    }

    static BufferedImage resize(BufferedImage in, int w, int h) {
        Image scaled = (w < in.getWidth())
            ? in.getScaledInstance(w, h, Image.SCALE_AREA_AVERAGING)
            : in.getScaledInstance(w, h, Image.SCALE_SMOOTH);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(scaled, 0, 0, null);
        g.dispose();
        return out;
    }

    static void writeJpeg(BufferedImage img, File file, float quality) throws Exception {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        try (ImageOutputStream out = ImageIO.createImageOutputStream(file)) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(img, null, null), param);
        }
        writer.dispose();
    }

    static void grid(String in, String out) throws Exception {
        BufferedImage src = ImageIO.read(new File(in));
        int w = 600, h = Math.round(600f * src.getHeight() / src.getWidth());
        BufferedImage img = resize(copy(src), w, h);
        Graphics2D g = img.createGraphics();
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        for (int p = 1; p < 10; p++) {
            g.setColor(new Color(255, 255, 0, 170));
            int x = w * p / 10, y = h * p / 10;
            g.drawLine(x, 0, x, h);
            g.drawLine(0, y, w, y);
            g.drawString(String.valueOf(src.getWidth() * p / 10), x + 2, 12);
            g.drawString(String.valueOf(src.getHeight() * p / 10), 2, y - 2);
        }
        g.dispose();
        ImageIO.write(img, "png", new File(out));
        System.out.println(in + " " + src.getWidth() + "x" + src.getHeight());
    }
}
