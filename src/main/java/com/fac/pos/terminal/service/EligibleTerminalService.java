package com.fac.pos.terminal.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.dto.response.EligibleTerminalResponse;
import com.fac.pos.terminal.dto.response.EligibleTerminalResponse.TerminalSummary;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.repository.TerminalRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only terminal options for authenticated, store-scoped SELL operators.
 * Each candidate is rechecked against trust/activation/expiry before exposure.
 * The final barcode operation reauthorizes the terminal independently.
 */
@Service
public class EligibleTerminalService {
    private final PosAuthorizationService authorization;
    private final TerminalRepository terminals;

    public EligibleTerminalService(PosAuthorizationService authorization, TerminalRepository terminals) {
        this.authorization = authorization;
        this.terminals = terminals;
    }

    @Transactional(readOnly = true)
    public EligibleTerminalResponse eligible(String verifiedIdentityId, UUID merchantId, UUID storeId) {
        // Reject unauthorized users BEFORE any terminal enumeration.
        var initial = authorization.requireStorePermission(verifiedIdentityId, merchantId, storeId, PosPermission.SELL);
        if (initial == null || initial.userId() == null || merchantId == null || storeId == null
                || !merchantId.equals(initial.merchantId()) || !storeId.equals(initial.storeId())) {
            throw new AccessDeniedException("POS access denied");
        }
        var options = new ArrayList<TerminalSummary>();
        var candidates = terminals.findTop100ByMerchantIdAndStoreIdAndStatusOrderByCodeAsc(
                merchantId, storeId, TerminalStatus.ACTIVE);
        if (candidates == null || candidates.size() > 100) throw inconsistentPage();
        var ids = new HashSet<UUID>();
        var codes = new HashSet<String>();
        for (var terminal : candidates) {
            if (terminal == null || terminal.getId() == null || terminal.getCode() == null
                    || terminal.getCode().isBlank() || terminal.getCode().length() > 40
                    || !merchantId.equals(terminal.getMerchantId()) || !storeId.equals(terminal.getStoreId())
                    || terminal.getStatus() != TerminalStatus.ACTIVE || !ids.add(terminal.getId())
                    || !codes.add(terminal.getCode())) throw inconsistentPage();
        }
        for (var terminal : candidates) {
            try {
                var trusted = authorization.requireActiveTerminalForSale(
                    verifiedIdentityId, merchantId, storeId, terminal.getId());
                if (!initial.equals(trusted)) throw inconsistentPage();
                options.add(new TerminalSummary(terminal.getId(), terminal.getCode()));
            } catch (AccessDeniedException ignored) {
                // Revoked/expired/mismatched terminals must never be suggested to a cashier.
            }
        }
        return new EligibleTerminalResponse(options);
    }

    private static IllegalStateException inconsistentPage() {
        return new IllegalStateException("Inconsistent eligible terminal list");
    }
}
