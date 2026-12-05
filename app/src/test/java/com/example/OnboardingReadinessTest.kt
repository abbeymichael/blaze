package com.example

import com.example.data.SelfieStatus
import com.example.data.UserAccount
import com.example.ui.screens.PickerOption
import com.example.ui.screens.computeOnboardingReadiness
import com.example.ui.screens.deriveWizardNeighborhood
import com.example.ui.screens.filterPickerOptions
import com.example.ui.screens.validateWizardBasics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingReadinessTest {

    @Test
    fun `filterPickerOptions filters case-insensitively and returns all when blank`() {
        val options = listOf(
            PickerOption(key = "GAR", label = "Greater Accra", value = "GAR"),
            PickerOption(key = "ASH", label = "Ashanti", value = "ASH"),
            PickerOption(key = "CEN", label = "Central", value = "CEN")
        )

        assertEquals(3, filterPickerOptions(options, "").size)
        assertEquals(3, filterPickerOptions(options, "   ").size)

        val accra = filterPickerOptions(options, "accra")
        assertEquals(1, accra.size)
        assertEquals("Greater Accra", accra.first().label)

        val none = filterPickerOptions(options, "Tamale")
        assertTrue(none.isEmpty())
    }

    @Test
    fun `validateWizardBasics allows omitting optional city`() {
        val validWithoutCity = validateWizardBasics(
            displayName = "Ama",
            ageText = "26",
            gender = "WOMAN",
            interestedIn = "MAN",
            regionCode = "GREATER_ACCRA",
            districtCode = "ACCRA_METRO"
        )
        assertNull(validWithoutCity)
    }

    @Test
    fun `validateWizardBasics still requires region and district`() {
        val missingRegion = validateWizardBasics(
            displayName = "Ama",
            ageText = "26",
            gender = "WOMAN",
            interestedIn = "MAN",
            regionCode = "",
            districtCode = "ACCRA_METRO"
        )
        assertNotNull(missingRegion)

        val missingDistrict = validateWizardBasics(
            displayName = "Ama",
            ageText = "26",
            gender = "WOMAN",
            interestedIn = "MAN",
            regionCode = "GREATER_ACCRA",
            districtCode = ""
        )
        assertNotNull(missingDistrict)
    }

    @Test
    fun `deriveWizardNeighborhood handles optional city cleanly`() {
        assertEquals(
            "East Legon, Ayawaso West",
            deriveWizardNeighborhood("East Legon", "Ayawaso West", "Greater Accra")
        )
        assertEquals(
            "Ayawaso West",
            deriveWizardNeighborhood("", "Ayawaso West", "Greater Accra")
        )
        assertEquals(
            "Greater Accra",
            deriveWizardNeighborhood("", "", "Greater Accra")
        )
    }

    @Test
    fun `computeOnboardingReadiness tracks post-registration milestones accurately`() {
        val freshAccount = UserAccount(
            userId = "u1",
            displayName = "Kojo",
            phoneVerified = false,
            ageConfirmed = false,
            selfieStatus = SelfieStatus.NOT_SUBMITTED.name,
            profileLocked = false
        )
        val step0 = computeOnboardingReadiness(freshAccount)
        assertEquals(0, step0.completedSteps)
        assertFalse(step0.phoneDone)
        assertTrue(step0.primaryActionLabel.contains("Phone"))

        val phoneVerifiedAccount = freshAccount.copy(
            phoneVerified = true,
            ageConfirmed = true,
            selfieStatus = SelfieStatus.PENDING_REVIEW.name
        )
        val step1Pending = computeOnboardingReadiness(phoneVerifiedAccount)
        assertEquals(1, step1Pending.completedSteps)
        assertTrue(step1Pending.phoneDone)
        assertTrue(step1Pending.selfiePendingReview)
        assertTrue(step1Pending.primaryActionLabel.contains("review", ignoreCase = true))

        val readyForProfileAccount = phoneVerifiedAccount.copy(
            selfieStatus = SelfieStatus.APPROVED.name,
            wizardStep = 3L
        )
        val step2 = computeOnboardingReadiness(readyForProfileAccount)
        assertEquals(2, step2.completedSteps)
        assertTrue(step2.selfieDone)
        assertTrue(step2.primaryActionLabel.contains("3/7"))
    }
}
