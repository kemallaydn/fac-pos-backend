package com.fac.pos.merchant.repository;

import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.entity.MerchantStatus;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MerchantRepository extends JpaRepository<Merchant, UUID> {
    Optional<Merchant> findByIdAndStatus(UUID id, MerchantStatus status);
    boolean existsByCode(String code);

    /**
     * Pessimistic lock serializes role changes and last-owner checks for this merchant.
     * Always acquire before counting/changing OWNER memberships.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Merchant m where m.id = :id and m.status = :status")
    Optional<Merchant> lockByIdAndStatus(@Param("id") UUID id,
                                        @Param("status") MerchantStatus status);
}
