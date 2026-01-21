package com.fanxan.product.messaging;

import com.fanxan.product.dto.StockUpdateMessage;
import com.fanxan.product.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class StockUpdateConsumer {
    private final ProductService productService;

    @RabbitListener(queues = "${rabbitmq.queue.name}")
    public void consumeStockUpdateMessage(StockUpdateMessage message) {
        log.info("Received stock update message: {}", message);
        try{
            productService.reduceStock(message.getProductId(), message.getQuantity());
        }catch (Exception e){
            log.error("error processing stock update message: {}", e.getMessage());
        }
    }
}
