package com.jewelwise.order;

import com.jewelwise.auth.AuthContext;
import com.jewelwise.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        OrderResponse created = orderService.createOrder(request);
        HttpStatus status = created.idempotentReplay() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(created);
    }

    @PostMapping("/{orderId}/payment")
    public ResponseEntity<OrderResponse> processSimulatedPayment(
            @PathVariable String orderId,
            @Valid @RequestBody SimulatedPaymentRequest request) {
        return ResponseEntity.ok(orderService.processSimulatedPayment(orderId.trim(), request));
    }

    @GetMapping("/my")
    public ResponseEntity<List<OrderResponse>> getMyOrders() {
        AuthenticatedUser user = AuthContext.requireAuthenticated();
        return ResponseEntity.ok(orderService.getOrdersForUser(user.userId()));
    }

    @GetMapping("/my/{orderId}")
    public ResponseEntity<OrderResponse> getMyOrder(@PathVariable String orderId) {
        AuthenticatedUser user = AuthContext.requireAuthenticated();
        return ResponseEntity.ok(orderService.getUserOrder(user.userId(), orderId.trim()));
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable String orderId) {
        return ResponseEntity.ok(orderService.getOrder(orderId.trim()));
    }
}
