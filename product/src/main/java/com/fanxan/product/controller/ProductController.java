package com.fanxan.product.controller;

import com.fanxan.product.dto.ApiResponse;
import com.fanxan.product.dto.CreateProductRequest;
import com.fanxan.product.dto.ProductResponse;
import com.fanxan.product.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@Slf4j
public class ProductController {

    private final ProductService productService;

    @PostMapping
    public ResponseEntity<ApiResponse<ProductResponse>> createProduct(
            @Valid @RequestBody CreateProductRequest request) {
        log.info("Received request to create product: {}", request.getName());

        ProductResponse product = productService.createProduct(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Product created successfully", product));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProductResponse>>> getAllProducts() {
        log.info("Received request to get all products");

        List<ProductResponse> products = productService.getAllProducts();

        return ResponseEntity.ok(
                ApiResponse.success("Products retrieved successfully", products));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProductResponse>> getProductById(@PathVariable Long id) {
        log.info("Received request to get product with id: {}", id);

        ProductResponse product = productService.getProductById(id);

        return ResponseEntity.ok(
                ApiResponse.success("Product retrieved successfully", product));
    }

    @PutMapping("/{id}/stock")
    public ResponseEntity<ApiResponse<ProductResponse>> updateStock(
            @PathVariable Long id,
            @RequestParam Integer stock) {
        log.info("Received request to update stock for product {} to {}", id, stock);

        ProductResponse product = productService.updateStock(id, stock);

        return ResponseEntity.ok(
                ApiResponse.success("Stock updated successfully", product));
    }
}
