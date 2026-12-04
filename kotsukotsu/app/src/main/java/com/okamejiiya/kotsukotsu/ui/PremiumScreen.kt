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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.billing.BillingManager
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.FREE_HABIT_LIMIT

/** P7: purchase buttons (Play Billing) and "購入を復元". The test switch only exists in debug builds. */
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
                title = { Text("⭐ プレミアム") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                if (state.premium) {
                    Text("プレミアムは有効です 🎉", style = MaterialTheme.typography.titleLarge)
                    Text("ご購入ありがとうございます。", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("無料版は習慣${FREE_HABIT_LIMIT}個まで", style = MaterialTheme.typography.titleLarge)
                    Text("機能はすべて使えます。プレミアムにすると次のことができます。", style = MaterialTheme.typography.bodyMedium)
                }
                VSpace(8.dp)
                listOf("習慣を無制限に追加", "今後追加するテーマや詳しい統計", "開発の応援").forEach {
                    Text("✓ $it", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 2.dp))
                }
            }

            if (!state.premium) {
                if (offers.isEmpty()) {
                    SectionCard {
                        Text(
                            "いまは購入できません。Google Play で公開され、ストアに商品が登録されると、ここに価格が表示されます。",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    offers.forEach { offer ->
                        Button(
                            onClick = { context.findActivity()?.let { billing.launch(it, offer) } },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${offer.label}  ${offer.price}", fontSize = 16.sp)
                                if (offer.basePlanId != null) Text("いつでも解約できます", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { billing.restore() }, enabled = !busy) { Text("購入を復元") }
                if (busy) {
                    HSpace(12.dp)
                    CircularProgressIndicator(Modifier.padding(4.dp))
                }
            }
            Text(
                "機種変更や再インストールのあとは「購入を復元」を押してください。同じ Google アカウントの購入を確認します。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }

            TextButton(onClick = {
                val uri = Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            }) { Text("定期購入の管理・解約（Google Play）") }

            if (BuildConfig.DEBUG) {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("開発・テスト用", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "デバッグ版だけに出るスイッチです。購入せずにプレミアムの動きを試せます（公開版には出ません）。",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(checked = state.devPremium, onCheckedChange = { on -> HabitRepository.update { it.copy(devPremium = on) } })
                    }
                }
            }
        }
    }
}
