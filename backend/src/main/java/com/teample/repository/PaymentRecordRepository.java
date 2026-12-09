package com.teample.repository;

import com.teample.entity.PaymentRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRecordRepository extends JpaRepository<PaymentRecord, String> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from PaymentRecord p where p.id = :id")
    Optional<PaymentRecord> findLockedById(@org.springframework.data.repository.query.Param("id") String id);

    List<PaymentRecord> findTop20ByUserIdOrderByCreatedAtDesc(String userId);

    Optional<PaymentRecord> findByOrderId(String orderId);

    Optional<PaymentRecord> findFirstBySubscriptionIdAndStatusOrderByCreatedAtDesc(String subscriptionId, String status);

    @org.springframework.data.jpa.repository.Query("select p from PaymentRecord p where p.status='PENDING' and p.createdAt < :before order by p.createdAt")
    List<PaymentRecord> findStalePending(@org.springframework.data.repository.query.Param("before") java.time.LocalDateTime before);
}
