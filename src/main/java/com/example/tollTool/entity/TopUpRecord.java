package com.example.tollTool.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "top_up_records", uniqueConstraints = @UniqueConstraint(name = "uk_top_up_user_key", columnNames = {"user_id", "idempotency_key"}))
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class TopUpRecord {
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "user_id", nullable = false, length = 50) private String userId;
    @Column(name = "idempotency_key", nullable = false, length = 128) private String idempotencyKey;
    @Column(name = "transaction_id", nullable = false, unique = true, length = 42) private String transactionId;
    @Column(name = "amount", nullable = false, precision = 10, scale = 2) private BigDecimal amount;
    @Enumerated(EnumType.STRING) @Column(name = "payment_method", nullable = false, length = 32) private PaymentMethod paymentMethod;
    @Column(name = "successful", nullable = false) private boolean successful;
    @Column(name = "previous_balance", precision = 10, scale = 2) private BigDecimal previousBalance;
    @Column(name = "new_balance", precision = 10, scale = 2) private BigDecimal newBalance;
    @Column(name = "payment_reference", length = 255) private String paymentReference;
    @Column(name = "gateway_transaction_id", length = 255) private String gatewayTransactionId;
    @Column(name = "failure_reason", length = 500) private String failureReason;
    @Column(name = "can_retry", nullable = false) private boolean canRetry;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;
}
