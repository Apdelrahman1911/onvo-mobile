package me.onvo.feature.profile.page

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import me.onvo.core.format.OnvoCountry
import me.onvo.core.format.OnvoFormat
import me.onvo.design.components.GroupedSection
import me.onvo.design.components.OnvoRow
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.text.tr
import me.onvo.design.theme.LocalLanguage
import me.onvo.domain.people.Profile

/** Only fields from this viewer's public profile response belong here. */
@Composable
internal fun ProfileAbout(
    profile: Profile,
    modifier: Modifier = Modifier,
) {
    GroupedSection(modifier, title = tr("profile.tabs.about")) {
        profile.author.bio?.takeIf { it.isNotBlank() }?.let { OnvoRow(it) }
        profile.createdAt?.let {
            OnvoRow(tr("profile.about.joined"), icon = OnvoIcon.Calendar, value = OnvoFormat.date(it, LocalLanguage.current))
        }
        profile.gender?.let {
            val label = if (it == "male") "settings.account.genderMale" else "settings.account.genderFemale"
            OnvoRow(tr("profile.about.gender"), icon = OnvoIcon.Person, value = tr(label))
        }
        profile.country?.let { OnvoCountry.byCode[it.uppercase()] }?.let {
            OnvoRow(tr("profile.about.country"), icon = OnvoIcon.Globe, value = it.name(LocalLanguage.current))
        }
    }
}
