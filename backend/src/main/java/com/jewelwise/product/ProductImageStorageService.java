package com.jewelwise.product;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent product image storage supporting:
 * 1. Local / mounted persistent volume storage (default: JEWELWISE_UPLOAD_DIR=./uploads/products)
 * 2. Optional S3-compatible object storage (AWS S3, Cloudflare R2, MinIO) via JEWELWISE_STORAGE_MODE=s3
 *
 * All uploaded images continue to be served transparently at GET /api/products/images/{filename}.
 */
@Service
public class ProductImageStorageService {

    private static final Logger log = LoggerFactory.getLogger(ProductImageStorageService.class);

    private static final long MAX_IMAGE_BYTES = 5L * 1024L * 1024L;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final DateTimeFormatter AMZ_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final DateTimeFormatter DATE_STAMP_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final StorageMode storageMode;
    private final Path uploadRoot;
    private final String s3Bucket;
    private final String s3Region;
    private final String s3Endpoint;
    private final String s3AccessKey;
    private final String s3SecretKey;
    private final String s3Prefix;
    private final HttpClient httpClient;

    public enum StorageMode {
        FILESYSTEM,
        S3
    }

    public ProductImageStorageService(String uploadDir) {
        this("filesystem", uploadDir, "", "us-east-1", "", "", "", "products/");
    }

    @Autowired
    public ProductImageStorageService(
            @Value("${app.upload.storage-mode:${JEWELWISE_STORAGE_MODE:filesystem}}") String storageModeRaw,
            @Value("${app.upload.dir:${JEWELWISE_UPLOAD_DIR:./uploads/products}}") String uploadDir,
            @Value("${app.upload.s3.bucket:${JEWELWISE_S3_BUCKET:}}") String s3Bucket,
            @Value("${app.upload.s3.region:${JEWELWISE_S3_REGION:us-east-1}}") String s3Region,
            @Value("${app.upload.s3.endpoint:${JEWELWISE_S3_ENDPOINT:}}") String s3Endpoint,
            @Value("${app.upload.s3.access-key:${JEWELWISE_S3_ACCESS_KEY:}}") String s3AccessKey,
            @Value("${app.upload.s3.secret-key:${JEWELWISE_S3_SECRET_KEY:}}") String s3SecretKey,
            @Value("${app.upload.s3.prefix:${JEWELWISE_S3_PREFIX:products/}}") String s3Prefix
    ) {
        this.storageMode = "s3".equalsIgnoreCase(storageModeRaw == null ? "" : storageModeRaw.trim())
                ? StorageMode.S3
                : StorageMode.FILESYSTEM;
        String safeUploadDir = (uploadDir == null || uploadDir.isBlank()) ? "./uploads/products" : uploadDir.trim();
        this.uploadRoot = Paths.get(safeUploadDir).toAbsolutePath().normalize();
        this.s3Bucket = s3Bucket == null ? "" : s3Bucket.trim();
        this.s3Region = (s3Region == null || s3Region.isBlank()) ? "us-east-1" : s3Region.trim();
        this.s3Endpoint = s3Endpoint == null ? "" : s3Endpoint.trim().replaceAll("/+$", "");
        this.s3AccessKey = s3AccessKey == null ? "" : s3AccessKey.trim();
        this.s3SecretKey = s3SecretKey == null ? "" : s3SecretKey.trim();
        String normalizedPrefix = (s3Prefix == null ? "products/" : s3Prefix.trim()).replaceAll("^/+", "");
        if (!normalizedPrefix.isEmpty() && !normalizedPrefix.endsWith("/")) {
            normalizedPrefix += "/";
        }
        this.s3Prefix = normalizedPrefix;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @PostConstruct
    public void validateStorageReadiness() {
        if (storageMode == StorageMode.S3) {
            if (s3Bucket.isBlank() || s3AccessKey.isBlank() || s3SecretKey.isBlank()) {
                throw new IllegalStateException(
                        "JEWELWISE_STORAGE_MODE=s3 requires JEWELWISE_S3_BUCKET, JEWELWISE_S3_ACCESS_KEY, and JEWELWISE_S3_SECRET_KEY.");
            }
            log.info("JewelWise product image storage initialized in S3 mode (bucket={}, prefix={}).", s3Bucket, s3Prefix);
            return;
        }

        String normalizedUnix = uploadRoot.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
        if (normalizedUnix.startsWith("/tmp/") || normalizedUnix.equals("/tmp")
                || normalizedUnix.contains("/target/") || normalizedUnix.contains("/build/")) {
            log.warn("Product image upload directory '{}' appears temporary or inside a build folder. Configure JEWELWISE_UPLOAD_DIR to a persistent path or mounted volume for production.", uploadRoot);
        }

        try {
            Files.createDirectories(uploadRoot);
            if (!Files.isWritable(uploadRoot)) {
                throw new IllegalStateException("Upload directory is not writable: " + uploadRoot);
            }
            log.info("JewelWise product image storage initialized in FILESYSTEM mode at {}.", uploadRoot);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to initialize persistent product image directory at " + uploadRoot, ex);
        }
    }

    public StorageMode getStorageMode() {
        return storageMode;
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

        byte[] payloadBytes;
        try {
            payloadBytes = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read uploaded image.", ex);
        }

        if (payloadBytes.length == 0 || payloadBytes.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("Image file must be non-empty and 5 MB or smaller.");
        }
        if (!matchesMagicBytes(payloadBytes, payloadBytes.length, ext)) {
            throw new IllegalArgumentException("Uploaded file content does not match a valid JPG, PNG, or WEBP image.");
        }

        String safeFileName = "prod-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16) + "." + ext;
        if (storageMode == StorageMode.S3) {
            putObjectToS3(safeFileName, payloadBytes, mediaTypeForExtension(ext));
            return "/api/products/images/" + safeFileName;
        }

        try {
            Files.createDirectories(uploadRoot);
            Path target = uploadRoot.resolve(safeFileName).normalize();
            if (!target.startsWith(uploadRoot)) {
                throw new IllegalArgumentException("Invalid upload file path.");
            }
            try (InputStream in = new java.io.ByteArrayInputStream(payloadBytes)) {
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
        String ext = extractExtension(filename);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            return null;
        }

        if (storageMode == StorageMode.S3) {
            return getObjectFromS3(filename, mediaTypeForExtension(ext));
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
            return new LoadedImage(resource, mediaTypeForExtension(ext));
        } catch (MalformedURLException ex) {
            return null;
        }
    }

    public record LoadedImage(Resource resource, MediaType mediaType) {}

    private void putObjectToS3(String filename, byte[] bytes, MediaType contentType) {
        try {
            S3Target target = resolveS3Target(filename);
            HttpRequest request = signS3Request("PUT", target, bytes, contentType.toString());
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("S3 image upload failed with HTTP " + response.statusCode());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while uploading image to S3 storage.", ex);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not upload product image to S3-compatible storage.", ex);
        }
    }

    private LoadedImage getObjectFromS3(String filename, MediaType fallbackMediaType) {
        try {
            S3Target target = resolveS3Target(filename);
            HttpRequest request = signS3Request("GET", target, new byte[0], null);
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 404 || response.statusCode() == 403) {
                return null;
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300 || response.body() == null) {
                throw new IllegalStateException("S3 image fetch failed with HTTP " + response.statusCode());
            }
            return new LoadedImage(new ByteArrayResource(response.body()), fallbackMediaType);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException ex) {
            log.warn("Failed to load image '{}' from S3 storage: {}", filename, ex.getMessage());
            return null;
        }
    }

    private S3Target resolveS3Target(String filename) {
        String keyPath = "/" + s3Prefix + filename;
        if (!s3Endpoint.isEmpty()) {
            URI base = URI.create(s3Endpoint);
            String pathPrefix = base.getPath() == null ? "" : base.getPath().replaceAll("/+$", "");
            String canonicalUri = pathPrefix + "/" + s3Bucket + keyPath;
            URI fullUri = URI.create(s3Endpoint + "/" + s3Bucket + keyPath);
            String hostHeader = base.getPort() > 0 ? base.getHost() + ":" + base.getPort() : base.getHost();
            return new S3Target(fullUri, hostHeader, canonicalUri);
        }
        String host = s3Bucket + ".s3." + s3Region + ".amazonaws.com";
        URI fullUri = URI.create("https://" + host + keyPath);
        return new S3Target(fullUri, host, keyPath);
    }

    private HttpRequest signS3Request(String method, S3Target target, byte[] payload, String contentType) {
        try {
            ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
            String amzDate = AMZ_DATE_FMT.format(now);
            String dateStamp = DATE_STAMP_FMT.format(now);
            String payloadHash = sha256Hex(payload);

            StringBuilder canonicalHeaders = new StringBuilder();
            String signedHeaders;
            if (contentType != null && !contentType.isBlank()) {
                canonicalHeaders.append("content-type:").append(contentType).append('\n');
                canonicalHeaders.append("host:").append(target.hostHeader()).append('\n');
                canonicalHeaders.append("x-amz-content-sha256:").append(payloadHash).append('\n');
                canonicalHeaders.append("x-amz-date:").append(amzDate).append('\n');
                signedHeaders = "content-type;host;x-amz-content-sha256;x-amz-date";
            } else {
                canonicalHeaders.append("host:").append(target.hostHeader()).append('\n');
                canonicalHeaders.append("x-amz-content-sha256:").append(payloadHash).append('\n');
                canonicalHeaders.append("x-amz-date:").append(amzDate).append('\n');
                signedHeaders = "host;x-amz-content-sha256;x-amz-date";
            }

            String canonicalRequest = method + "\n"
                    + target.canonicalUri() + "\n\n"
                    + canonicalHeaders + "\n"
                    + signedHeaders + "\n"
                    + payloadHash;

            String credentialScope = dateStamp + "/" + s3Region + "/s3/aws4_request";
            String stringToSign = "AWS4-HMAC-SHA256\n"
                    + amzDate + "\n"
                    + credentialScope + "\n"
                    + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

            byte[] signingKey = getSignatureKey(s3SecretKey, dateStamp, s3Region, "s3");
            String signature = bytesToHex(hmacSha256(signingKey, stringToSign));
            String authorization = "AWS4-HMAC-SHA256 Credential=" + s3AccessKey + "/" + credentialScope
                    + ", SignedHeaders=" + signedHeaders
                    + ", Signature=" + signature;

            HttpRequest.Builder builder = HttpRequest.newBuilder(target.uri())
                    .timeout(Duration.ofSeconds(20))
                    .header("x-amz-date", amzDate)
                    .header("x-amz-content-sha256", payloadHash)
                    .header("Authorization", authorization);

            if (contentType != null && !contentType.isBlank()) {
                builder.header("Content-Type", contentType);
            }
            if ("PUT".equals(method)) {
                builder.PUT(HttpRequest.BodyPublishers.ofByteArray(payload));
            } else {
                builder.GET();
            }
            return builder.build();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign S3 storage request.", ex);
        }
    }

    private record S3Target(URI uri, String hostHeader, String canonicalUri) {}

    private static byte[] hmacSha256(byte[] key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] getSignatureKey(String secretKey, String dateStamp, String region, String service) throws Exception {
        byte[] kSecret = ("AWS4" + secretKey).getBytes(StandardCharsets.UTF_8);
        byte[] kDate = hmacSha256(kSecret, dateStamp);
        byte[] kRegion = hmacSha256(kDate, region);
        byte[] kService = hmacSha256(kRegion, service);
        return hmacSha256(kService, "aws4_request");
    }

    private static String sha256Hex(byte[] bytes) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return bytesToHex(md.digest(bytes));
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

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
