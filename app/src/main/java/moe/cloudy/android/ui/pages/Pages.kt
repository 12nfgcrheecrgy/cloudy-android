package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** A page that exists but whose feature lands in a later milestone. */
@Composable
fun PlaceholderPage(title: String, plan: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(
            plan,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
fun HomePage() {
    PlaceholderPage("首页", "台历：每日推荐、风格推荐、私人雷达、私人 FM（M3）")
}

@Composable
fun DiscoveryPage() {
    PlaceholderPage("发现", "推荐歌单、排行榜（M2）")
}

@Composable
fun SearchPage() {
    PlaceholderPage("搜索", "单曲、歌手、专辑、歌单、播客，输入时给出建议（M2）")
}
