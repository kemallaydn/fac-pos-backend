package com.fac.pos.synchronization.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.synchronization.service.ReconciliationReviewService;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reconciliation")
public class ReconciliationReviewController {
    private final CurrentPosIdentity identity;
    private final ReconciliationReviewService review;

    public ReconciliationReviewController(CurrentPosIdentity identity, ReconciliationReviewService review) {
        this.identity = identity;
        this.review = review;
    }

    @GetMapping("/open-cases")
    public ResponseEntity<ReconciliationReviewService.Page> list(Authentication authentication,
            @RequestParam UUID merchantId, @RequestParam UUID storeId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int limit) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            review.list(identity.requireIdentityId(authentication), merchantId, storeId, page, limit));
    }
}
