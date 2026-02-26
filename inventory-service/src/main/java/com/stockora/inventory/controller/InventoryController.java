package com.stockora.inventory.controller;

import com.stockora.inventory.dto.InventoryRequest;
import com.stockora.inventory.dto.InventoryResponse;
import com.stockora.inventory.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @PostMapping("/add")
    public ResponseEntity<InventoryResponse> addStock(@Valid @RequestBody InventoryRequest request) {
        return new ResponseEntity<>(inventoryService.addOrUpdateStock(request), HttpStatus.OK);
    }
    
    @PutMapping("/update")
    public ResponseEntity<InventoryResponse> updateStock(@Valid @RequestBody InventoryRequest request) {
        return new ResponseEntity<>(inventoryService.updateStock(request), HttpStatus.OK);
    }

    @GetMapping("/{productId}")
    public ResponseEntity<InventoryResponse> checkStock(@PathVariable Long productId) {
        return ResponseEntity.ok(inventoryService.checkStock(productId));
    }

    @PostMapping("/deduct")
    public ResponseEntity<Void> deductStock(@RequestParam Long productId, @RequestParam Integer quantity) {
        inventoryService.deductStock(productId, quantity);
        return ResponseEntity.ok().build();
    }
}
