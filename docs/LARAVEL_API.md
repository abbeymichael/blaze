# MatchLock — Build-Ready Laravel API & Firebase Real-Time Relay Specification

**Version:** `v2.1 (Build-Ready · Laravel 13)`  
**Backend Stack:** **Laravel 13** (PHP 8.3 / 8.4), Laravel Sanctum, MySQL 8 / PostgreSQL 16, Redis (Cache, Queues, Ephemeral View-Once Photo Store), Private S3 Object Storage (Selfie Verification + Profile Snip/Reveal Portraits ONLY), Firebase Admin SDK (`kreait/laravel-firebase`), Firebase Realtime Database (Zero-Retention Chat Relay), Firebase Cloud Messaging (FCM HTTP v1).  
**Base URL:** `https://api.matchlock.app/api/v1`  
**Related Spec:** See [`LOCALITIES_AND_FIREBASE_COST.md`](./LOCALITIES_AND_FIREBASE_COST.md) for the Region/District/City feasibility analysis and Firebase cost reduction model.

---

## 1. Hybrid Architecture & Zero-Retention Real-Time Relay

MatchLock separates **durable member state** (Laravel 13 + SQL) from **real-time room delivery** (Firebase Realtime Database relay), while enforcing a **strict zero-retention policy for room chats and view-once images**.

```text
┌───────────────────────────┐         1. HTTPS + Sanctum          ┌────────────────────────────────┐
│   Android Client (Room)   │ ──────────────────────────────────▶ │     Laravel 13 REST API        │
│                           │                                     │  • Auth, Verification, Profile │
│ • Local Room DB (chat UI) │ ◀── 2. 201 Created (event_id) ───── │  • Lookups & Matching Engine   │
│ • Firebase RTDB Listener  │                                     │  • ExitGuard & Room Rules      │
│ • Ephemeral FLAG_SECURE   │         3. Admin SDK Write          │  • Redis Temp Photo Store      │
│   View-Once Viewer        │ ──────────────────────┐             └───────────────┬────────────────┘
└─────────────┬─────────────┘                       ▼                             │ 4. FCM Push
              │                     ┌──────────────────────────────┐              ▼
              │ 5. Real-time Read   │  Firebase Realtime Database  │       ┌──────────────┐
              │    (Client Read-    │  /room_relays/{roomId}/      │       │  FCM HTTP v1 │
              │     Only Rules)     │    inbox/{recipientUid}/{id} │       └──────┬───────┘
              │                     └───────────────┬──────────────┘              │
              │                                     ▲                             │
              │ 6. POST /rooms/{id}/relay/ack       │ 7. Admin SDK Immediate      │
              └────────── (event_ids[]) ────────────┴─── Delete + Redis Purge ────┘
```

### Non-Negotiable Architecture & Privacy Guarantees
1. **Zero Chat & Image Retention on Server or Firebase:**
   - **Neither Laravel SQL nor Firebase stores room conversation history or room images.**
   - Laravel acts as a **validated gatekeeper & dispatcher**: every note, question, photo request, time extension, and one-time photo hits Laravel first so `ExitGuard`, open-card caps, 24-hour cooldowns, consent locks, and NSFW checks cannot be bypassed.
   - Laravel pushes a transient JSON packet into the recipient's Firebase inbox (`/room_relays/{roomId}/inbox/{recipientUid}/{eventId}`) and triggers FCM.
   - The recipient listens in real time via Firebase RTDB, writes the card/note into their **on-device Room DB**, and immediately calls **`POST /rooms/{roomId}/relay/ack`**.
   - On `/relay/ack`, Laravel **immediately deletes** the relayed node(s) from Firebase and removes the index pointer.
2. **Ephemeral View-Once Live Camera Photos:**
   - Live camera photos uploaded via `POST /rooms/{roomId}/one-time-photos` are encrypted and held in **Redis (`ephemeral:photo:{photoId}`)** with a hard TTL matching room expiry—**never** saved to SQL, public/permanent S3, Firebase Storage, or device gallery.
   - When the recipient opens the photo (`POST /rooms/{roomId}/one-time-photos/{photoId}/open`), Laravel atomically returns the single-use image bytes inside a `FLAG_SECURE` viewer, **deletes the Redis payload immediately (`DEL`)**, purges any remaining relay reference, and dispatches a tiny `PHOTO_OPENED_RECEIPT` event to the sender so the sender's card flips to `"Opened · Photo deleted"`.
3. **No Read Receipts / Typing Indicators / Online Presence:**
   - `/relay/ack` is strictly an **infrastructure delivery acknowledgement** to purge the server/Firebase relay queue. Laravel **never** forwards `"Seen"` or `"Delivered"` timestamps for text notes to the other participant (unanswered cards display `"Waiting"` only).
4. **No Unmatched Photo Browsing & Private Interest:**
   - Pre-match `GET /batch` candidates return structured values + a low-res cropped/blurred `snip_preview_url`. Full portraits unlock simultaneously only upon mutual match.
   - `reciprocates` is **never** exposed in `GET /batch`.
5. **Client-Supplied Evidence on Safety Report:**
   - Because Laravel holds zero chat history, `POST /reports` accepts an optional `recent_context` array (last `<= 10` cards from the reporter's local Room DB), stored encrypted inside `safety_reports.evidence_snapshot` only when an abuse report is filed.

---

## 2. Pre-Match Profile Specification & Normalized Lookup Tables

All structured profile fields, hard-filter groups, scoring weights, guided room prompts, and safety report categories live in `lookup_*` tables so product/ops teams can manage values dynamically.

### 2.1 Common Lookup Columns
Every `lookup_*` table includes:
- `id` (`bigint unsigned primary key auto_increment`)
- `code` (`varchar(64) unique not null`) — stable slug used across API requests/responses
- `label` (`varchar(160) not null`) — exact UI display copy
- `sort_order` (`smallint unsigned default 0`)
- `is_active` (`boolean default true`)
- `created_at`, `updated_at`

### 2.2 Complete Lookup Tables & Required Seed Data

#### 1. `lookup_genders` (Wizard Step 1 — "I am a" & "Looking to meet")
| `code` | `label` | `interested_label` | `sort_order` |
|---|---|---|---|
| `WOMAN` | `Woman` | `Women` | `1` |
| `MAN` | `Man` | `Men` | `2` |

#### 2. `lookup_regions`, `lookup_districts` & `lookup_cities` (Wizard Step 1 — Hierarchical Localities)
Instead of a small static neighborhood list, localities use a **3-tier hierarchy** (full schema, deduplication, and anti-spam rules in [`LOCALITIES_AND_FIREBASE_COST.md`](./LOCALITIES_AND_FIREBASE_COST.md)):
- **`lookup_regions`** (`16` canonical seeded regions of Ghana; `id`, `code`, `name`, `country_code`, `sort_order`, `is_active`).
- **`lookup_districts`** (`261` canonical MMDA districts linked via `region_id`; carries `cohort_code` e.g. `accra_pilot` and `cohort_name` e.g. `Accra Pilot Cohort`).
- **`lookup_cities`** (`district_id`, `name`, `slug`, `is_seeded`, `status`: `VERIFIED | PENDING_REVIEW | MERGED | REJECTED`, `merged_into_city_id`, `created_by_user_id`, `usage_count`; unique `(district_id, slug)`). Major cities/towns are pre-seeded (`is_seeded = true`, `status = VERIFIED`); members can add missing towns via `POST /lookups/cities`.

Initial pilot city seeds:
| `region_code` | `district_code` | `city` (`name`) | `cohort_name` |
|---|---|---|---|
| `greater_accra` | `ayawaso_west` | `East Legon` | `Accra Pilot Cohort` |
| `greater_accra` | `la_dade_kotopon` | `Cantonments` | `Accra Pilot Cohort` |
| `greater_accra` | `korle_klottey` | `Osu / Labone` | `Accra Pilot Cohort` |
| `greater_accra` | `ayawaso_west` | `Airport Residential` | `Accra Pilot Cohort` |
| `greater_accra` | `ayawaso_west` | `Legon / UG Campus` | `Accra Pilot Cohort` |
| `greater_accra` | `tema_west` | `Spintex / Tema` | `Accra Pilot Cohort` |
| `greater_accra` | `ablekuma_west` | `Dansoman / Ablekuma` | `Accra Pilot Cohort` |
| `ashanti` | `oforikrom` | `Kumasi / KNUST` | `Kumasi Expansion` |

#### 3. `lookup_faith_practices` (Wizard Step 2 — Hard Filter Supported)
Extra column: `faith_group` (`varchar(32) not null`) for two-way hard filter equivalence.
| `code` | `label` | `faith_group` | `sort_order` |
|---|---|---|---|
| `christian_practicing` | `Christian — practicing` | `christian` | `1` |
| `christian_cultural` | `Christian — cultural` | `christian` | `2` |
| `muslim_practicing` | `Muslim — practicing` | `muslim` | `3` |
| `muslim_cultural` | `Muslim — cultural` | `muslim` | `4` |
| `spiritual_not_religious` | `Spiritual, not religious` | `spiritual` | `5` |
| `secular_humanist` | `Secular / Humanist` | `secular` | `6` |

#### 4. `lookup_children_views` (Wizard Step 3 — Hard Filter Supported)
Extra column: `allows_children` (`boolean not null`).
| `code` | `label` | `allows_children` | `sort_order` |
|---|---|---|---|
| `definitely_wants` | `Definitely wants children` | `true` | `1` |
| `open_to_children` | `Open to children` | `true` | `2` |
| `prefers_no_children` | `Prefers no children` | `false` | `3` |

#### 5. `lookup_family_involvements` (Wizard Step 3)
| `code` | `label` | `sort_order` |
|---|---|---|
| `close_knit` | `Close-knit & regularly involved` | `1` |
| `warm_boundaries` | `Warm with healthy boundaries` | `2` |
| `quiet_independent` | `Quiet & independent` | `3` |

#### 6. `lookup_five_year_goals` (Wizard Step 4)
| `code` | `label` | `sort_order` |
|---|---|---|
| `career_stability_home` | `Building career stability & home` | `1` |
| `growing_business_ghana` | `Growing a business in Ghana` | `2` |
| `postgrad_research` | `Postgraduate study & research` | `3` |
| `community_faith_leadership` | `Community service & faith leadership` | `4` |

#### 7. `lookup_lifestyle_rhythms` (Wizard Step 5)
| `code` | `label` | `sort_order` |
|---|---|---|
| `small_circle_quiet` | `Small circle dinners & quiet weekends` | `1` |
| `faith_family_gatherings` | `Faith community & family gatherings` | `2` |
| `active_outdoors` | `Active outdoors & morning walks` | `3` |
| `creative_arts_books` | `Creative arts, books & unhurried evenings` | `4` |

#### 8. `lookup_habits` (Wizard Step 5)
| `code` | `label` | `sort_order` |
|---|---|---|
| `no_smoke_no_alcohol` | `No smoking, no alcohol` | `1` |
| `no_smoke_rare_social` | `No smoking, rare social drink` | `2` |
| `social_drinker_non_smoker` | `Social drinker, non-smoker` | `3` |
| `flexible_balance` | `Flexible / prefers balance` | `4` |

#### 9. `lookup_relationship_expectations` (Wizard Step 6)
| `code` | `label` | `sort_order` |
|---|---|---|
| `marriage_minded` | `Marriage-minded, intentional` | `1` |
| `serious_courtship` | `Serious courtship toward marriage` | `2` |
| `steady_partnership` | `Taking time to build a steady partnership` | `3` |

#### 10. `lookup_body_types` (Wizard Step 7 — Words-Only)
| `code` | `label` | `sort_order` |
|---|---|---|
| `athletic_active` | `Athletic / Active` | `1` |
| `slim_lean` | `Slim / Lean` | `2` |
| `average_medium` | `Average / Medium` | `3` |
| `curvy_full` | `Curvy / Full-figured` | `4` |
| `broad_solid` | `Broad / Solid build` | `5` |

#### 11. `lookup_priority_topics` (Wizard Step 7 — Pick up to `2`)
Extra columns: `base_weight` (`decimal(5,2)`), `prioritized_weight` (`decimal(5,2)`).
| `code` | `label` | `base_weight` | `prioritized_weight` | `sort_order` |
|---|---|---|---|---|
| `faith_practice` | `Faith & Practice` | `18.00` | `28.00` | `1` |
| `family_children` | `Family & Children` | `16.00` | `26.00` | `2` |
| `five_year_goals` | `5-Year Life Goals` | `14.00` | `22.00` | `3` |
| `lifestyle_habits` | `Lifestyle & Habits` | `12.00` | `18.00` | `4` |
| `relationship_pace` | `Relationship Pace` | `14.00` | `20.00` | `5` |

#### 12. `lookup_room_question_prompts` (Introduction Room "Ask a question" Fixed List)
| `code` | `prompt_text` | `sort_order` |
|---|---|---|
| `good_sunday` | `What does a good Sunday look like for you?` | `1` |
| `resolve_disagreements` | `How do you prefer to resolve disagreements when life gets busy?` | `2` |
| `extended_family_role` | `What role do you hope extended family plays in your future home?` | `3` |
| `grounding_habit` | `What habit keeps you grounded during stressful seasons?` | `4` |
| `financial_honesty` | `What does financial honesty and teamwork look like to you?` | `5` |
| `character_pride` | `When have you felt most proud of your character recently?` | `6` |

#### 13. `lookup_report_categories` (3-Tap Safety Reporting)
Extra columns: `subtitle` (`varchar(180)`), `zero_tolerance` (`boolean not null`).
| `code` | `label` | `subtitle` | `zero_tolerance` | `sort_order` |
|---|---|---|---|---|
| `THREATS_OR_INTIMIDATION` | `Threats or intimidation` | `Triggers automatic suspension pending review` | `true` | `1` |
| `HATE_SPEECH` | `Hate speech` | `Triggers automatic suspension pending review` | `true` | `2` |
| `UNDER_18_SUSPECTED` | `Evidence of being under 18` | `Triggers automatic suspension pending review` | `true` | `3` |
| `HARASSMENT` | `Harassment or disrespect` | `Queued for moderation team review` | `false` | `4` |
| `FAKE_PROFILE` | `Fake or misleading information` | `Queued for moderation team review` | `false` | `5` |
| `UNSOLICITED_SEXUAL_CONTENT` | `Unsolicited sexual content` | `Queued for moderation team review` | `false` | `6` |
| `SCAM_OR_MONEY_REQUEST` | `Scam or money request` | `Queued for moderation team review` | `false` | `7` |

---

## 3. Laravel SQL Database Schema (Zero Chat History)

> **Important:** There is **NO `room_messages` table** and **NO `room_photos` table**. Chat content and view-once images are never persisted to SQL. Only room state, limits/cooldowns, and un-ACKed relay pointers exist on the server.

### 3.1 `users` (Account, Gates & Pre-Match Profile)
| Column | Type | Notes |
|---|---|---|
| `id` | `bigint unsigned PK` | Internal ID |
| `public_uid` | `char(26) unique` | ULID / `usr_...` also used as Firebase RTDB `uid` |
| `user_code` | `varchar(64) unique` | Opaque slug e.g. `ama_east_legon_9a2f` |
| `email` | `varchar(190) unique` | |
| `password` | `varchar(255)` | Argon2id / Bcrypt |
| `phone_number` | `varchar(24) unique nullable` | Normalized E.164 `+233...` |
| `phone_hash` | `char(64) nullable index` | SHA-256 hash retained on underage block |
| `phone_verified_at` | `timestamp nullable` | |
| `age_confirmed` | `boolean default false` | Must be `true` (`18+`) |
| `underage_blocked` | `boolean default false` | Permanent gate if under 18 |
| `selfie_status` | `enum('NOT_SUBMITTED','PENDING_REVIEW','APPROVED','REJECTED')` | Default `NOT_SUBMITTED` |
| `selfie_rejection_reason` | `varchar(200) default ''` | |
| `selfie_media_path` | `varchar(255) nullable` | Private S3 key (moderation only) |
| `profile_locked` | `boolean default false` | Locks profile edits |
| `lifetime_reset_used` | `boolean default false` | True once single lifetime reset used |
| `suspended` | `boolean default false` | |
| `suspension_reason` | `varchar(255) default ''` | |
| `wizard_step` | `tinyint unsigned default 0` | `0..7` |
| `display_name` | `varchar(40) default ''` | Step 1 |
| `age` | `tinyint unsigned default 26` | Step 1 (`18..100`) |
| `gender_code` | `varchar(64) nullable FK` | -> `lookup_genders.code` (Step 1) |
| `interested_in_code` | `varchar(64) nullable FK` | -> `lookup_genders.code` (Step 1) |
| `region_id` | `bigint unsigned nullable FK` | -> `lookup_regions.id` (Step 1) |
| `district_id` | `bigint unsigned nullable FK` | -> `lookup_districts.id` (Step 1) |
| `city_id` | `bigint unsigned nullable FK` | -> `lookup_cities.id` (Step 1 — seeded or user-added) |
| `faith_practice_id` | `bigint unsigned nullable FK` | -> `lookup_faith_practices.id` (Step 2) |
| `faith_hard_filter` | `boolean default false` | Step 2 |
| `children_view_id` | `bigint unsigned nullable FK` | -> `lookup_children_views.id` (Step 3) |
| `children_hard_filter` | `boolean default false` | Step 3 |
| `family_involvement_id` | `bigint unsigned nullable FK` | -> `lookup_family_involvements.id` (Step 3) |
| `five_year_goal_id` | `bigint unsigned nullable FK` | -> `lookup_five_year_goals.id` (Step 4) |
| `lifestyle_rhythm_id` | `bigint unsigned nullable FK` | -> `lookup_lifestyle_rhythms.id` (Step 5) |
| `habit_id` | `bigint unsigned nullable FK` | -> `lookup_habits.id` (Step 5) |
| `relationship_expectation_id` | `bigint unsigned nullable FK` | -> `lookup_relationship_expectations.id` (Step 6) |
| `dealbreaker` | `varchar(180) default ''` | Step 6 optional note (`ExitGuard` checked) |
| `body_type_id` | `bigint unsigned nullable FK` | -> `lookup_body_types.id` (Step 7) |
| `hidden_photo_path` | `varchar(255) nullable` | Private S3 full reveal portrait |
| `snip_preview_path` | `varchar(255) nullable` | Private S3 blurred/cropped snip derivative |
| `cohort_name` | `varchar(120) default 'Accra Pilot Cohort'` | Derived from `district.cohort_name` |
| `cohort_waitlisted` | `boolean default false` | |
| `cooling_off_active` | `boolean default false` | Section 10.3 |
| `cooling_off_started_at` | `timestamp nullable` | |
| `cooling_off_ends_at` | `timestamp nullable` | `started_at + 7 days` |
| `cooling_off_day6_notified_at` | `timestamp nullable` | Prevents duplicate Day 6 push |
| `handover_partner_name` | `varchar(40) default ''` | Shown during cooling-off week |
| `handover_partner_contact` | `varchar(120) default ''` | |
| `handover_my_contact` | `varchar(120) default ''` | |
| `created_at`, `updated_at` | `timestamps` | |

### 3.2 `user_priority_topics`
- `id`, `user_id` (`FK users.id cascade`), `priority_topic_id` (`FK lookup_priority_topics.id`), `rank` (`tinyint unsigned`, `1` or `2`). Unique `(user_id, priority_topic_id)`.

### 3.3 `user_devices`
- `id`, `user_id` (`FK users.id cascade`), `fcm_token` (`varchar(512)`), `device_name` (`varchar(120)`), `notif_matches` (`boolean default true`), `notif_room_activity` (`boolean default true`), `notif_interests_batches` (`boolean default true`), `notif_room_clock` (`boolean default true`), `updated_at`. Unique `(user_id, fcm_token)` or single latest device row per install.

### 3.4 `phone_otps` & `blocked_phone_hashes`
- `phone_otps`: `id`, `user_id`, `phone_number`, `code_hash`, `attempts`, `expires_at`, `verified_at`, `created_at`.
- `blocked_phone_hashes`: `id`, `phone_hash` (`unique`), `reason` (`UNDERAGE`, `ZERO_TOLERANCE_BAN`), `created_at`.

### 3.5 `pair_exclusions`
- `id`, `user_low_id` (`bigint unsigned`), `user_high_id` (`bigint unsigned`), `reason` (`enum('PASSED','NOT_WORKING','EXPIRED','HANDOVER_COMPLETE','REPORTED')`), `created_at`. Unique `(user_low_id, user_high_id)`.

### 3.6 `batch_profiles`
- `id` (`ulid/string PK`), `viewer_user_id` (`FK users.id cascade`), `candidate_user_id` (`FK users.id cascade`), `batch_cycle` (`varchar(64)`), `fit_reason` (`varchar(255)`), `compatibility_score` (`tinyint unsigned`), `shared_ground` (`varchar(255)`), `decision` (`enum('PENDING','INTERESTED','PASSED')`), `decided_at` (`timestamp nullable`), `created_at`. Unique `(viewer_user_id, candidate_user_id, batch_cycle)`.

### 3.7 `introduction_rooms` (Metadata, State & Relay Rules ONLY — Zero Chat Text)
| Column | Type | Notes |
|---|---|---|
| `id` | `char(26) PK` | ULID e.g. `rm_01J...` |
| `user_one_id` | `bigint unsigned FK` | `min(a, b)` |
| `user_two_id` | `bigint unsigned FK` | `max(a, b)` |
| `status` | `enum('ACTIVE','CLOSED')` | |
| `shared_ground` | `varchar(255)` | |
| `compatibility_score` | `tinyint unsigned` | |
| `room_total_days` | `tinyint unsigned default 10` | `10` or `13` |
| `extension_used` | `boolean default false` | |
| `user_one_reveal_seen` | `boolean default false` | |
| `user_two_reveal_seen` | `boolean default false` | |
| `user_one_stand` | `enum('KEEP_TALKING','NOT_WORKING','READY_TO_CONNECT')` | Private until mutual `READY_TO_CONNECT` |
| `user_two_stand` | `enum('KEEP_TALKING','NOT_WORKING','READY_TO_CONNECT')` | |
| `photo_consent_for_one` | `boolean default false` | True when user two accepts photo request; reset on send |
| `photo_consent_for_two` | `boolean default false` | True when user one accepts photo request; reset on send |
| `last_photo_no_thanks_at` | `timestamp nullable` | Enforces 24h cooldown |
| `open_question_by_one_id` | `char(26) nullable` | Active `WAITING` question card ID from user 1 |
| `open_question_by_two_id` | `char(26) nullable` | Active `WAITING` question card ID from user 2 |
| `open_photo_req_id` | `char(26) nullable` | Active `WAITING` photo request card ID |
| `open_photo_req_by_user_id` | `bigint unsigned nullable` | |
| `open_extension_card_id` | `char(26) nullable` | Active `WAITING` time-extension card ID |
| `open_extension_by_user_id` | `bigint unsigned nullable` | |
| `halfway_marker_sent_at` | `timestamp nullable` | Prevents duplicate halfway relay |
| `two_days_left_sent_at` | `timestamp nullable` | Prevents duplicate reminder relay |
| `user_one_handover_confirmed` | `boolean default false` | |
| `user_two_handover_confirmed` | `boolean default false` | |
| `user_one_handover_contact` | `varchar(120) nullable` | |
| `user_two_handover_contact` | `varchar(120) nullable` | |
| `closure_reason` | `enum('NOT_WORKING','EXPIRED','HANDOVER_COMPLETE','REPORTED') nullable` | |
| `closure_tip_message` | `varchar(300) default ''` | |
| `created_at`, `closed_at` | `timestamps` | |

### 3.8 `ephemeral_relay_index` (Transient Un-ACKed Tracking Only)
Tracks only in-flight relay deliveries waiting for client `/relay/ack` so Laravel can delete Redis/Firebase artifacts cleanly on ACK or room expiry. **No message body or image bytes are stored here.**
| Column | Type | Notes |
|---|---|---|
| `event_id` | `char(26) PK` | Matches Firebase RTDB node key |
| `room_id` | `char(26) index` | FK `introduction_rooms.id` cascade |
| `recipient_user_id` | `bigint unsigned index` | FK `users.id` cascade |
| `card_type` | `varchar(40)` | e.g. `SHORT_NOTE`, `VIEW_ONCE_PHOTO_CARD` |
| `ephemeral_photo_id` | `char(26) nullable` | Redis key suffix `ephemeral:photo:{id}` |
| `expires_at` | `timestamp index` | Hard TTL fallback (`room_ends_at`) |
| `created_at` | `timestamp` | Row is **`DELETE`d** immediately on `/relay/ack` |

### 3.9 `safety_reports`
- `id`, `reporter_user_id`, `target_user_id`, `room_id` (`nullable`), `surface` (`BATCH_PROFILE`, `MATCH`, `CHAT`), `category_code` (`FK lookup_report_categories.code`), `details` (`varchar(400)`), `zero_tolerance_triggered` (`boolean`), `moderation_status` (`AUTO_SUSPENDED_PENDING_REVIEW`, `QUEUED_FOR_REVIEW`), `evidence_snapshot` (`longtext` encrypted JSON of reporter-submitted `recent_context`), `created_at`.

---

## 4. Firebase Real-Time Relay Contract & Security Rules

### 4.1 Firebase Auth Token Flow
1. After Sanctum login, Android requests a short-lived Firebase Custom Token via `POST /auth/firebase-token`.
2. Laravel mints the token via Firebase Admin SDK with `uid = $user->public_uid` and custom claims containing active room IDs (or client reads its own recipient path `/room_relays/{roomId}/inbox/{uid}`):
   ```php
   $customToken = $firebaseAuth->createCustomToken($user->public_uid, [
       'app_user_id' => $user->id,
   ]);
   ```
3. Android signs into Firebase Auth (`signInWithCustomToken(token)`) and opens listeners **only** on `/room_relays/{roomId}/inbox/{myPublicUid}` for active rooms.

### 4.2 Firebase Realtime Database Path & Rules (`database.rules.json`)
Clients are **strictly read-only** (`".write": false`). Only Laravel Admin SDK writes packets and deletes them immediately upon `POST /rooms/{roomId}/relay/ack`.

```json
{
  "rules": {
    ".read": false,
    ".write": false,
    "room_relays": {
      "$roomId": {
        "inbox": {
          "$recipientUid": {
            ".read": "auth != null && auth.uid === $recipientUid",
            ".write": false
          }
        }
      }
    }
  }
}
```
> *Note (if using Cloud Firestore instead of RTDB):* Map each packet to `room_relays/{roomId}/inbox/{recipientUid}/events/{eventId}` with `allow read: if request.auth != null && request.auth.uid == recipientUid; allow write: if false;`.

### 4.3 Relay Event Schemas (Pushed to `/room_relays/{roomId}/inbox/{recipientUid}/{eventId}`)

Every packet shares this envelope:
```json
{
  "event_id": "evt_01J...",
  "room_id": "rm_01J...",
  "sender_uid": "usr_sender...",
  "event_kind": "NEW_CARD | CARD_UPDATE | ROOM_STATE",
  "card_id": "crd_01J...",
  "card_type": "SHORT_NOTE | QUESTION_CARD | PHOTO_REQUEST_CARD | VIEW_ONCE_PHOTO_CARD | TIME_EXTENSION_CARD | SYSTEM_SHARED_GROUND | SYSTEM_DAY_MARKER | ROOM_CLOSED",
  "body": "Akwaaba! How has your week been?",
  "card_status": "WAITING | ANSWERED | ACCEPTED | NOT_NOW | NO_THANKS | UNOPENED | OPENED | AGREED | NOT_NEEDED | CLOSED",
  "secondary_text": "",
  "photo_id": null,
  "flagged_explicit": false,
  "room_patch": null,
  "created_at_ms": 1733245000123
}
```

#### Event Payloads by Card Action
| Action | Target Inbox | `event_kind` | `card_type` | Key Fields |
|---|---|---|---|---|
| Mutual match opens room | Both inboxes | `NEW_CARD` | `SYSTEM_SHARED_GROUND` + `SYSTEM_DAY_MARKER` | `body` = shared ground + safety tip; `Day 1 of 10` |
| Send short note | Recipient | `NEW_CARD` | `SHORT_NOTE` | `body` (1..300 chars). If recipient had an open `QUESTION_CARD`, Laravel also includes `room_patch` or emits `CARD_UPDATE` (`QUESTION_CARD`, `card_status: "ANSWERED"`, `secondary_text: <body>`) |
| Ask question prompt | Recipient | `NEW_CARD` | `QUESTION_CARD` | `body` = prompt text, `card_status: "WAITING"` |
| Ask for photo | Recipient | `NEW_CARD` | `PHOTO_REQUEST_CARD` | `body` = `"Asked for a live one-time photo."`, `card_status: "WAITING"` |
| Respond to photo request | Sender (asker) | `CARD_UPDATE` | `PHOTO_REQUEST_CARD` | `card_id` = original card ID, `card_status: "ACCEPTED" | "NOT_NOW" | "NO_THANKS"`, `room_patch.photo_consent_granted` (`true/false`) |
| Send view-once photo | Recipient | `NEW_CARD` | `VIEW_ONCE_PHOTO_CARD` | `photo_id: "pht_01J..."`, `card_status: "UNOPENED"`, `flagged_explicit` (`true/false`), `secondary_text: "Auto-protected"` if explicit |
| Recipient opens view-once photo | Sender | `CARD_UPDATE` | `VIEW_ONCE_PHOTO_CARD` | `card_id` = photo card ID, `card_status: "OPENED"`, `secondary_text: "Opened · Photo deleted"` |
| Ask for +3 days | Recipient | `NEW_CARD` | `TIME_EXTENSION_CARD` | `body` = `"Proposed adding 3 days to this room."`, `card_status: "WAITING"` |
| Respond to time extension | Sender | `CARD_UPDATE` | `TIME_EXTENSION_CARD` | `card_status: "AGREED" | "NOT_NEEDED"`, `room_patch.room_total_days` (`13` or `10`) |
| Room milestone (`EvaluateRoomClocksJob`) | Both inboxes | `NEW_CARD` | `SYSTEM_DAY_MARKER` | `Halfway through...` or `Two days left...` |
| Both choose `READY_TO_CONNECT` | Both inboxes | `ROOM_STATE` | `ROOM_STATE` | `room_patch: { "both_ready_to_connect": true }` |
| Room closed (`NOT_WORKING`, `EXPIRED`, `HANDOVER_COMPLETE`, `REPORTED`) | Partner / Both | `ROOM_STATE` | `ROOM_CLOSED` | `card_status: "CLOSED"`, `room_patch: { "status": "CLOSED", "closure_reason": "...", "closure_tip_message": "...", "handover_partner_contact": "..." }` |

---

## 5. Two-Layer Compatibility & Batch Engine (`CuratedMatchingService`)

Executed on `POST /me/lock-profile`, `POST /me/cooling-off/restore`, and scheduled weekly cohort batch refresh (`max 6` profiles per batch):

1. **Layer 0 — Eligibility Pool:**
   - `candidate.id != viewer.id`
   - `candidate.gender_code === viewer.interested_in_code` AND `candidate.interested_in_code === viewer.gender_code`
   - `age >= 18`, `phone_verified_at != null`, `age_confirmed == true`, `underage_blocked == false`
   - `selfie_status == 'APPROVED'`, `profile_locked == true`, `suspended == false`, `cooling_off_active == false`
   - Pair `(min(viewer.id, candidate.id), max(viewer.id, candidate.id))` is **not** in `pair_exclusions`
2. **Layer 1 — Two-Way Hard Filters:**
   - **Faith:** If `viewer.faith_hard_filter || candidate.faith_hard_filter`, require `viewer.faith.faith_group === candidate.faith.faith_group`.
   - **Children:** If `viewer.children_hard_filter || candidate.children_hard_filter`, exclude if one has `allows_children === false` (`Prefers no children`) while the other has `allows_children === true`.
   - **Strict Pool Fallback:** If two-way strict filtering produces `0` rows, fall back to enforcing `viewer`'s own hard filters; if still `0`, set `cohort_waitlisted = true`.
3. **Layer 2 — Weighted Scoring (`64..98`):**
   - `faithWeight`: `28` if `faith_practice` in `viewer.priority_topics` else `18` (`1.0x` exact ID, `0.72x` same `faith_group`, `0.35x` other)
   - `childrenWeight`: `26` if `family_children` in priorities else `16` (`1.0x` exact ID, `0.70x` both `allows_children`, `0.20x` mismatch)
   - `goalWeight`: `22` if `five_year_goals` in priorities else `14` (`1.0x` exact ID, `0.55x` other)
   - `lifestyleWeight`: `18` if `lifestyle_habits` in priorities else `12` (`0.90x` if `lifestyle_rhythm_id` OR `habit_id` matches, `0.50x` other)
   - `paceWeight`: `20` if `relationship_pace` in priorities else `14` (`1.0x` exact ID, `0.55x` other)
   - `locationWeight`: `10` (`1.0x` same canonical `city_id`, `0.85x` same `district_id`, `0.60x` same `region_id`, `0.25x` otherwise)
   - `compatibility_score = clamp(round((earned / totalPossible) * 100), 64, 98)`
   - Generates `fit_reason` (top 3 shared reasons) and `shared_ground`, sorts descending, stores top `6`.

---

## 6. Authentication, Middleware & Error Codes

### Required Headers
```http
Accept: application/json
Content-Type: application/json
Authorization: Bearer <sanctum_token>
X-App-Version: 1.0
```

### Standard Middleware Stack
- `auth:sanctum` — Authenticated routes
- `not.suspended` — Blocks `suspended == true` or `underage_blocked == true` (`403`)
- `verified.adult` — Requires `phone_verified_at != null && age_confirmed && selfie_status == 'APPROVED'`
- `profile.locked` — Requires `profile_locked == true && cooling_off_active == false`

### Error Envelope & Domain Error Codes
```json
{
  "message": "Phone numbers cannot be sent inside the room. You can connect outside MatchLock once you both choose Ready to connect.",
  "code": "EXIT_GUARD_CONTACT_BLOCKED",
  "errors": {
    "body": ["Contact details are blocked until mutual handover."]
  }
}
```

| HTTP | `code` | Trigger |
|---|---|---|
| `401` | `UNAUTHENTICATED` | Missing/expired Sanctum token |
| `403` | `AGE_BLOCKED` | Member confirmed under 18 |
| `403` | `ACCOUNT_SUSPENDED` | Zero-tolerance safety suspension |
| `403` | `VERIFICATION_REQUIRED` | Phone OTP or live selfie pending/rejected |
| `409` | `PROFILE_ALREADY_LOCKED` | Editing profile fields while `profile_locked == true` |
| `409` | `LIFETIME_RESET_EXHAUSTED` | User already consumed their 1 lifetime reset |
| `422` | `INTEREST_CAP_REACHED` | Active batch `INTERESTED` count already `3` |
| `422` | `ROOM_CAP_REACHED` | Active Introduction Rooms already `3` |
| `422` | `EXIT_GUARD_CONTACT_BLOCKED` | Phone number, social handle/keyword, or URL blocked |
| `422` | `EXIT_GUARD_MONEY_FLAGGED` | MoMo, cash, airtime, or bank transfer request blocked |
| `422` | `OPEN_QUESTION_EXISTS` | Sender already has an unanswered `QUESTION_CARD` |
| `422` | `OPEN_PHOTO_REQUEST_EXISTS` | Room already has an open `PHOTO_REQUEST_CARD` |
| `429` | `PHOTO_REQUEST_COOLDOWN` | 24-hour cooldown active after `"No thanks"` |
| `422` | `PHOTO_CONSENT_REQUIRED` | Uploading one-time photo without accepted request |
| `422` | `EXTENSION_ALREADY_USED` | Single `+3 days` room extension already requested |
| `410` | `ONE_TIME_PHOTO_CONSUMED` | View-once photo already opened & deleted from Redis |
| `410` | `COOLING_OFF_EXPIRED` | Account purged because 7-day cooling-off week elapsed |

---

## 7. Build-Ready REST API Routes (`routes/api.php`)

### 7.1 Lookups (Pre-Match Profile & Room Dictionaries)

#### `GET /lookups` *(Public, `Cache-Control: max-age=3600`, ETag)*
Returns limits + all 13 lookup tables from Section 2.2.
- **Response (`200 OK`):**
  ```json
  {
    "limits": {
      "max_active_interests": 3,
      "max_active_matches": 3,
      "batch_size": 6,
      "default_room_days": 10,
      "extension_days": 3,
      "max_short_note_length": 300,
      "max_dealbreaker_length": 180,
      "max_priority_topics": 2,
      "photo_request_cooldown_hours": 24,
      "cooling_off_days": 7
    },
    "genders": [
      { "code": "WOMAN", "label": "Woman", "interested_label": "Women" },
      { "code": "MAN", "label": "Man", "interested_label": "Men" }
    ],
    "regions": [
      { "id": 1, "code": "greater_accra", "name": "Greater Accra Region" }
    ],
    "faith_practices": [
      { "id": 1, "code": "christian_practicing", "label": "Christian — practicing", "faith_group": "christian" }
    ],
    "children_views": [
      { "id": 1, "code": "definitely_wants", "label": "Definitely wants children", "allows_children": true }
    ],
    "family_involvements": [
      { "id": 2, "code": "warm_boundaries", "label": "Warm with healthy boundaries" }
    ],
    "five_year_goals": [
      { "id": 1, "code": "career_stability_home", "label": "Building career stability & home" }
    ],
    "lifestyle_rhythms": [
      { "id": 1, "code": "small_circle_quiet", "label": "Small circle dinners & quiet weekends" }
    ],
    "habits": [
      { "id": 2, "code": "no_smoke_rare_social", "label": "No smoking, rare social drink" }
    ],
    "relationship_expectations": [
      { "id": 1, "code": "marriage_minded", "label": "Marriage-minded, intentional" }
    ],
    "body_types": [
      { "id": 3, "code": "average_medium", "label": "Average / Medium" }
    ],
    "priority_topics": [
      { "id": 1, "code": "faith_practice", "label": "Faith & Practice", "base_weight": 18, "prioritized_weight": 28 }
    ],
    "room_question_prompts": [
      { "id": 1, "code": "good_sunday", "prompt_text": "What does a good Sunday look like for you?" }
    ],
    "report_categories": [
      { "code": "THREATS_OR_INTIMIDATION", "label": "Threats or intimidation", "subtitle": "Triggers automatic suspension pending review", "zero_tolerance": true }
    ]
  }
  ```

#### Cascading Localities & User-Submitted Cities (`Laravel 13` Cached Lookups)
- `GET /lookups/regions/{regionCode}/districts` — Returns active districts in the selected region.
- `GET /lookups/districts/{districtCode}/cities?q={query}` — Returns top `25` `VERIFIED` cities in that district (plus the authenticated member's own `PENDING_REVIEW` entries).
- `POST /lookups/cities` *(`auth:sanctum`, `throttle:3,1440`)* — Lets verified members add a missing city/town (`district_code`, `name`) with slug deduplication and `ExitGuard` validation.

---

### 7.2 Authentication, Firebase Token & Devices

#### `POST /auth/register` *(Throttle: `10/min`)*
- **Validation:** `display_name: required|string|min:2|max:40`, `email: required|email:rfc|unique:users,email`, `password: required|string|min:6|max:72`, `device_name: required|string|max:120`
- **Response (`201 Created`):** `{ "token": "<sanctum_token>", "firebase_custom_token": "<jwt>", "user": { ...UserAccount } }`

#### `POST /auth/login` *(Throttle: `10/min`)*
- **Validation:** `email: required|email`, `password: required|string`, `device_name: required|string|max:120`
- **Cooling-Off Check:** If `cooling_off_active && now >= cooling_off_ends_at`, executes permanent account wipe & returns `410 COOLING_OFF_EXPIRED`.
- **Response (`200 OK`):** `{ "token": "<sanctum_token>", "firebase_custom_token": "<jwt>", "user": { ...UserAccount } }`

#### `POST /auth/firebase-token` *(`auth:sanctum`, `not.suspended`)*
Refreshes the short-lived Firebase Custom Token whenever Firebase Auth expires (`~1h`).
- **Response (`200 OK`):** `{ "firebase_custom_token": "<jwt>", "firebase_uid": "usr_01J...", "expires_in_seconds": 3600 }`

#### `POST /auth/logout` *(`auth:sanctum`)*
Revokes current Sanctum token and clears device token association -> `204 No Content`.

#### `PUT /me/device` *(`auth:sanctum`, `not.suspended`)*
Registers FCM token & syncs the 4 Sanctuary notification channel toggles.
- **Validation:** `fcm_token: required|string|max:512`, `device_name: nullable|string|max:120`, `matches_enabled: required|boolean`, `room_activity_enabled: required|boolean`, `interests_and_batches_enabled: required|boolean`, `room_clock_enabled: required|boolean`
- **Response (`200 OK`):** `{ "synced": true }`

#### `DELETE /me` *(`auth:sanctum`)*
Immediate permanent account erasure:
1. Closes all active rooms kindly (`NOT_WORKING`), **purges `/room_relays/{roomId}` in Firebase + Redis `ephemeral:photo:*` + `ephemeral_relay_index`**, writes `pair_exclusions` & sends `ROOM_CLOSED` notice to active partners before deleting caller.
2. Deletes S3 `hidden_photo_path`, `snip_preview_path`, `selfie_media_path`, and deletes user row -> `204 No Content`.

---

### 7.3 Phone OTP, 18+ Gate & Live Selfie Verification

#### `POST /verification/phone/request-otp` *(`auth:sanctum`, `not.suspended`, Throttle `3/15min`)*
- **Request:** `{ "phone_number": "024 555 0194" }`
- **Logic:** Normalizes Ghana mobile format to `+233...`, verifies `phone_hash` is not in `blocked_phone_hashes`, stores bcrypt/HMAC hash with `300s` expiry, dispatches SMS OTP.
- **Response (`200 OK`):** `{ "normalized_phone": "+233245550194", "expires_in_seconds": 300 }`

#### `POST /verification/phone/verify` *(`auth:sanctum`, `not.suspended`)*
- **Request:** `{ "phone_number": "+233245550194", "otp_code": "482910", "age_confirmed": true }`
- **Validation:** `phone_number: required|string`, `otp_code: required|digits:6`, `age_confirmed: required|boolean`
- **Logic:**
  - If `age_confirmed === false`: sets `underage_blocked = true`, hashes phone into `blocked_phone_hashes`, revokes tokens, returns `403 AGE_BLOCKED`.
  - Otherwise validates OTP hash (`max 5` attempts), sets `phone_verified_at = now()`, `age_confirmed = true`.
- **Response (`200 OK`):** `{ "phone_verified": true, "age_confirmed": true, "selfie_status": "NOT_SUBMITTED" }`

#### `POST /verification/selfie` *(`auth:sanctum`, `not.suspended`, `multipart/form-data`)*
- **Validation:** `image: required|image|mimes:jpeg,jpg,png|max:5120`
- **Logic:** Stores privately in S3 (`selfies/{uid}/{uuid}.jpg`), sets `selfie_status = 'PENDING_REVIEW'`, dispatches liveness review job.
- **Response (`202 Accepted`):** `{ "selfie_status": "PENDING_REVIEW" }`

#### `GET /verification/status` *(`auth:sanctum`)*
- **Response (`200 OK`):** `{ "phone_verified": true, "age_confirmed": true, "underage_blocked": false, "selfie_status": "APPROVED", "selfie_rejection_reason": "" }`

---

### 7.4 Pre-Match 7-Step Profile Wizard, Snip Photo & Lock

#### `GET /me` *(`auth:sanctum`)*
Returns full `UserAccount` with lookup objects, verification flags, lock state, and cooling-off fields.
- **Response (`200 OK`):**
  ```json
  {
    "user_id": "usr_01J8X...",
    "user_code": "ama_east_legon_9a2f",
    "email": "ama@example.com",
    "phone_number": "+233245550194",
    "phone_verified": true,
    "age_confirmed": true,
    "underage_blocked": false,
    "selfie_status": "APPROVED",
    "selfie_rejection_reason": "",
    "profile_locked": false,
    "lifetime_reset_used": false,
    "suspended": false,
    "wizard_step": 6,
    "display_name": "Ama",
    "age": 26,
    "gender_code": "WOMAN",
    "interested_in_code": "MAN",
    "region": { "id": 1, "code": "greater_accra", "name": "Greater Accra Region" },
    "district": { "id": 12, "code": "ayawaso_west", "name": "Ayawaso West Municipal" },
    "city": { "id": 4, "slug": "east-legon", "name": "East Legon", "status": "VERIFIED" },
    "faith_practice": { "id": 1, "code": "christian_practicing", "label": "Christian — practicing" },
    "faith_hard_filter": true,
    "children_view": { "id": 1, "code": "definitely_wants", "label": "Definitely wants children" },
    "children_hard_filter": true,
    "family_involvement": { "id": 2, "code": "warm_boundaries", "label": "Warm with healthy boundaries" },
    "five_year_goal": { "id": 1, "code": "career_stability_home", "label": "Building career stability & home" },
    "lifestyle_rhythm": { "id": 1, "code": "small_circle_quiet", "label": "Small circle dinners & quiet weekends" },
    "habits": { "id": 2, "code": "no_smoke_rare_social", "label": "No smoking, rare social drink" },
    "relationship_expectation": { "id": 1, "code": "marriage_minded", "label": "Marriage-minded, intentional" },
    "dealbreaker": "Dishonesty or lack of accountability",
    "body_type": { "id": 3, "code": "average_medium", "label": "Average / Medium" },
    "priority_topics": [
      { "id": 1, "code": "faith_practice", "label": "Faith & Practice" },
      { "id": 2, "code": "family_children", "label": "Family & Children" }
    ],
    "hidden_photo_url": "https://cdn.matchlock.app/private/signed/...",
    "snip_preview_url": "https://cdn.matchlock.app/private/signed-snip/...",
    "cohort_name": "Accra Pilot Cohort",
    "cohort_waitlisted": false,
    "cooling_off_active": false,
    "cooling_off_started_at_ms": 0,
    "cooling_off_ends_at_ms": 0,
    "handover_partner_name": "",
    "handover_partner_contact": "",
    "handover_my_contact": ""
  }
  ```

#### `PATCH /me/wizard-draft` *(`auth:sanctum`, `verified.adult`)*
Auto-saves any partial step `0..7` while `profile_locked == false` (returns `409 PROFILE_ALREADY_LOCKED` if locked). Runs `ExitGuard` on `dealbreaker` so phone numbers/URLs/handles cannot be smuggled into pre-match profiles.
- **Validation:** `wizard_step: integer|between:0,7`, `display_name: string|min:2|max:40`, `age: integer|between:18,100`, `gender_code: exists:lookup_genders,code`, `interested_in_code: exists:lookup_genders,code`, `region_code: exists:lookup_regions,code`, `district_code: exists:lookup_districts,code`, `city_id: exists:lookup_cities,id`, `faith_practice_code: exists:lookup_faith_practices,code`, `faith_hard_filter: boolean`, `children_view_code: exists:lookup_children_views,code`, `children_hard_filter: boolean`, `family_involvement_code: exists:lookup_family_involvements,code`, `five_year_goal_code: exists:lookup_five_year_goals,code`, `lifestyle_rhythm_code: exists:lookup_lifestyle_rhythms,code`, `habit_code: exists:lookup_habits,code`, `relationship_expectation_code: exists:lookup_relationship_expectations,code`, `dealbreaker: nullable|string|max:180`, `body_type_code: exists:lookup_body_types,code`, `priority_topic_codes: array|max:2`, `priority_topic_codes.*: exists:lookup_priority_topics,code`
- **Response (`200 OK`):** Updated `UserAccount`.

#### `POST /me/hidden-photo` *(`auth:sanctum`, `verified.adult`, `multipart/form-data`)*
Uploads the member's reveal portrait (`photo` JPEG/PNG, max `8 MB`) while `profile_locked == false`. Server generates the blurred/cropped `snip_preview_path` derivative on private S3.
- **Response (`200 OK`):** `{ "hidden_photo_url": "<signed_url>", "snip_preview_url": "<signed_url>" }`

#### `POST /me/lock-profile` *(`auth:sanctum`, `verified.adult`)*
Finalizes Step 7 (`"Yes, lock my profile"`). Validates all required pre-match fields + `hidden_photo_path != null` + `1..2` priority topics. Sets `profile_locked = true`, `wizard_step = 7`, runs `CuratedMatchingService` (`max 6`), and dispatches `batch_ready` FCM push.
- **Response (`200 OK`):** `{ "user": { ...UserAccount }, "batch_count": 5, "cohort_waitlisted": false }`

#### `POST /me/lifetime-reset` *(`auth:sanctum`, `verified.adult`)*
Unlocks profile once (`lifetime_reset_used == false -> true`), sets `profile_locked = false`, `wizard_step = 0`, clears `PENDING` batch cards. Returns `409 LIFETIME_RESET_EXHAUSTED` if already used.
- **Response (`200 OK`):** Updated `UserAccount`.

---

### 7.5 Curated Batch & Private Interest

#### `GET /batch` *(`auth:sanctum`, `verified.adult`, `profile.locked`)*
Returns up to `6` candidates for the current cycle. **Never** includes `hidden_photo_url` or `reciprocates`.
- **Response (`200 OK`):**
  ```json
  {
    "cohort_name": "Accra Pilot Cohort",
    "cohort_waitlisted": false,
    "active_interest_count": 1,
    "max_active_interests": 3,
    "candidates": [
      {
        "id": "bp_01J...",
        "candidate_code": "kwame_cantonments",
        "display_name": "Kwame",
        "age": 29,
        "gender_code": "MAN",
        "neighborhood": "Cantonments, Accra",
        "faith_practice": "Christian — practicing",
        "children_view": "Definitely wants children",
        "family_involvement": "Warm with healthy boundaries",
        "five_year_goal": "Building career stability & home",
        "lifestyle_rhythm": "Small circle dinners & quiet weekends",
        "habits": "No smoking, rare social drink",
        "relationship_expectation": "Marriage-minded, intentional",
        "body_type": "Athletic / Active",
        "fit_reason": "Good fit through shared christian — practicing, aligned on family and children, matching 5-year direction.",
        "compatibility_score": 94,
        "batch_cycle": "Cycle 1 · Accra",
        "decision": "PENDING",
        "shared_ground": "You both value shared christian — practicing and aligned on family and children. Ask about building career stability & home.",
        "snip_preview_url": "https://cdn.matchlock.app/private/signed-snip/..."
      }
    ]
  }
  ```

#### `POST /batch/{batchProfileId}/decision` *(`auth:sanctum`, `verified.adult`, `profile.locked`)*
- **Validation:** `decision: required|in:INTERESTED,PASSED`
- **Rules:**
  - `PASSED`: writes `pair_exclusions` (`reason = PASSED`), returns `{ "matched": false }`.
  - `INTERESTED`: checks caller's `active_interest_count < 3` (`422 INTEREST_CAP_REACHED`). Checks if candidate already chose `INTERESTED` on caller:
    - **If mutual:** verifies both have `< 3` `ACTIVE` rooms (`422 ROOM_CAP_REACHED`), creates `introduction_rooms` (`10` days), relays `SYSTEM_SHARED_GROUND` + `SYSTEM_DAY_MARKER` (`Day 1 of 10`) into both Firebase RTDB inboxes, and pushes `mutual_match` FCM notification to both.
    - **If one-sided so far:** sends anonymous `private_interest_received` FCM push to candidate.
- **Response (`200 OK`):**
  ```json
  {
    "matched": true,
    "room": {
      "id": "rm_01J...",
      "display_name": "Kwame",
      "age": 29,
      "neighborhood": "Cantonments, Accra",
      "compatibility_score": 94,
      "shared_ground": "You both value...",
      "reveal_photo_url": "https://cdn.matchlock.app/private/signed-full/...",
      "room_total_days": 10,
      "room_created_at_ms": 1733245000000
    }
  }
  ```

---

### 7.6 Guided Introduction Room, Real-Time Relay, Receipt ACK & View-Once Camera

> **Zero Server Message Storage:** All room write endpoints validate rules, dispatch the real-time event to Firebase RTDB (`/room_relays/{roomId}/inbox/{recipientUid}/{eventId}`), record only the lightweight `ephemeral_relay_index` pointer, and return the authoritative `card_id` + `created_at_ms` to the caller so the caller saves it locally.

#### `GET /rooms` *(`auth:sanctum`, `verified.adult`)*
Lists caller's `ACTIVE` rooms and `CLOSED` room summaries (without chat logs).
- **Response (`200 OK`):**
  ```json
  {
    "rooms": [
      {
        "id": "rm_01J...",
        "candidate_code": "kwame_cantonments",
        "display_name": "Kwame",
        "age": 29,
        "neighborhood": "Cantonments, Accra",
        "compatibility_score": 94,
        "shared_ground": "...",
        "status": "ACTIVE",
        "reveal_photo_url": "https://cdn.matchlock.app/private/signed-full/...",
        "reveal_seen": true,
        "room_created_at_ms": 1733245000000,
        "room_total_days": 10,
        "current_day": 3,
        "extension_used": false,
        "my_stand": "KEEP_TALKING",
        "both_ready_to_connect": false,
        "photo_request_accepted_for_me": false,
        "last_photo_no_thanks_at_ms": 0,
        "handover_confirmed_by_me": false,
        "partner_handover_contact": null,
        "closure_reason": null,
        "closure_tip_message": ""
      }
    ]
  }
  ```

#### `GET /rooms/{roomId}` *(`auth:sanctum`, `verified.adult`)*
Single room state (enforces room participant membership).

#### `POST /rooms/{roomId}/reveal-seen` *(`auth:sanctum`, `verified.adult`)*
Marks `user_one_reveal_seen` / `user_two_reveal_seen = true` -> `200 OK`.

#### `POST /rooms/{roomId}/relay/ack` *(`auth:sanctum`)*
**Mandatory Receipt Acknowledgement & Server/Firebase Removal Endpoint.**  
Called by Android immediately after persisting relayed Firebase RTDB events to local Room DB (or immediately after processing a `ROOM_CLOSED` / `PHOTO_OPENED_RECEIPT` event).
- **Validation:** `event_ids: required|array|min:1|max:50`, `event_ids.*: required|string|max:40`
- **Server Execution (Atomic per `event_id`):**
  1. Verifies each `event_id` in `ephemeral_relay_index` belongs to `roomId` and `recipient_user_id == auth.id`.
  2. Deletes `/room_relays/{roomId}/inbox/{auth.public_uid}/{event_id}` from Firebase RTDB via Admin SDK.
  3. Deletes the matching row from `ephemeral_relay_index` *(does NOT delete Redis `ephemeral:photo:{id}` for `VIEW_ONCE_PHOTO_CARD` yet — the photo bytes stay in Redis until `/one-time-photos/{photoId}/open` or room closure)*.
- **Response (`200 OK`):** `{ "acknowledged_count": 2, "purged_from_relay": true }`

#### `POST /rooms/{roomId}/notes` *(`auth:sanctum`, `verified.adult`, Throttle `30/min`)*
Sends a short note (`1..300` chars).
- **Validation:** `body: required|string|min:1|max:300`
- **Server Checks:**
  1. Room must be `ACTIVE`.
  2. **ExitGuard** (`Section 9.5`): scans `body` for money requests (`422 EXIT_GUARD_MONEY_FLAGGED`), URLs, `@handles`, social platform keywords, and `>= 7`-digit phone candidates (`422 EXIT_GUARD_CONTACT_BLOCKED`).
  3. If partner currently has `open_question_by_partner_id != null`, clears that open question slot on `introduction_rooms` and dispatches a `CARD_UPDATE` (`QUESTION_CARD`, `card_status: "ANSWERED"`, `secondary_text: body`) alongside/before the note, or attaches `answered_question_id`.
  4. Writes `SHORT_NOTE` packet to partner's Firebase inbox + sends `room_note` FCM push (`notePreview` max 120 chars).
- **Response (`201 Created`):**
  ```json
  {
    "card_id": "crd_01J...",
    "event_id": "evt_01J...",
    "created_at_ms": 1733245999123,
    "answered_question_id": "crd_01H..."
  }
  ```

#### `POST /rooms/{roomId}/questions` *(`auth:sanctum`, `verified.adult`)*
Sends a fixed values prompt from `lookup_room_question_prompts`.
- **Validation:** `prompt_code: required|exists:lookup_room_question_prompts,code,is_active,1`
- **Server Checks:** Caller has no `open_question_by_*_id` (`422 OPEN_QUESTION_EXISTS`).
- **Response (`201 Created`):** `{ "card_id": "crd_01J...", "event_id": "evt_01J...", "prompt_text": "...", "card_status": "WAITING", "created_at_ms": ... }`

#### `POST /rooms/{roomId}/photo-requests` *(`auth:sanctum`, `verified.adult`)*
Asks partner for a live one-time photo.
- **Server Checks:** `open_photo_req_id == null` (`422 OPEN_PHOTO_REQUEST_EXISTS`) AND `(last_photo_no_thanks_at == null || now - 24h >= last_photo_no_thanks_at)` (`429 PHOTO_REQUEST_COOLDOWN`).
- **Response (`201 Created`):** `{ "card_id": "crd_01J...", "event_id": "evt_01J...", "card_status": "WAITING", "created_at_ms": ... }`

#### `POST /rooms/{roomId}/photo-requests/{cardId}/respond` *(`auth:sanctum`, `verified.adult`)*
- **Validation:** `response: required|in:ACCEPTED,NOT_NOW,NO_THANKS`
- **Server Checks:** `open_photo_req_id == cardId` and caller is **not** `open_photo_req_by_user_id`.
- **Execution:** Clears `open_photo_req_id`.
  - `ACCEPTED`: grants `photo_consent_for_{asker} = true`.
  - `NO_THANKS`: sets `last_photo_no_thanks_at = now()`.
  - Relays `CARD_UPDATE` (`PHOTO_REQUEST_CARD`) to asker's Firebase inbox + sends `room_card` FCM push.
- **Response (`200 OK`):** `{ "card_id": "crd_01J...", "card_status": "ACCEPTED", "updated_at_ms": ... }`

#### `POST /rooms/{roomId}/one-time-photos` *(`auth:sanctum`, `verified.adult`, `multipart/form-data`)*
Uploads a live-camera photo (`no gallery`).
- **Validation:** `photo: required|image|mimes:jpeg,jpg|max:4096`, `captured_live: required|accepted`
- **Server Checks & Ephemeral Storage:**
  1. Verifies caller's `photo_consent_for_{me} == true` (`422 PHOTO_CONSENT_REQUIRED`).
  2. Immediately resets `photo_consent_for_{me} = false` (one consent = one photo).
  3. Runs server explicit-content heuristic/ML check -> `flagged_explicit` (`boolean`).
  4. Encrypts JPEG bytes into **Redis `ephemeral:photo:{photoId}`** with TTL = remaining room duration (NEVER writes to SQL or permanent S3/Firebase Storage).
  5. Writes `VIEW_ONCE_PHOTO_CARD` metadata (`photo_id`, `card_status: "UNOPENED"`, `flagged_explicit`) to partner's Firebase inbox + sends `room_card` FCM push.
- **Response (`201 Created`):** `{ "card_id": "crd_01J...", "photo_id": "pht_01J...", "card_status": "UNOPENED", "flagged_explicit": false, "created_at_ms": ... }`

#### `POST /rooms/{roomId}/one-time-photos/{photoId}/open` *(`auth:sanctum`, `verified.adult`)*
**Single-Use Consume & Immediate Server Wipe (`FLAG_SECURE` viewer).**
- **Server Checks:** Caller is recipient of `photoId` in `roomId`.
- **Atomic Execution (`Cache::lock` + `Redis::getdel`):**
  1. Atomically reads & deletes `ephemeral:photo:{photoId}` from Redis (`GETDEL`). If missing/null -> returns `410 GONE` (`ONE_TIME_PHOTO_CONSUMED`).
  2. Purges any un-ACKed relay index entry for `photoId`.
  3. Dispatches `CARD_UPDATE` (`VIEW_ONCE_PHOTO_CARD`, `card_status: "OPENED"`, `secondary_text: "Opened · Photo deleted"`) to sender's Firebase inbox + optional FCM alert.
  4. Returns decrypted JPEG bytes once with `Cache-Control: no-store, no-cache, must-revalidate` (either `image/jpeg` binary or base64 JSON envelope `{ "mime_type": "image/jpeg", "image_base64": "...", "flagged_explicit": false, "deleted_from_server": true }`).
- **Result:** Photo no longer exists anywhere on Laravel or Firebase.

#### `POST /rooms/{roomId}/time-extension` *(`auth:sanctum`, `verified.adult`)*
Proposes `+3 days` once per room. Fails `422 EXTENSION_ALREADY_USED` if `extension_used == true`. Relays `TIME_EXTENSION_CARD` (`WAITING`) to partner.
- **Response (`201 Created`):** `{ "card_id": "crd_01J...", "event_id": "evt_01J...", "card_status": "WAITING", "created_at_ms": ... }`

#### `POST /rooms/{roomId}/time-extension/{cardId}/respond` *(`auth:sanctum`, `verified.adult`)*
- **Validation:** `agree: required|boolean`
- **Execution:** Clears `open_extension_card_id`. If `agree == true`, sets `room_total_days = 13`. Relays `CARD_UPDATE` (`AGREED` / `NOT_NEEDED`) + `room_total_days` to proposer.
- **Response (`200 OK`):** `{ "card_id": "crd_01J...", "card_status": "AGREED", "room_total_days": 13 }`

#### `PUT /rooms/{roomId}/stand` *(`auth:sanctum`, `verified.adult`)*
Updates caller's private decision (`KEEP_TALKING`, `NOT_WORKING`, `READY_TO_CONNECT`).
- **Validation:** `choice: required|in:KEEP_TALKING,NOT_WORKING,READY_TO_CONNECT`
- **Rules:**
  - `NOT_WORKING`: closes room immediately (`status = CLOSED`, `closure_reason = NOT_WORKING`), deletes `/room_relays/{roomId}` + Redis temp photos, adds `pair_exclusions`, notifies partner via `ROOM_CLOSED` relay + `room_milestone` FCM.
  - `READY_TO_CONNECT`: kept strictly secret unless partner is ALSO `READY_TO_CONNECT`; when both match, relays `ROOM_STATE` (`both_ready_to_connect: true`) + sends `mutual_ready_handover` FCM push to both.
- **Response (`200 OK`):** `{ "my_stand": "READY_TO_CONNECT", "both_ready_to_connect": false, "room_status": "ACTIVE" }`

#### `POST /rooms/{roomId}/handover` *(`auth:sanctum`, `verified.adult`)*
Submits WhatsApp contact once `both_ready_to_connect == true`.
- **Validation:** `contact_to_share: required|string|min:7|max:120` (validates phone or `wa.me/` format)
- **Execution:**
  - Stores caller's handover contact. If partner has not confirmed yet, waits silently (`handover_completed: false`).
  - Once **both** confirm: atomically swaps contacts, **purges all Firebase relays & Redis temp photos for `roomId`**, marks room `CLOSED` (`HANDOVER_COMPLETE`), writes permanent `pair_exclusions`, starts **7-day `cooling_off_active`** on both users, and sends partner's contact via `ROOM_CLOSED` relay + `room_milestone` FCM.
- **Response (`200 OK`):**
  ```json
  {
    "handover_completed": true,
    "partner_name": "Kwame",
    "partner_contact": "+233 24 810 4492",
    "my_contact": "+233 24 555 0194",
    "cooling_off_active": true,
    "cooling_off_ends_at_ms": 1733849800000
  }
  ```

#### `POST /me/cooling-off/restore` *(`auth:sanctum`, `not.suspended`)*
Exits 7-day cooling-off week early, clears cooling-off timestamps/contacts, **preserves `lifetime_reset_used` and `pair_exclusions`**, runs `CuratedMatchingService` for a fresh batch, and pushes `batch_ready`.
- **Response (`200 OK`):** `{ "user": { ...UserAccount }, "batch_count": 4 }`

---

### 7.7 Safety Reports & Client-Supplied Context

#### `POST /reports` *(`auth:sanctum`)*
- **Validation:**
  - `target_code: required|string|max:64`
  - `surface: required|in:BATCH_PROFILE,MATCH,CHAT`
  - `category_code: required|exists:lookup_report_categories,code,is_active,1`
  - `details: nullable|string|max:400`
  - `batch_candidate_id: nullable|string|max:64`
  - `room_id: nullable|string|max:40`
  - `recent_context: nullable|array|max:10` *(Submitted by reporter's local Room DB when reporting from `MATCH`/`CHAT`, since server retains no chat logs)*
  - `recent_context.*.sender_role: required_with:recent_context|in:ME,PARTNER,SYSTEM`
  - `recent_context.*.card_type: required_with:recent_context|string|max:40`
  - `recent_context.*.body: required_with:recent_context|string|max:300`
  - `recent_context.*.created_at_ms: required_with:recent_context|integer`
- **Execution:**
  1. Resolves `zero_tolerance` from `lookup_report_categories`. If `true`, immediately sets target `suspended = true` and revokes target's Sanctum + Firebase refresh tokens.
  2. Stores encrypted `recent_context` inside `safety_reports.evidence_snapshot`.
  3. If `room_id` is provided, immediately closes room (`REPORTED`), purges `/room_relays/{roomId}` + Redis `ephemeral:photo:*`, writes `pair_exclusions`, and emits `ROOM_CLOSED` relay to caller/devices.
- **Response (`201 Created`):** `{ "report_id": "rpt_01J...", "zero_tolerance_triggered": false, "moderation_status": "QUEUED_FOR_REVIEW" }`

#### `GET /reports/mine` *(`auth:sanctum`)*
Returns caller's submitted report statuses (`id`, `target_display_name`, `surface`, `category_code`, `zero_tolerance_triggered`, `moderation_status`, `created_at_ms`) without exposing `evidence_snapshot`.

---

## 8. `ExitGuardService` Rules, Scheduled Jobs & FCM Payloads

### 8.1 Server `ExitGuardService` (Mirrors Android `ExitGuard` Exactly)
Applied to `POST /rooms/{roomId}/notes` (`body`) and `PATCH /me/wizard-draft` (`dealbreaker`):
1. **Money / MoMo Pattern -> `422 EXIT_GUARD_MONEY_FLAGGED`:**
   ```regex
   /\b(momo|mobile\s*money|send\s*(me\s*)?(money|cash|funds|cedis|ghs)|vodafone\s*cash|telecel\s*cash|mtn\s*momo|airtime|data\s*bundle|transport\s*fare|tnt\s*money|bank\s*account|account\s*number|cashapp|paypal|zelle|gh₵|₵\s*\d+|ghs\s*\d+)\b/i
   ```
2. **URL Pattern -> `422 EXIT_GUARD_CONTACT_BLOCKED`:**
   ```regex
   /(https?:\/\/\S+|www\.\S+|\b[a-z0-9-]+\.(com|net|org|gh|io|co|me|ly|app|ng|uk)\b(\/\S*)?)/i
   ```
3. **Social Handle / App Pattern -> `422 EXIT_GUARD_CONTACT_BLOCKED`:**
   ```regex
   /(^|\s)@[a-z0-9._]{2,30}\b|\b(instagram|insta|ig\s*:|snapchat|snap\s*:|tiktok|telegram|t\.me|wa\.me|whatsapp|whats\s*app|facebook|fb\s*:|twitter|x\.com)\b/i
   ```
4. **Phone Candidate Pattern -> `422 EXIT_GUARD_CONTACT_BLOCKED`:**
   Matches `/(\+?\d[\d\s\-().]{6,}\d)/` and blocks if digit count `>= 7`.

### 8.2 Scheduled Jobs (`routes/console.php`)
1. **`EvaluateRoomClocksJob` (Hourly):**
   - Computes `current_day` for each `ACTIVE` room.
   - At `current_day == floor(room_total_days / 2)` (once): relays `SYSTEM_DAY_MARKER` (`Halfway through...`) + pushes `room_milestone`.
   - At `current_day == room_total_days - 2` (once): relays `SYSTEM_DAY_MARKER` (`Two days left...`) + pushes `room_milestone`.
   - At `current_day > room_total_days`: sets `status = CLOSED`, `closure_reason = EXPIRED`, purges Firebase RTDB `/room_relays/{roomId}` + Redis `ephemeral:photo:*`, writes `pair_exclusions`, sends `ROOM_CLOSED` relay + `room_milestone` FCM.
2. **`PurgeExpiredRelaysJob` (Every 15 minutes):**
   - Sweeps any orphaned `ephemeral_relay_index` rows where `expires_at <= now()` (e.g., offline recipient whose room expired), deletes Firebase RTDB node + Redis `ephemeral:photo:*` + index row.
3. **`CoolingOffLifecycleJob` (Daily):**
   - Day 6: sends `cooling_off_day_six` FCM push (`cooling_off_day6_notified_at` guarded).
   - Day 7 (`now >= cooling_off_ends_at`): executes full permanent user erasure (`DELETE` profile, photos, tokens).

### 8.3 FCM HTTP v1 Data Payload Contract (`MatchLockNotifier`)
```json
{
  "message": {
    "token": "<fcm_token>",
    "android": { "priority": "high" },
    "data": {
      "event_type": "mutual_match",
      "channel_id": "matchlock_matches_rooms",
      "nav_tab": "MATCHES",
      "match_id": "rm_01J...",
      "title": "Mutual match with Kwame",
      "body": "Both profiles revealed together. Your 10-day Introduction Room is now open.",
      "public_text": "You have a new mutual match in MatchLock"
    }
  }
}
```
Supported `event_type` values: `batch_ready`, `private_interest_received`, `mutual_match`, `room_note`, `room_card`, `mutual_ready_handover`, `room_milestone`, `cooling_off_day_six`.
