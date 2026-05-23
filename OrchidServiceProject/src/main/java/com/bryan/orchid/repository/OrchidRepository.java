package com.bryan.orchid.repository;

import com.bryan.orchid.entity.Orchid;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrchidRepository extends JpaRepository<Orchid, Long> {
    List<Orchid> findByCategoryCategoryId(Integer categoryId);

    List<Orchid> findByOrchidNameContaining(String namePattern);
}
