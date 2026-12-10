package com.fac.pos.reporting.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.sales.service.DaySalesReportService;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class DaySalesReportController {
    private final CurrentPosIdentity identity;
    private final DaySalesReportService reports;
    public DaySalesReportController(CurrentPosIdentity identity,DaySalesReportService reports) {
        this.identity=identity;this.reports=reports;
    }
    @GetMapping("/day-sales-with-refunds-and-cash")
    public ResponseEntity<DaySalesReportService.CashReport> reportWithCash(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@RequestParam String day) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            reports.reportWithCash(identity.requireIdentityId(authentication),merchantId,storeId,day));
    }
    @GetMapping("/day-sales-with-refunds")
    public ResponseEntity<DaySalesReportService.RefundReport> reportWithRefunds(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@RequestParam String day) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            reports.reportWithRefunds(identity.requireIdentityId(authentication),merchantId,storeId,day));
    }
    @GetMapping("/day-sales")
    public ResponseEntity<DaySalesReportService.Report> report(Authentication authentication,
            @RequestParam UUID merchantId,@RequestParam UUID storeId,@RequestParam String day) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            reports.report(identity.requireIdentityId(authentication),merchantId,storeId,day));
    }
}
