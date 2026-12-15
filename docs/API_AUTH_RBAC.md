# API: Authentication, Users, Roles, Organizations (Phase 2)

Base path `/api/v1`. Responses use the existing `ApiResponse` envelope (`{ success, message, data }`). The interactive OpenAPI UI is at `/swagger-ui.html`.

Status codes: `401` = missing/invalid/expired access token (or a refresh token used as an access token); `403` = authenticated but missing permission or outside scope; `400` = invalid input or invalid refresh token.

## Authentication

| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | `/auth/login` | public | `{email, password}` → `{accessToken, refreshToken, tokenType, user}`. Audits LOGIN_SUCCESS / LOGIN_FAILURE / LOGIN_BLOCKED_DISABLED. |
| POST | `/auth/refresh` | public | `{refreshToken}` → new access **and** new refresh token. The old refresh token is revoked (rotation). Reusing a revoked token revokes every refresh token of that user (400). A disabled account gets 403. |
| POST | `/auth/logout` | bearer | **Changed:** optional body `{refreshToken}`, which is revoked. Audits LOGOUT. Calls without a body still work as before. |
| GET | `/auth/me` (`/auth/profile`) | bearer | Authoritative profile: `roles`, `permissions`, `organizationId`, `assignedSiteIds`, `assignedFleetIds`, **`userType`** (new). |
| POST | `/auth/register` | `USER_CREATE` | Unknown roles now return 400 instead of being created. Grant rules apply. |

Token types: access tokens carry `typ=access` (24 h by default), refresh tokens carry `typ=refresh` and a `jti` (7 days). Tokens issued before Phase 2 keep working until they expire.

## Users (`/users`)

| Method | Path | Permission | Phase 2 rules |
|---|---|---|---|
| GET | `/users` | `USER_VIEW` | Organization-scoped (unchanged) |
| GET | `/users/{id}` | `USER_VIEW` | Another organization's user → 403 |
| POST | `/users` | `USER_CREATE` | Roles must be grantable by the caller; `userType` is derived from roles |
| PUT | `/users/{id}` | `USER_UPDATE` | Self-edits may change only name, phone and password; role/org/access/status changes on yourself → 403. Audits USER_UPDATED, USER_ROLES_CHANGED, USER_STATUS_CHANGED |
| PATCH | `/users/{id}/status` | `USER_STATUS_UPDATE` | Self → 403. Deactivation revokes all refresh tokens; existing access tokens stop working on the next request |
| PUT | `/users/{id}/access` | `USER_ACCESS_ASSIGN` | Roles, organization, sites, fleets. Self → 403. Audit records the before→after roles and organization |

## Roles (`/roles`)

| Method | Path | Permission |
|---|---|---|
| GET | `/roles`, `/roles/permissions` | `ROLE_VIEW` |
| PUT | `/roles/{id}/permissions` | `ROLE_MANAGE` (SUPER_ADMIN only after V10; SUPER_ADMIN's own role is immutable). Audits ROLE_PERMISSIONS_UPDATED |

## Organizations (`/organizations`)

| Method | Path | Permission | Change |
|---|---|---|---|
| GET | `/organizations` | `ORGANIZATION_VIEW`, `USER_VIEW`, `SITE_VIEW` or `DASHBOARD_VIEW` | Response adds `orgType` |
| POST | `/organizations` | `ORGANIZATION_MANAGE` (was role check `SUPER_ADMIN`) | Optional `orgType`: PLATFORM, CPO, HOST_BUSINESS, DISCOM or FLEET (default CPO) |

## Behaviour changes for existing callers

- `DRIVER` tokens now get 403 on `/sites`, `/chargers`, `/dashboard/*`. Their own sessions still work, even without an organization.
- `EV_OPERATOR` users without site assignments now see empty lists and get 403 on site details.
- `Settings` UI route now requires `SETTINGS_MANAGE` (held by SUPER_ADMIN and ORGANIZATION_ADMIN, as before).

## Invitations (Phase 3 closure, 2026-12-14)

| Method & path | Auth | Notes |
|---|---|---|
| `POST /users/invitations` | `USER_CREATE` | Body: email, fullName, phoneNumber?, organizationId?, roles[], assignedSiteIds?, assignedFleetIds?. Same organization/role/site/fleet checks as creating a user. Creates a disabled `INVITED` account. **Response 201 includes `activationToken` once**; it is never stored or shown again. |
| `GET /users/invitations?organizationId=&status=&page=&size=` | `USER_VIEW` | Non-Super-Admins see their own organization only. No tokens. |
| `POST /users/invitations/{id}/revoke` | `USER_CREATE` | Pending only (else 409). Same scope and grant checks as managing that user (403 otherwise). |
| `POST /users/invitations/{id}/resend` | `USER_CREATE` | Revokes the pending invitation and returns a new `activationToken`. Account must still be `INVITED` (409). |
| `POST /auth/invitations/inspect` | public | Body `{token}`. Returns name, email, organization, roles, expiry. Invalid, used, revoked or expired tokens all get the same 400. |
| `POST /auth/invitations/accept` | public | Body `{token, password}`. Password: 10–128 characters, a letter and a digit, not containing the email name. Activates the account. Single use. |

**Activation link format:** `<frontend>/activate#token=<token>`. The token is in the fragment, so it is not sent to servers or written to access logs.

### Behaviour changes for existing callers (password ownership)
- `POST /users` and `POST /auth/register` now return **403 unless the caller is SUPER_ADMIN**, with the message "Send an invitation instead".
- `PUT /users/{id}` with `password` returns **403** unless the caller is SUPER_ADMIN or changing their own password.
- Enabling an `INVITED` account through `PATCH /users/{id}/status` or `PUT /users/{id}` returns **400**: it must be activated by the invitee.

## Phase 4 additions (2026-12-15)

- Login, refresh and the public invitation endpoints may return **429** with `Retry-After` (rate limits); invitation creation is limited per user.
- Documents: `/api/v1/documents` (types, list, upload, get, history, content, replace, verify, reject). Every call checks the owner policy; responses never contain storage keys.
- Host: `/api/v1/host/profile`, `/api/v1/host/properties[/{id}[/applications]]`, `/api/v1/host-properties/{id}[/electricity]`, `/api/v1/host-profiles`, `/api/v1/host-applications/**`. Full list in PHASE4_IMPLEMENTATION_REPORT.md §5.
- `POST /api/v1/sessions/start` returns 400 for a site in `COMMISSIONING`.
