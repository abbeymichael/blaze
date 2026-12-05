# MatchLock API Reference

**API version:** v1  
**Base URL:** `{{baseUrl}}/api/v1`  
**Default local base URL:** `http://127.0.0.1:8000`

This reference documents the endpoints currently registered in `routes/api.php` and implemented by the API controllers. It does not describe planned endpoints that are not yet present in this codebase.

## Authentication and headers

All requests should send `Accept: application/json`. JSON requests should also send `Content-Type: application/json`. Protected endpoints use Laravel Sanctum bearer tokens:

```http
Authorization: Bearer <token>
```

Registration and login return a `token`. The Postman collection automatically saves it as `{{token}}` when those requests succeed. The Firebase custom token may be `null` until Firebase Admin credentials are configured.

## Endpoint overview

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| GET | `/lookups` | Public | Active dictionaries, limits and regions |
| GET | `/lookups/regions/{regionCode}/districts` | Public | Districts in a region |
| GET | `/lookups/districts/{districtCode}/cities?q=` | Public / optional auth | Cities in a district; own pending cities are visible when authenticated |
| POST | `/auth/register` | Public, 10/min | Create account and Sanctum token |
| POST | `/auth/login` | Public, 10/min | Authenticate and issue Sanctum token |
| POST | `/auth/logout` | Authenticated | Revoke current token |
| POST | `/auth/firebase-token` | Authenticated, active account | Mint Firebase custom token |
| GET | `/auth/me` | Authenticated | Return current account summary |
| POST | `/verification/phone/request-otp` | Authenticated, active account, 3/15 min | Request Ghana phone OTP |
| POST | `/verification/phone/verify` | Authenticated, active account | Verify OTP and age confirmation |
| POST | `/verification/selfie` | Authenticated, active account | Submit selfie for review |
| GET | `/verification/status` | Authenticated, active account | Read verification status |
| POST | `/lookups/cities` | Adult verified, 3/day | Submit missing city/town for review |
| GET | `/me` | Adult verified | Return account summary |
| PATCH | `/me/wizard-draft` | Adult verified, profile unlocked | Partially update profile wizard fields |
| POST | `/me/hidden-photo` | Adult verified, profile unlocked | Upload private portrait |
| POST | `/me/lock-profile` | Adult verified | Validate and lock profile; build batch |
| POST | `/me/lifetime-reset` | Adult verified | Use the one-time profile reset |
| GET | `/batch` | Adult verified, profile locked | Fetch current pending candidate batch |
| POST | `/batch/{batchProfileId}/decision` | Adult verified, profile locked | Mark candidate interested or passed |

The duplicate `GET /auth/me` and `GET /me` routes return the same account summary; use `/me` for profile workflows.

## Request details

### Public lookups

- `GET /lookups` returns active lookup groups, active regions and product limits. Response is cached for one hour.
- `GET /lookups/regions/{regionCode}/districts` returns the selected region and its active districts.
- `GET /lookups/districts/{districtCode}/cities?q=east` returns up to 25 matching verified cities. An authenticated member also sees their own pending-review cities.

### Authentication

`POST /auth/register`

```json
{
  "display_name": "Ama",
  "email": "ama@example.com",
  "password": "change-me-please",
  "device_name": "Android phone"
}
```

`POST /auth/login`

```json
{
  "email": "ama@example.com",
  "password": "change-me-please",
  "device_name": "Android phone"
}
```

Both successful responses include `token`, `firebase_custom_token`, and `user`. The Firebase token is `null` when Firebase Admin is unavailable. `POST /auth/logout` returns `204 No Content`.

`POST /auth/firebase-token` returns `firebase_custom_token`, `firebase_uid`, and `expires_in_seconds`; it returns `503 FIREBASE_NOT_CONFIGURED` until the Firebase Admin SDK is configured.

### Phone and selfie verification

`POST /verification/phone/request-otp`

```json
{ "phone_number": "024 555 0194" }
```

The server normalizes Ghana mobile numbers to `+233...`. Successful delivery returns `normalized_phone` and `expires_in_seconds` (300). Configure the SMS adapter using `SMS_GATEWAY_URL` and `SMS_GATEWAY_TOKEN`; otherwise the endpoint returns `503 SMS_PROVIDER_NOT_CONFIGURED`.

`POST /verification/phone/verify`

```json
{
  "phone_number": "+233245550194",
  "otp_code": "482910",
  "age_confirmed": true
}
```

The OTP expires after five minutes and allows at most five attempts. Setting `age_confirmed` to `false` blocks the account and the phone hash.

`POST /verification/selfie` is `multipart/form-data` with `image` (JPEG/PNG, max 5 MB). It returns `202` and `selfie_status: PENDING_REVIEW`. The review process is not automated in this first pass.

`GET /verification/status` returns phone, age and selfie verification flags.

### Locality submission

`POST /lookups/cities` is `application/json`:

```json
{ "district_code": "ayawaso-west", "name": "East Legon Hills" }
```

New entries are created with `PENDING_REVIEW`. A duplicate slug in the same district returns the existing record rather than creating a duplicate. This endpoint requires an adult-verified account and is rate-limited to three requests per day.

### Profile wizard

`PATCH /me/wizard-draft` accepts any subset of the fields below. Send only fields being changed:

```json
{
  "wizard_step": 2,
  "display_name": "Ama",
  "age": 26,
  "gender_code": "WOMAN",
  "interested_in_code": "MAN",
  "region_code": "greater_accra",
  "district_code": "ayawaso-west",
  "city_id": 4,
  "faith_practice_code": "christian_practicing",
  "faith_hard_filter": true,
  "children_view_code": "definitely_wants",
  "children_hard_filter": true,
  "family_involvement_code": "warm_boundaries",
  "five_year_goal_code": "career_stability_home",
  "lifestyle_rhythm_code": "small_circle_quiet",
  "habit_code": "no_smoke_rare_social",
  "relationship_expectation_code": "marriage_minded",
  "dealbreaker": "Dishonesty or lack of accountability",
  "body_type_code": "average_medium",
  "priority_topic_codes": ["faith_practice", "family_children"]
}
```

Lookup codes must exist in the active lookup tables. `priority_topic_codes` accepts at most two distinct codes. The selected district must belong to the selected region and the selected city must belong to the selected district. Dealbreaker text is checked by ExitGuard. A locked profile cannot be edited (`409 PROFILE_ALREADY_LOCKED`).

`POST /me/hidden-photo` is `multipart/form-data` with `photo` (JPEG/PNG, max 8 MB). It stores the private portrait and returns a temporary portrait URL. In this first pass `snip_preview_url` is `null` and `snip_preview_status` is `PENDING_DERIVATIVE`; configure the image-processing worker before profile locking can succeed.

`POST /me/lock-profile` takes no body. It requires all profile fields, a generated portrait snip derivative, and one or two priority topics. It locks the profile and builds up to six candidate records.

`POST /me/lifetime-reset` takes no body. It unlocks the profile and clears pending batch records. It can be used only once (`409 LIFETIME_RESET_EXHAUSTED`).

### Curated batch and interest decisions

`GET /batch` returns up to six pending candidates for the current weekly cycle. The response intentionally omits the candidate's hidden full portrait and any reciprocal-interest indicator.

`POST /batch/{batchProfileId}/decision`

```json
{ "decision": "INTERESTED" }
```

Allowed values are `INTERESTED` and `PASSED`. Passing creates a pair exclusion. Interest is private; if the other member has also expressed interest, the API creates introduction-room metadata and returns `matched: true`. The first-pass response explicitly reports `relay_status: FIREBASE_RELAY_NOT_CONFIGURED`; real-time room relay and room interaction endpoints are not yet included in this build.

## Common errors

| HTTP | Code | Meaning |
|---|---|---|
| 401 | `UNAUTHENTICATED` | Missing or invalid Sanctum token |
| 403 | `AGE_BLOCKED` | Member failed the adult confirmation gate |
| 403 | `ACCOUNT_SUSPENDED` | Account is suspended |
| 403 | `PHONE_BLOCKED` | Phone hash is blocked |
| 403 | `VERIFICATION_REQUIRED` | Adult/phone/selfie verification is incomplete |
| 409 | `PROFILE_ALREADY_LOCKED` | Attempt to edit a locked profile |
| 409 | `LIFETIME_RESET_EXHAUSTED` | One-time reset already consumed |
| 409 | `BATCH_ALREADY_DECIDED` | Batch card already has a decision |
| 422 | `VALIDATION_ERROR` | Request validation failed; details are in `errors` |
| 422 | `OTP_INVALID` | OTP is invalid, expired or exhausted |
| 422 | `INTEREST_CAP_REACHED` | Three active interests already exist |
| 422 | `ROOM_CAP_REACHED` | An active-room limit has been reached |
| 422 | `LOCALITY_MISMATCH` | Region, district and city selection is inconsistent |
| 422 | `PROFILE_INCOMPLETE` | Required profile fields or priority topics are missing |
| 503 | `SMS_PROVIDER_NOT_CONFIGURED` | SMS provider is not configured or did not accept delivery |
| 503 | `FIREBASE_NOT_CONFIGURED` | Firebase Admin SDK is unavailable |

Validation errors use the envelope `{ "message": "...", "code": "VALIDATION_ERROR", "errors": { ... } }`.

## Current implementation boundaries

This reference reflects the current first-pass code. The following parts of the broader MatchLock product specification are not yet implemented as API routes or complete workflows: introduction-room card actions and message relay/ACK, Redis view-once photos, FCM push delivery, room clock/lifecycle jobs, safety reports and moderation, account erasure/cooling-off workflows, automated selfie review, and snip portrait derivative generation. Do not build a client integration that assumes those endpoints are available until a later API release documents them.

## Postman

Import `public/postman/MatchLock.postman_collection.json` into Postman. Set the collection variable `baseUrl` to your environment URL (for example `http://127.0.0.1:8000`) and run Register or Login first; the collection stores the returned bearer token automatically.
