# Google Play 公開の手順（コツコツ習慣）

1. **本番署名鍵を作る**（一度だけ。なくすと更新できないので安全な場所に保管）
   ```
   keytool -genkeypair -v -keystore kotsukotsu-release.jks -alias kotsukotsu -keyalg RSA -keysize 2048 -validity 10000
   base64 -w0 kotsukotsu-release.jks   # 出力を Secrets に登録
   ```
2. **GitHub の Secrets** に `KOTSUKOTSU_KEYSTORE_BASE64` / `KOTSUKOTSU_KEYSTORE_PASSWORD` / `KOTSUKOTSU_KEY_ALIAS` / `KOTSUKOTSU_KEY_PASSWORD` を登録すると、CI が署名済み AAB（`kotsukotsu-release-aab`、7日保存）を作ります。
3. **Play Console**（登録料 25 ドル）でアプリを作成し、AAB を内部テストにアップロード（Play アプリ署名を有効に）。
4. **商品を作る**（収益化 → 商品）
   - アプリ内アイテム: `premium_lifetime`
   - 定期購入: `premium`、基本プラン `monthly`（月額・自動更新）と `yearly`（年額・自動更新）
5. **課金テスト**: 設定 → ライセンス テストに自分の Google アカウントを追加し、内部テスト版を Play ストアからインストールして、購入・解約・「購入を復元」・保留中の支払い（テストカード「遅れて承認」）を確認します。
6. **ストア掲載情報**: アプリ名、説明、スクリーンショット（今日・記録・詳細）、アイコン 512px、フィーチャーグラフィック 1024×500。
7. **プライバシーポリシー**: `PRIVACY.md` の内容を公開ページ（GitHub Pages など）に置き、URL を登録。データセーフティは「データの収集・共有なし」（購入は Google Play が処理）。
8. **コンテンツのレーティング**・対象年齢を回答して審査へ。

メモ: デバッグ版にだけある「開発・テスト用」スイッチは、公開版（release ビルド）には表示されません。
