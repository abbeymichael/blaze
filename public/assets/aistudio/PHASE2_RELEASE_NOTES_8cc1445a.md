# MatchLock Phase 2 Implementation Notes

Phase 2 is built on the uploaded working Phase 1 archive. Phase 1 controllers, schema, matching service, locality data and developer portal were retained and extended.

## Delivered API scope

- Introduction Room list/state, reveal-seen, short notes, fixed questions, photo requests/responses, time-extension requests/responses, private stand choices and mutual handover.
- Firebase RTDB transient relay dispatch, recipient-scoped relay ACK and purge.
- Encrypted Redis one-time photo payloads and encrypted transient authorization metadata, room TTL cleanup, atomic GETDEL/Lua consumption, and room-closure purge.
- Firebase Cloud Messaging registration, per-category notification preferences and data-message delivery.
- Client-supplied safety reports, encrypted recent context, zero-tolerance suspension, token revocation and room closure.
- Seven-day cooling-off restore, day-six reminder, day-seven erasure and immediate `DELETE /me`.
- Hourly room-clock scheduler, 15-minute relay purger and daily cooling-off lifecycle.

## Privacy and persistence boundaries

- No SQL room message or room photo tables were added.
- `ephemeral_relay_index` stores only unacknowledged delivery pointers and optional photo IDs.
- Room message/card bodies are transient Firebase RTDB payloads, deleted on ACK or lifecycle purge.
- One-time photo bytes and encrypted access metadata exist only in Redis, with TTL tied to the room's end time.
- Safety evidence is retained only when a report is filed and is encrypted in `safety_reports.evidence_snapshot`.

## Required environment configuration

```dotenv
FIREBASE_CREDENTIALS=/absolute/path/to/service-account.json
FIREBASE_DATABASE_URL=https://YOUR_PROJECT-default-rtdb.firebaseio.com
REDIS_HOST=127.0.0.1
REDIS_PORT=6379
PRIVATE_MEDIA_DRIVER=s3
PHOTO_MODERATION_URL=https://your-moderation-adapter.example/review
PHOTO_MODERATION_TOKEN=
```

For local development, `PRIVATE_MEDIA_DRIVER=local` and `PRIVATE_MEDIA_SERVE=true` enable signed local private-media URLs. The photo-moderation adapter is fail-closed: one-time photo uploads return a 503 until a configured adapter returns a boolean `flagged_explicit`.

## Scheduler

Run `php artisan schedule:work` locally. In production, invoke `php artisan schedule:run` every minute using the host scheduler.

## Verification performed on this archive

- PHP syntax check on all PHP files.
- JSON parse validation for `composer.json`, `database.rules.json` and the Postman v2.1 collection.
- ZIP archive integrity check.

Full Laravel route registration, feature tests and live Firebase/Redis/photo-moderation integration tests still require Composer dependencies and configured infrastructure.
