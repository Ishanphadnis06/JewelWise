package com.jewelwise.product;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductRepository products;

    public ProductController(ProductRepository products) {
        this.products = products;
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

    @GetMapping("/{productId}")
    public ResponseEntity<ProductResponse> getProduct(@PathVariable String productId) {
        return products.findById(productId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.<ProductResponse>notFound().build());
    }
}
