package com.fac.pos.terminal.dto.response;

import java.util.List;
import java.util.UUID;

/** Only identifiers for independently verified, currently eligible terminals.
 * This is NOT an attestation token, credential or authorization to charge.
 */
public record EligibleTerminalResponse(List<TerminalSummary> terminals) {
    public EligibleTerminalResponse {
        terminals = List.copyOf(terminals);
    }
    public record TerminalSummary(UUID id, String code) {}
}
