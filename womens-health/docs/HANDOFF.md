# 引き継ぎメモ（Antigravity・ほかの開発者向け）

最初にこのファイルを読んでください。全体の仕様は [spec.md](spec.md)（v0.2）にあります。spec.md は「最終的に作るもの」も含むので、**いま何ができていて何が未着手か**はこのメモで判断してください。

## 1. いまの状態（2026-12-06）

| 範囲 | 状態 | 主なファイル |
|---|---|---|
| 生理の記録・予測（学習／日数固定＋変更提案）、基礎体温、排卵検査薬、おりもの | できている | `domain/CyclePredictor.kt`, `domain/PeriodOps.kt`, `ui/BodyScreen.kt`, `ui/DayEditorScreen.kt` |
| モード（ふだん／避妊／妊活／妊娠中／産後） | できている | `domain/Model.kt`, `ui/SettingsScreen.kt` |
| 体重・目標体重の安全ルール（BMI 18.5 未満は同意、16 未満不可ほか） | できている | `domain/BodyMath.kt`, `ui/Dialogs.kt` |
| ホーム（ダッシュボード＋かんたん入力、並べ替え可） | できている | `ui/HomeScreen.kt`, `ui/QuickInputCard.kt` |
| Health Connect 読み書き | できている（実機未確認） | `health/HealthSync.kt` |
| 暗号化保存・アプリロック | できている | `data/SecureStore.kt`, `data/Repository.kt`, `MainActivity.kt` |
| コーチ／乙女ゲームモード（17キャラ、彼氏／友達、呼び名、表情8種、まばたき） | できている（17キャラ全員の清書アバター実装済み＋表情バッジ対応。表情差分イラストは未生成） | `domain/Companion.kt`, `ui/CompanionUi.kt`, `ui/AvatarFace.kt`, `assets/characters/*.json`, `res/drawable-nodpi/avatar_*_neutral.webp` |
| 通知（生理予定・PMS・妊娠しやすい時期・妊娠検査薬・基礎体温・ピル＋追い通知・今日の記録） | できている（v0.2 その1、実機未確認） | `domain/Reminders.kt`, `notify/Notifier.kt`, `ui/RemindersUi.kt` |
| コイン（金銀銅）・連続記録・お休みチケット・いたわりの日・なかよし度の交換 | できている（v0.2 その1） | `domain/Rewards.kt`, `ui/RewardsUi.kt` |
| ガチャ・なかま図鑑（ペット・植物）・進化・段階的な解放 | 未着手（spec 4.5〜4.6、v0.2 その2） | |
| 食事記録・カロリー推計・写真AI | 未着手（spec 5、v0.3〜v0.4） | |
| 端末内AI（Gemini Nano／Gemma）・医学知識ベース・返答キャッシュ | 未着手（spec 6、v0.2 以降） | |

作る順番は spec.md の「9.1 作る順番」に従います。

## 2. ビルドと確認

- Kotlin 2.4.10 / AGP 8.13.0 / Gradle 8.14.3 / JDK 17 / compileSdk 36 / minSdk 28。
- `./gradlew :app:testDebugUnitTest`（計算部の単体テスト）、`./gradlew :app:lintDebug :app:assembleDebug`。
- GitHub に push すると `.github/workflows/womens-health.yml` が動き、Release `womens-health-latest` の `WatashiRhythm-debug.apk` が上書きされます（容量節約のため、成功時の Artifact は残しません）。
- **作業報告時は毎回、最新 APK のダウンロードリンク**（`https://github.com/rtakijp-ux/001opened/releases/download/womens-health-latest/WatashiRhythm-debug.apk` および Release ページ `https://github.com/rtakijp-ux/001opened/releases/tag/womens-health-latest`）**を提示すること**。

## 3. 守るルール（壊れやすい所）

- **文字列は `res/values/strings.xml`（英語）と `res/values-ja/strings.xml`（日本語）の両方に同じキーで足す**。片方だけだと Lint（MissingTranslation）でビルドが止まります。コミットされた XML が正本です。
- **英語の `'` は `\'` と書く**（例 `don\'t`）。書かないとビルドが失敗します。
- 計算や判定は `domain/`（Android に依存しない）に書き、UI は `ui/` に書く。`domain/` を変えたらテストも足す。
- 医療・安全のルール（spec 3〜4、7）は変えない: 「安全日」を出さない、診断しない、BMI 16 未満の目標は不可、18歳未満・妊活・妊娠中・授乳中は低体重目標を不可、など。`BodyMathTest` と `CompanionTest` がこれを確かめています。
- データは端末内だけ。広告SDK・解析SDK・クラウド送信を足さない（spec 7.3）。

## 4. キャラクター（セリフ・アバター）の直し方

- **セリフ**: `app/src/main/assets/characters/ja.json` と `en.json`。両方に同じ `id` のキャラと、同じ場面キー（`morning` `day` `night` `logged` `period` `pms` `fertile_ttc` `weight_down` `weight_up` `goal` `comeback` `advice_intro` `advice_outro`）が必要です（テストで確認）。`<キー>_friend` / `<キー>_lover` があれば関係に合わせて優先されます。`{name}` は呼び名に置き換わります。
- **表情**: セリフの先頭に `[happy]` などを付けると、そのセリフだけ表情を指定できます。キャラごとの癖は `"emotions": {"goal": "shy"}`。使える表情: `neutral` `smile` `happy` `shy` `worried` `teary` `sleepy` `smug`。
- **セリフのルール**: 体型をからかわない、食事を抜く・減らすよう言わない、脅さない、性的な表現や自傷を思わせる言葉を使わない（`CompanionTest` の禁止語チェックあり）。`adult: true` は18歳以上のみ、`strong: true` は妊活・妊娠・産後・低体重目標の間お休み。
- **ごほうびのお礼セリフ（任意）**: キャラに `thanks`（`thanks_friend` / `thanks_lover` も可）を足すと、おやつ等をあげたときにそのセリフを出します。ない場合は「◯◯がうれしそう！」。
- **アバターの絵**: いまは `res/drawable/avatar_<id>.xml`（顔のない仮の体）＋アプリが描く顔です。清書した絵は `res/drawable/avatar_<id>_neutral.png` を置けば切り替わり、`_smile` `_happy` `_shy` `_worried` `_teary` `_sleepy` `_smug` を足すと表情ごとの絵になります（ない表情は neutral）。正方形・円で切り抜かれる前提で、顔が中央に来るように描いてください。

## 4.5 ごほうびの作り（壊さないで）

- コイン・チケット・連続記録は**保存せず、記録から毎回計算**します（`Rewards.compute`）。保存するのは「交換した履歴」（`Profile.spends`）だけ。記録を消すとコインも減るのは仕様です。
- 通知は「次の1件」だけを AlarmManager に予約し、鳴ったら次を予約します。記録や設定が変わるたびに `MainActivity` が予約し直します。

## 5. 未確認・注意

- Health Connect・生体認証ロック・通知（再起動後の再予約を含む）は実機でまだ確認していません。
- 仮の名前は「わたしリズム」（英語 My Rhythm）、パッケージ `com.okamejiiya.watashirhythm`。
- spec.md の更新は、プロジェクトファイル側（`specs/womens-health/`）とこの `docs/spec.md` の両方に反映してください。
