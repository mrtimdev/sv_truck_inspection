package timdev.timdev.service;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AvatarStorageService {

    private static final long MAX_AVATAR_SIZE = 2 * 1024 * 1024;
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/gif", ".gif");

    private final Path avatarDirectory;

    public AvatarStorageService(@Value("${file.upload-dir}") String uploadDirectory) {
        this.avatarDirectory = Paths.get(uploadDirectory).toAbsolutePath().normalize().resolve("avatars");
    }

    public String store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }
        if (file.getSize() > MAX_AVATAR_SIZE) {
            throw new IllegalArgumentException("Avatar must be 2 MB or smaller.");
        }

        String extension = ALLOWED_TYPES.get(file.getContentType());
        if (extension == null || !isReadableImage(file)) {
            throw new IllegalArgumentException("Avatar must be a valid JPG, PNG, or GIF image.");
        }

        Files.createDirectories(avatarDirectory);
        String filename = UUID.randomUUID() + extension;
        Path destination = avatarDirectory.resolve(filename).normalize();
        if (!destination.getParent().equals(avatarDirectory)) {
            throw new IllegalArgumentException("Invalid avatar filename.");
        }
        file.transferTo(destination);
        return "/uploads/avatars/" + filename;
    }

    public void delete(String avatarPath) {
        if (avatarPath == null || !avatarPath.startsWith("/uploads/avatars/")) {
            return;
        }
        String filename = avatarPath.substring("/uploads/avatars/".length());
        Path candidate = avatarDirectory.resolve(filename).normalize();
        if (!candidate.getParent().equals(avatarDirectory)) {
            return;
        }
        try {
            Files.deleteIfExists(candidate);
        } catch (IOException ignored) {
            // A stale avatar file must not make an otherwise valid profile update fail.
        }
    }

    private boolean isReadableImage(MultipartFile file) throws IOException {
        try (InputStream input = file.getInputStream()) {
            BufferedImage image = ImageIO.read(input);
            return image != null && image.getWidth() > 0 && image.getHeight() > 0;
        }
    }
}
