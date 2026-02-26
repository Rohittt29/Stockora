package com.stockora.order.service;

import com.stockora.order.dto.*;
import com.stockora.order.entity.Order;
import com.stockora.order.entity.OrderItem;
import com.stockora.order.exception.OrderCreationException;
import com.stockora.order.exception.ResourceNotFoundException;
import com.stockora.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final RestTemplate restTemplate;

    @Value("${app.product-service.url}")
    private String productServiceUrl;

    @Value("${app.inventory-service.url}")
    private String inventoryServiceUrl;

    @Value("${app.api.key}")
    private String apiKey;

    @Transactional
    public OrderResponse createOrder(OrderRequest request) {
        log.info("Processing order creation request");

        Order order = new Order();
        order.setOrderNumber(UUID.randomUUID().toString());
        order.setStatus("PLACED");

        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal totalPrice = BigDecimal.ZERO;

        HttpHeaders headers = new HttpHeaders();
        headers.set("x-api-key", apiKey);
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        for (OrderItemRequest itemRequest : request.getItems()) {
            // 1. Fetch Product to validate availability and get accurate price
            ProductResponse product;
            try {
                ResponseEntity<ProductResponse> response = restTemplate.exchange(
                        productServiceUrl + "/api/products/" + itemRequest.getProductId(),
                        HttpMethod.GET,
                        entity,
                        ProductResponse.class);
                product = response.getBody();
                if (product == null)
                    throw new ResourceNotFoundException("Product not found");
            } catch (Exception e) {
                log.error("Failed to fetch product {}", itemRequest.getProductId(), e);
                throw new OrderCreationException("Invalid Product ID: " + itemRequest.getProductId());
            }

            // 2. Add to Local Order Items
            OrderItem orderItem = OrderItem.builder()
                    .productId(itemRequest.getProductId())
                    .quantity(itemRequest.getQuantity())
                    .price(product.getPrice())
                    .order(order)
                    .build();
            orderItems.add(orderItem);

            totalPrice = totalPrice.add(product.getPrice().multiply(new BigDecimal(itemRequest.getQuantity())));

            // 3. Deduct Stock in Inventory Service synchronously
            // If this fails (e.g. 400 Bad Request due to insufficient stock),
            // a RestClientException is thrown, failing the transaction and rolling back DB
            // state.
            try {
                restTemplate.exchange(
                        inventoryServiceUrl + "/api/inventory/deduct?productId=" + itemRequest.getProductId()
                                + "&quantity=" + itemRequest.getQuantity(),
                        HttpMethod.POST,
                        entity,
                        Void.class);
            } catch (HttpClientErrorException.BadRequest e) {
                log.error("Stock deduction failed for product {}", itemRequest.getProductId(), e);
                throw new OrderCreationException("Insufficient stock for Product ID: " + itemRequest.getProductId());
            } catch (Exception e) {
                log.error("Inventory service unavailable for product {}", itemRequest.getProductId(), e);
                throw new OrderCreationException("Inventory Service unavailable");
            }
        }

        order.setItems(orderItems);
        order.setTotalPrice(totalPrice);

        Order savedOrder = orderRepository.save(order);
        log.info("Order created successfully with ID: {} and total price: {}", savedOrder.getId(),
                savedOrder.getTotalPrice());

        return mapToResponse(savedOrder);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrders() {
        log.info("Fetching all orders");
        return orderRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private OrderResponse mapToResponse(Order order) {
        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(item -> OrderItemResponse.builder()
                        .id(item.getId())
                        .productId(item.getProductId())
                        .quantity(item.getQuantity())
                        .price(item.getPrice())
                        .build())
                .collect(Collectors.toList());

        return OrderResponse.builder()
                .id(order.getId())
                .orderNumber(order.getOrderNumber())
                .totalPrice(order.getTotalPrice())
                .status(order.getStatus())
                .createdAt(order.getCreatedAt())
                .items(itemResponses)
                .build();
    }
}
