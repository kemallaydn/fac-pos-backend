package com.fac.pos.sales.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.sales.service.SaleRecoveryStatusService;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sale-recovery")
public class SaleRecoveryStatusController {
    private final CurrentPosIdentity identity;
    private final SaleRecoveryStatusService service;
    private final com.fac.pos.synchronization.service.ReconciliationReviewRequestService requests;
    public SaleRecoveryStatusController(CurrentPosIdentity identity,SaleRecoveryStatusService service,
            com.fac.pos.synchronization.service.ReconciliationReviewRequestService requests) {
        this.identity=identity;this.service=service;this.requests=requests;
    }
    @org.springframework.web.bind.annotation.PostMapping("/review-requests/{requestId}/submit")
    public ResponseEntity<com.fac.pos.synchronization.service.ReconciliationReviewRequestService.Receipt> submitReview(
            Authentication authentication,@org.springframework.web.bind.annotation.PathVariable UUID requestId,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@RequestParam UUID terminalId,
            @RequestParam UUID clientTransactionId,@RequestParam UUID caseId,@RequestParam UUID evidenceId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(requests.submit(
            identity.requireIdentityId(authentication),merchantId,storeId,terminalId,clientTransactionId,
            caseId,evidenceId,requestId));
    }
    @GetMapping("/status")
    public ResponseEntity<SaleRecoveryStatusService.Status> status(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@RequestParam UUID terminalId,
            @RequestParam UUID clientTransactionId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            service.status(identity.requireIdentityId(authentication),merchantId,storeId,terminalId,clientTransactionId));
    }
    @GetMapping("/reconciliation")
    public ResponseEntity<SaleRecoveryStatusService.ReconciliationHandoff> reconciliation(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@RequestParam UUID terminalId,
            @RequestParam UUID clientTransactionId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            service.reconciliation(identity.requireIdentityId(authentication),merchantId,storeId,terminalId,clientTransactionId));
    }
    @GetMapping("/evidence")
    public ResponseEntity<SaleRecoveryStatusService.EvidencePage> evidence(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@RequestParam UUID terminalId,
            @RequestParam UUID clientTransactionId,@RequestParam UUID caseId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int limit) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            service.evidence(identity.requireIdentityId(authentication),merchantId,storeId,terminalId,clientTransactionId,caseId,page,limit));
    }
    @GetMapping("/review-requests")
    public ResponseEntity<SaleRecoveryStatusService.ReviewRequestPage> reviewRequests(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@RequestParam UUID terminalId,
            @RequestParam UUID clientTransactionId,@RequestParam UUID caseId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int limit) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            service.reviewRequests(identity.requireIdentityId(authentication),merchantId,storeId,terminalId,clientTransactionId,caseId,page,limit));
    }
    @GetMapping("/review-requests/{requestId}")
    public ResponseEntity<SaleRecoveryStatusService.ReviewRequestStatus> reviewRequestStatus(Authentication authentication,
            @org.springframework.web.bind.annotation.PathVariable UUID requestId,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@RequestParam UUID terminalId,
            @RequestParam UUID clientTransactionId,@RequestParam UUID caseId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            service.reviewRequestStatus(identity.requireIdentityId(authentication),merchantId,storeId,terminalId,
                clientTransactionId,caseId,requestId));
    }
}
