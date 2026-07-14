package timdev.timdev.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class AvatarStorageServiceTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void storesValidImageWithGeneratedFilenameAndCanDeleteIt() throws Exception {
        AvatarStorageService service = new AvatarStorageService(temporaryDirectory.toString());
        MockMultipartFile image = new MockMultipartFile(
                "avatarFile", "profile.png", "image/png", validPng());

        String publicPath = service.store(image);

        assertThat(publicPath).startsWith("/uploads/avatars/").endsWith(".png");
        Path storedFile = temporaryDirectory.resolve(publicPath.substring("/uploads/".length()));
        assertThat(storedFile).exists();

        service.delete(publicPath);
        assertThat(Files.exists(storedFile)).isFalse();
    }

    @Test
    void rejectsContentThatIsNotAReadableImage() {
        AvatarStorageService service = new AvatarStorageService(temporaryDirectory.toString());
        MockMultipartFile fakeImage = new MockMultipartFile(
                "avatarFile", "profile.png", "image/png", "not an image".getBytes());

        assertThatThrownBy(() -> service.store(fakeImage))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("valid JPG, PNG, or GIF");
    }

    private byte[] validPng() throws Exception {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
