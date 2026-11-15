package com.fac.pos.terminal.repository;

import com.fac.pos.terminal.entity.TerminalActivationRecord;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TerminalActivationRepository extends JpaRepository<TerminalActivationRecord, UUID> {
    Optional<TerminalActivationRecord> findByMerchantIdAndStoreIdAndTerminalId(
        UUID merchantId, UUID storeId, UUID terminalId);
}
