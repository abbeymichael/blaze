package com.example.data.remote

data class LookupCatalogState(
    val regions: List<RegionItem> = emptyList(),
    val districtsByRegion: Map<String, List<DistrictItem>> = emptyMap(),
    val citiesByDistrict: Map<String, List<CityItem>> = emptyMap(),
    val genders: List<LookupOption> = emptyList(),
    val interestedInOptions: List<LookupOption> = emptyList(),
    val faithOptions: List<LookupOption> = emptyList(),
    val childrenOptions: List<LookupOption> = emptyList(),
    val familyInvolvementOptions: List<LookupOption> = emptyList(),
    val fiveYearGoals: List<LookupOption> = emptyList(),
    val lifestyleOptions: List<LookupOption> = emptyList(),
    val habitOptions: List<LookupOption> = emptyList(),
    val expectationOptions: List<LookupOption> = emptyList(),
    val bodyTypeOptions: List<LookupOption> = emptyList(),
    val priorityTopics: List<LookupOption> = emptyList(),
    val roomQuestionPrompts: List<QuestionPromptItem> = emptyList(),
    val reportCategories: List<ReportCategoryItem> = emptyList(),
    val limits: ProductLimits = ProductLimits(),
    val syncedFromServer: Boolean = false
) {
    fun districtsFor(regionCode: String): List<DistrictItem> =
        districtsByRegion[regionCode].orEmpty()

    fun citiesFor(districtCode: String): List<CityItem> =
        citiesByDistrict[districtCode].orEmpty()

    fun regionNameFor(code: String): String =
        regions.firstOrNull { it.code == code }?.name ?: code

    fun districtNameFor(regionCode: String, districtCode: String): String =
        districtsByRegion[regionCode]?.firstOrNull { it.code == districtCode }?.name
            ?: districtsByRegion.values.flatten().firstOrNull { it.code == districtCode }?.name
            ?: districtCode

    fun cityNameFor(districtCode: String, cityId: Long?): String =
        if (cityId == null) "" else {
            citiesByDistrict[districtCode]?.firstOrNull { it.id == cityId }?.name
                ?: citiesByDistrict.values.flatten().firstOrNull { it.id == cityId }?.name
                ?: ""
        }

    fun faithLabelFor(codeOrLabel: String): String =
        resolveLabel(faithOptions, codeOrLabel)

    fun faithCodeFor(labelOrCode: String): String =
        resolveCode(faithOptions, labelOrCode)

    fun childrenLabelFor(codeOrLabel: String): String =
        resolveLabel(childrenOptions, codeOrLabel)

    fun childrenCodeFor(labelOrCode: String): String =
        resolveCode(childrenOptions, labelOrCode)

    fun familyLabelFor(codeOrLabel: String): String =
        resolveLabel(familyInvolvementOptions, codeOrLabel)

    fun familyCodeFor(labelOrCode: String): String =
        resolveCode(familyInvolvementOptions, labelOrCode)

    fun goalLabelFor(codeOrLabel: String): String =
        resolveLabel(fiveYearGoals, codeOrLabel)

    fun goalCodeFor(labelOrCode: String): String =
        resolveCode(fiveYearGoals, labelOrCode)

    fun lifestyleLabelFor(codeOrLabel: String): String =
        resolveLabel(lifestyleOptions, codeOrLabel)

    fun lifestyleCodeFor(labelOrCode: String): String =
        resolveCode(lifestyleOptions, labelOrCode)

    fun habitLabelFor(codeOrLabel: String): String =
        resolveLabel(habitOptions, codeOrLabel)

    fun habitCodeFor(labelOrCode: String): String =
        resolveCode(habitOptions, labelOrCode)

    fun expectationLabelFor(codeOrLabel: String): String =
        resolveLabel(expectationOptions, codeOrLabel)

    fun expectationCodeFor(labelOrCode: String): String =
        resolveCode(expectationOptions, labelOrCode)

    fun bodyTypeLabelFor(codeOrLabel: String): String =
        resolveLabel(bodyTypeOptions, codeOrLabel)

    fun bodyTypeCodeFor(labelOrCode: String): String =
        resolveCode(bodyTypeOptions, labelOrCode)

    fun priorityLabelsFor(codesOrLabels: List<String>): List<String> =
        codesOrLabels.map { resolveLabel(priorityTopics, it) }

    fun priorityCodesFor(labelsOrCodes: List<String>): List<String> =
        labelsOrCodes.map { resolveCode(priorityTopics, it) }.distinct().take(2)

    private fun resolveLabel(options: List<LookupOption>, raw: String): String {
        if (raw.isBlank()) return ""
        return options.firstOrNull { it.code.equals(raw, ignoreCase = true) }?.label
            ?: options.firstOrNull { it.label.equals(raw, ignoreCase = true) }?.label
            ?: raw
    }

    private fun resolveCode(options: List<LookupOption>, raw: String): String {
        if (raw.isBlank()) return ""
        return options.firstOrNull { it.code.equals(raw, ignoreCase = true) }?.code
            ?: options.firstOrNull { it.label.equals(raw, ignoreCase = true) }?.code
            ?: raw
    }
}
