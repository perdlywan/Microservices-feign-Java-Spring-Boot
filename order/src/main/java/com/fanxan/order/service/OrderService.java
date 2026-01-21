package com.fanxan.order.service;

import com.fanxan.order.config.ProductServiceClient;
import com.fanxan.order.dto.*;
import com.fanxan.order.entity.Order;
import com.fanxan.order.exception.InsufficientStockException;
import com.fanxan.order.exception.ProductNotFoundException;
import com.fanxan.order.repository.OrderRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {
    private final OrderRepository orderRepository;
    private final ProductServiceClient productServiceClient;
    private final RabbitTemplate rabbitTemplate;


    @Value("${spring.rabbitmq.exchange.name}")
    private String exchangeName;

    @Value("${spring.rabbitmq.routing.key}")
    private String routingKey;

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        log.info("Creating order for product: {} with quantity: {}",
                request.getProductId(), request.getQuantity());
        ApiResponse<ProductResponse> productResponse = productServiceClient.getProduct(request.getProductId());
        if(!productResponse.isSuccess() || productResponse.getData() == null) {
            throw new ProductNotFoundException(request.getProductId());
        }
        ProductResponse product = productResponse.getData();

        if(product.getStock() < request.getQuantity()){
            throw new InsufficientStockException(
                    request.getProductId(),
                    request.getQuantity(),
                    product.getStock()
            );
        }

        BigDecimal totalAmount = product.getPrice()
                .multiply(BigDecimal.valueOf(request.getQuantity()));

        Order order = Order.builder()
                .productId(product.getId())
                .productName(product.getName())
                .quantity(request.getQuantity())
                .price(product.getPrice())
                .totalAmount(totalAmount)
                .status(Order.OrderStatus.PENDING)
                .build();

        Order savedOrder = orderRepository.save(order);
        log.info("Order created with ID: {}", savedOrder.getId());

        StockUpdateMessage message = StockUpdateMessage.builder()
                .productId(product.getId())
                .quantity(request.getQuantity())
                .build();
        rabbitTemplate.convertAndSend(exchangeName, routingKey, message);
        log.info("Order created with ID: {}", savedOrder.getId());
        return mapToResponse(savedOrder);
    }

    private OrderResponse mapToResponse(Order order) {
        return OrderResponse.builder()
                .id(order.getId())
                .productId(order.getProductId())
                .productName(order.getProductName())
                .quantity(order.getQuantity())
                .price(order.getPrice())
                .totalAmount(order.getTotalAmount())
                .status(order.getStatus())
                .createdAt(order.getCreatedAt())
                .build();
    }
}
