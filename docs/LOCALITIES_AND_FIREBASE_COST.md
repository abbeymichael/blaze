# MatchLock — Localities Architecture (Region, District, Seeded + User-Added Cities), Feasibility & Firebase Cost Reduction

**Version:** `v1.0`  
**Target Backend:** **Laravel 13** (PHP 8.3 / 8.4, MySQL 8 / PostgreSQL 16, Redis, Sanctum) + **Firebase RTDB Zero-Retention Relay** + **FCM HTTP v1**

---

## 1. Executive Summary & Feasibility Verdict

**Verdict: Highly Feasible and Recommended.**

Moving MatchLock from a flat list of 8 Accra neighborhoods (`lookup_neighborhoods`) to a **3-level hierarchical locality model (`Region -> District -> City/Town`)**—where **Regions** and **Districts** are canonical seeded tables and **Cities/Towns** combine curated seeds with user-submitted additions—solves nationwide expansion across Ghana without bloating maintenance or breaking the curated cohort model.

Key reasons this works cleanly in **Laravel 13**:
1. **Bounded Top-Level Geography:** Ghana has **16 Regions** and **261 Metropolitan, Municipal, and District Assemblies (MMDAs)**. Both are finite, standardized, and rarely change—making them ideal canonical lookup tables (`lookup_regions`, `lookup_districts`).
2. **Unbounded Granularity Without Manual Curation Bottlenecks:** Ghana has thousands of towns, estates, and suburbs (e.g., *East Legon*, *Adjiringanor*, *Haatso*, *Prampram*, *Ejisu*, *Winneba*). Pre-seeding the ~120–250 highest-density cities/towns and letting members add a missing city/town **scoped under their chosen District** eliminates onboarding dead ends while keeping data structured.
3. **Zero Harm to Cohort Density & Matching Quality:** Because **`CuratedMatchingService` scores proximity primarily via `district_id` and `region_id`** (with a bonus for exact `city_id`), a user who types a newly added suburb is **never stranded in a 1-person cohort**—they immediately match with compatible members across their District and Region.
4. **Substantial Firebase Cost Reduction:** Keeping all locality dictionaries, typeahead searches, profile data, matching queries, and view-once image storage inside **Laravel 13 + SQL + Redis** eliminates Firebase Firestore/Storage read, index, and retention costs—leaving Firebase strictly as a **zero-retention RTDB relay** (plus free FCM).

---

## 2. Three-Tier Locality Model (`Laravel 13` Schema)

```text
lookup_regions (16 canonical rows, admin-managed)
   └──▶ lookup_districts (261 canonical MMDA rows, admin-managed; carries cohort_code)
           └──▶ lookup_cities (seeded major cities/suburbs + user-added towns)
```

### 2.1 `lookup_regions`
| Column | Type | Notes |
|---|---|---|
| `id` | `bigint unsigned PK` | |
| `code` | `varchar(64) unique` | e.g. `greater_accra`, `ashanti`, `central`, `eastern`, `western` |
| `name` | `varchar(120)` | e.g. `Greater Accra Region` |
| `country_code` | `char(2) default 'GH'` | |
| `sort_order` | `smallint unsigned` | |
| `is_active` | `boolean default true` | |

### 2.2 `lookup_districts`
| Column | Type | Notes |
|---|---|---|
| `id` | `bigint unsigned PK` | |
| `region_id` | `bigint unsigned FK` | `-> lookup_regions.id` |
| `code` | `varchar(80) unique` | e.g. `ayawaso_west`, `accra_metro`, `tema_metro`, `kumasi_metro` |
| `name` | `varchar(140)` | e.g. `Ayawaso West Municipal` |
| `cohort_code` | `varchar(64) index` | Maps districts into pilot cohorts (e.g. `accra_pilot`, `kumasi_cohort`) |
| `cohort_name` | `varchar(120)` | e.g. `Accra Pilot Cohort` |
| `is_active` | `boolean default true` | |

### 2.3 `lookup_cities` (Hybrid: Seeded + User-Submitted)
| Column | Type | Notes |
|---|---|---|
| `id` | `bigint unsigned PK` | |
| `district_id` | `bigint unsigned FK` | `-> lookup_districts.id` |
| `name` | `varchar(100)` | Display name, e.g. `East Legon` or `Adjiringanor` |
| `slug` | `varchar(120)` | Normalized lowercase ASCII key: `Str::slug(Str::squish($name))` |
| `is_seeded` | `boolean default false` | `true` for curated initial cities |
| `status` | `enum('VERIFIED','PENDING_REVIEW','MERGED','REJECTED')` | Default `VERIFIED` for seeds, `PENDING_REVIEW` for user additions |
| `merged_into_city_id` | `bigint unsigned nullable FK` | Points to canonical `lookup_cities.id` if ops merges a typo/alias |
| `created_by_user_id` | `bigint unsigned nullable FK` | Null for seeds; tracks creator for abuse throttling |
| `usage_count` | `int unsigned default 0` | Popularity ranking for autocomplete sorting |
| `created_at`, `updated_at` | `timestamps` | |
| **Unique Index** | `(district_id, slug)` | Prevents `"East Legon"`, `"east legon "`, `"East-Legon"` duplicates |

### 2.4 `users` Profile Columns Update
Replace single `neighborhood_id` on `users` with:
- `region_id` (`FK lookup_regions.id`)
- `district_id` (`FK lookup_districts.id`)
- `city_id` (`FK lookup_cities.id`)

*(On user creation/draft update, Laravel derives `cohort_name` from `lookup_districts.cohort_name` and guarantees `city.district_id === district_id` and `district.region_id === region_id`.)*

---

## 3. Feasibility Analysis: Risks & Guardrails for User-Added Cities

Allowing users to insert locality rows creates four predictable risks. Each has a clean, low-cost mitigation in **Laravel 13**:

| Risk | Why It Matters | Laravel 13 Mitigation |
|---|---|---|
| **1. Duplicates & Typos** (`"Madina"`, `"madina "`, `"Madina Zongo"`) | Fragments city list and confuses typeahead | Normalize `slug = Str::slug(Str::squish($name))` before insert; enforce `UNIQUE(district_id, slug)`. On duplicate collision (`firstOrCreate` / catch SQL `23000`), silently attach the existing `city_id` instead of failing. Admins can later merge aliases via `merged_into_city_id` (`usage_count` transfers automatically). |
| **2. Contact Smuggling / Spam** (`"East Legon 0245550194"`, `"@kwame"`, `"wa.me/..."`) | Members trying to bypass `ExitGuard` before a match by embedding handles/phones in their profile city | Run **`ExitGuardService::inspectNote()`** on every `POST /lookups/cities` submission. Reject any phone number, URL, social keyword, or MoMo term with `422 EXIT_GUARD_CONTACT_BLOCKED`, plus enforce strict regex `^[\pL\pN\s\-\.'\/]{2,80}$`. |
| **3. Empty Cohorts for New Towns** | A user who adds `"Abokobi New Site"` might see 0 matches if matching requires exact city equality | **Do NOT partition cohorts by `city_id`.** Cohort assignment runs at `district.cohort_code` / `region_id`, and `CuratedMatchingService` awards partial location weight for same-district (`0.85x`) and same-region (`0.60x`). |
| **4. Spam Flooding / Offensive Names** | Malicious users creating hundreds of fake cities to pollute the autocomplete dropdown | **Visibility isolation + Rate limit:** Newly submitted cities get `status = PENDING_REVIEW`—the creator sees and uses their city immediately (zero UX friction), while **other users only see `VERIFIED` cities in autocomplete** until promoted (either by ops review or auto-promotion once `>= 3` verified distinct accounts in that district choose the same slug). Rate-limit `POST /lookups/cities` to `3 per 24 hours` per verified user. |

---

## 4. Updated Location Matching & Proximity Scoring

In `CuratedMatchingService`, the constant `locationWeight = 10.0` (see `LARAVEL_API.md` Section 5) upgrades to a 4-level geographic proximity scale:

| Relationship Between Viewer & Candidate | Multiplier | Score (`max 10`) | Generated `fit_reason` Fragment |
|---|---|---|---|
| Same `resolvedCityId(user) == resolvedCityId(candidate)` *(resolving `merged_into_city_id`)* | `1.00x` | `10.0` | `"both in {CityName}"` |
| Same `district_id` (different cities/towns) | `0.85x` | `8.5` | `"both in {DistrictName}"` |
| Same `region_id` (different districts) | `0.60x` | `6.0` | `"both in {RegionName}"` |
| Different `region_id` | `0.25x` | `2.5` | *(omitted from top reasons)* |

**Cross-region option:** By default, Layer 0 cohort matching pulls from the user's `cohort_code` (or `region_id`), expanding cleanly across regions only if the cohort pool falls below `BATCH_SIZE = 6` or when the user enables wider discovery.

---

## 5. Laravel 13 API Design for Cascading Localities

Laravel 13 provides clean controller/request ergonomics (`routes/api.php`, `Cache::flexible()`, `RateLimiter::for()`, strict Eloquent casting, and `Rule::exists()`).

### 5.1 Endpoints
| Method & Path | Purpose | Caching / Rate Limit |
|---|---|---|
| `GET /lookups/regions` | Returns the 16 seeded `lookup_regions` | `Cache::flexible('lookups:regions', [3600, 86400])` + HTTP `ETag` |
| `GET /lookups/regions/{regionCode}/districts` | Returns active `lookup_districts` in the chosen region | Redis cached per region (`1h` stale-while-revalidate) |
| `GET /lookups/districts/{districtCode}/cities?q={query}` | Returns top `25` `VERIFIED` cities (ordered by `usage_count DESC, name ASC`) matching prefix/substring `q` (plus caller's own `PENDING_REVIEW` cities in that district) | Redis cached when `q` is empty; SQL `LIKE` on indexed `(district_id, status, slug)` when `q` is present |
| `POST /lookups/cities` | Allows a verified member to add a missing city/town under `district_code` | `auth:sanctum`, `throttle:3,1440` (3/day), `ExitGuard` checked |

### 5.2 `POST /lookups/cities` Request & Response Contract

**Request:**
```json
{
  "district_code": "ga_east",
  "name": "Abokobi"
}
```

**Laravel 13 Validation & Idempotent Deduplication Logic:**
1. Validate `district_code` exists in `lookup_districts` (`is_active = true`) and `name` matches `/^[\pL\pN\s\-\.'\/]{2,80}$/u`.
2. Run `ExitGuardService::inspectNote($name)` — block phone numbers, `@handles`, social keywords, URLs, or money/MoMo strings (`422 EXIT_GUARD_CONTACT_BLOCKED`).
3. Canonicalize:
   - `$cleanName = Str::title(Str::squish($request->string('name')));`
   - `$slug = Str::slug($cleanName);`
4. Lookup existing `(district_id, slug)`:
   - If found (and `merged_into_city_id` is set, follow to canonical target), return `200 OK` with `{ "city": ..., "created": false }` (zero duplicate rows!).
   - Otherwise create row with `is_seeded = false`, `status = 'PENDING_REVIEW'`, `created_by_user_id = $user->id`, return `201 Created`.

**Response (`201 Created`):**
```json
{
  "created": true,
  "city": {
    "id": 412,
    "name": "Abokobi",
    "slug": "abokobi",
    "district_code": "ga_east",
    "district_name": "Ga East Municipal",
    "region_code": "greater_accra",
    "region_name": "Greater Accra Region",
    "status": "PENDING_REVIEW"
  }
}
```

---

## 6. How This Architecture Dramatically Reduces Firebase Cost

Using **Laravel 13 (SQL + Redis)** for localities, profiles, matching, and view-once photo buffering—while limiting **Firebase strictly to an ephemeral ACK-purged RTDB chat relay + FCM**—cuts Firebase usage across every billable dimension: **Document Reads/Writes, Storage, Bandwidth/Egress, and Cloud Functions**.

### 6.1 Cost Driver Elimination Breakdown

| System Workload | All-Firebase Approach (High Cost) | MatchLock Hybrid: Laravel 13 + ACK-Purged Firebase RTDB (Low/Near-$0 Cost) | Cost Impact |
|---|---|---|---|
| **1. Locality Pickers & City Autocomplete** (`Region -> District -> City`) | Every keystroke in city typeahead triggers Firestore prefix queries (`10–30` doc reads per keystroke * `16` regions / `261` districts / thousands of cities). | Served from **Laravel 13 Redis cache & indexed SQL** with `ETag` HTTP caching on Android. | **100% reduction** (0 Firebase reads/writes) |
| **2. Onboarding Wizard Drafts & Pre-Match Profiles** | Frequent `wizard_step` auto-saves (`0..7`) + profile fetches charge Firestore writes & reads on every resume. | Stored in Laravel 13 `users` table; Android caches locally in Room DB. | **100% reduction** (0 Firebase reads/writes) |
| **3. Two-Layer Batch Matching & Hard Filters** | Querying & scoring compatible cohorts in Firestore requires scanning dozens/hundreds of candidate docs per user (`6..50+` reads per refresh) plus composite index overhead. | Computed in **Laravel 13 SQL (`CuratedMatchingService`)** using composite indexes on `(gender_code, interested_in_code, region_id, cohort_code, selfie_status, profile_locked)`. | **100% reduction** (0 Firebase reads/indexes) |
| **4. Room Chat History Storage** | Storing every note, question card, and day marker permanently in Firestore/RTDB means total stored GB grows indefinitely and clients re-download thread history across devices/restarts. | **Zero-retention RTDB relay:** Laravel writes tiny JSON packets (`~300–600 bytes`), client saves locally in Room DB and calls `POST /rooms/{id}/relay/ack`, and **Laravel deletes the RTDB node immediately**. Active RTDB dataset stays near **0 MB**. | **~95–99% storage reduction** & minimal RTDB egress |
| **5. View-Once Room Photos & Snip Portraits** | Storing selfies, hidden portraits, snip previews, and room photos in Firebase Storage incurs per-GB storage + **$0.12/GB** download egress + Cloud Functions resize/blur triggers. | Pre-match portraits use private S3/Cloudflare R2 (`$0` egress on R2 / CloudFront). **Room view-once photos stay in Laravel 13 Redis (`ephemeral:photo:{id}`)** and are deleted on first open (`GETDEL`). | **100% Firebase Storage elimination** ($0/mo) |
| **6. Push Notifications (`FCM`)** | Same, or triggered via billed Cloud Functions invocations. | Dispatched directly from **Laravel 13 Queue Workers** via FCM HTTP v1. **FCM messaging is free.** | **$0 Cloud Functions compute cost** |

### 6.2 Estimated Monthly Firebase Bill Comparison (Illustrative Pilot -> Scale)

Assumptions per active member/month: `1` onboarding/locality flow, `20` batch refreshes, `3` rooms with `60` short notes/cards and `4` one-time photos (`~400 KB` each).

| Scale | Pure Firebase (Firestore + Storage + Functions) | Laravel 13 + ACK-Purged Firebase RTDB Relay |
|---|---|---|
| **1,000 MAU** *(Accra Pilot)* | ~$5–$15 / mo *(Storage egress + Cloud Function triggers + Firestore batch query reads)* | **$0.00 / mo** *(Well inside Firebase Spark/Blaze free allowance: `<10 MB` transient RTDB storage, `<1 GB` tiny JSON relay egress, FCM free)* |
| **10,000 MAU** *(Ghana Nationwide)* | ~$65–$140 / mo *(Batch matching reads, locality typeahead queries, image egress, retained chat docs)* | **~$0–$5 / mo** on Firebase *(RTDB peak stored data stays `<50 MB` due to ACK purge; ~`0.5–1 GB` relay JSON bandwidth)* + predictable fixed Laravel 13 VPS/Redis cost (~$20–$40/mo) |
| **50,000 MAU** | ~$450–$950+ / mo *(Scales super-linearly with chat history growth & re-reads)* | **~$15–$35 / mo** on Firebase *(Linear only to transient JSON relay bytes; zero chat storage accumulation, zero image egress)* |

---

## 7. Why Keep Firebase RTDB Relay at All (vs. Pure Laravel Polling/WebSockets)?

While Laravel 13 moves 95% of data and media off Firebase, keeping **Firebase RTDB exclusively as the ACK-purged room relay** remains optimal for mobile:
- **Sub-150ms Real-Time Room Feel Without Running Stateful WebSocket Clusters:** Laravel Reverb / Echo requires tuning persistent TCP connection pools, sticky load balancers, and reconnect backoff across flaky mobile 3G/4G networks in Ghana. Firebase RTDB handles mobile reconnection, offline queuing, and battery-friendly socket multiplexing out of the box.
- **Strict Cost Ceiling:** Because Laravel 13 owns all validation (`ExitGuard`), blocks client writes (`".write": false`), stores photos in Redis instead of Firebase, and **deletes every RTDB node on `/relay/ack`**, you get real-time Firebase UX with **zero database bloat and predictable near-zero Firebase billing**.
