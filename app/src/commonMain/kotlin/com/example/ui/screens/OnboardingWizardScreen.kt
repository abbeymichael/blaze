package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Church
import androidx.compose.material.icons.rounded.CompassCalibration
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.data.UserAccount
import com.example.platform.EncodedImage
import com.example.platform.PlatformBackHandler
import com.example.platform.decodeEncodedImageBitmap
import com.example.platform.rememberPhotoPickerLauncher
import com.example.data.remote.CityItem
import com.example.data.remote.DistrictItem
import com.example.data.remote.LookupCatalogState
import com.example.data.remote.RegionItem
import com.example.ui.components.MatchLockTopBar
import com.example.ui.components.SoftElevatedCard
import com.example.ui.components.TopBarPillAction
import com.example.ui.components.matchLockCanvasBrush
import com.example.ui.components.matchLockTextFieldColors
import com.example.ui.components.softAmbientShadow
import kotlinx.coroutines.delay

private enum class ActiveLocationPicker {
    REGION,
    DISTRICT,
    CITY
}

internal fun deriveWizardNeighborhood(
    cityName: String,
    districtName: String,
    regionName: String
): String = listOf(cityName, districtName)
    .filter { it.isNotBlank() }
    .joinToString(", ")
    .ifBlank { regionName }

internal fun validateWizardBasics(
    displayName: String,
    ageText: String,
    gender: String,
    interestedIn: String,
    regionCode: String,
    districtCode: String
): String? {
    val ageInt = ageText.toIntOrNull() ?: 0
    return when {
        displayName.isBlank() -> "Please enter your first name."
        ageInt < 18 -> "You must be 18 or older to create a profile."
        gender.isBlank() || interestedIn.isBlank() -> "Please select your gender and who you're looking to meet."
        regionCode.isBlank() -> "Please search and select your region in Ghana."
        districtCode.isBlank() -> "Please search and select your district or municipality."
        else -> null
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingWizardScreen(
    account: UserAccount,
    isBusy: Boolean,
    onSaveDraft: (UserAccount) -> Unit,
    onLockProfile: (UserAccount) -> Unit,
    onSignOut: () -> Unit = {},
    onBackToHub: (() -> Unit)? = null,
    lookupCatalog: LookupCatalogState = LookupCatalogState(),
    citiesInDistrict: List<CityItem> = emptyList(),
    onRefreshLookups: () -> Unit = {},
    onLoadDistricts: (String) -> Unit = {},
    onSearchCities: (String, String) -> Unit = { _, _ -> },
    onUploadHiddenPhoto: (EncodedImage) -> Unit = {}
) {
    var step by rememberSaveable(account.userId) {
        mutableIntStateOf(account.wizardStep.toInt().coerceIn(0, 7))
    }
    var displayName by rememberSaveable(account.userId) { mutableStateOf(account.displayName) }
    var ageText by rememberSaveable(account.userId) {
        mutableStateOf(if (account.age >= 18L) account.age.toString() else "")
    }
    var gender by rememberSaveable(account.userId) { mutableStateOf(account.gender) }
    var interestedIn by rememberSaveable(account.userId) { mutableStateOf(account.interestedIn) }

    var selectedRegionCode by rememberSaveable(account.userId) { mutableStateOf(account.regionCode) }
    var selectedDistrictCode by rememberSaveable(account.userId) { mutableStateOf(account.districtCode) }
    var selectedCityId by rememberSaveable(account.userId) { mutableStateOf(account.cityId) }
    var selectedCityName by rememberSaveable(account.userId) { mutableStateOf(account.cityName) }
    var selectedCityStatus by rememberSaveable(account.userId) { mutableStateOf(account.cityStatus) }

    var activePicker by remember { mutableStateOf<ActiveLocationPicker?>(null) }
    var pickerQuery by remember { mutableStateOf("") }

    val availableDistricts = lookupCatalog.districtsFor(selectedRegionCode)
    val availableCities = remember(citiesInDistrict, lookupCatalog.citiesByDistrict, selectedDistrictCode) {
        (citiesInDistrict + lookupCatalog.citiesFor(selectedDistrictCode))
            .distinctBy { it.id }
            .filter { it.districtCode.isBlank() || it.districtCode == selectedDistrictCode }
    }
    val selectedRegionName = lookupCatalog.regionNameFor(selectedRegionCode)
    val selectedDistrictName = lookupCatalog.districtNameFor(selectedRegionCode, selectedDistrictCode)
    val derivedNeighborhood = deriveWizardNeighborhood(selectedCityName, selectedDistrictName, selectedRegionName)

    LaunchedEffect(selectedRegionCode) {
        if (selectedRegionCode.isNotBlank()) {
            onLoadDistricts(selectedRegionCode)
        }
    }

    LaunchedEffect(selectedDistrictCode) {
        if (selectedDistrictCode.isNotBlank()) {
            onSearchCities(selectedDistrictCode, "")
        }
    }

    LaunchedEffect(activePicker, pickerQuery, selectedDistrictCode) {
        if (activePicker == ActiveLocationPicker.CITY && selectedDistrictCode.isNotBlank()) {
            delay(220)
            onSearchCities(selectedDistrictCode, pickerQuery.trim())
        }
    }

    val faithLabels = lookupCatalog.faithOptions.map { it.label }
    val childrenLabels = lookupCatalog.childrenOptions.map { it.label }
    val familyLabels = lookupCatalog.familyInvolvementOptions.map { it.label }
    val goalLabels = lookupCatalog.fiveYearGoals.map { it.label }
    val lifestyleLabels = lookupCatalog.lifestyleOptions.map { it.label }
    val habitLabels = lookupCatalog.habitOptions.map { it.label }
    val expectationLabels = lookupCatalog.expectationOptions.map { it.label }
    val bodyTypeLabels = lookupCatalog.bodyTypeOptions.map { it.label }
    val priorityLabels = lookupCatalog.priorityTopics.map { it.label }

    var faithPractice by rememberSaveable(account.userId) { mutableStateOf(account.faithPractice) }
    var faithHardFilter by rememberSaveable(account.userId) { mutableStateOf(account.faithHardFilter) }
    var childrenView by rememberSaveable(account.userId) { mutableStateOf(account.childrenView) }
    var childrenHardFilter by rememberSaveable(account.userId) { mutableStateOf(account.childrenHardFilter) }
    var familyInvolvement by rememberSaveable(account.userId) { mutableStateOf(account.familyInvolvement) }
    var fiveYearGoal by rememberSaveable(account.userId) { mutableStateOf(account.fiveYearGoal) }
    var lifestyleRhythm by rememberSaveable(account.userId) { mutableStateOf(account.lifestyleRhythm) }
    var habits by rememberSaveable(account.userId) { mutableStateOf(account.habits) }
    var relationshipExpectation by rememberSaveable(account.userId) {
        mutableStateOf(account.relationshipExpectation)
    }
    var dealbreaker by rememberSaveable(account.userId) { mutableStateOf(account.dealbreaker) }
    var bodyTypeText by rememberSaveable(account.userId) { mutableStateOf(account.bodyTypeText) }
    var priorities by remember(account.userId) { mutableStateOf(account.priorityTopics) }
    var hiddenPhotoUri by rememberSaveable(account.userId) { mutableStateOf(account.hiddenPhotoUri) }
    var pickedHiddenImage by remember(account.userId) { mutableStateOf<EncodedImage?>(null) }
    var showLockDialog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val fieldShape = RoundedCornerShape(16.dp)
    val fieldColors = matchLockTextFieldColors()

    val launchPhotoPicker = rememberPhotoPickerLauncher { encoded ->
        if (encoded != null) {
            pickedHiddenImage = encoded
            validationError = null
            onUploadHiddenPhoto(encoded)
        }
    }

    fun buildDraft(targetStep: Int): UserAccount {
        val parsedAge = ageText.toLongOrNull()?.coerceIn(18L, 100L) ?: 0L
        return account.copy(
            wizardStep = targetStep.toLong(),
            displayName = displayName.trim(),
            age = parsedAge,
            gender = gender,
            interestedIn = interestedIn,
            neighborhood = derivedNeighborhood.ifBlank { account.neighborhood },
            regionCode = selectedRegionCode,
            regionName = selectedRegionName,
            districtCode = selectedDistrictCode,
            districtName = selectedDistrictName,
            cityId = selectedCityId,
            cityName = selectedCityName,
            cityStatus = selectedCityStatus,
            faithPractice = faithPractice,
            faithHardFilter = faithHardFilter,
            childrenView = childrenView,
            childrenHardFilter = childrenHardFilter,
            familyInvolvement = familyInvolvement,
            fiveYearGoal = fiveYearGoal,
            lifestyleRhythm = lifestyleRhythm,
            habits = habits,
            relationshipExpectation = relationshipExpectation,
            dealbreaker = dealbreaker.trim(),
            bodyTypeText = bodyTypeText,
            priorityTopics = priorities.take(2),
            hiddenPhotoUri = hiddenPhotoUri
        )
    }

    val handleBackNavigation: (() -> Unit)? = when {
        step > 0 -> {
            {
                val prev = step - 1
                step = prev
                onSaveDraft(buildDraft(prev))
            }
        }
        onBackToHub != null -> {
            {
                onSaveDraft(buildDraft(0))
                onBackToHub()
            }
        }
        else -> null
    }

    if (handleBackNavigation != null) {
        PlatformBackHandler { handleBackNavigation() }
    }

    val stepBadges = listOf(
        "Roots & Basics",
        "Faith Anchor",
        "Family Vision",
        "5-Year Compass",
        "Weekend Rhythm",
        "Relationship Heart",
        "Priorities & Portrait",
        "Ready to Lock"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(matchLockCanvasBrush())
            .navigationBarsPadding()
    ) {
        MatchLockTopBar(
            title = if (step < 7) "Build Your Profile" else "Review & Lock",
            subtitle = if (step < 7) "Step ${step + 1} of 7 · Auto-saved" else "Last check before entering the pool",
            onBack = handleBackNavigation,
            actions = {
                TopBarPillAction(
                    label = "Sign out",
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    onClick = onSignOut
                )
            }
        )

        WizardMilestoneStrip(
            currentStep = step,
            stepBadge = stepBadges.getOrElse(step) { "Your Profile" }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        val direction = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(240)) { it / 5 * direction } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(200)) { -it / 5 * direction } + fadeOut(tween(180)))
                    },
                    label = "wizardStep"
                ) { currentStep ->
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        when (currentStep) {
                            0 -> {
                                WizardHeader(
                                    title = "First, how should someone greet you?",
                                    subtitle = "Your first name and Ghana locality shape your matching cohort — never your phone number or handles.",
                                    icon = Icons.Rounded.Explore
                                )

                                SoftElevatedCard(
                                    shape = RoundedCornerShape(22.dp),
                                    shadowElevation = 10.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = displayName,
                                            onValueChange = { displayName = it; validationError = null },
                                            label = { Text("First name or preferred name") },
                                            placeholder = { Text("e.g. Ama") },
                                            singleLine = true,
                                            shape = fieldShape,
                                            colors = fieldColors,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("wizard_name_input")
                                        )
                                        OutlinedTextField(
                                            value = ageText,
                                            onValueChange = {
                                                ageText = it.filter { ch -> ch.isDigit() }.take(2)
                                                validationError = null
                                            },
                                            label = { Text("Age (18+)") },
                                            placeholder = { Text("e.g. 26") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            shape = fieldShape,
                                            colors = fieldColors,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("wizard_age_input")
                                        )
                                    }
                                }

                                Text("I am a", style = MaterialTheme.typography.titleSmall)
                                TactileChoicePair(
                                    firstLabel = "Woman",
                                    firstSelected = gender == "WOMAN",
                                    onFirstClick = { gender = "WOMAN"; interestedIn = "MAN"; validationError = null },
                                    secondLabel = "Man",
                                    secondSelected = gender == "MAN",
                                    onSecondClick = { gender = "MAN"; interestedIn = "WOMAN"; validationError = null }
                                )

                                Text("Looking to meet", style = MaterialTheme.typography.titleSmall)
                                TactileChoicePair(
                                    firstLabel = "Men",
                                    firstSelected = interestedIn == "MAN",
                                    onFirstClick = { interestedIn = "MAN"; validationError = null },
                                    secondLabel = "Women",
                                    secondSelected = interestedIn == "WOMAN",
                                    onSecondClick = { interestedIn = "WOMAN"; validationError = null }
                                )

                                if (!lookupCatalog.syncedFromServer || lookupCatalog.regions.isEmpty()) {
                                    SoftElevatedCard(
                                        shape = RoundedCornerShape(18.dp),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "Loading Ghana regions & districts",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Text(
                                                text = "Regions, districts, and profile lookups sync from match.exchosoft.com.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            FilledTonalButton(
                                                onClick = onRefreshLookups,
                                                enabled = !isBusy,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("reload_lookups_button")
                                            ) {
                                                Text("Reload options from server")
                                            }
                                        }
                                    }
                                }

                                Text("Where you're based in Ghana", style = MaterialTheme.typography.titleSmall)

                                LocationSelectorField(
                                    label = "Region in Ghana",
                                    value = if (selectedRegionCode.isNotBlank()) selectedRegionName else "",
                                    placeholder = "Search & choose region",
                                    icon = Icons.Rounded.Map,
                                    enabled = lookupCatalog.regions.isNotEmpty(),
                                    onClick = {
                                        pickerQuery = ""
                                        activePicker = ActiveLocationPicker.REGION
                                    },
                                    modifier = Modifier.testTag("region_selector_field")
                                )

                                LocationSelectorField(
                                    label = "District / Municipality",
                                    value = if (selectedDistrictCode.isNotBlank()) selectedDistrictName else "",
                                    placeholder = if (selectedRegionCode.isBlank()) {
                                        "Choose a region first"
                                    } else {
                                        "Search & choose district"
                                    },
                                    icon = Icons.Rounded.LocationCity,
                                    enabled = selectedRegionCode.isNotBlank(),
                                    onClick = {
                                        pickerQuery = ""
                                        activePicker = ActiveLocationPicker.DISTRICT
                                    },
                                    modifier = Modifier.testTag("district_selector_field")
                                )

                                LocationSelectorField(
                                    label = "City or Town",
                                    value = selectedCityName,
                                    placeholder = if (selectedDistrictCode.isBlank()) {
                                        "Choose a district first (optional)"
                                    } else {
                                        "Search town or skip (optional)"
                                    },
                                    icon = Icons.Rounded.Place,
                                    enabled = selectedDistrictCode.isNotBlank(),
                                    isOptional = true,
                                    onClear = if (selectedCityName.isNotBlank()) {
                                        {
                                            selectedCityId = null
                                            selectedCityName = ""
                                            selectedCityStatus = ""
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        pickerQuery = ""
                                        activePicker = ActiveLocationPicker.CITY
                                    },
                                    modifier = Modifier.testTag("city_selector_field")
                                )
                            }

                            1 -> {
                                WizardHeader(
                                    title = "What role does faith play in your life?",
                                    subtitle = "Be open here. You can also mark this as a hard filter so only aligned people appear.",
                                    icon = Icons.Rounded.Church
                                )
                                SelectableList(
                                    options = faithLabels,
                                    selected = faithPractice,
                                    onSelect = { faithPractice = it; validationError = null }
                                )
                                HardFilterToggleCard(
                                    title = "Require shared faith (Hard filter)",
                                    subtitle = "If turned on, candidates outside your faith outlook will never be shown in either direction.",
                                    checked = faithHardFilter,
                                    onCheckedChange = { faithHardFilter = it }
                                )
                            }

                            2 -> {
                                WizardHeader(
                                    title = "How do you see family & children?",
                                    subtitle = "Clarity here protects everyone's heart before any conversation starts.",
                                    icon = Icons.Rounded.FamilyRestroom
                                )
                                SelectableList(
                                    options = childrenLabels,
                                    selected = childrenView,
                                    onSelect = { childrenView = it; validationError = null }
                                )
                                HardFilterToggleCard(
                                    title = "Make children alignment a hard filter",
                                    subtitle = "Excludes anyone whose answer directly conflicts with yours.",
                                    checked = childrenHardFilter,
                                    onCheckedChange = { childrenHardFilter = it }
                                )
                                Text("Family involvement in relationships", style = MaterialTheme.typography.titleSmall)
                                SelectableList(
                                    options = familyLabels,
                                    selected = familyInvolvement,
                                    onSelect = { familyInvolvement = it; validationError = null }
                                )
                            }

                            3 -> {
                                WizardHeader(
                                    title = "Where are you heading in the next five years?",
                                    subtitle = "Pick the anchor that best captures your current season.",
                                    icon = Icons.Rounded.CompassCalibration
                                )
                                SelectableList(
                                    options = goalLabels,
                                    selected = fiveYearGoal,
                                    onSelect = { fiveYearGoal = it; validationError = null }
                                )
                            }

                            4 -> {
                                WizardHeader(
                                    title = "What does an ordinary weekend look like for you?",
                                    subtitle = "Small everyday rhythms often matter more than grand promises.",
                                    icon = Icons.Rounded.Weekend
                                )
                                SelectableList(
                                    options = lifestyleLabels,
                                    selected = lifestyleRhythm,
                                    onSelect = { lifestyleRhythm = it; validationError = null }
                                )
                                Text("Day-to-day habits", style = MaterialTheme.typography.titleSmall)
                                SelectableList(
                                    options = habitLabels,
                                    selected = habits,
                                    onSelect = { habits = it; validationError = null }
                                )
                            }

                            5 -> {
                                WizardHeader(
                                    title = "What are you building toward, and what's a dealbreaker?",
                                    subtitle = "Honesty attracts compatibility — keep contact details and handles private.",
                                    icon = Icons.Rounded.Favorite
                                )
                                SelectableList(
                                    options = expectationLabels,
                                    selected = relationshipExpectation,
                                    onSelect = { relationshipExpectation = it; validationError = null }
                                )
                                SoftElevatedCard(
                                    shape = RoundedCornerShape(20.dp),
                                    shadowElevation = 8.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        OutlinedTextField(
                                            value = dealbreaker,
                                            onValueChange = { if (it.length <= 180) dealbreaker = it },
                                            label = { Text("One boundary or dealbreaker (optional)") },
                                            placeholder = { Text("e.g. Dishonesty, disrespect toward elders, or lack of accountability") },
                                            minLines = 2,
                                            maxLines = 4,
                                            shape = fieldShape,
                                            colors = fieldColors,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            6 -> {
                                WizardHeader(
                                    title = "Body type, top priorities, & hidden portrait",
                                    subtitle = "In batches, a softened snip preview can be peeked before expressing interest; your full portrait reveals on a mutual match.",
                                    icon = Icons.Rounded.AutoAwesome
                                )
                                Text("Body type (shown as text only)", style = MaterialTheme.typography.titleSmall)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    bodyTypeLabels.forEach { option ->
                                        SoftChoiceChip(
                                            label = option,
                                            selected = bodyTypeText == option,
                                            onClick = { bodyTypeText = option; validationError = null }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Pick up to 2 top priorities",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (priorities.size == 2) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    ) {
                                        Text(
                                            text = "${priorities.size}/2 picked",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (priorities.size == 2) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    priorityLabels.forEach { topic ->
                                        val isSelected = topic in priorities
                                        SoftChoiceChip(
                                            label = topic,
                                            selected = isSelected,
                                            onClick = {
                                                validationError = null
                                                priorities = if (isSelected) {
                                                    priorities - topic
                                                } else if (priorities.size < 2) {
                                                    priorities + topic
                                                } else {
                                                    priorities.drop(1) + topic
                                                }
                                            }
                                        )
                                    }
                                }

                                SoftElevatedCard(
                                    shape = RoundedCornerShape(20.dp),
                                    shadowElevation = 10.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        val localPreviewBitmap = remember(pickedHiddenImage) {
                                            pickedHiddenImage?.let { decodeEncodedImageBitmap(it.bytes) }
                                        }
                                        val displayPhoto = account.snipPreviewUrl.ifBlank { hiddenPhotoUri }
                                        if (localPreviewBitmap != null) {
                                            Image(
                                                bitmap = localPreviewBitmap,
                                                contentDescription = "Hidden profile photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(CircleShape)
                                            )
                                        } else if (displayPhoto.isNotBlank()) {
                                            AsyncImage(
                                                model = displayPhoto,
                                                contentDescription = "Hidden profile photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(CircleShape)
                                            )
                                        } else {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                modifier = Modifier.size(56.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PhotoLibrary,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.secondary
                                                    )
                                                }
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Hidden portrait & snip photo (required)",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = when {
                                                    account.snipPreviewStatus == "READY" ->
                                                        "Blurred snip preview ready. Full portrait reveals only on mutual match."
                                                    isBusy ->
                                                        "Uploading portrait and generating blurred snip preview..."
                                                    else ->
                                                        "Shown as a softened snip preview in batches; uncropped full reveal unlocks on mutual match."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (account.snipPreviewStatus == "READY") {
                                                    MaterialTheme.colorScheme.secondary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { launchPhotoPicker() },
                                            enabled = !isBusy,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.testTag("wizard_pick_photo_button")
                                        ) {
                                            Text(if (pickedHiddenImage == null && hiddenPhotoUri.isBlank() && account.snipPreviewUrl.isBlank()) "Choose" else "Change")
                                        }
                                    }
                                }
                            }

                            else -> {
                                WizardHeader(
                                    title = "You, in words — ready for the pool.",
                                    subtitle = "Read through calmly. Once you lock this profile, you immediately enter your cohort matching pool.",
                                    icon = Icons.Rounded.Lock
                                )

                                SoftElevatedCard(
                                    shape = RoundedCornerShape(24.dp),
                                    shadowElevation = 14.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        SummaryLine(
                                            "Name & Locality",
                                            "${displayName.ifBlank { account.displayName }}, $ageText · $derivedNeighborhood"
                                        )
                                        SummaryLine(
                                            "Faith & Practice",
                                            faithPractice + if (faithHardFilter) " (Hard filter)" else ""
                                        )
                                        SummaryLine(
                                            "Children & Family",
                                            "$childrenView · $familyInvolvement" + if (childrenHardFilter) " (Hard filter)" else ""
                                        )
                                        SummaryLine("5-Year Direction", fiveYearGoal)
                                        SummaryLine("Lifestyle & Habits", "$lifestyleRhythm · $habits")
                                        SummaryLine("Expectation", relationshipExpectation)
                                        if (dealbreaker.isNotBlank()) {
                                            SummaryLine("Boundary", dealbreaker)
                                        }
                                        SummaryLine("Body Type (text)", bodyTypeText)
                                        SummaryLine("Top Priorities", priorities.joinToString(", "))
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.softAmbientShadow(elevation = 6.dp, shape = RoundedCornerShape(18.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            text = "Locking prevents endless profile tweaking. You have ${if (account.lifetimeResetUsed) "0 lifetime resets left" else "1 lifetime reset available"} after locking.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (step < 7) {
                    Button(
                        onClick = {
                            when (step) {
                                0 -> {
                                    val err = validateWizardBasics(
                                        displayName = displayName,
                                        ageText = ageText,
                                        gender = gender,
                                        interestedIn = interestedIn,
                                        regionCode = selectedRegionCode,
                                        districtCode = selectedDistrictCode
                                    )
                                    if (err != null) {
                                        validationError = err
                                        return@Button
                                    }
                                }
                                1 -> if (faithPractice.isBlank()) {
                                    validationError = "Please select your faith & practice."
                                    return@Button
                                }
                                2 -> if (childrenView.isBlank() || familyInvolvement.isBlank()) {
                                    validationError = "Please select both your children view and family involvement."
                                    return@Button
                                }
                                3 -> if (fiveYearGoal.isBlank()) {
                                    validationError = "Please select your 5-year direction."
                                    return@Button
                                }
                                4 -> if (lifestyleRhythm.isBlank() || habits.isBlank()) {
                                    validationError = "Please select your weekend rhythm and habits."
                                    return@Button
                                }
                                5 -> if (relationshipExpectation.isBlank()) {
                                    validationError = "Please select your relationship expectation."
                                    return@Button
                                }
                                6 -> {
                                    if (bodyTypeText.isBlank()) {
                                        validationError = "Please select your body type description."
                                        return@Button
                                    }
                                    if (priorities.isEmpty()) {
                                        validationError = "Please pick at least 1 priority topic."
                                        return@Button
                                    }
                                    if (pickedHiddenImage == null && hiddenPhotoUri.isBlank() && account.snipPreviewUrl.isBlank()) {
                                        validationError = "Please choose a hidden portrait photo to generate your snip preview."
                                        return@Button
                                    }
                                }
                            }
                            validationError = null
                            val next = step + 1
                            step = next
                            onSaveDraft(buildDraft(next))
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .softAmbientShadow(elevation = 10.dp, shape = RoundedCornerShape(16.dp))
                            .testTag("wizard_next_button")
                    ) {
                        Text(if (step == 6) "Review my words" else "Continue")
                    }
                } else {
                    Button(
                        onClick = { showLockDialog = true },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .softAmbientShadow(elevation = 12.dp, shape = RoundedCornerShape(16.dp))
                            .testTag("lock_profile_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Lock profile & enter matching pool")
                    }
                }
            }
        }
    }

    when (activePicker) {
        ActiveLocationPicker.REGION -> {
            SearchablePickerSheet<RegionItem>(
                title = "Select Region in Ghana",
                subtitle = "Type to filter regions quickly",
                searchPlaceholder = "Search region...",
                query = pickerQuery,
                onQueryChange = { pickerQuery = it },
                options = lookupCatalog.regions.map { region ->
                    PickerOption(
                        key = region.code,
                        label = region.name,
                        value = region
                    )
                },
                selectedKey = selectedRegionCode,
                emptyMessage = "No matching region found.",
                onSelect = { option ->
                    val region = option.value
                    selectedRegionCode = region.code
                    selectedDistrictCode = ""
                    selectedCityId = null
                    selectedCityName = ""
                    selectedCityStatus = ""
                    validationError = null
                    onLoadDistricts(region.code)
                },
                onDismiss = { activePicker = null }
            )
        }

        ActiveLocationPicker.DISTRICT -> {
            SearchablePickerSheet<DistrictItem>(
                title = "Select District / Municipality",
                subtitle = if (selectedRegionName.isNotBlank()) "Within $selectedRegionName" else null,
                searchPlaceholder = "Search district...",
                query = pickerQuery,
                onQueryChange = { pickerQuery = it },
                options = availableDistricts.map { district ->
                    PickerOption(
                        key = district.code,
                        label = district.name,
                        value = district
                    )
                },
                selectedKey = selectedDistrictCode,
                emptyMessage = "No matching district found in $selectedRegionName.",
                onSelect = { option ->
                    val district = option.value
                    selectedDistrictCode = district.code
                    selectedCityId = null
                    selectedCityName = ""
                    selectedCityStatus = ""
                    validationError = null
                    onSearchCities(district.code, "")
                },
                onDismiss = { activePicker = null }
            )
        }

        ActiveLocationPicker.CITY -> {
            SearchablePickerSheet<CityItem>(
                title = "Select City or Town (Optional)",
                subtitle = "Optional — pick a town in $selectedDistrictName or skip",
                searchPlaceholder = "Search town or city...",
                query = pickerQuery,
                onQueryChange = { pickerQuery = it },
                options = availableCities.map { city ->
                    PickerOption(
                        key = city.id.toString(),
                        label = city.name,
                        value = city
                    )
                },
                selectedKey = selectedCityId?.toString(),
                optionalSkipLabel = "Any town in $selectedDistrictName",
                onSkipSelection = {
                    selectedCityId = null
                    selectedCityName = ""
                    selectedCityStatus = ""
                    validationError = null
                },
                emptyMessage = "No matching town listed — city is optional so you can skip.",
                onSelect = { option ->
                    val city = option.value
                    selectedCityId = city.id
                    selectedCityName = city.name
                    selectedCityStatus = city.status
                    validationError = null
                },
                onDismiss = { activePicker = null }
            )
        }

        null -> Unit
    }

    if (showLockDialog) {
        AlertDialog(
            onDismissRequest = { showLockDialog = false },
            icon = { Icon(Icons.Rounded.Shield, contentDescription = null) },
            title = { Text("Enter the matching pool?") },
            text = {
                Text("Once locked, your profile answers become permanent so everyone meets the real you — not a profile tuned for clicks. You only get one lifetime reset.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLockDialog = false
                        onLockProfile(buildDraft(7))
                    },
                    modifier = Modifier.testTag("confirm_lock_button")
                ) {
                    Text("Yes, enter matching pool")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLockDialog = false }) {
                    Text("Read once more")
                }
            }
        )
    }
}
