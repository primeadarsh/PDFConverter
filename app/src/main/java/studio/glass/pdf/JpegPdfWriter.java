package studio.glass.pdf;

import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

/** Writes baseline RGB JPEGs directly into a PDF, keeping only object offsets in memory. */
public final class JpegPdfWriter implements Closeable {
    private final FileOutputStream out;
    private final long[] offsets;
    private final int expected;
    private int pages;
    private boolean finished;

    public JpegPdfWriter(File output, int count) throws IOException {
        if (count < 1) throw new IllegalArgumentException("Choose at least one page.");
        expected = count;
        offsets = new long[3 + 3 * count];
        out = new FileOutputStream(output);
        try {
            text("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");
            object(1, "<< /Type /Catalog /Pages 2 0 R >>");
            start(2);
            text("<< /Type /Pages /Count " + count + " /Kids [");
            for (int i = 0; i < count; i++) text((3 + i * 3) + " 0 R ");
            text("] >>\nendobj\n");
        } catch (IOException e) {
            out.close();
            throw e;
        }
    }

    public void add(File jpeg, int pixelsWide, int pixelsHigh, double width, double height,
                    double margin) throws IOException {
        if (finished || pages >= expected) throw new IllegalStateException("Too many pages");
        if (pixelsWide < 1 || pixelsHigh < 1 || margin < 0 || width <= margin * 2 || height <= margin * 2)
            throw new IllegalArgumentException("Invalid page dimensions");
        int page = 3 + pages * 3;
        int image = page + 1;
        int content = page + 2;
        double scale = Math.min((width - 2 * margin) / pixelsWide, (height - 2 * margin) / pixelsHigh);
        double w = pixelsWide * scale;
        double h = pixelsHigh * scale;
        object(page, String.format(Locale.ROOT,
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %.4f %.4f] " +
            "/Resources << /XObject << /Im %d 0 R >> >> /Contents %d 0 R >>",
            width, height, image, content));
        start(image);
        text("<< /Type /XObject /Subtype /Image /Width " + pixelsWide + " /Height " + pixelsHigh
            + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length " + jpeg.length()
            + " >>\nstream\n");
        Files.copy(jpeg.toPath(), out);
        text("\nendstream\nendobj\n");
        String paint = String.format(Locale.ROOT, "q %.5f 0 0 %.5f %.5f %.5f cm /Im Do Q\n",
            w, h, (width-w)/2, (height-h)/2);
        start(content);
        text("<< /Length " + paint.length() + " >>\nstream\n" + paint + "endstream\nendobj\n");
        pages++;
    }

    public void finish() throws IOException {
        if (finished || pages != expected) throw new IllegalStateException("Incomplete PDF");
        long start = out.getChannel().position();
        text("xref\n0 " + offsets.length + "\n0000000000 65535 f \n");
        for (int i = 1; i < offsets.length; i++)
            text(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i]));
        text("trailer\n<< /Size " + offsets.length + " /Root 1 0 R >>\nstartxref\n" + start + "\n%%EOF\n");
        out.getFD().sync();
        finished = true;
    }

    private void start(int id) throws IOException {
        offsets[id] = out.getChannel().position();
        text(id + " 0 obj\n");
    }

    private void object(int id, String body) throws IOException {
        start(id);
        text(body + "\nendobj\n");
    }

    private void text(String value) throws IOException {
        out.write(value.getBytes(StandardCharsets.ISO_8859_1));
    }

    @Override public void close() throws IOException { out.close(); }
}