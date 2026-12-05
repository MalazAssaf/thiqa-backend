package com.thiqa.backend.thiqa.backend.service;

import com.thiqa.backend.thiqa.backend.dto.ScoreBreakdown;
import com.thiqa.backend.thiqa.backend.entity.Customer;
import com.thiqa.backend.thiqa.backend.entity.Order;
import com.thiqa.backend.thiqa.backend.entity.OrderStatus;
import com.thiqa.backend.thiqa.backend.entity.PaymentMethod;
import com.thiqa.backend.thiqa.backend.repository.OrderRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ScoreService {

  // Shape of commitment-model.json, exported from commitment-score.ipynb (section
  // 7)
  private record Feature(double weight, double mean, double scale) {
  }

  private record Model(double intercept, List<String> logFeatures, Map<String, Feature> features) {
  }

  // One order can lower the score by at most this many points below the
  // customer's history score
  private static final double CAP = 10;

  private static final List<OrderStatus> CUSTOMER_OUTCOMES = List.of(OrderStatus.DELIVERED, OrderStatus.REFUSED,
      OrderStatus.CANCELLED);

  private final OrderRepository orderRepository;
  private Model model;

  @PostConstruct
  void loadModel() throws IOException {
    try (InputStream in = new ClassPathResource("commitment-model.json").getInputStream()) {
      model = new ObjectMapper().readValue(in, Model.class);
    }
  }

  // History score: for an order of the customer's usual size (My score page)
  public Integer score(Customer customer) {
    return breakdown(customer).score();
  }

  // Score for a specific order: history score, lowered by at most CAP points if
  // this order is unusually large.
  // An order never raises the score, so customers can't unlock COD with small
  // orders.
  public Integer score(Customer customer, BigDecimal orderTotal) {
    List<Order> history = orderRepository.findByCustomerAndStatusIn(customer, CUSTOMER_OUTCOMES);
    if (history.isEmpty()) {
      return null;
    }
    double usual = predict(history, 1.0);
    double thisOrder = predict(history, valueRatio(history, orderTotal));
    return (int) Math.round(Math.max(usual - CAP, Math.min(usual, thisOrder)));
  }

  public ScoreBreakdown breakdown(Customer customer) {
    List<Order> orders = orderRepository.findByCustomerAndStatusIn(customer, CUSTOMER_OUTCOMES);

    int received = 0, prepaid = 0, delayed = 0, cancelled = 0, refused = 0;

    for (Order o : orders) {
      switch (o.getStatus()) {
        case DELIVERED -> {
          if (o.isDelayed())
            delayed++;
          else if (o.getPaymentMethod() == PaymentMethod.CARD)
            prepaid++;
          else
            received++;
        }
        case CANCELLED -> cancelled++;
        case REFUSED -> refused++;
        default -> {
        }
      }
    }

    Integer score = orders.isEmpty() ? null : (int) Math.round(predict(orders, 1.0));
    return new ScoreBreakdown(score, received, prepaid, delayed, cancelled, refused, orders.size());
  }

  // This order's value compared with the customer's average order (same as the
  // notebook, capped at 20)
  private double valueRatio(List<Order> history, BigDecimal orderTotal) {
    double avg = history.stream().mapToDouble(o -> o.getTotal().doubleValue()).average().orElse(0);
    double value = orderTotal.doubleValue();
    if (avg == 0) {
      return value == 0 ? 1 : 20;
    }
    return Math.min(20, value / avg);
  }

  // Applies the trained model and returns a score out of 100 (not rounded)
  private double predict(List<Order> history, double valueRatio) {
    int total = history.size();
    int cancelled = 0, refused = 0, delayed = 0, card = 0, items = 0;
    Order last = history.get(0);

    for (Order o : history) {
      if (o.getStatus() == OrderStatus.CANCELLED)
        cancelled++;
      if (o.getStatus() == OrderStatus.REFUSED)
        refused++;
      if (o.getStatus() == OrderStatus.DELIVERED && o.isDelayed())
        delayed++;
      if (o.getPaymentMethod() == PaymentMethod.CARD)
        card++;
      items += o.getItems().size();
      if (o.getCreatedAt().isAfter(last.getCreatedAt()))
        last = o;
    }

    // 1. Features, with the same names as in the notebook
    Map<String, Double> x = new HashMap<>();
    x.put("prior_orders", (double) total);
    x.put("prior_cancel_rate", (double) cancelled / total);
    x.put("prior_refuse_rate", (refused + 0.5 * delayed) / total); // a delayed order counts as half a refusal
    x.put("prior_prepaid_rate", (double) card / total);
    x.put("days_since_last", (double) Math.max(0, ChronoUnit.DAYS.between(last.getCreatedAt(), LocalDateTime.now())));
    x.put("last_failed", (last.getStatus() == OrderStatus.CANCELLED || last.getStatus() == OrderStatus.REFUSED) ? 1.0
        : last.isDelayed() ? 0.5 : 0.0);
    x.put("prior_avg_items", (double) items / total);
    x.put("value_ratio", valueRatio);

    // 2. Log, scale, and weighted sum, using the numbers from the JSON file
    double z = model.intercept();
    for (Map.Entry<String, Feature> e : model.features().entrySet()) {
      double v = x.get(e.getKey());
      if (model.logFeatures().contains(e.getKey()))
        v = Math.log1p(v);
      Feature f = e.getValue();
      z += f.weight() * (v - f.mean()) / f.scale();
    }

    // 3. Probability of failure -> score out of 100
    double pFail = 1 / (1 + Math.exp(-z));
    return (1 - pFail) * 100;
  }
}