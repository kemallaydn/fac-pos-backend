package com.fac.pos.terminal.repository;

import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrustedTerminalDeviceKeyRepository extends JpaRepository<TrustedTerminalDeviceKey, UUID> {
    Optional<TrustedTerminalDeviceKey> findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
        UUID merchantId, UUID storeId, UUID terminalId);
}
