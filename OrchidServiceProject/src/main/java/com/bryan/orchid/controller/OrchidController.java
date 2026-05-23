package com.bryan.orchid.controller;

import com.bryan.orchid.dto.OrchidDTO;
import com.bryan.orchid.entity.Orchid;
import com.bryan.orchid.service.OrchidService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orchids")
@RequiredArgsConstructor
public class OrchidController {

    private final OrchidService orchidService;

    @GetMapping("/{id}")
    public ResponseEntity<OrchidDTO> getOrchid(@PathVariable Long id) {
        return ResponseEntity.ok(orchidService.getOrchidById(id));
    }

    @PutMapping("/{id}/decrement")
    public ResponseEntity<OrchidDTO> decrementStock(@PathVariable Long id,
                                                    @RequestParam int quantity) {
        Orchid updated = orchidService.decrementStock(id, quantity);
        return ResponseEntity.ok(new OrchidDTO(
                updated.getOrchidId(),
                updated.getOrchidName(),
                updated.getPrice(),
                updated.getStockQuantity()
        ));
    }
}
