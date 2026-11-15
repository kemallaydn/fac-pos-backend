package com.fac.pos.audit.repository;

import com.fac.pos.audit.entity.PosAuditEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PosAuditEventRepository extends JpaRepository<PosAuditEvent, UUID> {
    List<PosAuditEvent> findByMerchantIdOrderByCreatedAtDesc(UUID merchantId);
}
