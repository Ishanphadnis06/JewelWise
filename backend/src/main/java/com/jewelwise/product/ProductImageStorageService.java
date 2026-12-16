package com.jewelwise.product;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class ProductImageStorageService {

    private static final long MAX_IMAGE_BYTES = 5L * 1024L * 1024L;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");

    private final Path uploadRoot;

    public ProductImageStorageService(
            @Value("${app.upload.dir:${JEWELWISE_UPLOAD_DIR:./uploads/products}}") String uploadDir
    ) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public String storeImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a product image file to upload.");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("Image file must be 5 MB or smaller.");
        }

        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().trim();
        String ext = extractExtension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("Only JPG, PNG, and WEBP product images are supported.");
        }

        byte[] header = new byte[12];
        int read;
        try (InputStream in = file.getInputStream()) {
            read = in.read(header);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to inspect uploaded image.", ex);
        }

        if (!matchesMagicBytes(header, read, ext)) {
            throw new IllegalArgumentException("Uploaded file content does not match a valid JPG, PNG, or WEBP image.");
        }

        try {
            Files.createDirectories(uploadRoot);
            String safeFileName = "prod-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16) + "." + ext;
            Path target = uploadRoot.resolve(safeFileName).normalize();
            if (!target.startsWith(uploadRoot)) {
                throw new IllegalArgumentException("Invalid upload file path.");
            }
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return "/api/products/images/" + safeFileName;
        } catch (IOException ex) {
            throw new IllegalStateException("Could not store uploaded product image on server.", ex);
        }
    }

    public LoadedImage loadImage(String filename) {
        if (filename == null || !filename.matches("^[a-zA-Z0-9._-]+$")) {
            throw new IllegalArgumentException("Invalid image filename.");
        }
        Path target = uploadRoot.resolve(filename).normalize();
        if (!target.startsWith(uploadRoot) || !Files.exists(target) || !Files.isRegularFile(target)) {
            return null;
        }
        try {
            Resource resource = new UrlResource(target.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                return null;
            }
            return new LoadedImage(resource, mediaTypeForExtension(extractExtension(filename)));
        } catch (MalformedURLException ex) {
            return null;
        }
    }

    public record LoadedImage(Resource resource, MediaType mediaType) {}

    private String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) return "";
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private MediaType mediaTypeForExtension(String ext) {
        return switch (ext) {
            case "png" -> MediaType.IMAGE_PNG;
            case "webp" -> MediaType.parseMediaType("image/webp");
            default -> MediaType.IMAGE_JPEG;
        };
    }

    private boolean matchesMagicBytes(byte[] h, int len, String ext) {
        if (len < 4) return false;
        if ("jpg".equals(ext) || "jpeg".equals(ext)) {
            return (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
        }
        if ("png".equals(ext)) {
            return (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
        }
        if ("webp".equals(ext)) {
            return len >= 12
                    && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                    && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P';
        }
        return false;
    }
}
