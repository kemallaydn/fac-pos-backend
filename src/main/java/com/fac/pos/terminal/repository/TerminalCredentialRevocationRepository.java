package com.fac.pos.terminal.repository;

import com.fac.pos.terminal.entity.TerminalCredentialRevocation;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TerminalCredentialRevocationRepository
        extends JpaRepository<TerminalCredentialRevocation, UUID> {
    Optional<TerminalCredentialRevocation> findByMerchantIdAndStoreIdAndTerminalId(
        UUID merchantId, UUID storeId, UUID terminalId);
}
