package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.model.CatalogItemSnapshot;
import com.fac.pos.catalog.model.CatalogLookupStatus;
import com.fac.pos.catalog.model.PmsLookupRequest;
import com.fac.pos.catalog.port.PmsCatalogPort;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.repository.TerminalRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

class PmsCatalogLookupServiceTest {
    private final UUID merchantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID terminalId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final StoreRepository stores = mock(StoreRepository.class);
    private final TerminalRepository terminals = mock(TerminalRepository.class);
    private final PmsCatalogPort client = mock(PmsCatalogPort.class);
    private final PmsCatalogLookupService service = new PmsCatalogLookupService(
        authorization, stores, terminals, client, 9);

    @Test
    void deniesUnapprovedTerminalBeforeAnyPmsRequest() {
        when(authorization.requireActiveTerminalForSale("user-1", merchantId, storeId, terminalId))
            .thenThrow(new AccessDeniedException("Denied"));
        assertThrows(AccessDeniedException.class, () ->
            service.lookup("user-1", merchantId, storeId, terminalId, "00012345"));
        verifyNoInteractions(stores, terminals, client);
    }

    @Test
    void derivesOutboundStoreAndPosNumbersOnlyFromAuthorizedDatabaseRecords() {
        when(authorization.requireActiveTerminalForSale("user-1", merchantId, storeId, terminalId))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                userId, merchantId, storeId, MerchantRole.CASHIER));
        Store store = mock(Store.class);
        when(store.getCode()).thenReturn("STORE-9");
        when(stores.findByIdAndMerchantIdAndStatus(storeId, merchantId, StoreStatus.ACTIVE))
            .thenReturn(Optional.of(store));
        Terminal terminal = mock(Terminal.class);
        when(terminal.getCode()).thenReturn("POS-3");
        when(terminals.findByIdAndMerchantIdAndStoreIdAndStatus(
            terminalId, merchantId, storeId, TerminalStatus.ACTIVE))
            .thenReturn(Optional.of(terminal));
        when(client.lookup(any(PmsLookupRequest.class)))
            .thenReturn(CatalogLookupResult.unknown());

        assertEquals(CatalogLookupStatus.UNKNOWN,
            service.lookup("user-1", merchantId, storeId, terminalId, "00012345").status());
        ArgumentCaptor<PmsLookupRequest> sent = ArgumentCaptor.forClass(PmsLookupRequest.class);
        verify(client, times(1)).lookup(sent.capture());
        assertEquals("STORE-9", sent.getValue().storeNo());
        assertEquals("POS-3", sent.getValue().posNo());
        assertEquals(9, sent.getValue().providerId());
        assertEquals("00012345", sent.getValue().barcode());
    }

    @Test
    void neverCallsPmsWhenStoreOrTerminalDoesNotMatchMerchant() {
        when(authorization.requireActiveTerminalForSale("user-1", merchantId, storeId, terminalId))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                userId, merchantId, storeId, MerchantRole.CASHIER));
        assertThrows(AccessDeniedException.class, () ->
            service.lookup("user-1", merchantId, storeId, terminalId, "8699118"));
        verifyNoInteractions(client);
    }

    @Test
    void malformedBarcodeIsRejectedBeforePermissionsAndNetwork() {
        assertThrows(IllegalArgumentException.class, () ->
            service.lookup("user-1", merchantId, storeId, terminalId, "/api/internal"));
        verifyNoInteractions(authorization, stores, terminals, client);
    }

    @Test
    void rejectsProviderSubstitutionWhenReturnedBarcodeDiffersFromScan() {
        when(authorization.requireActiveTerminalForSale("user-1", merchantId, storeId, terminalId))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                userId, merchantId, storeId, MerchantRole.CASHIER));
        Store store = mock(Store.class);
        when(store.getCode()).thenReturn("STORE-9");
        when(stores.findByIdAndMerchantIdAndStatus(storeId, merchantId, StoreStatus.ACTIVE))
            .thenReturn(Optional.of(store));
        Terminal terminal = mock(Terminal.class);
        when(terminal.getCode()).thenReturn("POS-3");
        when(terminals.findByIdAndMerchantIdAndStoreIdAndStatus(
            terminalId, merchantId, storeId, TerminalStatus.ACTIVE))
            .thenReturn(Optional.of(terminal));

        when(client.lookup(any(PmsLookupRequest.class)))
            .thenReturn(CatalogLookupResult.found(
                new CatalogItemSnapshot("8690009999999", "OTHER-SKU", "Other product")));
        var rejected = service.lookup("user-1", merchantId, storeId, terminalId, "8690000000001");
        assertEquals(CatalogLookupStatus.UNKNOWN, rejected.status());
        org.junit.jupiter.api.Assertions.assertNull(rejected.item());

        when(client.lookup(any(PmsLookupRequest.class)))
            .thenReturn(CatalogLookupResult.found(
                new CatalogItemSnapshot("8690000000001", "MATCH-SKU", "Matching product")));
        var accepted = service.lookup("user-1", merchantId, storeId, terminalId, "8690000000001");
        assertEquals(CatalogLookupStatus.FOUND, accepted.status());
        assertEquals("MATCH-SKU", accepted.item().stockCode());

        when(client.lookup(any(PmsLookupRequest.class))).thenReturn(null);
        assertEquals(CatalogLookupStatus.UNKNOWN,
            service.lookup("user-1", merchantId, storeId, terminalId, "8690000000001").status());
        verify(client, times(3)).lookup(any(PmsLookupRequest.class));
    }
}
