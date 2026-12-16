package com.jewelwise.product;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductRepository products;
    private final ProductImageStorageService imageStorage;

    @Autowired
    public ProductController(ProductRepository products, ProductImageStorageService imageStorage) {
        this.products = products;
        this.imageStorage = imageStorage;
    }

    public ProductController(ProductRepository products) {
        this(products, null);
    }

    @GetMapping
    public List<ProductResponse> getProducts(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String material,
            @RequestParam(required = false) String outfit,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String audience,
            @RequestParam(required = false) BigDecimal minBudget,
            @RequestParam(required = false) BigDecimal maxBudget,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String collection) {
        return products.search(q, category, material, outfit, type, audience, minBudget, maxBudget, sort, collection);
    }

    public List<ProductResponse> getProducts(
            String q,
            String category,
            String material,
            String outfit,
            String type,
            String audience,
            BigDecimal minBudget,
            BigDecimal maxBudget,
            String sort) {
        return products.search(q, category, material, outfit, type, audience, minBudget, maxBudget, sort, null);
    }

    @GetMapping("/meta")
    public Map<String, Object> getCatalogueMetadata() {
        return products.getCatalogueMetadata();
    }

    @GetMapping("/images/{filename}")
    public ResponseEntity<Resource> getUploadedProductImage(@PathVariable String filename) {
        if (imageStorage == null) {
            return ResponseEntity.notFound().build();
        }
        ProductImageStorageService.LoadedImage loaded = imageStorage.loadImage(filename);
        if (loaded == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(loaded.mediaType())
                .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic())
                .body(loaded.resource());
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ProductResponse> getProduct(@PathVariable String productId) {
        return products.findById(productId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.<ProductResponse>notFound().build());
    }
}
