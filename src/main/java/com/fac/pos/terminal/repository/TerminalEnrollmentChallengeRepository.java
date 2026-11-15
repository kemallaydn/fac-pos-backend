package com.fac.pos.terminal.repository;

import com.fac.pos.terminal.entity.TerminalEnrollmentChallenge;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Row lock ensures proof consumption cannot succeed twice concurrently. */
public interface TerminalEnrollmentChallengeRepository
        extends JpaRepository<TerminalEnrollmentChallenge, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from TerminalEnrollmentChallenge c where c.id = :id and "
        + "c.merchantId = :merchantId and c.storeId = :storeId and c.terminalId = :terminalId")
    Optional<TerminalEnrollmentChallenge> lockScoped(
        @Param("id") UUID id, @Param("merchantId") UUID merchantId,
        @Param("storeId") UUID storeId, @Param("terminalId") UUID terminalId);
}
