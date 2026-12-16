package com.jewelwise.admin;

import com.jewelwise.auth.AuthContext;
import com.jewelwise.product.AdminProductRequest;
import com.jewelwise.product.ProductImageStorageService;
import com.jewelwise.product.ProductRepository;
import com.jewelwise.product.ProductResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {

    private final ProductRepository productRepository;
    private final ProductImageStorageService imageStorageService;

    public AdminProductController(ProductRepository productRepository, ProductImageStorageService imageStorageService) {
        this.productRepository = productRepository;
        this.imageStorageService = imageStorageService;
    }

    @GetMapping
    public ResponseEntity<List<ProductResponse>> listAllProducts(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean available) {
        AuthContext.requireAdmin();
        return ResponseEntity.ok(productRepository.searchAllForAdmin(q, category, available));
    }

    @PostMapping
    public ResponseEntity<ProductResponse> createProduct(@Valid @RequestBody AdminProductRequest request) {
        AuthContext.requireAdmin();
        return ResponseEntity.status(HttpStatus.CREATED).body(productRepository.createProduct(request));
    }

    @PutMapping("/{productId}")
    public ResponseEntity<ProductResponse> updateProduct(
            @PathVariable String productId,
            @Valid @RequestBody AdminProductRequest request) {
        AuthContext.requireAdmin();
        return ResponseEntity.ok(productRepository.updateProduct(productId, request));
    }

    @PatchMapping("/{productId}/availability")
    public ResponseEntity<ProductResponse> setAvailability(
            @PathVariable String productId,
            @RequestBody Map<String, Object> body) {
        AuthContext.requireAdmin();
        Object raw = body != null ? body.get("available") : null;
        if (raw == null) {
            throw new IllegalArgumentException("Field 'available' (boolean) is required.");
        }
        boolean available = raw instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(raw));
        return ResponseEntity.ok(productRepository.setAvailability(productId, available));
    }

    @PatchMapping("/{productId}/stock")
    public ResponseEntity<ProductResponse> updateStock(
            @PathVariable String productId,
            @RequestBody Map<String, Object> body) {
        AuthContext.requireAdmin();
        Object raw = body != null ? body.get("stockQuantity") : null;
        if (raw == null) {
            throw new IllegalArgumentException("Field 'stockQuantity' (integer >= 0) is required.");
        }
        int stock = raw instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(raw));
        return ResponseEntity.ok(productRepository.updateStock(productId, stock));
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<Map<String, String>> deleteProduct(@PathVariable String productId) {
        AuthContext.requireAdmin();
        productRepository.deleteProduct(productId);
        return ResponseEntity.ok(Map.of("message", "Product '" + productId + "' deleted cleanly."));
    }

    @PostMapping("/upload-image")
    public ResponseEntity<Map<String, String>> uploadImage(@RequestParam("file") MultipartFile file) {
        AuthContext.requireAdmin();
        String imageUrl = imageStorageService.storeImage(file);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("imageUrl", imageUrl));
    }
}
