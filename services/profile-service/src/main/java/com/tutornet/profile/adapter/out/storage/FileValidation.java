package com.tutornet.profile.adapter.out.storage;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.out.UploadFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;

public final class FileValidation {
    private FileValidation() {}

    public record Upload(byte[] bytes, String contentType) {}

    public static Upload read(UploadFile file, boolean certificate) {
        long limit = (certificate ? 10 : 5) * 1024L * 1024;
        if (file.isEmpty() || file.getSize() > limit) throw ApiException.invalid("file", "Empty or oversized file");
        try {
            byte[] bytes = file.getBytes();
            String type;
            if (bytes.length >= 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
                if (!certificate) throw ApiException.invalid("file", "Avatar must be JPEG or PNG");
                try (var pdf = org.apache.pdfbox.Loader.loadPDF(bytes)) {
                    if (pdf.isEncrypted() || pdf.getNumberOfPages() == 0)
                        throw ApiException.invalid("file", "PDF must be readable and contain a page");
                }
                type = "application/pdf";
            } else {
                boolean png = bytes.length > 8
                        && bytes[0] == (byte) 137
                        && bytes[1] == 80
                        && bytes[2] == 78
                        && bytes[3] == 71;
                boolean jpg =
                        bytes.length > 3 && bytes[0] == (byte) 255 && bytes[1] == (byte) 216 && bytes[2] == (byte) 255;
                if (!png && !jpg) throw ApiException.invalid("file", "Use JPEG, PNG or certificate PDF");
                try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                    var readers = ImageIO.getImageReaders(stream);
                    if (!readers.hasNext()) throw ApiException.invalid("file", "Invalid image");
                    var reader = readers.next();
                    try {
                        reader.setInput(stream);
                        if ((long) reader.getWidth(0) * reader.getHeight(0) > 25000000)
                            throw ApiException.invalid("file", "Image exceeds 25 megapixels");
                        if (reader.read(0) == null) throw ApiException.invalid("file", "Invalid image");
                    } finally {
                        reader.dispose();
                    }
                }
                type = png ? "image/png" : "image/jpeg";
            }
            if (!type.equalsIgnoreCase(file.getContentType()))
                throw ApiException.invalid("file", "Content does not match Content-Type");
            return new Upload(bytes, type);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.invalid("file", "Unreadable file");
        }
    }
}
