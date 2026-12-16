package com.example.tollTool.repository;

import com.example.tollTool.entity.TopUpRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface TopUpRecordRepository extends JpaRepository<TopUpRecord, UUID> {
    Optional<TopUpRecord> findByUserIdAndIdempotencyKey(String userId, String idempotencyKey);
}
