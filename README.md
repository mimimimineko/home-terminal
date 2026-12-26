# Luma

つけっぱなしのタブレットに、時刻・天気・サーバーの監視を出し続ける Android アプリです。スマホの縦画面でも使えます。

![自然の風景](docs/images/nature-day.png)

| | |
|---|---|
| ![夕方](docs/images/nature-evening.png) | ![情報を多く](docs/images/day.png) |
| ![夜](docs/images/night.png) | ![配置を変える](docs/images/editor.png) |

## できること

- 時計、日付、世界時計、カウントダウン、天気(いま・時間ごと・週間・雨)、日の出と日の入り、監視の状態・アラート・グラフ、好きな文字
- Grafana と Zabbix の監視。重大なアラートは画面いっぱいに出し、値が古いときは「正常」と言わず「不明」にします
- 部屋の明るさに合わせた輝度調整と、暗くなったときの消灯
- 12x8 マスの自由な配置。朝・昼・夜ごとに何枚でも画面を作って順番を並び替えられ、8種類の動きで自動的に切り替わります
- テーマ: 標準、白地に黒、黒地に白、自然の風景(12か所の絵が、日付・季節・時間帯・天気で変わります)

## 使い始める

Android 8.0 以降で動きます。画面を軽く触ると「次の画面」「配置を変える」「設定」が出ます。左右に払っても画面が変わります。

「配置を変える」では、「＋ 項目を足す」で項目を選び、つかんで動かします。項目を選ぶと、背景の色や透明を選べます。画面の名前を横へ引くと順番が変わり、切り替わる動きを選ぶとその場で試し見できます。

| 設定 | 用意するもの |
|---|---|
| 天気 | 市区町村の名前で探します。日本の市区町村は端末の中の一覧、海外は Open-Meteo を使います(初期値は東京) |
| Grafana | URL と、権限が Viewer のサービスアカウントのトークン。グラフには Prometheus のデータソース UID と式 |
| Zabbix | URL と API トークン。グラフにはアイテム ID |
| 画面を消す | 端末管理の許可。Android 14 以降は「画面をオンにする」の許可も |
| 再起動後に開く | 「他のアプリの上に重ねて表示」の許可 |

自己証明書のサーバーへは、設定画面に出る証明書の内容を見て「この証明書を信頼する」を押すとつながります。信頼した1枚だけを通し、証明書が変わったときはもう一度尋ねます。

トークンは端末の Keystore にある鍵で暗号化して保存し、画面には戻しません。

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
| テーマ | `LumaTheme` を実装して `Themes.all` |
| 切り替えの動き | `ui/motion/Motions.kt` の `all` |
| 監視サーバーの種類 | `MonitorSource` を実装して `DataRepository.source` |

`targetSdk` は 36 のままにしています。37 にすると、家の中のサーバーへつなぐのに別の実行時許可が必要になります。

## 使っているもの

- 天気データ: [Open-Meteo.com](https://open-meteo.com/)(CC BY 4.0、非商用)
- 市区町村の位置: [Geolonia 住所データ](https://github.com/geolonia/japanese-addresses)(CC BY 4.0)を `tools/municipalities.py` で加工
- 書体: Barlow Semi Condensed、Zen Kaku Gothic New、Zen Maru Gothic、Zen Old Mincho(SIL Open Font License、`third_party/fonts`)
