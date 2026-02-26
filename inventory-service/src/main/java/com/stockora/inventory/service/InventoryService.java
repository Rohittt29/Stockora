package com.stockora.inventory.service;

import com.stockora.inventory.dto.InventoryRequest;
import com.stockora.inventory.dto.InventoryResponse;
import com.stockora.inventory.entity.Inventory;
import com.stockora.inventory.exception.InsufficientStockException;
import com.stockora.inventory.exception.ResourceNotFoundException;
import com.stockora.inventory.repository.InventoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final RestTemplate restTemplate;

    @Value("${app.product-service.url}")
    private String productServiceUrl;

    @Value("${app.api.key}")
    private String apiKey;

    @Transactional
    public InventoryResponse addOrUpdateStock(InventoryRequest request) {
        log.info("Updating stock for product ID: {}", request.getProductId());
        
        // Sync with product service (ensure product exists)
        String url = productServiceUrl + "/api/products/" + request.getProductId();
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-api-key", apiKey);
        HttpEntity<String> entity = new HttpEntity<>(headers);
        
        try {
            ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.GET, entity, String.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new ResourceNotFoundException("Product not found in Product Service");
            }
        } catch (Exception e) {
            log.error("Failed to verify product existence", e);
            throw new ResourceNotFoundException("Product not found in Product Service or Service Unavailable");
        }

        Inventory inventory = inventoryRepository.findByProductId(request.getProductId())
                .orElse(Inventory.builder()
                        .productId(request.getProductId())
                        .quantity(0)
                        .build());
                        
        inventory.setQuantity(inventory.getQuantity() + request.getQuantity());
        Inventory saved = inventoryRepository.save(inventory);
        return mapToResponse(saved);
    }

    @Transactional
    public InventoryResponse updateStock(InventoryRequest request) {
        Inventory inventory = inventoryRepository.findByProductId(request.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product ID: " + request.getProductId()));
        inventory.setQuantity(request.getQuantity());
        return mapToResponse(inventoryRepository.save(inventory));
    }

    @Transactional(readOnly = true)
    public InventoryResponse checkStock(Long productId) {
        log.info("Checking stock for product ID: {}", productId);
        return inventoryRepository.findByProductId(productId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product ID: " + productId));
    }

    @Transactional
    public void deductStock(Long productId, Integer quantityToDeduct) {
        log.info("Deducting {} stock for product ID: {}", quantityToDeduct, productId);
        Inventory inventory = inventoryRepository.findByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product ID: " + productId));

        if (inventory.getQuantity() < quantityToDeduct) {
            log.error("Insufficient stock for product ID: {}. Requested: {}, Available: {}", productId, quantityToDeduct, inventory.getQuantity());
            throw new InsufficientStockException("Insufficient stock for product ID: " + productId + ". Available: " + inventory.getQuantity());
        }

        inventory.setQuantity(inventory.getQuantity() - quantityToDeduct);
        inventoryRepository.save(inventory);
        log.info("Successfully deducted stock for product ID: {}. Remaining: {}", productId, inventory.getQuantity());
    }

    private InventoryResponse mapToResponse(Inventory inventory) {
        return InventoryResponse.builder()
                .id(inventory.getId())
                .productId(inventory.getProductId())
                .quantity(inventory.getQuantity())
                .available(inventory.getQuantity() > 0)
                .build();
    }
}
