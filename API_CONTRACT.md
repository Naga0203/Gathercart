# GatherCart — API Contract

> **Status**: Synchronized & verified against implemented controllers (Phase 9).
>
> **Base URL**: `http://localhost:8081/api/v1` (configured via `SERVER_PORT=8081`; `WebConfig` prefixes all `@RestController` routes except `/` and `/health`).
>
> **Authentication**: Stateless `Authorization: Bearer <jwt>` header (required where marked 🔒).

---

## Response Envelope

Success response:
```json
{
  "success": true,
  "data": { },
  "message": "Operation succeeded",
  "timestamp": "2026-12-01T05:45:00Z"
}
```

Error response (`GlobalExceptionHandler` / `AuthEntryPoint` / `SecurityConfig.accessDeniedHandler`):
```json
{
  "success": false,
  "data": null,
  "message": "Validation failed",
  "errors": [
    { "field": "phone", "message": "Please enter a valid 10 to 20 digit mobile number" }
  ],
  "timestamp": "2026-12-01T05:45:00Z"
}
```

Paginated `PageResponse<T>` inside `data`:
```json
{
  "content": [ ],
  "page": 0,
  "size": 12,
  "totalElements": 6,
  "totalPages": 1
}
```

### HTTP Status Codes

| Code | Meaning |
|---|---|
| `200` | OK |
| `201` | Created (`register`, `createAddress`, `joinBatch`, `addToCart`, `checkout`, `createSuggestion`, admin `createProduct`/`createBatch`) |
| `400` | Validation error (`errors` list), malformed JSON (`Invalid request payload format`), missing query param, or invalid path variable type (`Invalid parameter 'id'`) |
| `401` | Missing/expired/invalid JWT, inactive user token, or invalid login credentials |
| `403` | Insufficient role (`CUSTOMER` calling `/admin/**`) or cross-user pledge access (`Access denied. Insufficient permissions.`) |
| `404` | Resource not found or hidden cross-user `orders`/`addresses` lookup |
| `405` | HTTP method not supported for route |
| `409` | Unique/data integrity constraint violation (`email`/`phone` already exists) |
| `422` | Business rule violation (`BusinessException`: inactive product checkout, expired payment window, batch full, household limit exceeded, duplicate pledge) |
| `500` | Unexpected internal error (sanitized generic message, no stack trace leaked) |

---

## 1. System & Health APIs

| Method | Path | Auth | Purpose |
|---|---|---|---|
| `GET` | `/` | Public | Root metadata (`application`, `status`, `version`, `health`, `timestamp`) |
| `GET` | `/health` or `/api/v1/health` | Public | Live server + PostgreSQL JDBC connectivity check |

---

## 2. Authentication & User Profile (`/auth`)

| Method | Endpoint | Auth | Request Body / Notes | Status |
|---|---|---|---|---|
| `POST` | `/auth/register` | Public | `RegisterRequest`: `fullName` (2–150), `phone` (`^\+?[0-9\s-]{10,20}$`), `email` (max 255), `password` (8–100), optional `clusterId`/`addressLine1`/`addressLine2`/`handoverPreference`/`preferredPickupNodeId`, `agreedToTerms` (`true`) | `201` |
| `POST` | `/auth/login` | Public | `LoginRequest`: `{ email, password }` → `AuthResponse` (`id`, `fullName`, `email`, `phone`, `role`, `clusterName`, `token`) | `200` |
| `POST` | `/auth/logout` | 🔒 | Stateless client token discard acknowledgment *(shortcut without server blacklist)* | `200` |
| `GET` | `/auth/me` | 🔒 | Returns `UserProfileResponse` (omits `passwordHash`) | `200` |
| `PUT` | `/auth/profile` | 🔒 | `UpdateProfileRequest`: `{ fullName, phone }` → `UserProfileResponse` | `200` |

---

## 3. Categories & Products (`/categories`, `/products`, `/admin/products`)

| Method | Endpoint | Auth | Notes |
|---|---|---|---|
| `GET` | `/categories` | Public | List active `CategoryResponse` items |
| `GET` | `/products` | Public | Query params: `categoryId`, `search`, `page` (0), `size` (12), `sortBy` (`id`), `sortDir` (`desc`) → `PageResponse<ProductSummaryResponse>` |
| `GET` | `/products/{id}` | Public | Returns `ProductDetailResponse` (with `images` gallery & `coopProfile`); invalid non-numeric `id` returns `400` |
| `POST` | `/admin/products` | 🔒 ADMIN | `CreateProductRequest` → `201 ProductDetailResponse` |
| `PUT` | `/admin/products/{id}` | 🔒 ADMIN | `UpdateProductRequest` → `200 ProductDetailResponse` |
| `DELETE` | `/admin/products/{id}` | 🔒 ADMIN | Soft-deactivates product (`isActive = false`) |

---

## 4. Group Purchases & Pledges (`/batches` or `/group-purchases`)

All endpoints under `/batches` also respond under the `/group-purchases` alias.

| Method | Endpoint | Auth | Notes |
|---|---|---|---|
| `GET` | `/batches` | Public | Query params: `status` (`OPEN`, `CONFIRMED`, etc.), `filter` (text search), `categoryId`, `Pageable`. SQL-paginated `PageResponse<GroupPurchaseResponse>`. `recentParticipants` omit sensitive fields (`commitmentCode`, `utrReference`, `pickupPin`). |
| `GET` | `/batches/{id}` | Public | Full `GroupPurchaseResponse` with progress & redacted recent participants |
| `GET` | `/batches/by-product/{productId}` | Public | Returns active batch for product (or auto-creates a fallback `OPEN` batch for an active product using unique `HYD-{productId}-{uuid4}` code) |
| `GET` | `/batches/{id}/participants` | Public | Returns active/pending/paid `GroupParticipantResponse` entries with `commitmentCode`, `utrReference`, and `pickupPin` nulled for privacy |
| `GET` | `/batches/my-pledges` | 🔒 | Authenticated user's own pledges (includes `commitmentCode`, `utrReference`, `pickupPin`) |
| `POST` | `/batches/{id}/pledge` | 🔒 | `JoinGroupRequest` (`quantity >= 1`) → `201 GroupParticipantResponse`; checks active pledge uniqueness, batch capacity, and per-phone household limit (`GROUP_PURCHASE.household_limit`) |
| `PATCH` | `/batches/pledges/{participantId}` | 🔒 | `UpdatePledgeQuantityRequest` (`quantity >= 1`) → `200`; owner-only while batch is `OPEN` (`403` on non-owner) |
| `DELETE` | `/batches/pledges/{participantId}` | 🔒 | Cancels owner's pledge, restores `current_quantity`, and reverts `CONFIRMED` batch to `OPEN` if before deadline |
| `GET` | `/batches/pledges/{participantId}` | 🔒 | Owner-only pledge detail with PIN/UTR (`403` for other users) |
| `POST` | `/batches/pledges/{participantId}/pay` | 🔒 | `SubmitUtrRequest` (`^\d{12}$`) → verifies owner (`403`), enforces `PAYMENT_PENDING` status & non-expired `paymentDueAt` (`422`), persists UTR & issues `PKP-xxxx` pickup PIN |
| `POST` | `/batches` | 🔒 ADMIN | `CreateGroupPurchaseRequest` → `201 GroupPurchaseResponse` |

---

## 5. Shopping Cart & Pricing (`/cart`)

| Method | Endpoint | Auth | Notes |
|---|---|---|---|
| `GET` | `/cart` | 🔒 | Returns `CartResponse` with calculated line totals, discounts, delivery fee, and `finalEstimatedTotal` |
| `POST` | `/cart/items` | 🔒 | `AddToCartRequest` (`productId`, `quantity >= 1`) → `201 CartResponse` |
| `PUT` | `/cart/items/{itemId}` | 🔒 | `UpdateCartItemRequest` (`quantity >= 1`) → `200 CartResponse` |
| `DELETE` | `/cart/items/{itemId}` | 🔒 | Removes cart item → `200 CartResponse` |
| `DELETE` | `/cart` | 🔒 | Clears all items in user cart → `200 CartResponse` |
| `PUT` | `/cart/fulfillment` | 🔒 | `UpdateFulfillmentRequest` (`fulfillmentType`: `STORE_PICKUP` \| `HOME_DELIVERY`, optional `deliveryAddress`) → `200 CartResponse` |

**Pricing Rules (`PricingCalculationService`)**:
- Volume discount tiers: `0%` for qty 1–4; `4.0% + (qty - 5) * 0.8%` for qty 5–25 (reaching `20.0%` at 25 units), clamped at vendor floor `vendorCostPrice * 1.05` (fallback `0.70 * mrp * 1.05`).
- Delivery fee: `₹0.00` for `STORE_PICKUP`; `₹40.00 + sum(quantity * unitWeightKg * ₹10.00)` for `HOME_DELIVERY`.

---

## 6. Orders & Payments (`/orders`)

| Method | Endpoint | Auth | Notes |
|---|---|---|---|
| `POST` | `/orders/checkout` | 🔒 | Validates active products, snapshots cart pricing & delivery fee into `customer_order`/`customer_order_item`, clears cart → `201 OrderResponse` (`GC-ORD-...`) |
| `GET` | `/orders` | 🔒 | Lists authenticated user's orders newest-first (`@EntityGraph` eager items + products) |
| `GET` | `/orders/{id}` | 🔒 | Owner-scoped `OrderResponse` (`404` if order belongs to another user or doesn't exist) |
| `POST` | `/orders/{id}/cancel` | 🔒 | Optional `CancelOrderRequest` (`{ reason }`); ₹0 fee within 2 hours of creation, ₹50.00 fee (paid) or ₹35.00 fee (unpaid) after 2 hours |
| `POST` | `/orders/{id}/pay` | 🔒 | `SubmitUtrRequest` (`utrReference`: 12 digits) → sets `paymentStatus = "VERIFIED"`, `status = CONFIRMED` (if `PLACED`), generates `pickupPin` (`PKP-xxxx`) |

---

## 7. Saved Addresses (`/addresses`)

| Method | Endpoint | Auth | Notes |
|---|---|---|---|
| `GET` | `/addresses` | 🔒 | Lists up to 5 addresses belonging to authenticated user |
| `POST` | `/addresses` | 🔒 | `AddressRequest` (`label`, `addressLine1`, `addressLine2`, `pincode` `^[0-9]{5,10}$`, `isDefault`) → `201 AddressResponse` |
| `PUT` | `/addresses/{id}` | 🔒 | Owner-scoped update (`404` if not owned by caller) |
| `DELETE` | `/addresses/{id}` | 🔒 | Owner-scoped delete (`404` if not owned by caller) |

---

## 8. Bulk Pool Suggestions (`/pool-suggestions`)

| Method | Endpoint | Auth | Notes |
|---|---|---|---|
| `POST` | `/pool-suggestions` | Public (attaches user if logged in) | `BulkPoolSuggestionRequest` (`productName`, `category`, `clusterName`, `notes`, `contactPhone`) → `201 BulkPoolSuggestionResponse` |
| `GET` | `/pool-suggestions/mine` | 🔒 | Lists authenticated user's submitted pool suggestions |

---

## Phase 0 Draft Endpoints Deferred / Consolidated

The following early Phase 0 draft endpoints were intentionally replaced or deferred post-MVP:
- `/clusters/{id}` and `/clusters/{id}/stats`: Replaced by inline cluster labels/seed data (`DataInitializer`).
- Separate `/payments` and `/pickup-tokens/{pledgeId}` controllers: Consolidated into `/orders/{id}/pay` and `/batches/pledges/{participantId}/pay`, returning persistent `utrReference` and `pickupPin` fields rendered by `PickupTokenPage`.
- `/admin/batches/{id}/status`, `/admin/categories`, `/admin/coop-profiles`: Deferred post-MVP.
