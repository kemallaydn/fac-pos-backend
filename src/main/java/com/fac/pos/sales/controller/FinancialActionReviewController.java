package com.fac.pos.sales.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.sales.service.FinancialActionReviewService;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/financial-actions")
public class FinancialActionReviewController {
    private final CurrentPosIdentity identity;
    private final FinancialActionReviewService review;
    public FinancialActionReviewController(CurrentPosIdentity identity,FinancialActionReviewService review) {
        this.identity=identity;this.review=review;
    }
    @GetMapping("/history")
    public ResponseEntity<FinancialActionReviewService.HistoryPage> history(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int limit) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            review.history(identity.requireIdentityId(authentication),merchantId,storeId,page,limit));
    }
    @GetMapping("/pending/{requestId}/status")
    public ResponseEntity<FinancialActionReviewService.DecisionStatus> decisionStatus(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@PathVariable UUID requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            review.decisionStatus(identity.requireIdentityId(authentication),merchantId,storeId,requestId));
    }
    @GetMapping("/pending/{requestId}")
    public ResponseEntity<FinancialActionReviewService.Detail> detail(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@PathVariable UUID requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            review.detail(identity.requireIdentityId(authentication),merchantId,storeId,requestId));
    }
    @PostMapping("/pending/{requestId}/reject")
    public ResponseEntity<FinancialActionReviewService.Rejected> reject(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@PathVariable UUID requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            review.reject(identity.requireIdentityId(authentication),merchantId,storeId,requestId));
    }
    @GetMapping("/pending")
    public ResponseEntity<FinancialActionReviewService.Page> list(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int limit) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            review.list(identity.requireIdentityId(authentication),merchantId,storeId,page,limit));
    }
}
