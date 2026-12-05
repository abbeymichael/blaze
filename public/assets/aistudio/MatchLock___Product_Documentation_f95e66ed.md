# MatchLock — Product Documentation

Values-first matchmaking for Ghana · Version 0.1 (draft) · Prepared from the July 2026 BD Partnership Brief

## 1. Purpose and scope

This document defines what MatchLock is as a product: who it serves, how users move through it, and the rules that govern every feature. It is the source of truth for product decisions. It sits above the engineering specification (architecture, data model, API) and the operations playbook (moderation, compliance), and should never contradict either. Where a rule here conflicts with the engineering spec, flag it and resolve it in this document first.

Out of scope here: technical architecture, database design, pricing details, and legal text. These are covered in their own documents.

## 2. Product vision and principles

**Vision.** A matchmaking platform for Ghanaian youth where people are chosen for who they are, not how they photograph.

**Core promise.** MatchLock makes catfishing and doom-scrolling structurally impossible, not merely against the rules.

Every feature decision is tested against six principles:

1. **Values before looks.** Compatibility is the entry point. Appearance comes later.
2. **Considered over casual.** Profiles are answered carefully once, not tweaked endlessly.
3. **Curated, never infinite.** Users see a small, scored batch, never a feed.
4. **Trust is the product.** Safety features are core, not polish.
5. **Clean endings.** Connections end with dignity and leave no data behind.
6. **Revenue must not corrupt design.** No monetization that rewards time spent or manufactured urgency.

## 3. Target users

**Primary audience:** Ghanaian adults aged 18+, mainly young urban professionals and students, starting in Accra (or a single university or professional network for the pilot).

**Typical needs:**

- People who distrust or avoid existing dating apps because of fake profiles and vanity-driven culture.
- People for whom faith, family orientation, character, and life goals matter in choosing a partner.
- People on lower-end Android phones and limited data bundles, who need an app that is light on storage and data.

**Not for:** anyone under 18 (hard exclusion), and users seeking high-volume casual swiping.

## 4. Product at a glance

| Design decision | What it prevents | Rule |
| --- | --- | --- |
| No photos before a match | Catfishing, appearance-first bias | Profiles show text only until mutual match |
| Locked profiles | Bait-optimized, endlessly tweaked profiles | Immutable after review; one lifetime reset |
| Curated batches | Doom-scrolling | Small scored list; no infinite feed |
| Selfie verification | Fake accounts | Reviewed before profile becomes visible |
| Clean closure | Lingering data, awkward endings | Mutual close deletes messages and shared contact info |
| Zero-tolerance reporting | Abuse, threats, underage use | Report everywhere; automatic suspension for severe categories |

## 5. Platform: Android first, API later

- **Format:** A native Android app, built Android-first. For launch, the phone is the whole product.
- **Where it lives:** On older and mid-range Android phones, on thin data bundles, over patchy networks. It should open quickly, feel light, and forgive a dropped connection.
- **Identity anchor:** Phone number verification by SMS, suited to Ghana's mobile carriers.
- **Age gate:** Hard 18+ check at signup.
- **Later:** An API follows the first Android release so other platforms can come after. It is not part of the first picture. Make the first release the best possible MatchLock on one phone, not a stepping stone.

## 6. User journey

### 6.1 Overview

Sign up → Verify phone → Verify selfie → Onboarding wizard → Review and lock profile → Wait for approval → Receive curated batch → Express interest → Mutual match → Chat and photos unlock → Close match → Closing message.

### 6.2 Step-by-step

**Step 1: Sign up.** The user enters a phone number and confirms they are 18 or older. Underage users are blocked and cannot retry with the same number.

**Step 2: Verify phone.** A one-time code is sent by SMS. Accounts are tied to a single verified number.

**Step 3: Selfie check.** The user submits a live selfie. The selfie is reviewed before the profile becomes visible to anyone. It is not shown to other users at this stage and is held only for verification purposes.

**Step 4: Onboarding wizard.** A one-time guided flow collects profile answers and match preferences (see section 7). The wizard saves progress so users can return if interrupted, but nothing is shown to others until the profile is locked and approved.

**Step 5: Review and lock.** The user sees a full summary of their answers and a clear warning that submission makes them immutable (apart from the one lifetime reset). They must confirm explicitly.

**Step 6: Approval.** Once the selfie review passes, the profile becomes visible to compatible users. If it fails, the user is told why and can resubmit a selfie.

**Step 7: Curated batch.** The user receives a small batch of scored, compatible, text-only profiles. There is no infinite scroll and no "load more" loop (see section 8).

**Step 8: Express interest.** The user can express interest in any profile in the batch. The other person is not notified unless interest is mutual.

**Step 9: Mutual match.** When both people independently express interest, a match is created. Photos and chat unlock for both at the same moment.

**Step 10: Close the match.** Either person can initiate closure. The other confirms. All messages and shared contact information are permanently deleted, and both receive a short well-wishes message with basic safety tips.

### 6.3 Picture it: one evening with MatchLock

Ama is a made-up user. She is here so you can feel the product before you build it.

It is a Sunday evening in Accra. Ama is 26, works at a bank, and has deleted two dating apps this year because she was tired of faces and games. She is on an Android phone, watching her data bundle, when a friend tells her about MatchLock.

**The first minute.** The app opens quickly and quietly. No feed, no faces, no confetti. One warm line asks for her number. A code arrives, she types it in, and a plain screen confirms she is eighteen or older. There is nothing to swipe because there is nothing yet. It feels like walking into a calm room, not a marketplace.

**The selfie.** She takes a selfie. The app tells her straight: nobody will see this, we only need to know you are you. She feels a little safer, and she knows everyone she is matched with has done the same.

**The questions.** This should feel like a thoughtful friend asking over a long dinner, not a form. One question at a time, plenty of room to breathe. Faith. Family. Where she wants to be in five years. What she cannot live with. She closes the app halfway through and her place is kept. When she finishes, she has said more true things about herself than any dating app has ever asked of her.

**The lock.** Her answers appear as one page of her, in words. The app tells her plainly that once she locks this, it stays. The pause here is on purpose. The button is not "Submit". It should feel like closing a door gently behind her. She rereads it, changes one answer, and locks.

**The wait.** A calm screen says her selfie is being checked. Then, quietly, she is visible to the right people.

**The batch.** Next morning a soft notification says her people are ready. It does not say someone liked her. She opens six cards. No faces. Each card is a few lines of text about someone who puts faith first, wants children, lives across town, with a short line on why they fit. Six cards, and then it ends. The app tells her warmly that she has seen everyone for now and the next batch is coming. She puts the phone down after four minutes. She is not bored and not hungry for more. That is the design working.

**The interest.** She taps interest on two of them. Nothing flashes, no counter appears, no "seen" tick. She goes about her day.

**The match.** Two days later: a match. This is the most rewarding moment in the whole app. After days of words, a face arrives. Give it a beat, a gentle reveal, not a flash. Both of them see each other at the same instant. Chat opens beneath, and the first conversation starts on common ground they already know they share, not with "hey".

**The ending.** Weeks later it has run its course. She taps close, he confirms, and the messages and shared contact details vanish. Both receive a kind note wishing them well, with a couple of safety tips. No ghosting, no lingering thread, no archive to screenshot later. She leaves feeling like she finished a good conversation, not like she burned a bridge.

### 6.4 The feeling to build toward

- **Calm.** Unhurried, generous space, nothing blinking at her.
- **Warm.** The voice of a trusted friend, natural Ghanaian English, never corporate.
- **Deliberate.** The app slows her down where care matters (locking, showing interest, closing) and gets out of the way everywhere else.
- **Trustworthy.** She always knows what is private, what is hidden, and what happens to her words.
- **Finite.** Every screen has an end. She can finish and close the app, satisfied.

It must never feel like a slot machine, a red badge begging for attention, a scoreboard of looks, or a countdown telling her only two matches are left.

## 7. Profiles

### 7.1 What a profile contains

Profiles are built from a **configurable field library**, so administrators can adjust which values and preferences are collected without a code change. Indicative categories, to be finalized with the founders:

- **Values and beliefs:** faith and practice, character priorities.
- **Family and relationships:** family orientation, views on children, family involvement in relationships.
- **Life goals:** career, location, long-term plans.
- **Lifestyle:** habits and day-to-day preferences.
- **Relationship expectations:** what they are looking for and what they are not.
- **Body type:** shown as text only, never an image.
- **Preferences:** both hard requirements and soft preferences for the matching engine (section 8).

### 7.2 What others see before a match

Text only: selected values, expectations, preferences, and body type. No photos, no phone number, no social handles, no free-text field that could be used to smuggle in contact details.

### 7.3 Profile locking

- Once the user confirms, answers become immutable.
- **One lifetime reset** is allowed per account. A reset clears the profile and returns the user to the wizard, and the account may be asked to re-verify.
- The reset is final. The interface must make clear it can be used only once.
- Changes to the field library by admins do not retroactively alter locked profiles.

### 7.4 Photos

Photos are uploaded only after a match exists, or collected at onboarding and held hidden until a match. The final choice is a product decision (see section 14). Either way, no photo is visible to a non-matched user under any circumstance.

## 8. Matching

### 8.1 Two layers

1. **Hard filters.** Non-negotiable requirements set by the user (for example, a faith requirement, or not wanting children). A candidate who fails any hard filter is never shown, in either direction.
2. **Soft preferences.** Weighted preferences that produce a compatibility score from 0 to 100. Higher weights apply to questions the user marks as most important.

### 8.2 Curated batches

- Each batch contains a small, fixed number of profiles (a starting point is 5 to 10, to be tuned in the pilot).
- Profiles are ranked by compatibility score and shown with a short explanation of why they fit (shared values, aligned goals).
- New batches are released on a set rhythm, not on demand. Users cannot refresh for more.
- Profiles that have been seen and passed on are not resurfaced to the same user.

### 8.3 Fairness and visibility

- Scores are two-way: a candidate is shown only if both people clear each other's hard filters.
- The product tracks gender balance in each launch cohort and should plan for imbalance rather than assuming it away (section 12).
- Users are not shown who has expressed interest in them.

## 9. Interest, matching, and chat

### 9.1 Expressing interest

- Interest is private and one-directional until reciprocated.
- There is no "super like", no ranking of who liked whom, and no pay-to-see mechanic.
- A limited number of active interests at a time keeps choices considered (exact limit to be tuned).

### 9.2 What unlocks on a match

| Unlock | Detail |
| --- | --- |
| Photos | Visible to both people from the moment of match |
| In-app chat | Text chat inside MatchLock |
| Contact sharing | Optional and user-controlled; phone numbers are never exposed automatically |

### 9.3 Match limits

To protect the "considered" principle and prevent users from running many conversations at once, the number of simultaneous active matches should be capped (value to be decided, see section 14).

## 10. Closing a match

1. Either person selects **Close this match**.
2. The other person receives a request to confirm.
3. On confirmation, all messages and any shared contact details are **permanently deleted**. There is no archive and no recovery.
4. Both people receive a short, warm closing message wishing them well, together with basic safety tips.
5. The matched pair is not shown to each other again.

**Edge cases to specify:**

- *The other person does not respond to a closure request.* Define a time limit after which closure completes automatically.
- *Closure after a report.* If a match is closed because of a report, evidence needed for moderation is retained under the retention policy in the operations document, separate from the deletion promised to users.
- *Account deletion.* Deleting an account closes all active matches.

## 11. Safety, trust, and moderation

### 11.1 Safety features

- Selfie verification before visibility.
- Phone-number verification.
- Reporting available on every screen where another user's content appears: profiles, matches, and chat.
- Safety tips in onboarding, at first match, and in the closing message.

### 11.2 Zero-tolerance categories

The following trigger **automatic suspension** pending review:

- Threats or intimidation.
- Hate speech.
- Evidence of a user being under 18.

Other report categories (harassment, fake information, unsolicited sexual content, scam or money requests) go to the moderation queue for human review with defined response times.

### 11.3 User experience of reporting

- Reporting takes at most three taps.
- The reporter receives confirmation and, where appropriate, an outcome notice.
- The reported user is not told who reported them.
- Reporters are protected from retaliation.

## 12. Launch scope and cold-start considerations

- **Pilot:** a private cohort of trusted users, in Accra or within one university or professional network.
- **Critical mass:** scores are meaningful only with enough users who share a location and community. Do not open to the public until each cohort passes a minimum size threshold (to be decided).
- **Gender balance:** set a target ratio for each cohort and use invitation or waitlist controls to manage it.
- **Waitlist:** a verified user who cannot yet be matched is told so honestly and given a clear expectation, not left with an empty screen.

## 13. Monetization principles

Monetization is not yet locked. Product-side guardrails regardless of the model chosen:

- No mechanic that rewards time on the app or manufactures urgency.
- No pay-to-see-who-liked-you, and no pay-to-bypass profile locking.
- Directions under consideration: a small fee per active match cycle, or freemium tiers based on curation quality, not visibility.
- Mobile money (MTN MoMo and Telecel Cash) as the primary payment rail.
- Safety features and reporting are always free.

## 14. Open product decisions

| # | Decision | Owner | Notes |
| --- | --- | --- | --- |
| 1 | Photo timing: collect at onboarding (hidden) or upload after match | Product | Affects trust and verification flow |
| 2 | Batch size and release cadence | Product | Tune in pilot |
| 3 | Maximum active interests and active matches | Product | Protects the "considered" principle |
| 4 | Auto-close timeout for unanswered closure requests | Product | Needs a user-friendly default |
| 5 | Final field library and hard-filter list | Founders and BD | Include faith, family, and life-goal fields |
| 6 | Pilot cohort and size thresholds | BD | Depends on launch network |
| 7 | Gender balance plan | BD | Waitlist, invitation, or both |
| 8 | Monetization model | BD and Founders | See section 13 |
| 9 | Languages supported at launch | Product | English first; consider Twi |

## 15. Success metrics

Metrics should reward good matches, not engagement time.

- **Match quality:** percentage of matches that reach a meaningful conversation; percentage closed with a positive outcome.
- **Trust:** reports per 1,000 users, verification pass rate, moderation response time.
- **Health:** gender ratio per cohort, time to first match, share of users who find the batch relevant.
- **Anti-metrics (do not optimize):** daily time in app, session count, notification open rate.

## 16. Glossary

- **Batch:** the small, scored set of profiles shown to a user at one time.
- **Hard filter:** a non-negotiable requirement that excludes a candidate entirely.
- **Soft preference:** a weighted preference that contributes to the compatibility score.
- **Lock:** the point at which profile answers become immutable.
- **Match:** a mutual expression of interest that unlocks photos and chat.
- **Closure:** the mutual ending of a match, with permanent deletion of messages and shared contact info.

## 17. Related documents

- Engineering specification (architecture, data model, API, build order): already exists, to be linked.
- Operations and compliance (moderation playbook, Data Protection Commission registration, retention): to be drafted.
- User-facing help centre and in-app copy: to be drafted.
