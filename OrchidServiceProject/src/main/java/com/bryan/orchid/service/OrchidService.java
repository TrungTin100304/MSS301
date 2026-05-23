package com.bryan.orchid.service;

import com.bryan.orchid.dto.OrchidDTO;
import com.bryan.orchid.entity.Orchid;

import java.util.Optional;

public interface OrchidService {
    Optional<Orchid> findById(Long id);

    OrchidDTO getOrchidById(Long id);

    Orchid decrementStock(Long orchidId, int quantity);
}
