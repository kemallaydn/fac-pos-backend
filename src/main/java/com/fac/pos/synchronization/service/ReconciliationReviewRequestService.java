package com.fac.pos.synchronization.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;
import com.fac.pos.authorization.service.PosAuthorizationService;

/** Creates only a HOLD review request. No provider action, approval or release. */
@Service
public class ReconciliationReviewRequestService {
    private final ReconciliationReviewRequestJournal journal;
    private final boolean enabled;

    @org.springframework.beans.factory.annotation.Autowired
    public ReconciliationReviewRequestService(NamedParameterJdbcTemplate sql,PosAuthorizationService auth,
            PlatformTransactionManager manager,
            @Value("${fac.pos.sales.recovery-status-enabled:false}") boolean recoveryEnabled,
            @Value("${fac.pos.sales.reconciliation-request-enabled:false}") boolean requestEnabled) {
        this(sql,auth,manager,recoveryEnabled,requestEnabled,Clock.systemUTC());
    }

    ReconciliationReviewRequestService(NamedParameterJdbcTemplate sql,PosAuthorizationService auth,
            PlatformTransactionManager manager,boolean recoveryEnabled,boolean requestEnabled,Clock clock) {
        journal=new ReconciliationReviewRequestJournal(sql,auth,manager,clock);
        enabled=recoveryEnabled && requestEnabled;
    }

    public Receipt submit(String identity,UUID merchant,UUID store,UUID terminal,UUID clientTransaction,
            UUID caseId,UUID evidenceId,UUID requestId) {
        if(!enabled)throw new AccessDeniedException("Reconciliation request disabled");
        var scope=new ReconciliationReviewAdmission.Scope(merchant,store,terminal,clientTransaction,caseId);
        try {
            var result=journal.requestAsOwner(identity,scope,evidenceId,requestId);
            return new Receipt(merchant,store,terminal,clientTransaction,caseId,evidenceId,
                result.requestId(),result.expiresAt(),result.duplicate());
        } catch(DuplicateKeyException conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Review request already exists");
        }
    }

    public record Receipt(UUID merchantId,UUID storeId,UUID terminalId,UUID clientTransactionId,
        UUID caseId,UUID evidenceId,UUID requestId,Instant expiresAt,boolean duplicate) {}
}
