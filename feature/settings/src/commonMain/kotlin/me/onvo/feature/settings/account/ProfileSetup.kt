package me.onvo.feature.settings.account

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.time.Instant
import kotlinx.coroutines.launch
import me.onvo.core.error.status
import me.onvo.core.format.OnvoCountry
import me.onvo.core.format.OnvoFormat
import me.onvo.core.result.AppResult
import me.onvo.core.result.getOrNull
import me.onvo.design.components.ActionRow
import me.onvo.design.components.CountryPicker
import me.onvo.design.components.GroupedSection
import me.onvo.design.components.Hint
import me.onvo.design.components.HintTone
import me.onvo.design.components.RowAccessory
import me.onvo.design.components.ToggleRow
import me.onvo.design.controls.ButtonKind
import me.onvo.design.controls.ButtonSize
import me.onvo.design.controls.MenuEntry
import me.onvo.design.controls.OnvoButton
import me.onvo.design.controls.OnvoMenu
import me.onvo.design.controls.OnvoSheet
import me.onvo.design.controls.SheetHeader
import me.onvo.design.controls.SheetStyle
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.text.tr
import me.onvo.design.theme.LocalLanguage
import me.onvo.design.theme.OnvoSpacing
import me.onvo.domain.account.AccountRepository
import me.onvo.domain.account.BirthDates
import me.onvo.domain.account.PersonalDetails
import me.onvo.domain.session.SessionStore
import me.onvo.domain.session.member
import org.koin.compose.koinInject

/** The same sheet opens after sign-in and from Personal details. */
@Composable
fun ProfileSetup(
    accountID: String,
    isPrompt: Boolean,
    onDismiss: () -> Unit,
    accounts: AccountRepository = koinInject(),
    session: SessionStore = koinInject(),
) = key(accountID) {
    val dates = remember { BirthDates() }
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf<PersonalDetails?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(attempt) {
        error = null
        val user = accounts.loadPersonalDetails().getOrNull()
        if (user?.id == accountID) {
            draft = PersonalDetails(user, dates)
            if (isPrompt && !user.profileSetupRequired && draft?.update(dates) != null) {
                session.refresh()
                onDismiss()
            }
        } else {
            error = "toast.networkError"
        }
    }
    PersonalDetailsSheet(
        isPrompt = isPrompt,
        draft = draft,
        dates = dates,
        saving = saving,
        error = error,
        edit = { draft = it },
        onRetry = { attempt++ },
        onDismiss = onDismiss,
        onSave = {
            val changes = draft?.update(dates)
            if (changes != null && !saving && session.state.value.member?.id == accountID) {
                saving = true
                error = null
                scope.launch {
                    try {
                        when (val result = accounts.updateProfile(changes)) {
                            is AppResult.Failure -> error = if (result.error.status == 422) "setup.rejected" else "settings.save.error"
                            is AppResult.Success -> {
                                session.refresh()
                                onDismiss()
                            }
                        }
                    } finally {
                        saving = false
                    }
                }
            }
        },
    )
}

@Composable
internal fun PersonalDetailsSheet(
    isPrompt: Boolean,
    draft: PersonalDetails?,
    dates: BirthDates,
    saving: Boolean,
    error: String?,
    edit: (PersonalDetails) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val canDismiss = isPrompt || !saving
    OnvoSheet(onDismiss, SheetStyle.Tall, canDismiss = canDismiss) {
        SheetHeader(tr(if (isPrompt) "setup.title" else "settings.security.personal"), onClose = if (canDismiss) onDismiss else null)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = OnvoSpacing.page)) {
            val current = draft
            if (current != null) {
                PersonalFields(current, dates, enabled = !saving, edit = edit)
            }
            error?.let { Hint(tr(it), icon = OnvoIcon.Alert, tone = HintTone.Warning) }
            if (error != null && current == null) {
                OnvoButton(tr("common.retry"), onRetry, kind = ButtonKind.Secondary, fullWidth = true)
            } else {
                val changes = current?.update(dates)
                OnvoButton(
                    tr(if (isPrompt) "setup.continue" else "setup.save"),
                    onClick = onSave,
                    size = ButtonSize.Large,
                    enabled = changes != null,
                    isLoading = saving || current == null,
                    fullWidth = true,
                )
            }
        }
    }
}

@Composable
private fun PersonalFields(
    details: PersonalDetails,
    dates: BirthDates,
    enabled: Boolean,
    edit: (PersonalDetails) -> Unit,
) {
    var choosingDate by remember { mutableStateOf(false) }
    var choosingGender by remember { mutableStateOf(false) }
    var choosingCountry by remember { mutableStateOf(false) }
    val language = LocalLanguage.current
    GroupedSection(Modifier.padding(bottom = OnvoSpacing.lg), footer = tr("setup.birthHint")) {
        ActionRow(
            tr("setup.birthDate"),
            { choosingDate = true },
            icon = OnvoIcon.Calendar,
            value = details.date?.let { OnvoFormat.date(Instant.fromEpochMilliseconds(it), language, "UTC") } ?: tr("setup.choose"),
            accessory = RowAccessory.Chevron,
            enabled = enabled,
        )
    }
    GroupedSection(Modifier.padding(bottom = OnvoSpacing.lg)) {
        Box {
            ActionRow(
                tr("settings.account.gender"),
                { choosingGender = true },
                icon = OnvoIcon.Person,
                value = tr(Gender.of(details.gender).key),
                accessory = RowAccessory.Chevron,
                enabled = enabled,
            )
            OnvoMenu(
                isOpen = choosingGender,
                onDismiss = { choosingGender = false },
                items = listOf(Gender.Male, Gender.Female).map { gender ->
                    MenuEntry(tr(gender.key), isChecked = details.gender == gender.wire) { edit(details.copy(gender = gender.wire)) }
                },
            )
        }
        ToggleRow(tr("setup.showGender"), details.showGender, { edit(details.copy(showGender = it)) }, enabled = enabled)
    }
    GroupedSection(Modifier.padding(bottom = OnvoSpacing.lg)) {
        ActionRow(
            tr("settings.account.country"),
            { choosingCountry = true },
            icon = OnvoIcon.Globe,
            detail = details.country?.let { OnvoCountry.byCode[it]?.label(language) } ?: tr("setup.choose"),
            accessory = RowAccessory.Chevron,
            enabled = enabled,
        )
        ToggleRow(tr("editProfile.display.country"), details.showCountry, { edit(details.copy(showCountry = it)) }, enabled = enabled)
    }
    if (choosingDate) {
        BirthDatePicker(details.date, dates, { choosingDate = false }) {
            edit(details.copy(date = it))
            choosingDate = false
        }
    }
    if (choosingCountry) {
        OnvoSheet({ choosingCountry = false }, SheetStyle.Tall) {
            SheetHeader(tr("settings.account.country"))
            CountryPicker(
                selection = details.country,
                onSelect = {
                    edit(details.copy(country = it))
                    choosingCountry = false
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthDatePicker(
    date: Long?,
    dates: BirthDates,
    dismiss: () -> Unit,
    select: (Long) -> Unit,
) {
    val allowed = remember(dates) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in dates.days
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date,
        initialDisplayedMonthMillis = date ?: dates.days.last,
        yearRange = dates.years,
        selectableDates = allowed,
    )
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            OnvoButton(tr("common.done"), { state.selectedDateMillis?.let(select) }, enabled = state.selectedDateMillis != null)
        },
        dismissButton = { OnvoButton(tr("common.cancel"), dismiss, kind = ButtonKind.Plain) },
    ) { DatePicker(state) }
}
