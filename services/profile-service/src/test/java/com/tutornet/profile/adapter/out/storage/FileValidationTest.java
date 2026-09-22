package com.tutornet.profile.adapter.out.storage;

import static org.assertj.core.api.Assertions.*;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.support.TestUpload;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class FileValidationTest {
    @Test
    void parsesActualPdfAndRejectsHeaderOnlyForgery() throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument()) {
            pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdf.save(bytes);
        }
        assertThat(FileValidation.read(new TestUpload("file", "a.pdf", "application/pdf", bytes.toByteArray()), true)
                        .contentType())
                .isEqualTo("application/pdf");
        assertThatThrownBy(() -> FileValidation.read(
                        new TestUpload("file", "a.pdf", "application/pdf", "%PDF-1.4\n%%EOF".getBytes()), true))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void readsRealPngRegardlessOfFilename() throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", out);
        var file = new TestUpload("file", "avatar.exe", "image/png", out.toByteArray());
        assertThat(FileValidation.read(file, false).contentType()).isEqualTo("image/png");
    }

    @Test
    void rejectsSpoofedContentAndOversizedAvatar() {
        assertThatThrownBy(() ->
                        FileValidation.read(new TestUpload("file", "a.png", "image/png", "not png".getBytes()), false))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> FileValidation.read(
                        new TestUpload("file", "a.png", "image/png", new byte[5 * 1024 * 1024 + 1]), false))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsPdfAvatarAndContentTypeMismatch() throws Exception {
        assertThatThrownBy(() -> FileValidation.read(
                        new TestUpload("file", "a.pdf", "application/pdf", "%PDF-1.4\n%%EOF".getBytes()), false))
                .isInstanceOf(ApiException.class);
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", out);
        assertThatThrownBy(() ->
                        FileValidation.read(new TestUpload("file", "a.jpg", "image/jpeg", out.toByteArray()), true))
                .isInstanceOf(ApiException.class);
    }
}
