package com.thiqa.backend.thiqa.backend.controller;

import com.thiqa.backend.thiqa.backend.dto.OrderRequest;
import com.thiqa.backend.thiqa.backend.dto.OrderResponse;
import com.thiqa.backend.thiqa.backend.entity.Customer;
import com.thiqa.backend.thiqa.backend.service.OrderService;
import com.thiqa.backend.thiqa.backend.shared.GlobalResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/customer/orders")
@RequiredArgsConstructor
public class OrderController {

  private final OrderService orderService;

  @PostMapping
  public GlobalResponse<OrderResponse> place(@AuthenticationPrincipal Customer customer,
      @Valid @RequestBody OrderRequest request) {
    return new GlobalResponse<>(orderService.place(customer, request));
  }

  @GetMapping
  public GlobalResponse<List<OrderResponse>> myOrders(@AuthenticationPrincipal Customer customer) {
    return new GlobalResponse<>(orderService.myOrders(customer));
  }

  @PatchMapping("/{id}/cancel")
  public GlobalResponse<OrderResponse> cancel(@AuthenticationPrincipal Customer customer, @PathVariable Long id) {
    return new GlobalResponse<>(orderService.cancel(customer, id));
  }

  @GetMapping("/{id}")
  public GlobalResponse<OrderResponse> getOne(@AuthenticationPrincipal Customer customer,
      @PathVariable Long id) {
    return new GlobalResponse<>(orderService.getMine(customer, id));
  }

  @GetMapping("/cod-allowed")
  public GlobalResponse<Boolean> codAllowed(@AuthenticationPrincipal Customer customer,
      @RequestParam Long storeId,
      @RequestParam BigDecimal total) {
    return new GlobalResponse<>(orderService.codAllowed(customer, storeId, total));
  }
}