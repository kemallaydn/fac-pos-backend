package com.fac.pos.merchant.repository;

import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.entity.MerchantStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantRepository extends JpaRepository<Merchant, UUID> {
    Optional<Merchant> findByIdAndStatus(UUID id, MerchantStatus status);
}
