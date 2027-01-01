package io.github.mimimimineko.luma.data

/**
 * おまかせのことば。1行に1つで、「話題 | 条件 | ことば」の順。条件は空白で区切り、すべて合うときだけ出る。
 * 条件の名前は [Phrases] の tags にある。{temp} などは、そのときの値に置きかわる。
 * 天気にふれることばには、必ず天気の条件か値を付ける。付けないと、雨の日に「いい天気」と出てしまう。
 */
object PhraseBook {
    private const val FEW = """
hello | morning | おはよう
hello | morning | よい朝を
hello | morning work | いってらっしゃい
hello | morning rest | ゆっくり朝を
hello | noon | こんにちは
hello | noon | お昼ですよ
hello | noon | ひと休み
hello | afternoon | おやつの時間
hello | afternoon | もうひと息
hello | evening | おかえり
hello | evening | おつかれさま
hello | evening | 夕ごはん何？
hello | night | こんばんは
hello | night | のんびり
hello | night | おつかれさま
hello | late | おやすみ
hello | late | よい夢を
hello | mon work | 月曜日、始動
hello | wed work | 週のまんなか
hello | fri work | 花金です
hello | rest | よい休日を
hello | eve evening | 明日はお休み
hello | holiday | {holiday}
season | m1 | 冬晴れの月
season | m2 | 梅のころ
season | m3 | 春はすぐ
season | m4 | 桜のころ
season | m5 | 新緑の月
season | m6 | あじさいの月
season | m7 | 夏が来た
season | m8 | 夏まっさかり
season | m9 | 月見のころ
season | m10 | 実りの秋
season | m11 | 紅葉のころ
season | m12 | 師走です
season | winter | 冬ごもり
season | spring | 春うらら
season | summer | 夏の色
season | autumn | 秋深まる
sky | sunny morning | 晴れの朝
sky | sunny noon | 青空です
sky | sunny afternoon | いい天気
sky | sunny night | 星が見えそう
sky | sunny late | 静かな夜
sky | partly | 雲とおひさま
sky | cloudy | くもり空
sky | fog | 霧の中
sky | rain | 雨の音
sky | rain | 傘を忘れずに
sky | snow | 雪です
sky | snow | 足もと注意
sky | thunder | 雷に注意
sky | later | 傘を持って
sky | hot | 水分補給を
sky | cold | あたたかく
sky | windy | 風が強め
sky | {temp}度です
hello | d0101 | 謹賀新年
hello | d0102 | 初夢は見た？
hello | d0103 | 三が日
hello | d0214 | バレンタイン
hello | d0303 | ひなまつり
hello | d0707 | 七夕です
hello | d1031 | ハロウィン
hello | d1224 | 聖なる夜
hello | d1225 | クリスマス
hello | d1231 | 大みそか
"""

    private const val ONE = """
hello | morning | 今日もいい日になりますように
hello | morning | まずは深呼吸をひとつ
hello | morning work | 忘れものはありませんか
hello | morning work | 気をつけていってらっしゃい
hello | morning rest | 急がなくていい朝です
hello | noon | お昼ごはんは食べましたか
hello | noon | 午後もほどほどに
hello | afternoon | お茶でもいかがですか
hello | afternoon | 肩の力を抜いてみましょう
hello | evening | 今日もおつかれさまでした
hello | evening | おかえりなさい
hello | evening | 夕ごはんのいい時間です
hello | night | あとはのんびりしましょう
hello | night | 今日いちばんよかったことは？
hello | night | お風呂であたたまりましょう
hello | late | そろそろ目を休めませんか
hello | late | 静かな時間です
hello | mon work morning | 一週間、ゆるりと始めましょう
hello | tue work | 火曜日、調子はいかがですか
hello | wed work | 週のまんなか、もう少し
hello | thu work | あと少しで週末です
hello | fri work evening | 一週間おつかれさまでした
hello | sat | 土曜日、何をしましょうか
hello | sun | 日曜日はゆったりと
hello | eve evening | 明日はお休み、夜ふかしもいいかも
hello | lastrest evening | 明日の用意はできましたか
hello | holiday | 今日は{holiday}です
season | m1 | 新しい年も、どうぞよろしく
season | m2 | 日が少しずつのびています
season | m3 | 春の気配がしてきました
season | m4 | 新しいことを始めたくなる季節
season | m5 | 若葉がまぶしい季節です
season | m6 | あじさいが見ごろの季節です
season | m7 | 夏の計画は決まりましたか
season | m8 | 冷たいものがおいしい季節
season | m9 | 虫の声が聞こえるころです
season | m10 | 本を開きたくなる秋の日
season | m11 | 落ち葉の道を歩きたくなります
season | m12 | 今年もあと少しです
season | winter | 湯気のうれしい季節です
season | spring | 花を見に出かけたくなります
season | summer | 夕涼みの気持ちいい季節
season | autumn | おいしいものの多い季節です
season | winter evening | お鍋の恋しい夜です
season | autumn night | 月を見上げてみませんか
season | summer night | 風鈴の似合う夜です
sky | sunny morning | 気持ちのいい青空です
sky | sunny morning dry | 洗濯びよりになりそう
sky | sunny noon | 少し外を歩きませんか
sky | sunny afternoon | 日なたが気持ちよさそう
sky | sunny evening | きれいな夕空かもしれません
sky | sunny night | 星を探してみませんか
sky | partly | 雲の形をながめる日
sky | cloudy | おだやかなくもり空です
sky | cloudy dry | くもりでも雨の心配はなさそう
sky | fog | 霧が出ています。足もとに注意
sky | rain | 雨の日は家でゆっくり
sky | rain morning | 傘を忘れずにいってらっしゃい
sky | rain night | 雨の音を聞きながら
sky | snow | 雪です。足もとにお気をつけて
sky | thunder | 雷のあいだは家の中で
sky | later | {rain}になりそうです
sky | later morning | 帰りの傘も忘れずに
sky | dry morning | 傘は持たなくてよさそう
sky | hot | こまめに水分をとりましょう
sky | cold | あたたかくしてお過ごしください
sky | cold morning | 手ぶくろがあるといい朝です
sky | windy | 風が強いのでお気をつけて
sky | dryair | 空気が乾いています。加湿を
sky | gap | 朝晩の冷えにご注意を
sky | | いまの気温は{temp}度です
sky | morning | 今日の最高は{high}度です
sky | night | 明日は{tomorrow}
hello | d0101 | あけましておめでとうございます
hello | d0107 | 七草がゆの日です
hello | d0203 | そろそろ節分、春が近づきます
hello | d0214 | 甘いものをひとつ、いかがですか
hello | d0303 | 今日はひなまつりです
hello | d0505 | こどもの日、柏もちはいかが
hello | d0707 | 短冊に何を書きますか
hello | d1031 | お菓子の用意はできましたか
hello | d1224 | すてきなイブを
hello | d1225 | メリークリスマス
hello | d1231 | よいお年をお迎えください
"""

    private const val SHORT = """
hello | morning | おはようございます。今日も自分のペースで始めましょう。
hello | morning work | いってらっしゃい。鍵とお財布、スマホは持ちましたか。
hello | morning rest | お休みの朝です。いつもより少しゆっくりどうぞ。
hello | noon | そろそろお昼です。画面から目を離して、ひと休みしましょう。
hello | afternoon | 午後のひととき。あたたかい飲みもので一息つきませんか。
hello | afternoon work | あと少し。無理をせず、できるところからで大丈夫です。
hello | evening | おかえりなさい。今日も一日、おつかれさまでした。
hello | evening rest | お休みの夕方です。夜は何をして過ごしましょうか。
hello | night | 今日できたことを、ひとつ思い出してみましょう。
hello | night | あとは自分の時間。好きなことをしてお過ごしください。
hello | late | 夜も更けました。あたたかくして、ゆっくりお休みください。
hello | eve evening | 明日はお休みです。今夜は少しだけ夜ふかしもいいですね。
hello | lastrest night | 明日からまた一週間。早めに休むと朝が楽になります。
hello | fri work evening | 一週間おつかれさまでした。よい週末をお過ごしください。
hello | holiday morning | 今日は{holiday}です。よい休日をお過ごしください。
season | m1 | 寒さの中にも、日ざしが少しずつ明るくなってきます。
season | m2 | 梅の花がほころぶころ。春はもうすぐそこです。
season | m3 | 風がやわらかくなってきました。つぼみを探してみませんか。
season | m4 | 花の便りが届く季節。いつもと違う道を歩くのもいいですね。
season | m5 | 新緑の気持ちいい季節。窓を開けて風を入れましょう。
season | m6 | しっとりした季節。あじさいの色の移り変わりが楽しみです。
season | m7 | 夏本番はもうすぐ。暑さに体を慣らしていきましょう。
season | m8 | 夏まっさかり。すいかやかき氷のおいしい季節です。
season | m9 | 夕暮れが少しずつ早くなり、虫の声が聞こえてきます。
season | m10 | 空の高い季節。散歩や読書にちょうどいい気候です。
season | m11 | 木々が色づくころ。落ち葉の音も楽しんでみませんか。
season | m12 | 今年も残りわずか。やり残したことを、ひとつだけ選びましょう。
season | winter evening | 日が落ちるのが早い季節です。今日の日の入りは{set}です。
season | spring evening | 日が長くなってきました。今日の日の入りは{set}です。
season | summer evening | 今日の日の入りは{set}。夕方の風を感じてみませんか。
season | autumn evening | 秋の日はつるべ落とし。今日の日の入りは{set}です。
sky | sunny morning dry | 気持ちよく晴れています。洗濯ものがよく乾きそうです。
sky | sunny noon | 外はいい天気。お昼のついでに少し歩いてみませんか。
sky | sunny afternoon | 青空が広がっています。窓を開けて空気を入れかえましょう。
sky | sunny night | 空が晴れています。寝る前に星をひとつ探してみませんか。
sky | partly | 雲のあいだから光がさしています。空をながめてみましょう。
sky | cloudy dry | くもり空ですが、雨の心配はなさそうです。
sky | fog | 霧が出ています。外に出るときは足もとと車に気をつけて。
sky | rain | {rain}の予報です。雨の音を聞きながらゆっくりどうぞ。
sky | rain morning | 雨の朝です。傘を持って、少し早めに出ましょう。
sky | snow | 雪が降っています。歩くときは小さな歩幅でゆっくりと。
sky | thunder | 雷雨になっています。外に出るのは少し待ちましょう。
sky | later | {rain}になりそうです。出かけるなら傘を忘れずに。
sky | hot | いま{temp}度。のどが渇く前に水分をとりましょう。
sky | cold | いま{temp}度。首もとをあたためると体が楽になります。
sky | windy | 風が強く吹いています。ベランダのものを見ておきましょう。
sky | dryair | 空気が乾いています。水を飲んで、加湿も忘れずに。
sky | gap | 最高{high}度、最低{low}度。羽織るものがあると安心です。
sky | morning | 今日の最高は{high}度。服装の目安は、{clothes}です。
sky | night | 明日は{tomorrow}の予報です。
hello | d0101 | あけましておめでとうございます。よい一年になりますように。
hello | d1224 | クリスマスイブです。あたたかい夜をお過ごしください。
hello | d1231 | 今年もありがとうございました。よいお年をお迎えください。
"""

    private const val LONG = """
hello | morning | おはようございます。{date}、{weekday}の朝です。
hello | morning work | おはようございます。{weekday}が始まります。深呼吸をしてから出かけましょう。
hello | morning rest | おはようございます。今日はお休み。朝ごはんをゆっくり楽しめますね。
hello | noon | こんにちは。{date}のお昼です。少し手を止めて休みましょう。
hello | noon | こんにちは。お昼ごはんは決まりましたか。
hello | afternoon | 午後になりました。お茶を入れて、ひと息つきませんか。
hello | afternoon | 一日も後半です。焦らず、ひとつずつ進めましょう。
hello | evening | 今日も一日おつかれさまでした。
hello | evening | おかえりなさい。まずは荷物を置いて、楽にしてください。
hello | night | こんばんは。ここからは自分のための時間です。
hello | night | 今日も一日、よくがんばりました。
hello | late | 夜も更けてきました。そろそろ体を休めましょう。
hello | fri work evening | 一週間おつかれさまでした。今夜はゆっくりしましょう。
hello | eve evening | 明日はお休みです。今夜は少しのんびりできますね。
hello | lastrest night | お休みも終わりに近づきました。明日の用意をして、早めに休みましょう。
hello | holiday | 今日は{holiday}です。
hello | d0101 | あけましておめでとうございます。本年もよろしくお願いします。
hello | d1225 | メリークリスマス。今日がすてきな一日になりますように。
hello | d1231 | 大みそかになりました。今年もありがとうございました。
sky | sunny morning | 外は気持ちよく晴れています。最高気温は{high}度の予報です。
sky | sunny noon | 青空が広がり、いまの気温は{temp}度です。
sky | sunny afternoon | よく晴れています。日の入りは{set}ごろです。
sky | sunny evening | 晴れた空に、きれいな夕焼けが見られるかもしれません。
sky | sunny night | 空はよく晴れています。明日は{tomorrow}の予報です。
sky | sunny late | 晴れた静かな夜です。
sky | partly | 雲のあいだから空が見えています。いまの気温は{temp}度です。
sky | cloudy dry | 空は雲におおわれていますが、雨の心配はなさそうです。
sky | cloudy | くもり空で、いまの気温は{temp}度です。
sky | fog | 外は霧で見通しが悪くなっています。出かけるときは気をつけてください。
sky | rain | 外は雨です。予報では{rain}となっています。
sky | rain | 雨が降っています。出かけるときは傘と、ぬれてもよい靴で。
sky | snow | 外は雪です。道がすべりやすいので、ゆっくり歩きましょう。
sky | thunder | 雷雨になっています。落ち着くまで家の中で過ごしましょう。
sky | later | {rain}になりそうです。出かけるときは傘を持ちましょう。
sky | later sunny | いまは晴れていますが、{rain}になりそうです。
sky | hot | いま{temp}度と、とても暑くなっています。こまめに水分をとってください。
sky | cold | いま{temp}度と冷えています。あたたかくしてお過ごしください。
sky | gap | 今日は最高{high}度、最低{low}度。羽織るものがあると安心です。
sky | windy | 風が強く吹いています。飛ばされそうなものは中に入れましょう。
sky | night | 明日は{tomorrow}の予報です。
sky | | いまの気温は{temp}度です。
season | m1 | 一年でいちばん寒いころですが、日は少しずつ長くなっています。
season | m1 | おもちやお鍋で、体の中からあたたまりましょう。
season | m2 | 梅の花が咲きはじめ、春の足音が聞こえてきます。
season | m2 | 寒さの残る季節です。手洗いとうがいも忘れずに。
season | m3 | つぼみがふくらみ、出会いと別れの季節がやってきました。
season | m3 | 日ざしがやわらかくなりました。軽い上着で歩きたくなりますね。
season | m4 | 花が咲き、新しいことを始めるのにぴったりの季節です。
season | m4 | 近くの公園の花も、そろそろ見ごろかもしれません。
season | m5 | 若葉が風にゆれる、さわやかな季節です。
season | m5 | 窓を開けると、気持ちのよい風が入ってきそうです。
season | m6 | あじさいが色づき、しっとりとした景色が楽しめます。
season | m6 | 蒸し暑い日も増えてきます。除湿もうまく使いましょう。
season | m7 | 夏祭りや花火の便りが聞こえてくるころです。
season | m7 | 冷たいそうめんや麦茶がおいしい季節になりました。
season | m8 | 夏まっさかり。朝と夕方の涼しい時間を楽しみましょう。
season | m8 | すいかや桃のおいしい季節です。
season | m9 | 虫の声が聞こえ、少しずつ秋が近づいています。
season | m9 | お月見の季節です。夜空を見上げてみませんか。
season | m10 | 空が高く、散歩の楽しい季節です。
season | m10 | 新米やきのこなど、おいしいものがそろう季節です。
season | m11 | 木々が色づき、景色の美しい季節になりました。
season | m11 | 夜が長くなりました。本や映画を楽しむのもいいですね。
season | m12 | 街の明かりがきれいな季節です。
season | m12 | 今年も残りわずか。少しずつ片づけを始めましょう。
"""

    private val books: Map<PhraseSize, List<Phrase>> by lazy {
        mapOf(PhraseSize.FEW to FEW, PhraseSize.ONE to ONE, PhraseSize.SHORT to SHORT, PhraseSize.LONG to LONG).mapValues { (_, text) ->
            text.lines().filter { it.isNotBlank() }.map { line ->
                val parts = line.split('|').map { it.trim() }
                Phrase(Topic.entries.first { it.id == parts.first() }, parts.drop(1).dropLast(1).joinToString(" ").split(' ').filter { it.isNotEmpty() }, parts.last())
            }
        }
    }

    fun of(size: PhraseSize): List<Phrase> = books.getValue(size)
}
