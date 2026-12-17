# Backend issue brief’leri: CI, denetim ve sözleşme incelemesi

> Backend main `36bb14a517f2e0b0d4bd6d380457cc8593a789ba`, 17 Aralık 2026 açık issue ve kaynak denetimi. Brief tamamlanmış iş, canlı sözleşme veya üretim izni değildir.

[Envanter](README.md) · [Kararlar](../DECISION_INDEX.md) · [Çapraz depo sırası](../CROSS_REPO_DEPENDENCIES.md)

<a id="issue-2"></a>

## [#2](https://github.com/kemallaydn/fac-pos-backend/issues/2) POS-INT-001: Legacy API sözleşmeleri ve güvenli örnek cevaplar

**Amaç ve iş kuralları.** Characterize each provider call from named legacy network method through callers and documented sanitized response envelopes. Do not treat fixture codes/types as a provider contract. Deliver redacted examples and a contract-status table; do not add routes or schema.

**Kod ve kaynak kanıtı.** `identity, catalog, payment` alanında önce `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md`, `docs/OPENAPI_V1_CONTRACT.md` dosyalarını kontrol et. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Yeni tablo/migrasyon gereksinimi doğrulanmadı. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#148](https://github.com/kemallaydn/fac-pos-backend/issues/148); [#97](https://github.com/kemallaydn/fac-pos-backend/issues/97); [#113](https://github.com/kemallaydn/fac-pos-backend/issues/113). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Check success, malformed envelope, unknown status, timeout and wrong scope per method. A fixture export containing token, phone, raw URL, PAN/CVV or a live merchant identifier must be rejected. Record which examples need independent provider sign-off before adapter coding. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-32"></a>

## [#32](https://github.com/kemallaydn/fac-pos-backend/issues/32) POS-REVIEW: post-merge security, CI and production release gates

**Amaç ve iş kuralları.** Re-evaluate the historical migration and review checklist against exact live main, current Flyway boundary, least-privilege PostgreSQL roles and immutable audit. This issue is a release gate, not a code-merge rerun or blanket security approval.

**Kod ve kaynak kanıtı.** `release and operations` alanında önce `docs/PRODUCTION_DB_MIGRATION_BOUNDARY.md`, `docs/PR_19_28_MERGE_READINESS.md`, `docs/EVIDENCE_DB_ROLE_PREFLIGHT.md` dosyalarını kontrol et. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Yeni tablo/migrasyon gereksinimi doğrulanmadı. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207); [#259](https://github.com/kemallaydn/fac-pos-backend/issues/259); [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Require independent human security/financial evidence, exact-head and post-merge CI, disposable least-privilege restore, approved rollback, MFA/routing where applicable, and real staged provider/device receipts; no live calls or migrations from docs. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-143"></a>

## [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143) LEG-138 [OPER]: Kişisel/finansal veri maskeleme ve denetim log sözleşmesi

**Amaç ve iş kuralları.** Separate immutable audit identity/event from application diagnostics. Current bootstrap reference sanitization is partial, not blanket PII detection; define allowlist per producer, visibility/retention, protected evidence references and privileged review under policy.

**Kod ve kaynak kanıtı.** `audit and operations` alanında önce `docs/LEG_138_AUDIT_INPUT_SAFETY.md`, `docs/PROVIDER_V2_INTEGRITY_AUDIT_TRAIL.md`, `docs/PROVIDER_REFERENCE_VAULT_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Logging.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js); ledger sınıfı `P`, kapı `security-review`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V3__pos_audit_events.sql`, `V11__provider_reference_vault.sql`, `V14__provider_v2_integrity_scan_audit.sql`, `V17__owner_audit_keyset_index.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#146](https://github.com/kemallaydn/fac-pos-backend/issues/146); [#32](https://github.com/kemallaydn/fac-pos-backend/issues/32). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Audit identifiers are opaque and sensitive text never reflected into response/log or provider evidence metadata. Verify malformed reference, 401/403/500, HTTP logs + async dispatch + errors, actor visibility, retention and redaction of synthetic payment/customer payloads. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-144"></a>

## [#144](https://github.com/kemallaydn/fac-pos-backend/issues/144) LEG-140 [OPER]: Kaynak bazlı rate limit timeout ve iptal politikası

**Amaç ve iş kuralları.** Current source gate covers bounded, disabled-by-default read-only single runtime; don't infer distributed rate control or reuse retry semantics for financial calls. Independently approve per-source timeout/rate/cancellation and provider restrictions before enabling.

**Kod ve kaynak kanıtı.** `outbound PMS transport` alanında önce `src/main/java/com/fac/pos/integration/pms/adapter/PmsReadOnlyRequestGate.java`, `docs/LEG_140_PMS_SOURCE_ADMISSION.md`, `src/main/java/com/fac/pos/catalog/service/PmsCatalogLookupService.java` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/ServiceBusApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/ServiceBusApi.js); ledger sınıfı `P`, kapı `security-review`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Yeni tablo/migrasyon gereksinimi doğrulanmadı. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#97](https://github.com/kemallaydn/fac-pos-backend/issues/97); [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143); [#259](https://github.com/kemallaydn/fac-pos-backend/issues/259) for exact CI availability. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Single JVM saturation, no credit reset on completion, interruption, connect→body timing, repeated denied attempt, config reload and two-node capacity policy. Deadline and ambiguous result map to UNKNOWN; no outbound retry proliferation. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-146"></a>

## [#146](https://github.com/kemallaydn/fac-pos-backend/issues/146) LEG-143 [OPER]: Ödeme/fiş/TMS izleme correlation-id modeli

**Amaç ve iş kuralları.** Server-minted opaque HTTP X-Request-Id is a source foundation, not durable payment/receipt/TMS operation identity. Define separate typed correlation IDs for authorized evidence journals, not raw provider identifiers, and scope linkage/retention under policy.

**Kod ve kaynak kanıtı.** `request/operation correlation` alanında önce `src/main/java/com/fac/pos/security/HttpRequestCorrelationFilter.java`, `docs/LEG_143_HTTP_REQUEST_CORRELATION.md`, `docs/RECONCILIATION_EVIDENCE_JOURNAL_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Logging.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js); ledger sınıfı `P`, kapı `provider-evidence`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V3__pos_audit_events.sql`, `V9__sale_reconciliation_outbox.sql`, `V33__reconciliation_review_evidence.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yalnız sunucunun ürettiği HTTP `X-Request-Id` mevcut; ödeme/fiscal/TMS operation kimliği yerine kullanılmaz.

**Sıra ve yetki.** [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145); [#118](https://github.com/kemallaydn/fac-pos-backend/issues/118); [#137](https://github.com/kemallaydn/fac-pos-backend/issues/137). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Verify caller header ignored, generated ID for 401 and errors, MDC cleared on thread reuse, asynchronous operation IDs across retries and unrelated scope denied. Physical/provider correlation proof remains open. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-148"></a>

## [#148](https://github.com/kemallaydn/fac-pos-backend/issues/148) LEG-EPIC: legacy kaynak kapsamını tüketen ayrıntılı audit ve sağlayıcı sözleşmeleri

**Amaç ve iş kuralları.** Audit frozen routes, modal entry points, reducers/config/role flags, network callsites and native modules including commented or disabled branches. Map each observed branch to an existing LEG ID or explicitly untracked gap. Do not count static test or old manifest as complete runtime coverage.

**Kod ve kaynak kanıtı.** `legacy audit program` alanında önce `docs/legacy-parity/FEATURE_MATRIX.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md`, `docs/legacy-parity/DELIVERY_RUNBOOK.md` dosyalarını kontrol et. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Yeni tablo/migrasyon gereksinimi doğrulanmadı. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#2](https://github.com/kemallaydn/fac-pos-backend/issues/2); [#32](https://github.com/kemallaydn/fac-pos-backend/issues/32); all LEG acceptance items are children/evidence, not a strict CI chain. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Baseline inventory, deterministic rerun and missing-row check; register owner and confirmation needed per gap, preserve pinned evidence; stage/doc acceptance and independent hardware/provider closure separate. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-259"></a>

## [#259](https://github.com/kemallaydn/fac-pos-backend/issues/259) CI OPS: POS self-hosted macOS runners stuck at Set up job (backend + mobile)

**Amaç ve iş kuralları.** December 8 Set up job stall was infrastructure, not a Java failure. Recheck exact workflow job and labels versus actual runner/group, host free space, trust/connectivity and Docker/Java toolchain; only operator-approved changes. No credentials/config exposure or destructive workspace cleanup.

**Kod ve kaynak kanıtı.** `CI operations` alanında önce `.github/workflows/backend-verify.yml`, `docs/agent/SESSION_PROTOCOL.md` dosyalarını kontrol et. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Yeni tablo/migrasyon gereksinimi doğrulanmadı. API veya schema değişikliği yok; Actions workflow ve operator kanıtı esas.

**Sıra ve yetki.** [#32](https://github.com/kemallaydn/fac-pos-backend/issues/32) consumes release evidence; paired mobile Actions. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Record timestamped current exact-head job and full source-check conclusion separately from stale incident IDs; verify backend and mobile exact-head workflows and document recurring cause/owner before closing. Repository source or Docker test process must never be marked green from a runner heartbeat. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.
