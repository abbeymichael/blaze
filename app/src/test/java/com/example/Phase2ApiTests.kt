package com.example

import android.util.Base64
import com.example.data.MatchStatus
import com.example.data.PrivateStandChoice
import com.example.data.remote.ApiErrorParser
import com.example.data.remote.LookupCatalogState
import com.example.data.remote.MatchLockApiMapper
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase2ApiTests {

    @Test
    fun `lookups parser reads room question prompts, report categories, and room limits`() {
        val raw = """
            {
              "regions": [{"code": "greater_accra", "name": "Greater Accra"}],
              "lookups": {
                "room_question_prompts": [
                  {"code": "sunday_rhythm", "prompt_text": "What does a peaceful Sunday look like for you?"},
                  {"code": "conflict_style", "prompt_text": "How do you prefer to resolve disagreements?"}
                ],
                "report_categories": [
                  {"code": "THREATS_OR_INTIMIDATION", "label": "Threats or intimidation", "subtitle": "Auto-suspended immediately", "zero_tolerance": true},
                  {"code": "HARASSMENT", "label": "Harassment or disrespect", "subtitle": "Moderator review", "zero_tolerance": false}
                ]
              },
              "limits": {
                "max_active_interests": 3,
                "max_active_matches": 3,
                "batch_size": 6,
                "default_room_days": 10,
                "extension_days": 3,
                "max_short_note_length": 300,
                "max_dealbreaker_length": 180,
                "cooling_off_days": 7
              }
            }
        """.trimIndent()

        val catalog = MatchLockApiMapper.parseLookups(raw, LookupCatalogState())
        assertEquals(2, catalog.roomQuestionPrompts.size)
        assertEquals("sunday_rhythm", catalog.roomQuestionPrompts[0].code)
        assertEquals(
            "What does a peaceful Sunday look like for you?",
            catalog.roomQuestionPrompts[0].promptText
        )
        assertEquals(2, catalog.reportCategories.size)
        assertTrue(catalog.reportCategories[0].zeroTolerance)
        assertFalse(catalog.reportCategories[1].zeroTolerance)
        assertEquals(10, catalog.limits.defaultRoomDays)
        assertEquals(3, catalog.limits.extensionDays)
        assertEquals(7, catalog.limits.coolingOffDays)
    }

    @Test
    fun `error parser maps all Phase 2 Laravel error codes accurately`() {
        val cases = listOf(
            422 to "OPEN_QUESTION_EXISTS",
            422 to "OPEN_PHOTO_REQUEST_EXISTS",
            429 to "PHOTO_REQUEST_COOLDOWN",
            422 to "PHOTO_CONSENT_REQUIRED",
            422 to "EXTENSION_ALREADY_USED",
            410 to "ONE_TIME_PHOTO_CONSUMED",
            410 to "COOLING_OFF_EXPIRED"
        )

        cases.forEach { (status, code) ->
            val err = ApiErrorParser.parse(status, """{"code":"$code"}""")
            assertEquals(status, err.httpStatus)
            assertEquals(code, err.errorCode)
            assertTrue("Expected message for $code", err.message.isNotBlank())
        }
    }

    @Test
    fun `batch decision and room list mappers parse reveal_photo_url, consent, stand, and extension state`() {
        val decisionRaw = """
            {
              "matched": true,
              "relay_status": "QUEUED",
              "room": {
                "id": "room_901",
                "candidate_code": "cand_901",
                "partner_name": "Kofi A.",
                "age": 31,
                "neighborhood": "Cantonments, Accra",
                "compatibility_score": 94,
                "shared_ground": "Both value marriage-minded intent.",
                "reveal_photo_url": "https://match.exchosoft.com/storage/hidden/901.jpg",
                "room_total_days": 10,
                "room_created_at_ms": 1760000000000
              }
            }
        """.trimIndent()

        val decision = MatchLockApiMapper.parseBatchDecisionResponse(decisionRaw)
        assertTrue(decision.matched)
        assertEquals("room_901", decision.matchId)
        assertEquals("cand_901", decision.candidateCode)
        assertEquals("Kofi A.", decision.roomPartnerName)
        assertEquals(31L, decision.age)
        assertEquals("https://match.exchosoft.com/storage/hidden/901.jpg", decision.revealPhotoUrl)
        assertEquals(10, decision.roomTotalDays)

        val roomsRaw = """
            {
              "rooms": [
                {
                  "id": "room_901",
                  "candidate_code": "cand_901",
                  "partner_name": "Kofi A.",
                  "age": 31,
                  "neighborhood": "Cantonments, Accra",
                  "snip_preview_url": "https://match.exchosoft.com/storage/snips/901.jpg",
                  "reveal_photo_url": "https://match.exchosoft.com/storage/hidden/901.jpg",
                  "compatibility_score": 94,
                  "shared_ground": "Both value marriage-minded intent.",
                  "status": "ACTIVE",
                  "reveal_seen": true,
                  "room_total_days": 13,
                  "extension_used": true,
                  "my_stand": "READY_TO_CONNECT",
                  "both_ready_to_connect": true,
                  "photo_request_accepted_for_me": true,
                  "handover_confirmed_by_me": false,
                  "room_created_at_ms": 1760000000000
                }
              ]
            }
        """.trimIndent()

        val rooms = MatchLockApiMapper.parseRoomsList(roomsRaw, userId = "42")
        assertEquals(1, rooms.size)
        val room = rooms.single()
        assertEquals("room_901", room.id)
        assertEquals(MatchStatus.ACTIVE.name, room.status)
        assertTrue(room.revealSeen)
        assertEquals(13, room.roomTotalDays)
        assertTrue(room.extensionUsed)
        assertEquals(PrivateStandChoice.READY_TO_CONNECT.name, room.myStand)
        assertTrue(room.bothReadyToConnect)
        assertTrue(room.photoRequestAcceptedByPartner)
        assertEquals("https://match.exchosoft.com/storage/hidden/901.jpg", room.revealPhotoUrl)
    }

    @Test
    fun `room card mutations, one-time photos, stand, handover, and reports parse cleanly`() {
        val note = MatchLockApiMapper.parseCardMutationResult(
            """{"card_id":"card_1","event_id":"ev_1","card_status":"SENT","answered_question_id":"q_9","created_at_ms":1760000001000}"""
        )
        assertEquals("card_1", note.cardId)
        assertEquals("q_9", note.answeredQuestionId)

        val upload = MatchLockApiMapper.parseOneTimePhotoUpload(
            """{"card_id":"card_p1","photo_id":"otp_77","card_status":"UNOPENED","flagged_explicit":false,"created_at_ms":1760000002000}"""
        )
        assertEquals("card_p1", upload.cardId)
        assertEquals("otp_77", upload.photoId)
        assertEquals("UNOPENED", upload.cardStatus)

        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02)
        val b64 = Base64.encodeToString(fakeJpeg, Base64.NO_WRAP)
        val opened = MatchLockApiMapper.parseOneTimePhotoOpenJson(
            """{"image_base64":"$b64","flagged_explicit":true}"""
        )
        assertTrue(opened.flaggedExplicit)
        assertEquals(4, opened.jpegBytes.size)

        val ext = MatchLockApiMapper.parseTimeExtensionRespond(
            """{"card_id":"card_e1","card_status":"AGREED","room_total_days":13}"""
        )
        assertEquals("AGREED", ext.cardStatus)
        assertEquals(13, ext.roomTotalDays)

        val stand = MatchLockApiMapper.parseStandUpdate(
            """{"my_stand":"READY_TO_CONNECT","both_ready_to_connect":true,"room_status":"ACTIVE"}"""
        )
        assertTrue(stand.bothReadyToConnect)
        assertEquals("ACTIVE", stand.roomStatus)

        val partialHandover = MatchLockApiMapper.parseHandoverResult(
            """{"handover_completed":false,"my_contact":"+233245550194"}"""
        )
        assertFalse(partialHandover.handoverCompleted)
        assertEquals("+233245550194", partialHandover.myContact)

        val doneHandover = MatchLockApiMapper.parseHandoverResult(
            """{"handover_completed":true,"partner_name":"Kofi A.","partner_contact":"+233201112233","my_contact":"+233245550194","cooling_off_active":true,"cooling_off_ends_at_ms":1760604800000}"""
        )
        assertTrue(doneHandover.handoverCompleted)
        assertEquals("+233201112233", doneHandover.partnerContact)
        assertTrue(doneHandover.coolingOffActive)

        val reports = MatchLockApiMapper.parseMyReports(
            """{"reports":[{"id":"rep_1","target_code":"cand_9","target_display_name":"Kwesi","surface":"CHAT","category_code":"HARASSMENT","zero_tolerance_triggered":false,"moderation_status":"QUEUED_FOR_REVIEW","created_at_ms":1760000003000}]}""",
            reporterUid = "42"
        )
        assertEquals(1, reports.size)
        assertEquals("rep_1", reports.single().id)
        assertEquals("HARASSMENT", reports.single().category)
    }

    @Test
    fun `rtdb relay envelope and firebase jwt uid extractor parse incoming events`() {
        val payloadJson = Base64.encodeToString(
            """{"uid":"ml_user_42","iss":"matchlock"}""".toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val extracted = MatchLockApiMapper.extractUidFromCustomToken("hdr.$payloadJson.sig")
        assertEquals("ml_user_42", extracted)
        assertNull(MatchLockApiMapper.extractUidFromCustomToken("invalid"))

        val relayJson = JSONObject(
            """
            {
              "event_id": "ev_505",
              "room_id": "room_901",
              "sender_uid": "ml_user_99",
              "event_kind": "NEW_CARD",
              "card_id": "card_505",
              "card_type": "VIEW_ONCE_PHOTO_CARD",
              "body": "One-time live photo",
              "card_status": "UNOPENED",
              "photo_id": "otp_505",
              "flagged_explicit": true,
              "room_patch": {
                "photo_consent_granted": false,
                "both_ready_to_connect": false
              },
              "created_at_ms": 1760000005000
            }
            """.trimIndent()
        )
        val env = MatchLockApiMapper.parseRelayEventJson(relayJson)
        assertNotNull(env)
        assertEquals("ev_505", env?.eventId)
        assertEquals("room_901", env?.roomId)
        assertEquals("VIEW_ONCE_PHOTO_CARD", env?.cardType)
        assertEquals("otp_505", env?.photoId)
        assertTrue(env?.flaggedExplicit == true)
        assertEquals(false, env?.roomPatch?.photoConsentGranted)
    }
}
