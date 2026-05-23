package com.bryan.order.client;

import com.bryan.order.dto.OrchidDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "orchid-service", url = "${services.orchid.url}")
public interface OrchidClient {

    @GetMapping("/api/orchids/{id}")
    OrchidDTO getOrchid(@PathVariable("id") Long id);

    @PutMapping("/api/orchids/{id}/decrement")
    OrchidDTO decrementStock(@PathVariable("id") Long id, @RequestParam("quantity") int quantity);
}
