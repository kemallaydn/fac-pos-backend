package com.fac.pos.drafts.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.drafts.model.IdentityDraftCommand;
import com.fac.pos.drafts.model.IdentityDraftHistoryResponse;
import com.fac.pos.drafts.model.IdentityDraftHistoryResponse.IdentityDraftSummary;
import com.fac.pos.drafts.model.IdentityDraftLine;
import com.fac.pos.drafts.model.IdentityDraftResponse;
import com.fac.pos.drafts.repository.IdentityDraftRepository;
import com.fac.pos.drafts.repository.IdentityDraftRepository.Row;
import com.fac.pos.drafts.repository.IdentityDraftRepository.Summary;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Save/retrieve an UNPRICED display-only product identity list.
 * No sale, settlement, inventory reservation or money calculations.
 * Every operation independently reauthorizes the currently trusted terminal,
 * and only the original author can read/update their draft.
 */
@Service
public class IdentityDraftService {
    private static final String BARCODE_REGEX = "[A-Za-z0-9._-]{1,64}";
    private final PosAuthorizationService authorization;
    private final IdentityDraftRepository repository;
    private final Clock clock;

    @Autowired
    public IdentityDraftService(PosAuthorizationService authorization, IdentityDraftRepository repository) {
        this(authorization, repository, Clock.systemUTC());
    }

    IdentityDraftService(PosAuthorizationService authorization, IdentityDraftRepository repository, Clock clock) {
        this.authorization = Objects.requireNonNull(authorization);
        this.repository = Objects.requireNonNull(repository);
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public IdentityDraftResponse create(String identity, IdentityDraftCommand request) {
        validate(request, false);
        UUID user = authorize(identity, request.merchantId(), request.storeId(), request.terminalId());
        Instant at = clock.instant();
        // Mobile JS runtimes need no insecure Math.random UUID fallback.
        // An omitted draft ID is issued by the server. A supplied ID provides
        // stable idempotency for clients with approved secure UUID generation.
        UUID draftId = request.draftId() == null ? UUID.randomUUID() : request.draftId();
        int inserted = repository.insert(draftId, request.merchantId(), request.storeId(),
            request.terminalId(), user, List.copyOf(request.items()), at);
        if (inserted != 0 && inserted != 1) throw new IllegalStateException("Draft insert failed");
        Row row = repository.findOwned(request.merchantId(), request.storeId(),
            request.terminalId(), user, draftId).orElseThrow(
            () -> new ResponseStatusException(HttpStatus.CONFLICT, "Draft identifier collision"));
        // Create replays are idempotent ONLY when the full owner/scope/identity list matches.
        if (!sameScope(row, request.merchantId(), request.storeId(), request.terminalId(), user)
                || !draftId.equals(row.id()) || !row.items().equals(request.items()) || row.version() != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Draft identifier conflict");
        }
        return toResponse(row);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public IdentityDraftResponse update(String identity, IdentityDraftCommand request) {
        validate(request, true);
        UUID user = authorize(identity, request.merchantId(), request.storeId(), request.terminalId());
        int updated = repository.update(request.draftId(), request.merchantId(), request.storeId(),
            request.terminalId(), user, request.expectedVersion(), List.copyOf(request.items()),
            clock.instant());
        // Optimistic version CAS prevents two cashiers/tabs silently overwriting each other.
        if (updated != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Draft version/scope conflict");
        }
        Row row = repository.findOwned(request.merchantId(), request.storeId(),
            request.terminalId(), user, request.draftId())
            .orElseThrow(() -> new IllegalStateException("Updated draft unavailable"));
        if (!sameScope(row, request.merchantId(), request.storeId(), request.terminalId(), user)
                || !request.draftId().equals(row.id())
                || row.version() != (long) request.expectedVersion() + 1
                || !request.items().equals(row.items())) {
            // Roll back a write whose readback is not the exact intended revision.
            throw new IllegalStateException("Updated draft readback mismatch");
        }
        return toResponse(row);
    }

    /** Atomic compare-and-delete after fresh authorization of the trusted terminal. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(String identity, UUID merchant, UUID store, UUID terminal,
            UUID draftId, int expectedVersion) {
        if (merchant == null || store == null || terminal == null || draftId == null
                || expectedVersion < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid draft delete");
        }
        UUID user = authorize(identity, merchant, store, terminal);
        int deleted = repository.delete(draftId, merchant, store, terminal, user, expectedVersion);
        if (deleted != 1) {
            // The same 409 covers stale/deleted/other-author: do not leak existence.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Draft version/scope conflict");
        }
    }

    @Transactional(readOnly = true)
    public IdentityDraftResponse get(String identity, UUID merchant, UUID store, UUID terminal, UUID draftId) {
        if (merchant == null || store == null || terminal == null || draftId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing draft context");
        }
        UUID user = authorize(identity, merchant, store, terminal);
        Row row = repository.findOwned(merchant, store, terminal, user, draftId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Draft not found"));
        if (!sameScope(row, merchant, store, terminal, user) || !draftId.equals(row.id())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Draft not found");
        }
        return toResponse(row);
    }

    @Transactional(readOnly = true)
    public IdentityDraftResponse latest(String identity, UUID merchant, UUID store, UUID terminal) {
        if (merchant == null || store == null || terminal == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing draft context");
        }
        UUID user = authorize(identity, merchant, store, terminal);
        Row row = repository.latest(merchant, store, terminal, user)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Draft not found"));
        if (!sameScope(row, merchant, store, terminal, user)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Draft not found");
        }
        return toResponse(row);
    }

    /** Lists only current caller's bounded same-terminal drafts after fresh device trust check. */
    @Transactional(readOnly = true)
    public IdentityDraftHistoryResponse history(
            String identity, UUID merchant, UUID store, UUID terminal, int limit) {
        if (merchant == null || store == null || terminal == null || limit < 1 || limit > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid draft history scope or limit");
        }
        UUID user = authorize(identity, merchant, store, terminal);
        return historyResponse(repository.history(merchant, store, terminal, user, limit),
            limit, null, null);
    }

    /** Exclusive descending keyset, never an offset or a financial snapshot. */
    @Transactional(readOnly = true)
    public IdentityDraftHistoryResponse historyBefore(String identity, UUID merchant,
            UUID store, UUID terminal, int limit, String beforeUpdatedAt, UUID beforeDraftId) {
        if (merchant == null || store == null || terminal == null || limit < 1 || limit > 20
                || beforeUpdatedAt == null || beforeDraftId == null || beforeUpdatedAt.length() > 40) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid draft history cursor");
        }
        Instant before;
        try {
            before = Instant.parse(beforeUpdatedAt);
            if (!before.toString().equals(beforeUpdatedAt)) {
                throw new IllegalArgumentException("Noncanonical cursor");
            }
            // Keep the cursor within ordinary PostgreSQL/ISO calendar bounds.
            if (before.isBefore(Instant.parse("0001-01-01T00:00:00Z"))
                    || !before.isBefore(Instant.parse("9999-12-31T23:59:59.999999999Z"))
                    || before.getNano() % 1000 != 0) {
                throw new IllegalArgumentException("Cursor precision or range");
            }
        } catch (java.time.DateTimeException | IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid draft history cursor");
        }
        UUID user = authorize(identity, merchant, store, terminal);
        return historyResponse(repository.historyBefore(
            merchant, store, terminal, user, limit, before, beforeDraftId), limit, before, beforeDraftId);
    }

    private static IdentityDraftHistoryResponse historyResponse(List<Summary> rows, int limit,
            Instant before, UUID beforeId) {
        if (rows == null || rows.size() > limit) throw invalidHistory();
        Set<UUID> seen = new HashSet<>();
        Instant previous = before;
        UUID previousId = beforeId;
        for (var row : rows) {
            if (row == null || row.id() == null || row.updatedAt() == null
                    || row.version() < 1 || row.itemCount() < 1 || row.itemCount() > 80
                    || !validStoredTimestamp(row.updatedAt()) || !seen.add(row.id())) throw invalidHistory();
            if (previous != null) {
                int timeOrder = row.updatedAt().compareTo(previous);
                if (timeOrder > 0 || (timeOrder == 0 && postgresUuidCompare(row.id(), previousId) >= 0)) {
                    throw invalidHistory();
                }
            }
            previous = row.updatedAt();
            previousId = row.id();
        }
        return new IdentityDraftHistoryResponse(rows.stream()
            .map(row -> new IdentityDraftSummary(row.id(), row.version(), row.itemCount(),
                "UNPRICED", row.updatedAt())).toList());
    }

    // PostgreSQL compares UUID bytes unsigned, unlike java.util.UUID.compareTo.
    private static int postgresUuidCompare(UUID left, UUID right) {
        int upper = Long.compareUnsigned(left.getMostSignificantBits(), right.getMostSignificantBits());
        return upper != 0 ? upper : Long.compareUnsigned(left.getLeastSignificantBits(), right.getLeastSignificantBits());
    }

    private static IllegalStateException invalidHistory() {
        return new IllegalStateException("Inconsistent draft history");
    }

    private UUID authorize(String identity, UUID merchant, UUID store, UUID terminal) {
        return authorization.requireActiveTerminalForSale(
            identity, merchant, store, terminal).userId();
    }

    private static boolean sameScope(Row row, UUID merchant, UUID store, UUID terminal, UUID user) {
        return merchant.equals(row.merchantId()) && store.equals(row.storeId()) && terminal.equals(row.terminalId())
            && user.equals(row.userId());
    }

    private static boolean validStoredTimestamp(Instant at) {
        return at != null && at.getNano() % 1000 == 0
            && !at.isBefore(Instant.parse("0001-01-01T00:00:00Z"))
            && at.isBefore(Instant.parse("9999-12-31T23:59:59.999999999Z"));
    }

    private static IdentityDraftResponse toResponse(Row row) {
        if (row.id() == null || row.version() < 1 || !validStoredTimestamp(row.updatedAt())
                || !validLines(row.items())) {
            throw new IllegalStateException("Inconsistent identity draft readback");
        }
        return new IdentityDraftResponse(row.id(), row.merchantId(), row.storeId(),
            row.terminalId(), row.version(), "UNPRICED", row.items(), row.updatedAt());
    }

    private static void validate(IdentityDraftCommand command, boolean update) {
        if (command == null || (update && command.draftId() == null)
                || command.merchantId() == null
                || command.storeId() == null || command.terminalId() == null
                || (update ? command.expectedVersion() == null || command.expectedVersion() < 1
                    : command.expectedVersion() != null)
                || command.items() == null || command.items().isEmpty()
                || command.items().size() > 80) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid identity draft");
        }
        if (!validLines(command.items())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid identity draft line");
        }
    }

    private static boolean validLines(List<IdentityDraftLine> items) {
        if (items == null || items.isEmpty() || items.size() > 80) return false;
        Set<String> barcodes = new HashSet<>();
        for (IdentityDraftLine line : items) {
            if (line == null || line.barcode() == null
                    || !line.barcode().matches(BARCODE_REGEX)
                    || !validText(line.stockCode(), 100)
                    || !validText(line.description(), 300)
                    || line.quantity() == null || line.quantity() < 1 || line.quantity() > 999
                    || !barcodes.add(line.barcode())) {
                return false;
            }
        }
        return true;
    }

    private static boolean validText(String s, int maxLength) {
        return s != null && !s.isBlank() && s.length() <= maxLength;
    }
}
