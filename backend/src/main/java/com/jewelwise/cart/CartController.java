package com.jewelwise.cart;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartRepository cartRepository;

    public CartController(CartRepository cartRepository) {
        this.cartRepository = cartRepository;
    }

    @GetMapping
    public CartResponse getCart(@RequestParam(required = false, defaultValue = "") String token) {
        return cartRepository.getCart(token.trim());
    }

    @PostMapping("/items")
    public CartResponse addItem(@Valid @RequestBody CartItemRequest request) {
        return cartRepository.addItem(request.cartToken().trim(), request.productId().trim(), request.quantity());
    }

    @PutMapping("/items/{productId}")
    public CartResponse updateQuantity(
            @PathVariable String productId,
            @Valid @RequestBody UpdateCartQuantityRequest request) {
        return cartRepository.updateItemQuantity(request.cartToken().trim(), productId.trim(), request.quantity());
    }

    @DeleteMapping("/items/{productId}")
    public CartResponse removeItem(
            @PathVariable String productId,
            @RequestParam String token) {
        return cartRepository.removeItem(token.trim(), productId.trim());
    }

    @DeleteMapping
    public CartResponse clearCart(@RequestParam String token) {
        cartRepository.clearCart(token.trim());
        return cartRepository.getCart(token.trim());
    }
}
