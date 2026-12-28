package me.onvo.feature.profile.page

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import me.onvo.core.paging.PagedList
import me.onvo.design.components.EmptyArt
import me.onvo.design.components.EmptyState
import me.onvo.design.components.PullToRefresh
import me.onvo.design.controls.OnvoPage
import me.onvo.design.controls.OnvoTopBar
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoSpacing
import me.onvo.domain.people.Author
import me.onvo.domain.people.PeopleRepository
import me.onvo.navigation.LocalNavigator
import me.onvo.shared.people.PersonRow
import org.koin.compose.koinInject

/** Everybody who belongs to a business or crew. */
@Composable
fun AffiliatesRoot(
    business: String,
    peopleRepo: PeopleRepository = koinInject(),
) {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val paged = remember(business) { PagedList(scope, peopleRepo.affiliates(business)) { it.id } }
    var items by remember { mutableStateOf<List<Author>>(emptyList()) }
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(paged) {
        paged.load()
        paged.state.collect { state ->
            items = state.items
            isRefreshing = state.isRefreshing
        }
    }

    OnvoPage(
        topBar = { OnvoTopBar(title = tr("badge.affiliates"), onBack = navigator::back) },
    ) { padding ->
        PullToRefresh(isRefreshing = isRefreshing, onRefresh = { paged.refresh() }, topInset = padding.calculateTopPadding()) {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = OnvoSpacing.page),
                contentPadding = padding,
            ) {
                if (items.isEmpty() && !isRefreshing) {
                    item(key = "empty") {
                        EmptyState(title = tr("badge.affiliates"), art = EmptyArt.People)
                    }
                } else {
                    items(items, key = { it.id }) { person ->
                        PersonRow(person = person)
                    }
                }
            }
        }
    }
}
