package com.fac.pos.terminal.repository;

import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TerminalRepository extends JpaRepository<Terminal, UUID> {
    Optional<Terminal> findByIdAndMerchantIdAndStoreIdAndStatus(
        UUID id, UUID merchantId, UUID storeId, TerminalStatus status);

    /** Bounded and scoped: no unfiltered terminal inventory access. */
    List<Terminal> findTop100ByMerchantIdAndStoreIdAndStatusOrderByCodeAsc(
        UUID merchantId, UUID storeId, TerminalStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Terminal t where t.id = :id and t.merchantId = :merchantId and t.storeId = :storeId")
    Optional<Terminal> lockByIdAndMerchantIdAndStoreId(@Param("id") UUID id,
        @Param("merchantId") UUID merchantId, @Param("storeId") UUID storeId);
}
