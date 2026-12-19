package moe.cloudy.android.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.contentOrNull
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.CloudyApp

private data class Supporter(val no: Int, val name: String)

/** 感谢墙：每厅一百座，坐满的厅收起来，可以切换着看。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThanksPage(app: CloudyApp, onBack: () -> Unit) {
    val context = LocalContext.current
    val supporters = remember {
        runCatching {
            val text = context.assets.open("supporters.json").bufferedReader().use { it.readText() }
            val root = Json.parseToJsonElement(text).jsonObject
            root["supporters"]?.jsonArray?.mapNotNull { e ->
                val o = e.jsonObject
                val name = o["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (name.isEmpty()) null else Supporter(o["no"]?.jsonPrimitive?.intOrNull ?: 0, name)
            }?.sortedBy { if (it.no > 0) it.no else Int.MAX_VALUE } ?: emptyList()
        }.getOrDefault(emptyList())
    }
    val halls = supporters.chunked(100)
    var hall by remember { mutableStateOf(0) }

    KitPage("感谢墙", onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Text(
                "感谢每一位支持 Cloudy 的朋友。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            if (supporters.isEmpty()) {
                EmptyState("还没有感谢名单")
                return@Column
            }
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                halls.forEachIndexed { i, h ->
                    val start = h.first().no.coerceAtLeast(i * 100 + 1)
                    val end = h.last().no
                    FilterChip(
                        selected = hall == i,
                        onClick = { hall = i },
                        label = { Text("第 ${i + 1} 厅 · $start–$end") },
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                halls.getOrNull(hall).orEmpty().forEach { s ->
                    Text(
                        if (s.no > 0) "${s.no}  ${s.name}" else s.name,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
