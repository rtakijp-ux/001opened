# コツコツ習慣

毎日の習慣をチェックするだけで、連続記録とカレンダーが育っていく習慣トラッカーです。通信なし・端末内保存のみ（購入の確認だけ Google Play を使います）。
再構築仕様書（`specs/kotsukotsu/コツコツ習慣_再構築仕様書.md`）にもとづく作り直しで、9章の改善提案 P1〜P7 をすべて取り込んでいます。

## インストール
スマホで Releases の [`kotsukotsu-latest`](../../releases/tag/kotsukotsu-latest) から `Kotsukotsu-debug.apk` をダウンロードしてインストールします。
デバッグ鍵（`app/debug.keystore`、パスワード `android` / alias `androiddebugkey`）を固定しているので、新しいビルドを上書きインストールできます。
Android 8.0（API 26）以上。

## 使い方（かんたん）
1. 最初は「最初の習慣を決めましょう」の例（読書 10分、運動する、水を2L飲む…）をタップして「保存」。名前を入れるだけでも保存できます（曜日は毎日、アイコンと色は名前から自動）。
2. 保存すると「20:00に知らせますか？」と1回だけ聞かれます。知らせる場合は、まだやっていない日だけ通知が届きます。
3. 今日画面の丸をタップで達成／取り消し。達成すると「メモを残す」でひとこと書けます。
4. 習慣をタップで詳細（カレンダーで付け忘れた日も付け外し、連続・最長・30日の達成率・合計回数・メモ）。
5. 細かい設定は「もっと設定する」を開いたときだけ表示されます。

## 改善提案の実装（P1〜P7）
| # | 内容 | 実装 |
|---|---|---|
| P1 | かんたん追加と詳しい設定の分離 | 名前だけで保存（曜日=毎日、アイコン・色は名前から自動選択）。保存後に「◯時に知らせますか？」を1回だけ提案（「今後は聞かない」あり）。「もっと設定する」に曜日・目標・アイコン・色・リマインダー。最初の1週間は今日のチェックを大きく、記録タブは約3日分たまるまで「記録がたまると、ここにグラフが出ます」。設定は「よく使う」と折りたたみの「その他」。リマインダーを入れた時点で通知許可ダイアログへ案内 |
| P2 | 日付の区切り時刻 | 設定 → その他 →「1日の区切り」を0〜5時から選択。例えば2時なら深夜1時台のチェックは前の日として記録。連続・通知・ウィジェットも同じ区切りで計算 |
| P3 | 回数・数値の目標 | 目標タイプ「やった／やらない」（既定）・「1日に◯回」（タップで+1）・「数値（分・ページなど）」（入力）・「週に◯回」（好きな曜日、連続は週単位） |
| P4 | 並べ替え・一時停止 | 今日画面で長押し → 並べ替え（長押しドラッグ、矢印ボタンも可）／一時停止（旅行中など）。一時停止中の日は予定に数えず、連続は途切れません。詳細画面からも一時停止・再開 |
| P5 | ふりかえりメモ | 達成後のスナックバー「メモを残す」、丸の長押し、カレンダーの日付長押しで一言メモ。詳細画面に新しい順で表示 |
| P6 | ウィジェットから達成 | Glance のホーム画面ウィジェット「今日の習慣」。残りの習慣をタップするだけで記録（回数は+1、数値は目標まで） |
| P7 | Play Billing の組み込み | Play Billing Library 8。買い切り（`premium_lifetime`）と定期購入（`premium` の基本プラン `monthly` / `yearly`）の購入ボタン、購入の承認（acknowledge）、「購入を復元」、起動のたびに購入状態を確認（解約後は無料版に戻る）、保留中の支払いの案内、定期購入の管理リンク。テスト用スイッチはデバッグ版だけに表示 |

## 収益化（Play Console で用意するもの）
- アプリ内アイテム `premium_lifetime`（買い切り、目安1,500〜2,000円）
- 定期購入 `premium`、基本プラン `monthly`（目安300〜400円）と `yearly`（目安2,000〜2,500円）
- 商品が未登録・未公開のあいだ、プレミアム画面は「いまは購入できません」と表示します。購入状態の確認は端末内（Google Play の購入情報）で行い、サーバー検証はしていません。
- 実際の購入テストは Play Console の内部テスト版とライセンステスターで行ってください（デバッグAPKの直接インストールでは購入画面は開けません）。

## ビルド
```
cd kotsukotsu
./gradlew testDebugUnitTest lintDebug assembleDebug
```
Android SDK 36・JDK 17。Gradle 8.14.3、AGP 8.13.0、Kotlin 2.2.21、Jetpack Compose（Material 3、compose-bom 2025.08.00）、Glance 1.1.1、Play Billing 8.0.0。
CI（`.github/workflows/kotsukotsu.yml`）がテスト・lint・デバッグAPKを作り（署名用 Secrets があるときだけ `bundleRelease` も）、デバッグAPKを Release `kotsukotsu-latest` に置きます。
リリース署名は Secrets `KOTSUKOTSU_KEYSTORE_BASE64` / `KOTSUKOTSU_KEYSTORE_PASSWORD` / `KOTSUKOTSU_KEY_ALIAS` / `KOTSUKOTSU_KEY_PASSWORD` があるときだけ使います。

## 構成
- `domain/` Android に依存しない計算（予定日、連続・最長、30日の達成率、週目標、日付の区切り、ヒートマップ、次の通知、記録の編集、名前からのアイコン選択）。JVM 単体テストあり。
- `data/` `HabitRepository`（画面・通知・ウィジェット共通の状態、`filesDir/state.json` に一時ファイル→rename で保存、読めないファイルは `state.broken.json` に退避）と `StateCodec`（JSON v2。旧 v1 の `done` 形式も読み込み、別アプリのファイルは拒否）。
- `reminder/` `AlarmManager.setAndAllowWhileIdle` のリマインダー（正確なアラーム権限は使わないため数分ずれることがあります）、通知の「達成した」ボタン、再起動・更新・時刻変更での再登録。
- `widget/` Glance ウィジェット。
- `billing/` Play Billing。
- `ui/` Compose 画面（今日・記録・設定・追加/編集・詳細・並べ替え・プレミアム）。

データの形式: `{"app":"kotsukotsu","v":2,"dayStartHour":0,"habits":[{"id","name","emoji","color","days":[1..7],"reminder":分|null,"created":epochDay,"goal":{"type":"CHECK|COUNT|AMOUNT|WEEKLY","target","unit"},"entries":[{"d":epochDay,"v":値,"n":"メモ"}],"pauses":[{"s","e"}]}]}`。
バックアップの書き出しには購入状態を含めません（購入は Google Play の情報から復元します）。

Play 公開の手順は [PLAY_STORE.md](PLAY_STORE.md)、プライバシーポリシーは [PRIVACY.md](PRIVACY.md)。

## GitHub の容量を増やさない工夫
- APK は Release `kotsukotsu-latest` の1ファイルを毎回上書き（古いビルドは残らない）。
- Actions のアーティファクトは、失敗時のレポート（3日で削除）と、署名用 Secrets があるときの AAB（7日で削除）だけ。
- Gradle キャッシュは main ブランチだけが書き込み、古いものは自動で削除。
