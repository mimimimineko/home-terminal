package io.github.mimimimineko.luma.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.data.CheckTarget
import io.github.mimimimineko.luma.model.Place
import io.github.mimimimineko.luma.ui.item.BoardData
import java.io.IOException
import kotlinx.coroutines.launch

@Composable
internal fun WeatherSection(app: LumaApp, data: BoardData) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Place>()) }
    var message by remember { mutableStateOf("") }
    Card("天気と日の出の場所") {
    Text(data.settings.place.name, style = MaterialTheme.typography.headlineSmall)
    data.weather.error?.let { Note("天気を取得できません: $it", error = true) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        OutlinedTextField(query, { query = it }, Modifier.weight(1f), label = { Text("市区町村の名前") }, singleLine = true)
        Button({
            message = "探しています"
            scope.launch {
                try {
                    results = app.places.search(query)
                    message = if (results.isEmpty()) "見つかりません。「横浜市」のように短い名前で試してください" else ""
                } catch (e: IOException) {
                    message = e.message.orEmpty()
                }
            }
        }, enabled = query.isNotBlank()) { Text("探す") }
    }
    if (message.isNotEmpty()) Note(message)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (place in results) OutlinedButton({
            app.updateSettings { it.copy(place = place) }
            results = emptyList()
            query = ""
        }) { Text(place.name) }
    }
    CheckButton("天気が届くか確かめる") { app.data.check(CheckTarget.Weather, data.settings) }
    Note("天気データ: Open-Meteo.com（CC BY 4.0）。市区町村の位置: Geolonia 住所データ（CC BY 4.0）を加工")
    }
}
