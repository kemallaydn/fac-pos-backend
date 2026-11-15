package com.fac.pos.catalog.model;

/**
 * Store/POS numbers MUST originate from tenant-scoped persisted entities,
 * not unchecked client headers. The providerId comes from trusted server config.
 */
public record PmsLookupRequest(String storeNo, String posNo, int providerId, String barcode) {
    public PmsLookupRequest {
        if (!validCode(storeNo) || !validCode(posNo) || providerId < 1 || providerId > 999_999
                || barcode == null || !barcode.matches("[A-Za-z0-9._-]{1,64}")) {
            throw new IllegalArgumentException("Invalid PMS product lookup context");
        }
    }

    private static boolean validCode(String code) {
        return code != null && code.matches("[A-Za-z0-9_-]{1,40}");
    }
}
