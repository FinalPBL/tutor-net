package com.tutornet.profile.support;

import com.tutornet.profile.adapter.out.storage.FileValidation;
import com.tutornet.profile.application.port.out.UploadFile;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;

/** Runs inside the packaged runtime image, outside the Maven JVM. */
public final class RuntimeFileProbe {
    private RuntimeFileProbe() {}

    public static void main(String[] args) throws Exception {
        if (!"true".equals(System.getProperty("java.awt.headless"))) throw new IllegalStateException("Not headless");
        for (String format : new String[] {"png", "jpeg"}) {
            var bytes = new ByteArrayOutputStream();
            if (!ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), format, bytes))
                throw new IllegalStateException("Missing image encoder: " + format);
            String type = "image/" + format;
            if (!type.equals(FileValidation.read(new Fixture(bytes.toByteArray(), type), false)
                    .contentType())) throw new IllegalStateException("Image validation failed: " + format);
        }
        var bytes = new ByteArrayOutputStream();
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(bytes);
        }
        if (!"application/pdf"
                .equals(FileValidation.read(new Fixture(bytes.toByteArray(), "application/pdf"), true)
                        .contentType())) throw new IllegalStateException("PDF validation failed");
        System.out.println("RUNTIME_FILE_PROBE_PASS Java=" + System.getProperty("java.version"));
    }

    private record Fixture(byte[] bytes, String type) implements UploadFile {
        public boolean isEmpty() {
            return bytes.length == 0;
        }

        public long getSize() {
            return bytes.length;
        }

        public byte[] getBytes() {
            return bytes;
        }

        public String getContentType() {
            return type;
        }
    }
}
