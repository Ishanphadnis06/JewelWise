package com.jewelwise;

import com.jewelwise.product.ProductImageStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class DeploymentReadinessTests {

    @Autowired
    private ProductImageStorageService configuredImageStorage;

    @Test
    void configuredImageStorageDefaultsToFilesystemMode() {
        assertEquals(ProductImageStorageService.StorageMode.FILESYSTEM, configuredImageStorage.getStorageMode());
    }

    @Test
    void persistentFilesystemStorageValidatesStoresLoadsAndBlocksPathTraversal(@TempDir Path tempDir) throws Exception {
        ProductImageStorageService storage = new ProductImageStorageService(tempDir.toString());
        storage.validateStorageReadiness();

        // Valid PNG magic bytes
        byte[] validPng = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        MockMultipartFile pngFile = new MockMultipartFile("file", "ring.png", "image/png", validPng);

        String url = storage.storeImage(pngFile);
        assertTrue(url.startsWith("/api/products/images/prod-"));
        assertTrue(url.endsWith(".png"));

        String filename = url.substring("/api/products/images/".length());
        assertTrue(Files.exists(tempDir.resolve(filename)));

        ProductImageStorageService.LoadedImage loaded = storage.loadImage(filename);
        assertNotNull(loaded);
        assertEquals("image/png", loaded.mediaType().toString());

        // Reject spoofed extension / magic bytes
        MockMultipartFile spoofed = new MockMultipartFile("file", "evil.png", "image/png", "not-a-png".getBytes());
        assertThrows(IllegalArgumentException.class, () -> storage.storeImage(spoofed));

        // Reject path traversal
        assertThrows(IllegalArgumentException.class, () -> storage.loadImage("../application.properties"));
    }
}
