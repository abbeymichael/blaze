package com.example

import com.example.data.BatchDecision
import com.example.data.SelfieStatus
import com.example.data.remote.ApiDefaults
import com.example.data.remote.ApiErrorParser
import com.example.data.remote.LookupCatalogState
import com.example.data.remote.MatchLockApiMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase1ApiTests {

    private fun serverCatalogFixture(): LookupCatalogState {
        val lookupsJson = """
            {
              "regions": [
                {"code": "greater_accra", "name": "Greater Accra"}
              ],
              "lookups": {
                "faith_practice": [
                  {"code": "christian_practicing", "label": "Christian — practicing"}
                ],
                "children_view": [
                  {"code": "definitely_wants", "label": "Definitely wants children"},
                  {"code": "open_to_children", "label": "Open to children"}
                ],
                "family_involvement": [
                  {"code": "close_knit", "label": "Close-knit — family advises early"},
                  {"code": "warm_boundaries", "label": "Warm respect with healthy boundaries"}
                ],
                "five_year_goal": [
                  {"code": "career_stability_home", "label": "Steady career growth & building a calm home"},
                  {"code": "growing_business_ghana", "label": "Growing a business or practice in Ghana"}
                ],
                "lifestyle_rhythm": [
                  {"code": "small_circle_quiet", "label": "Quiet evenings, faith fellowship, and close friends"},
                  {"code": "balanced_social", "label": "Balanced weekends — service, dinners, and errands"},
                  {"code": "active_outdoors", "label": "Active outdoors, hosting friends, and traveling"}
                ],
                "habit": [
                  {"code": "no_smoke_no_alcohol", "label": "No smoking, no alcohol"},
                  {"code": "no_smoke_rare_social", "label": "No smoking, rare social drink"}
                ],
                "relationship_expectation": [
                  {"code": "marriage_minded", "label": "Marriage-minded — intentional within 1–2 years"},
                  {"code": "serious_courtship", "label": "Serious courtship leading toward marriage"}
                ],
                "body_type": [
                  {"code": "athletic_active", "label": "Athletic / active"},
                  {"code": "average_medium", "label": "Average / medium build"}
                ],
                "priority_topic": [
                  {"code": "faith_practice", "label": "Faith & daily values"},
                  {"code": "family_children", "label": "Children & family involvement"},
                  {"code": "five_year_direction", "label": "5-year career & location"},
                  {"code": "lifestyle_habits", "label": "Lifestyle & habits"},
                  {"code": "relationship_pace", "label": "Relationship pace & marriage"}
                ]
              },
              "limits": {
                "max_active_interests": 3,
                "max_active_matches": 3,
                "batch_size": 6
              }
            }
        """.trimIndent()
        return MatchLockApiMapper.parseLookups(lookupsJson, LookupCatalogState())
    }

    @Test
    fun `lookup catalog defaults empty with no hardcoded pilot options`() {
        val empty = LookupCatalogState()
        assertFalse(empty.syncedFromServer)
        assertTrue(empty.regions.isEmpty())
        assertTrue(empty.faithOptions.isEmpty())
        assertTrue(empty.childrenOptions.isEmpty())
        assertTrue(empty.familyInvolvementOptions.isEmpty())
        assertTrue(empty.fiveYearGoals.isEmpty())
        assertTrue(empty.lifestyleOptions.isEmpty())
        assertTrue(empty.habitOptions.isEmpty())
        assertTrue(empty.expectationOptions.isEmpty())
        assertTrue(empty.bodyTypeOptions.isEmpty())
        assertTrue(empty.priorityTopics.isEmpty())
        assertEquals("https://match.exchosoft.com", ApiDefaults.LIVE_BASE_URL)
        assertEquals("https://match.exchosoft.com/", ApiDefaults.normalizeBaseUrl())
    }

    @Test
    fun `error parser maps all documented Phase 1 Laravel error codes`() {
        val cases = listOf(
            401 to "UNAUTHENTICATED",
            403 to "AGE_BLOCKED",
            403 to "ACCOUNT_SUSPENDED",
            403 to "PHONE_BLOCKED",
            403 to "VERIFICATION_REQUIRED",
            409 to "PROFILE_ALREADY_LOCKED",
            409 to "LIFETIME_RESET_EXHAUSTED",
            409 to "BATCH_ALREADY_DECIDED",
            422 to "OTP_INVALID",
            422 to "INTEREST_CAP_REACHED",
            422 to "ROOM_CAP_REACHED",
            422 to "LOCALITY_MISMATCH",
            422 to "PROFILE_INCOMPLETE",
            422 to "PROFILE_PHOTO_INCOMPLETE",
            422 to "EXIT_GUARD_CONTACT_BLOCKED",
            422 to "EXIT_GUARD_MONEY_FLAGGED",
            422 to "PHOTO_DERIVATIVE_FAILED",
            503 to "SMS_PROVIDER_NOT_CONFIGURED",
            503 to "FIREBASE_NOT_CONFIGURED"
        )

        cases.forEach { (status, code) ->
            val parsed = ApiErrorParser.parse(status, """{"code":"$code"}""")
            assertEquals(status, parsed.httpStatus)
            assertEquals(code, parsed.errorCode)
            assertTrue("Expected non-blank friendly message for $code", parsed.message.isNotBlank())
        }

        val validationParsed = ApiErrorParser.parse(
            422,
            """{"code":"VALIDATION_ERROR","errors":{"city_id":["The selected city does not belong to the chosen district."]}}"""
        )
        assertEquals("VALIDATION_ERROR", validationParsed.errorCode)
        assertEquals("The selected city does not belong to the chosen district.", validationParsed.message)
    }

    @Test
    fun `auth and user mapper parses Sanctum token, firebase custom token, and 3-tier locality`() {
        val catalog = serverCatalogFixture()
        val raw = """
            {
              "token": "1|sanctum_token_abc",
              "firebase_custom_token": "eyJhbGciOiJSUzI1NiJ9.firebase_jwt",
              "user": {
                "id": 42,
                "email": "ama@matchlock.gh",
                "display_name": "Ama Mensah",
                "age": 27,
                "gender_code": "WOMAN",
                "interested_in_code": "MAN",
                "phone_number": "+233245550194",
                "phone_verified": true,
                "age_confirmed": true,
                "selfie_status": "APPROVED",
                "profile_locked": false,
                "wizard_step": 6,
                "region_code": "greater_accra",
                "region": {"code": "greater_accra", "name": "Greater Accra"},
                "district_code": "ayawaso_west",
                "district": {"code": "ayawaso_west", "name": "Ayawaso West"},
                "city_id": 4,
                "city": {"id": 4, "name": "East Legon", "status": "VERIFIED"},
                "faith_practice_code": "christian_practicing",
                "faith_hard_filter": true,
                "children_view_code": "definitely_wants",
                "children_hard_filter": false,
                "family_involvement_code": "warm_boundaries",
                "five_year_goal_code": "career_stability_home",
                "lifestyle_rhythm_code": "small_circle_quiet",
                "habit_code": "no_smoke_rare_social",
                "relationship_expectation_code": "marriage_minded",
                "body_type_code": "average_medium",
                "priority_topic_codes": ["faith_practice", "family_children"],
                "snip_preview_url": "https://api.example.test/storage/snips/42.jpg",
                "snip_preview_status": "READY"
              }
            }
        """.trimIndent()

        val auth = MatchLockApiMapper.parseAuthPayload(raw)
        assertEquals("1|sanctum_token_abc", auth.token)
        assertEquals("eyJhbGciOiJSUzI1NiJ9.firebase_jwt", auth.firebaseCustomToken)

        val entity = MatchLockApiMapper.mergeUserEntity(
            existing = null,
            userJson = auth.userJson,
            catalog = catalog
        )
        assertEquals("42", entity.userId)
        assertEquals(SelfieStatus.APPROVED.name, entity.selfieStatus)
        assertEquals("greater_accra", entity.regionCode)
        assertEquals("ayawaso_west", entity.districtCode)
        assertEquals(4L, entity.cityId)
        assertEquals("East Legon", entity.cityName)
        assertEquals("East Legon, Ayawaso West", entity.neighborhood)
        assertEquals("Christian — practicing", entity.faithPractice)
        assertEquals("Definitely wants children", entity.childrenView)
        assertEquals("READY", entity.snipPreviewStatus)
        assertTrue(entity.remoteSynced)
    }

    @Test
    fun `lookup catalog converts every Phase 1 code to label and back`() {
        val catalog = serverCatalogFixture()
        assertEquals("christian_practicing", catalog.faithCodeFor("Christian — practicing"))
        assertEquals("Christian — practicing", catalog.faithLabelFor("christian_practicing"))
        assertEquals("open_to_children", catalog.childrenCodeFor("Open to children"))
        assertEquals("close_knit", catalog.familyCodeFor("Close-knit — family advises early"))
        assertEquals("growing_business_ghana", catalog.goalCodeFor("Growing a business or practice in Ghana"))
        assertEquals("active_outdoors", catalog.lifestyleCodeFor("Active outdoors, hosting friends, and traveling"))
        assertEquals("no_smoke_no_alcohol", catalog.habitCodeFor("No smoking, no alcohol"))
        assertEquals("serious_courtship", catalog.expectationCodeFor("Serious courtship leading toward marriage"))
        assertEquals("athletic_active", catalog.bodyTypeCodeFor("Athletic / active"))
        assertEquals(
            listOf("faith_practice", "relationship_pace"),
            catalog.priorityCodesFor(listOf("Faith & daily values", "Relationship pace & marriage"))
        )
    }

    @Test
    fun `lookups, districts, cities, hidden photo, batch, and mutual decision parsers work end-to-end`() {
        val catalog = serverCatalogFixture()
        assertTrue(catalog.syncedFromServer)
        assertEquals(1, catalog.regions.size)
        assertEquals(3, catalog.limits.maxActiveInterests)

        val districts = MatchLockApiMapper.parseDistrictsResponse(
            """{"districts":[{"code":"ayawaso_west","name":"Ayawaso West"}]}""",
            "greater_accra"
        )
        assertEquals("ayawaso_west", districts.single().code)

        val city = MatchLockApiMapper.parseSingleCityResponse(
            """{"city":{"id":99,"district_code":"ayawaso_west","name":"Adjiringanor","status":"PENDING_REVIEW"}}""",
            "ayawaso_west"
        )
        assertEquals(99L, city.id)
        assertEquals("PENDING_REVIEW", city.status)

        val photo = MatchLockApiMapper.parseHiddenPhotoResult(
            """{"hidden_photo_url":"https://api/hidden/42.jpg","snip_preview_url":"https://api/snips/42.jpg","snip_preview_status":"READY"}"""
        )
        assertEquals("https://api/snips/42.jpg", photo.snipPreviewUrl)
        assertEquals("READY", photo.snipPreviewStatus)

        val batch = MatchLockApiMapper.parseBatchProfiles(
            """
            {
              "profiles": [
                {
                  "id": 701,
                  "candidate_code": "cand_701",
                  "compatibility_score": 92,
                  "fit_reason": "Shared faith rhythm and timelines.",
                  "decision": "PENDING",
                  "candidate": {
                    "display_name": "Kwame B.",
                    "age": 29,
                    "gender_code": "MAN",
                    "city_name": "East Legon",
                    "district_name": "Ayawaso West",
                    "faith_practice_code": "christian_practicing",
                    "children_view_code": "definitely_wants",
                    "family_involvement_code": "warm_boundaries",
                    "five_year_goal_code": "career_stability_home",
                    "lifestyle_rhythm_code": "small_circle_quiet",
                    "habit_code": "no_smoke_no_alcohol",
                    "relationship_expectation_code": "marriage_minded",
                    "body_type_code": "athletic_active",
                    "snip_preview_url": "https://api/snips/kwame.jpg"
                  }
                }
              ]
            }
            """.trimIndent(),
            userId = "42",
            catalog = catalog
        )
        assertEquals(1, batch.size)
        val item = batch.single()
        assertEquals("701", item.id)
        assertEquals("cand_701", item.candidateCode)
        assertEquals(BatchDecision.PENDING.name, item.decision)
        assertEquals("https://api/snips/kwame.jpg", item.snipPreviewUrl)
        assertEquals("Shared faith rhythm and timelines.", item.fitReason)

        val decision = MatchLockApiMapper.parseBatchDecisionResponse(
            """{"matched":true,"room":{"id":"room_12","partner_name":"Kwame B."},"relay_status":"QUEUED"}"""
        )
        assertTrue(decision.matched)
        assertEquals("room_12", decision.matchId)
        assertEquals("QUEUED", decision.relayStatus)
    }
}
