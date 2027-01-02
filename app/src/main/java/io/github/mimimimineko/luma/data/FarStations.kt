package io.github.mimimimineko.luma.data

/**
 * 乗り入れ先の終着駅の控え。窓口に名前や駅番号がない会社と、その会社のトークンをまだ入れていないときに使う。
 * 名前と番号は各社が公開しているもの。提供されたデータの写しではない。
 */
object FarStations {
    data class Far(val name: String, val code: String)

    /** 1行に1路線。「会社.路線 記号」のあとに「データでの名前:日本語の名前:番号」が並ぶ。 */
    private const val TABLE = """
TokyoMetro.Ginza G Shibuya:渋谷:01 TameikeSanno:溜池山王:06 Ueno:上野:16 Asakusa:浅草:19
TokyoMetro.Marunouchi M Ogikubo:荻窪:01 NakanoSakaue:中野坂上:06 Shinjuku:新宿:08 Ginza:銀座:16 Myogadani:茗荷谷:23 Ikebukuro:池袋:25
TokyoMetro.Hibiya H NakaMeguro:中目黒:01 Roppongi:六本木:04 Kasumigaseki:霞ケ関:07 Hatchobori:八丁堀:12 MinamiSenju:南千住:21 KitaSenju:北千住:22
TokyoMetro.Tozai T Nakano:中野:01 Takadanobaba:高田馬場:03 Kudanshita:九段下:07 Toyocho:東陽町:14 Kasai:葛西:17 Urayasu:浦安:18 Myoden:妙典:21 NishiFunabashi:西船橋:23
TokyoMetro.Chiyoda C YoyogiUehara:代々木上原:01 MeijiJingumae:明治神宮前:03 Kasumigaseki:霞ケ関:08 Yushima:湯島:13 KitaSenju:北千住:18 Ayase:綾瀬:19 KitaAyase:北綾瀬:20
TokyoMetro.Yurakucho Y Wakoshi:和光市:01 KotakeMukaihara:小竹向原:06 Ikebukuro:池袋:09 Ichigaya:市ケ谷:14 Yurakucho:有楽町:18 Toyosu:豊洲:22 ShinKiba:新木場:24
TokyoMetro.Hanzomon Z Shibuya:渋谷:01 Hanzomon:半蔵門:05 KiyosumiShirakawa:清澄白河:11 Sumiyoshi:住吉:12 Oshiage:押上:14
TokyoMetro.Namboku N Meguro:目黒:01 ShirokaneTakanawa:白金高輪:03 Komagome:駒込:14 OjiKamiya:王子神谷:17 AkabaneIwabuchi:赤羽岩淵:19
TokyoMetro.Fukutoshin F Wakoshi:和光市:01 KotakeMukaihara:小竹向原:06 Ikebukuro:池袋:09 ShinjukuSanchome:新宿三丁目:13 Shibuya:渋谷:16
Tobu.Tojo TJ Ikebukuro:池袋:01 Wakoshi:和光市:11 Shiki:志木:14 Kawagoe:川越:21 Kawagoeshi:川越市:22 Kasumigaseki:霞ヶ関:23 Sakado:坂戸:26 ShinrinKoen:森林公園:30 Ogawamachi:小川町:33
Tobu.TobuSkytree TS Asakusa:浅草:01 Oshiage:押上:03 Hikifune:曳舟:04 KitaSenju:北千住:09 NishiArai:西新井:13 Takenotsuka:竹ノ塚:14 Soka:草加:16 ShinKoshigaya:新越谷:20 Koshigaya:越谷:21 KitaKoshigaya:北越谷:22 Sengendai:せんげん台:24 Kasukabe:春日部:27 KitaKasukabe:北春日部:28 TobuDobutsuKoen:東武動物公園:30
Tobu.Isesaki TI Kuki:久喜:02 Hanyu:羽生:07 Tatebayashi:館林:10 Ota:太田:18 Isesaki:伊勢崎:25
Tobu.Nikko TN MinamiKurihashi:南栗橋:03
Seibu.Ikebukuro SI Ikebukuro:池袋:01 Nerima:練馬:06 ShakujiiKoen:石神井公園:10 OizumiGakuen:大泉学園:11 Hoya:保谷:12 Hibarigaoka:ひばりヶ丘:13 Kiyose:清瀬:15 Tokorozawa:所沢:17 NishiTokorozawa:西所沢:18 Kotesashi:小手指:19 Irumashi:入間市:23 Hanno:飯能:26
Seibu.Toshima SI Toshimaen:豊島園:39
Seibu.Sayama SI SeibuKyujoMae:西武球場前:41
Seibu.SeibuYurakucho SI Nerima:練馬:06 KotakeMukaihara:小竹向原:38
Keisei.Main KS KeiseiUeno:京成上野:01 Aoto:青砥:09 KeiseiTakasago:京成高砂:10 KeiseiYawata:京成八幡:16 KeiseiFunabashi:京成船橋:22 KeiseiTsudanuma:京成津田沼:26 Yachiyodai:八千代台:29 KeiseiSakura:京成佐倉:35 Sogosando:宗吾参道:38 KeiseiNarita:京成成田:40 NaritaAirportTerminal2and3:空港第2ビル:41 NaritaAirportTerminal1:成田空港:42
Keisei.Oshiage KS Oshiage:押上:45 Aoto:青砥:09
Keisei.NaritaSkyAccess KS NaritaAirportTerminal1:成田空港:42 NaritaAirportTerminal2and3:空港第2ビル:41
Hokuso.Hokuso HS InzaiMakinohara:印西牧の原:13 ImbaNihonIdai:印旛日本医大:14
Shibayama.Shibayama SR ShibayamaChiyoda:芝山千代田:01
Keikyu.Main KK Shinagawa:品川:01 KeikyuKamata:京急蒲田:11 KanagawaShimmachi:神奈川新町:34 KanazawaBunko:金沢文庫:49 KanazawaHakkei:金沢八景:50 Uraga:浦賀:64
Keikyu.Airport KK HanedaAirportTerminal3:羽田空港第3ターミナル:16 HanedaAirportTerminal1and2:羽田空港:17
Keikyu.Zushi KK ZushiHayama:逗子・葉山:53
Keikyu.Kurihama KK KeikyuKurihama:京急久里浜:67 Miurakaigan:三浦海岸:71 Misakiguchi:三崎口:72
Keio.KeioNew KO Sasazuka:笹塚:04
Keio.Keio KO Sasazuka:笹塚:04 Chofu:調布:18
Keio.Sagamihara KO Wakabadai:若葉台:39 KeioNagayama:京王永山:40 KeioTamaCenter:京王多摩センター:41 KeioHorinouchi:京王堀之内:42 Hashimoto:橋本:45
Keio.Takao KO Takaosanguchi:高尾山口:53
Odakyu.Odawara OH YoyogiUehara:代々木上原:05 SeijogakuenMae:成城学園前:14 Noborito:登戸:18 MukogaokaYuen:向ヶ丘遊園:19 ShinYurigaoka:新百合ヶ丘:23 Machida:町田:27 SagamiOno:相模大野:28 Ebina:海老名:32 HonAtsugi:本厚木:34 Isehara:伊勢原:36 ShinMatsuda:新松田:41 Odawara:小田原:47
Odakyu.Tama OT OdakyuTamaCenter:小田急多摩センター:06 Karakida:唐木田:07
Sotetsu.Main SO Nishiya:西谷:08 Yamato:大和:14 Sagamino:さがみ野:16 Ebina:海老名:18
Sotetsu.Izumino SO Yumegaoka:ゆめが丘:36 Shonandai:湘南台:37
Sotetsu.SotetsuShinYokohama SO Nishiya:西谷:08 HazawaYokohamaKokudai:羽沢横浜国大:51 ShinYokohama:新横浜:52
Tokyu.Toyoko TY MusashiKosugi:武蔵小杉:11 Motosumiyoshi:元住吉:12 Hiyoshi:日吉:13 Kikuna:菊名:16
Tokyu.Meguro MG Meguro:目黒:01 MusashiKosugi:武蔵小杉:11 Hiyoshi:日吉:13
Tokyu.TokyuShinYokohama SH ShinYokohama:新横浜:01 ShinTsunashima:新綱島:02 Hiyoshi:日吉:03
Tokyu.DenEnToshi DT Shibuya:渋谷:01 Saginuma:鷺沼:14 Nagatsuta:長津田:22 ChuoRinkan:中央林間:27
Minatomirai.Minatomirai MM MotomachiChukagai:元町・中華街:06
SaitamaRailway.SaitamaRailway SR AkabaneIwabuchi:赤羽岩淵:19 Hatogaya:鳩ヶ谷:22 UrawaMisono:浦和美園:26
ToyoRapid.ToyoRapid TR NishiFunabashi:西船橋:01 YachiyoMidorigaoka:八千代緑が丘:06 ToyoKatsutadai:東葉勝田台:09
JR-East.JobanLocal JL Ayase:綾瀬:19 Matsudo:松戸:22 Kashiwa:柏:28 Abiko:我孫子:30 Toride:取手:32
JR-East.ChuoSobuLocal JB Mitaka:三鷹:01 Nakano:中野:07 NishiFunabashi:西船橋:30 Tsudanuma:津田沼:33
JR-East.SaikyoKawagoe JA Osaki:大崎:08 Shinjuku:新宿:11 Ikebukuro:池袋:12 Akabane:赤羽:15 MusashiUrawa:武蔵浦和:21 Omiya:大宮:26 Kawagoe:川越:
TWR.Rinkai R ShinKiba:新木場:01 TokyoTeleport:東京テレポート:04
"""

    private val exact = mutableMapOf<String, Far>()
    /** 路線の書き方が変わっても見つけられるよう、会社と駅だけでも引けるようにする。番号が違う駅は、先に書いたもの。 */
    private val loose = mutableMapOf<String, Far>()

    init {
        for (line in TABLE.trim().lines()) {
            val words = line.split(' ')
            val (operator, railway) = words[0].split('.')
            for (word in words.drop(2)) {
                val (id, name, number) = word.split(':')
                val far = Far(name, if (number.isEmpty()) "" else words[1] + number)
                exact[key("$operator.$railway.$id")] = far
                loose.putIfAbsent(key("$operator.$id"), far)
            }
        }
    }

    private fun key(id: String) = id.lowercase().filter { it != '-' && it != '_' }

    /** [id] は「odpt.Station:会社.路線.駅」。 */
    fun of(id: String): Far? {
        val parts = id.substringAfter(':').split('.')
        if (parts.size < 2) return null
        return exact[key(parts.joinToString("."))] ?: loose[key("${parts.first()}.${parts.last()}")]
    }
}
