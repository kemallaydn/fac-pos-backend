package com.fac.pos.terminal.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.dto.response.EligibleTerminalResponse;
import com.fac.pos.terminal.dto.response.EligibleTerminalResponse.TerminalSummary;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.repository.TerminalRepository;
import java.util.ArrayList;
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
        authorization.requireStorePermission(verifiedIdentityId, merchantId, storeId, PosPermission.SELL);
        var options = new ArrayList<TerminalSummary>();
        for (var terminal : terminals.findTop100ByMerchantIdAndStoreIdAndStatusOrderByCodeAsc(
                merchantId, storeId, TerminalStatus.ACTIVE)) {
            try {
                authorization.requireActiveTerminalForSale(
                    verifiedIdentityId, merchantId, storeId, terminal.getId());
                options.add(new TerminalSummary(terminal.getId(), terminal.getCode()));
            } catch (AccessDeniedException ignored) {
                // Revoked/expired/mismatched terminals must never be suggested to a cashier.
            }
        }
        return new EligibleTerminalResponse(options);
    }
}
