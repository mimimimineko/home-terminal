# Luma

つけっぱなしのタブレットに、時刻・天気・サーバーの監視を出し続ける Android アプリです。スマホの縦画面でも使えます。

![自然の風景](docs/images/nature-day.png)

| | |
|---|---|
| ![夕方](docs/images/nature-evening.png) | ![情報を多く](docs/images/day.png) |
| ![アラートのL字](docs/images/alert-frame.png) | ![アラートのバナー](docs/images/alert-banner.png) |
| ![夜](docs/images/night.png) | ![配置を変える](docs/images/editor.png) |

使い方は[マニュアル](docs/MANUAL.md)にあります。アプリは[最新版のページ](https://github.com/mimimimineko/home-terminal/releases/latest)から入れられます。

## できること

- 時計、日付、世界時計、カウントダウン、天気(いま・時間ごと・週間・雨)、日の出と日の入り、監視の状態・アラート・グラフ、好きな文字
- Grafana と Zabbix の監視。重大なアラートは画面いっぱいに出し、値が古いときは「正常」と言わず「不明」にします
- アラートの知らせ方は、重大と警告のそれぞれで、全画面、L字、バナー、流れるテロップから選べます。画面のふちの点滅も組み合わせられます。全画面のほかは、いつもの画面を縮めて出すので表示が隠れません
- 監視は、Zabbix と Grafana のどちらを優先するかを選べます
- 電車の運行状況と、その情報が作られた時刻。都営の路線は何も用意しなくても使え、JR東日本や私鉄などはトークンを入れると選べます
- 電車の枠ごとに、出す路線、見せ方(一覧、ページを送る、1路線ずつ)、路線カラー(左の帯、記号の札、路線名の文字、行の背景)を選べます。よく使う路線は設定のリストにまとめ、リストにない路線も枠に足せます
- 路線記号の札は会社ごとに形を描き分けます。形は会社ごとに選べ、端末の画像を札にすることもできます(画像は端末の中だけで使います)
- スマホの目覚まし [WakeClock](https://github.com/mimimimineko/WakeClock) との連携。鳴る前に画面が朝焼けになり、スマホといっしょに鳴って、Luma の画面でも止められます
- 部屋の明るさに合わせた輝度調整と、暗くなったときの消灯
- 12x8 マスの自由な配置。何枚でも画面を作って順番を並び替えられ、9種類の動きで自動的に切り替わります。「流れて並び替わる」では、続けて出る項目が大きさを変えながら次の配置へ動きます
- 1日中同じ配置にも、朝・昼・夜で分けることもできます。ある時間帯の配置を、ほかの時間帯へ上書きできます
- 1つの枠に複数の項目を入れて、枠の中身だけを順に入れ替えることもできます
- テーマ: 標準、白地に黒、黒地に白、自然の風景(12か所の絵が、日付・季節・時間帯・天気で変わります)

## 使い始める

Android 8.0 以降で動きます。画面を軽く触ると「次の画面」「配置を変える」「設定」が出ます。左右に払っても画面が変わります。

「配置を変える」では、「＋ 項目を足す」で項目を選び、つかんで動かします。四隅と四辺のどこを引いても大きさが変わります。項目を選ぶと、背景の色や透明を選べます。画面の名前を横へ引くと順番が変わり、切り替わる動きを選ぶとその場で試し見できます。項目を選んで「＋ 順に見せる」を押すと、同じ枠で入れ替わる項目を足せます。

| 設定 | 用意するもの |
|---|---|
| 天気 | 市区町村の名前で探します。日本の市区町村は端末の中の一覧、海外は Open-Meteo を使います(初期値は東京) |
| Grafana | URL と、権限が Viewer のサービスアカウントのトークン。グラフには Prometheus のデータソース UID と式 |
| Zabbix | URL と API トークン。グラフにはアイテム ID |
| 電車の運行状況 | 都営はなし。ほかは[公共交通オープンデータセンター](https://developer.odpt.org/)のアクセストークン。JR東日本や私鉄の一部は「公共交通オープンデータチャレンジ2026」のトークン、東京メトロなどは通常のトークン |
| スマホの目覚まし | スマホの WakeClock。Luma の設定で「スマホとつなぐ」を押し、出た番号を WakeClock の「Lumaとつなぐ」に入れます |
| 画面を消す | 端末管理の許可。Android 14 以降は「画面をオンにする」の許可も |
| 再起動後に開く、ほかのアプリの上に朝の画面を出す | 「他のアプリの上に重ねて表示」の許可 |

自己証明書のサーバーへは、設定画面に出る証明書の内容を見て「この証明書を信頼する」を押すとつながります。信頼した1枚だけを通し、証明書が変わったときはもう一度尋ねます。

トークンや URL が正しいかは、設定の「接続の確認」でまとめて確かめられます。

トークンは端末の Keystore にある鍵で暗号化して保存し、画面には戻しません。

### スマホとの連携

スマホと Luma は家の Wi-Fi の中だけで話し、外のサーバーは使いません。スマホは、Luma につながらなくても必ず鳴ります。消灯中でも朝の画面は出ます。画面を消す設定で使うときは、端末を充電器につないでおいてください。

通信は暗号化していない http です。つなぐときに決めたトークンを持つスマホからの知らせだけを受け取ります。約束ごとは `link/Protocol.kt` にあります。

JR東日本などの運行状況は、チャレンジの期間(2027年3月12日まで)のあと、使えなくなることがあります。

### 消灯の代わりの動き

| 端末の事情 | 動き |
|---|---|
| 照度センサーがない | 明るさは固定。決まった時刻に消灯 |
| 画面を消すとセンサーが止まる | 自動で見つけて、以後は真っ黒な画面にする |
| 消した画面を点け直せない、許可がない | 真っ黒な画面にする |

## 開発

JDK 17 以降と Android SDK 37.1 が必要です。

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

テストは主な画面の絵を `app/build/screens` に残します。`app/debug.keystore` は、どこで作った APK でも上書き更新できるようにするための開発用の鍵で、公開配布には使いません。

### 増やし方

| 増やすもの | 場所 |
|---|---|
| 項目 | `ui/item/ItemKinds.kt` の `all` |
| 朝の景色と音 | `ui/morning/Scenes.kt` と `link/RingPlayer.kt`。名前は WakeClock とそろえる |
| 電車の会社 | `data/Trains.kt` の `TrainOperator` |
| 路線の記号と色の初期値 | `data/LineMarks.kt` |
| 路線記号の札の形 | `data/LineShape.kt` と `ui/item/LineBadge.kt` |
| 項目ごとの選択肢 | `ui/item/ItemKinds.kt` の `ItemOption` |
| 設定のページ | `ui/settings/SettingsScreen.kt` の `SettingsPage` |
| テーマ | `LumaTheme` を実装して `Themes.all` |
| 切り替えの動き | `ui/motion/Motions.kt` の `all` |
| アラートを出す形 | `model/Settings.kt` の `AlertShape` と `ui/AlertFrame.kt` |
| 監視サーバーの種類 | `MonitorSource` を実装して `DataRepository.source` |

`targetSdk` は 36 のままにしています。37 にすると、家の中のサーバーへつなぐのに別の実行時許可が必要になります。

## 使っているもの

- 天気データ: [Open-Meteo.com](https://open-meteo.com/)(CC BY 4.0、非商用)
- 運行状況: [公共交通オープンデータセンター](https://www.odpt.org/)。正確さや完全さは保証されません。表示の内容を交通事業者へ直接問い合わせないでください。問い合わせ先は [Issues](https://github.com/mimimimineko/home-terminal/issues) です
- 都営の運行状況: 東京都交通局、[運行情報](https://ckan.odpt.org/dataset/r_train_status-toei)([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.ja))。見出しを付けて表示
- 市区町村の位置: [Geolonia 住所データ](https://github.com/geolonia/japanese-addresses)(CC BY 4.0)を `tools/municipalities.py` で加工
- 書体: Barlow Semi Condensed、Zen Kaku Gothic New、Zen Maru Gothic、Zen Old Mincho(SIL Open Font License、`third_party/fonts`)。Zen の3書体は、秒が進んでも文字が動かないように、数字の幅を `tools/tabular_digits.py` でそろえています
- 路線カラーと記号: 見分けるための目安で、鉄道会社の公式の図柄は使っていません。都営は東京都交通局のデータの色、ほかは近い色です
