package com.fac.pos.terminal.repository;

import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TerminalRepository extends JpaRepository<Terminal, UUID> {
    Optional<Terminal> findByIdAndMerchantIdAndStoreIdAndStatus(
        UUID id, UUID merchantId, UUID storeId, TerminalStatus status);
}
