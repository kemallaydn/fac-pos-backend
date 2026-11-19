package com.fac.pos.user.repository;

import com.fac.pos.user.entity.PosUser;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PosUserRepository extends JpaRepository<PosUser, UUID> {
    Optional<PosUser> findByIdentityIdAndActiveTrue(String identityId);
    Optional<PosUser> findByIdentityId(String identityId);
}
