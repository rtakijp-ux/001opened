package com.okamejiiya.kotsukotsu.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.billing.BillingManager
import com.okamejiiya.kotsukotsu.billing.PremiumCatalog
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Avatar
import com.okamejiiya.kotsukotsu.domain.FREE_HABIT_LIMIT

/** Purchase buttons (Play Billing), restore, and what Premium includes. The test switch only exists in debug builds. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumScreen(state: AppState, billing: BillingManager, onBack: () -> Unit) {
    val context = LocalContext.current
    val offers by billing.offers.collectAsStateWithLifecycle()
    val message by billing.message.collectAsStateWithLifecycle()
    val busy by billing.busy.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { billing.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("⭐ " + stringResource(R.string.premium)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (state.hasPremium(com.okamejiiya.kotsukotsu.BuildConfig.DEBUG)) {
                            Text(stringResource(R.string.premium_active), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.premium_thanks), style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Text(stringResource(R.string.premium_free_title, FREE_HABIT_LIMIT), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.premium_free_text), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    AvatarView(Avatar.SORA, Mood.CHEER, 72.dp)
                }
                VSpace(8.dp)
                // A peek at the Premium cheer buddies.
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(Avatar.GOU, Avatar.REIKA, Avatar.MOCHI, Avatar.MOYAPPI, Avatar.BONYO).forEach { AvatarView(it, Mood.HAPPY, 52.dp) }
                }
                VSpace(4.dp)
                listOf(
                    R.string.pf_unlimited, R.string.pf_coach, R.string.pf_avatars, R.string.pf_praise, R.string.pf_themes,
                    R.string.pf_stats, R.string.pf_shield, R.string.pf_csv, R.string.pf_support,
                ).forEach {
                    Text("✓ " + stringResource(it), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 2.dp))
                }
            }

            if (!state.premium) {
                if (offers.isEmpty()) {
                    SectionCard { Text(stringResource(R.string.premium_not_ready), style = MaterialTheme.typography.bodyMedium) }
                } else {
                    offers.forEach { offer ->
                        Button(onClick = { context.findActivity()?.let { billing.launch(it, offer) } }, modifier = Modifier.fillMaxWidth()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(planLabel(offer.plan)) + "  " + offer.price, fontSize = 16.sp)
                                if (offer.basePlanId != null) Text(stringResource(R.string.premium_cancel_anytime), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { billing.restore() }, enabled = !busy) { Text(stringResource(R.string.premium_restore)) }
                if (busy) {
                    HSpace(12.dp)
                    CircularProgressIndicator(Modifier.padding(4.dp))
                }
            }
            Text(stringResource(R.string.premium_restore_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            message?.let { m ->
                Text(if (m.arg != null) stringResource(m.res, m.arg) else stringResource(m.res),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }

            TextButton(onClick = {
                val uri = Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            }) { Text(stringResource(R.string.premium_manage)) }

            if (BuildConfig.DEBUG) {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.dev_title), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.dev_text), style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = state.devPremium, onCheckedChange = { on -> HabitRepository.update { it.copy(devPremium = on) } })
                    }
                }
            }
        }
    }
}

fun planLabel(p: PremiumCatalog.Plan): Int = when (p) {
    PremiumCatalog.Plan.LIFETIME -> R.string.plan_lifetime
    PremiumCatalog.Plan.YEARLY -> R.string.plan_yearly
    PremiumCatalog.Plan.MONTHLY -> R.string.plan_monthly
    PremiumCatalog.Plan.OTHER -> R.string.plan_other
}
