package com.tuencargo.infrastructure.persistence.repository;

import com.tuencargo.infrastructure.persistence.entity.PreAlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JpaPreAlertRepository extends JpaRepository<PreAlertEntity, Long> {

    List<PreAlertEntity> findByUserIdOrderByCreatedAtDesc(Long userId);

    boolean existsByUserIdAndTrackingNumber(Long userId, String trackingNumber);
}
