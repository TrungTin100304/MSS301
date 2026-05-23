package com.bryan.orchid.service.impl;

import com.bryan.orchid.dto.OrchidDTO;
import com.bryan.orchid.entity.Orchid;
import com.bryan.orchid.repository.OrchidRepository;
import com.bryan.orchid.service.OrchidService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class OrchidServiceImpl implements OrchidService {

    private final OrchidRepository orchidRepository;

    @Override
    public Optional<Orchid> findById(Long id) {
        return orchidRepository.findById(id);
    }

    @Override
    public OrchidDTO getOrchidById(Long id) {
        Orchid orchid = orchidRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Orchid not found with id: " + id));
        return new OrchidDTO(
                orchid.getOrchidId(),
                orchid.getOrchidName(),
                orchid.getPrice(),
                orchid.getStockQuantity()
        );
    }

    @Override
    @Transactional
    public Orchid decrementStock(Long orchidId, int quantity) {
        Orchid orchid = orchidRepository.findById(orchidId)
                .orElseThrow(() -> new RuntimeException("Orchid not found with id: " + orchidId));
        if (orchid.getStockQuantity() < quantity) {
            throw new RuntimeException("Insufficient stock for orchid id: " + orchidId
                    + " (available: " + orchid.getStockQuantity() + ", requested: " + quantity + ")");
        }
        orchid.setStockQuantity(orchid.getStockQuantity() - quantity);
        return orchidRepository.save(orchid);
    }
}
