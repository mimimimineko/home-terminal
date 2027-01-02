package io.github.mimimimineko.luma.ui.settings

import io.github.mimimimineko.luma.model.WeatherSource
import io.github.mimimimineko.luma.model.WeatherChoice
import io.github.mimimimineko.luma.data.YahooRain
import io.github.mimimimineko.luma.data.JmaWeather
import io.github.mimimimineko.luma.data.JmaOffice
import io.github.mimimimineko.luma.data.JmaForecast
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.produceState
import androidx.compose.material3.Surface
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
    PlaceCard(app, data)
    SourceCard(app, data)
    YahooCard(app, data)
}

@Composable
private fun PlaceCard(app: LumaApp, data: BoardData) = Card("場所") {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Place>()) }
    var message by remember { mutableStateOf("") }
    Text(data.settings.place.name, style = MaterialTheme.typography.headlineSmall)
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
    Buttons {
        for (place in results) OutlinedButton({
            // 場所を変えたら、予報の区域も選び直しになる。
            app.updateSettings { it.copy(place = place, weather = it.weather.copy(office = "", area = "", station = "")) }
            results = emptyList()
            query = ""
        }) { Text(place.name) }
    }
    Note("天気と、日の出・日の入りに使います。市区町村の位置: Geolonia 住所データ（CC BY 4.0）を加工")
}

@Composable
private fun SourceCard(app: LumaApp, data: BoardData) = Card("天気の情報源") {
    val choice = data.settings.weather
    fun change(f: (WeatherChoice) -> WeatherChoice) = app.updateSettings { it.copy(weather = f(it.weather)) }
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
        SourceRow("気象庁", "天気予報と週間予報に、気象庁の発表をそのまま使います。日本の中だけ。鍵はいりません。", choice.source == WeatherSource.JMA) { change { it.copy(source = WeatherSource.JMA) } }
        SourceRow("Open-Meteo", "世界の気象機関の計算をもとにした予報です。海外の場所でも使えます。鍵はいりません。", choice.source == WeatherSource.OPEN_METEO) { change { it.copy(source = WeatherSource.OPEN_METEO) } }
    }
    data.weather.error?.let { Note("天気を取得できません: $it", error = true) }
    if (choice.source == WeatherSource.JMA) JmaDetail(app, data, choice, ::change)
    CheckButton("天気が届くか確かめる") { app.data.check(CheckTarget.Weather, data.settings) }
    if (choice.source == WeatherSource.JMA) Note(
        "気象庁から: 天気、最高と最低の気温、降水確率、3時間ごとの天気。\n" +
            "気象庁の予報にない、いまの気温、1時間ごとの気温、湿度、風、気圧、紫外線、雨量は、Open-Meteoで補います。発表のない日や時間もOpen-Meteoの値です。\n" +
            "出典: 気象庁ホームページ（https://www.jma.go.jp/）の気象庁防災情報XMLを加工。天気データ: Open-Meteo.com（CC BY 4.0）",
    ) else Note("天気データ: Open-Meteo.com（CC BY 4.0）")
}

/** どの区域の予報か。場所から決めた区域が違うこともあるので、いつも見せて、選び直せるようにする。 */
@Composable
private fun JmaDetail(app: LumaApp, data: BoardData, choice: WeatherChoice, change: ((WeatherChoice) -> WeatherChoice) -> Unit) {
    val place = data.settings.place
    val offices by produceState(emptyList<JmaOffice>(), place) { value = app.places.prefecture(place)?.let(JmaWeather::offices).orEmpty() }
    val official = data.weather.value?.official ?: return Note("予報を読んでいます。")
    if (offices.isNotEmpty()) Choice("予報を出しているところ", offices.map { it.code to it.name }, official.office.code) { v -> change { it.copy(office = v, area = "", station = "") } }
    if (official.areas.size > 1) Choice("予報の区域（${place.name}に近いものを選んであります。違うときは選び直してください）", official.areas.map { it.code to it.name }, official.area(choice.area)?.code) { v -> change { it.copy(area = v.orEmpty()) } }
    else official.areas.firstOrNull()?.let { Note("予報の区域: ${it.name}") }
    if (official.stations.size > 1) Choice("最高と最低の気温の地点", official.stations.map { it.code to it.name }, official.station(choice.station)?.code) { v -> change { it.copy(station = v.orEmpty()) } }
    official.at?.let { at -> Note("気象庁の発表 " + at.atZone(JmaForecast.TOKYO).let { "%d月%d日 %d:%02d".format(it.monthValue, it.dayOfMonth, it.hour, it.minute) }) }
}

@Composable
private fun SourceRow(name: String, note: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick), MaterialTheme.shapes.medium,
        if (selected) colors.surface else Color.White, border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.surfaceContainerHighest),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            RadioButton(selected, null)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Note(note)
            }
        }
    }
}

/** これから1時間の雨。全部の天気は出せないので、情報源とは別に、足すかどうかを選ぶ。 */
@Composable
private fun YahooCard(app: LumaApp, data: BoardData) {
    val on = data.settings.weather.yahoo
    var id by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(!app.secrets.token(YahooRain.SECRET).isNullOrBlank()) }
    fun save(value: String) {
        app.secrets.setToken(YahooRain.SECRET, value)
        saved = value.isNotBlank()
        id = ""
        app.updateSettings { it.copy(weather = it.weather.copy(yahoo = value.isNotBlank())) }
        app.data.tokensChanged()
    }
    Fold("これから1時間の雨（Yahoo! JAPAN）", if (!saved) "使っていません" else if (on) "使っています" else "止めています") {
        Note("「雨の予報」の「ことば」で、「15分ほどで雨」のように分の細かさで出せるようになります。Yahoo!デベロッパーネットワークで、自分の Client ID を無料で作って入れてください。1時間より先の予報や気温は、Yahoo!からは受け取れません。")
        if (saved) {
            Toggle("雨の予報に使う", on) { v -> app.updateSettings { it.copy(weather = it.weather.copy(yahoo = v)) } }
            CheckButton("雨の情報が届くか確かめる") { app.data.check(CheckTarget.Rain, data.settings) }
        }
        OutlinedTextField(id, { id = it }, Modifier.fillMaxWidth(), label = { Text(if (saved) "Client ID（保存済み。変えるときだけ入力）" else "Client ID") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        Buttons {
            Button({ save(id.trim()) }, enabled = id.isNotBlank()) { Text("保存して使う") }
            if (saved) OutlinedButton({ save("") }) { Text("Client IDを消す") }
        }
        Note("${YahooRain.CREDIT}（${YahooRain.CREDIT_URL}）")
    }
}
