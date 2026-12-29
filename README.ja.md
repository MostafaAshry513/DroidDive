# DroidDive for Android

[English](README.md) · [العربية](README.ar.md)

**DroidDive は Android 用の AI エージェントです。** Muse、または任意の OpenAI API 互換モデルに話しかけて、Android の電話を操作させられます。Muse モードでは
DroidDive が電話を自分の Muse にガジェット（「DroidDive Android」）として登録します。OpenAI モードでは
電話側でツールループを実行します。どちらも同じ `phone.*` ツールをユーザー補助（アクセシビリティ）サービスで
実行し、画面の文字を読み、タップ・スワイプ・入力（日本語や絵文字も）・アプリを開くことができます。

**[GitHub Releases から APK をダウンロード](https://github.com/MostafaAshry513/DroidDive/releases)** ・ [設計](docs/DESIGN.md) ・ [対応コマンド](docs/API-REFERENCE.md)

自分の Muse を使う非公式のコミュニティプロジェクトです。ESP32 基板は不要です。同じスマホでの接続は Mac と USB を使う方法を確認済みです。Mac を使わずに接続できたという利用者の報告も下記に紹介しています。開発中のため、重要な操作を頼むときは画面を確認してください。

**プライバシー**　操作のため、画面の文字や画像、音声入力が Meta のサーバー上の Muse（Muse モード）または設定した OpenAI API 互換プロバイダーに送られることがあります。Muse モードでは、最後に送った画面画像が次の画像で置き換わるまで Muse に残ります。機密情報を扱うアプリは「くわしく」で除外し、操作を止めるには通知から一時停止するか、Android の設定でユーザー補助をオフにしてください。ペアリングファイル、SDK トークン、プロバイダーの API キーは共有しないでください。

## このフォークの変更

- **OpenAI API 互換モード** を追加。電話側でツールループを実行します。
- プロバイダー画面で **Muse** と **OpenAI API 互換** を同じ大きさのボタンにしました。
- `GET /models` からモデルを読み込み、検索・絞り込み・手入力ができます。
- **Chat Completions ストリーミング** と **文単位のストリーミング TTS** を追加しました。
- 通知・ホーム・詳細・音声状態の表示を **AI / Muse** に切り替えます。
- API キーを **Android Keystore** の AES-256-GCM で暗号化して保存します。
- 401 / 429 / 5xx、ネットワーク失敗、不正な JSON などを読みやすいエラーにしました。
- プロジェクトとリポジトリを **DroidDive** に改名しました（Muse モードは維持）。
- **言語:** アプリと README は英語・日本語・アラビア語に対応。
- ストリーミング、ツール呼び出し、モデル一覧、プロバイダー設定のテストを追加しました。
- アプリのアラビア語対応（`values-ar`）と [README.ar.md](README.ar.md) を追加し、日本語 README を更新しました。
- 汎用 UI の文言を AI 中心にし、Muse は DroidDive 内の一つのプロバイダーモードとして位置づけました。
- アプリの主要クラスとアバター内部名を MuseDive/Muse から DroidDive/Droid に改名しました。既存のパッケージとアプリ ID は更新互換のため維持しています。

## OpenAI API 互換モデルを使う

Muse モードが既定です。別のモデルを使うには **くわしく → AI プロバイダー** を開き、
**OpenAI API 互換** を選んでベース URL と API キーを入力します。**モデルを読み込む** を押すと
`/models` の一覧を取得できるので、検索・絞り込みして選びます。`/models` に対応しないプロバイダーでは
モデル ID を直接入力できます。ツールループは電話側で実行され、モデルは Android のユーザー補助サービスを通じて
同じ `phone.*` ツールを呼び出します。既定のプロバイダーはありません。

例: OpenAI、OpenRouter、Groq、DeepSeek、Together、Ollama、LM Studio、vLLM、Gemini の OpenAI API 互換
エンドポイント。**Chat Completions のツール呼び出し** に対応している必要があります。テキストのみの
エンドポイントでは会話はできますが、電話は操作できません。

- **テキスト:** ホームの **入力**、または **くわしく → リクエストを入力**。返答は画面にストリーミング表示されます。
- **音声:** 音声認識モデル（例: `whisper-1`）を設定し、通常の「話す」ボタンを使います。返答は文単位で
  Android の TTS にストリーミングされ、最後に残りを読み上げます。
- **画像:** 任意。オフのままなら画面のテキストのみを送ります。画像を受け取れるモデルではオンにします。
- **モデル読み込み:** **モデルを読み込む** にはベース URL と API キーの両方が必要です。キー不要の
  ローカルサーバーではモデル ID を直接入力します。
- **キー保存:** API キーは Android Keystore の AES-256-GCM で暗号化されます。古い版の平文キーは
  一度だけ移行され、設定ファイルから削除されます。
- **エラー:** 401、429、5xx、タイムアウト、空のモデル一覧、不正な JSON、不正なツール引数は
  読みやすいエラーとして表示されます。
- **表示名:** OpenAI モードでは通知・ホーム・詳細・音声状態が **AI**、Muse モードでは **Muse** になります。

Muse モードではペアリングが必要です。OpenAI モードでは Muse のペアリングは不要です。**Muse** に戻すと
既存のリンクが再開します。

## ビルド

通常は Releases の署名済み APK を使ってください。ソースからアバター付きでビルドするには Android NDK 27.2.12479018 が必要です。[描画モジュール](avatar/README.md)を参照してください。開発版と公開版は署名が異なるため、切り替えには再インストールと再ペアリングが必要です。

必要なもの: アプリは JDK 17 以上、Android 36 の Robolectric テストは JDK 21（`JAVA_HOME` を設定するか `PATH` に `java`）、Android SDK の platform android-36
（`local.properties` に `sdk.dir=…`、または `ANDROID_HOME`）。

```sh
./gradlew test assembleDebug
```

できる APK は `app/build/outputs/apk/debug/app-debug.apk` です。Gradle は wrapper が決まった版を取ってきます。
ライブラリの版は `gradle/libs.versions.toml` で固定しています。

## 入れ方

Releases から APK をダウンロードし、SHA-256 が公開値と一致することを確認してからスマホで開きます。以下のデバッグ版の手順は開発者向けです。

Android 8.0（API 26）以上。画面の画像を渡すのは Android 11 から、キーボードに頼らない入力は Android 13 からです。

- USB でつなぎ、開発者向けオプションをオンにして: `adb install -r app/build/outputs/apk/debug/app-debug.apk`
- または APK を電話にコピーして開きます（ファイルアプリに「不明なアプリのインストール」を許可）。

Android 13 以降では、Google Play 以外から入れたアプリはそのままではユーザー補助をオンにできません。
設定 › アプリ › DroidDive › ⋮ › **制限付き設定を許可** を先に押してください。セットアップのその段でも案内します。

## セットアップ（アプリの中）

1. **ようこそ**
2. **DroidDive が読むもの、その理由**: 読んで **同意する** を押します（これより前には何もオンにしません）。
3. **ユーザー補助**: 設定 › ユーザー補助 で DroidDive をオンにします。
4. **マイク** と 5. **通知**: どちらも許可します。
6. **裏でも動き続けるようにする**: DroidDive を「最適化しない」／「制限なし」にします。
7. **AI を接続**: Muse とペアリングするか、**OpenAI API 互換** を選んでプロバイダーを設定します。
8. **アバター**　タップで会話、長押しで非表示。左右の端までドラッグすると顔だけが残ります。顔をタップすると元に戻ります。クイック設定の「DROID」タイルかアプリのホーム画面で、接続を保ったまま表示を切り替えられます。
9. **開始**: つながりを始め、そのまま保ちます。通知に状態と **話す**・**一時停止**・**終了**（AI の操作中は
   **止める** も）が出ます。

話すボタンを押して話すと、選択した AI が電話を操作します。今の画面はそのままです。終わると最後の答え、
答えが無いときは「できたよ ✓」が出ます。**くわしく** では、セットアップの各項目、AI の接続、最近の指示
（名前・結果・かかった時間だけで、画面の文字は残しません）、DroidDive が決して読んだり触ったりしないアプリの
一覧を見られます。

Muse モードでは、音声での新しい会話を DroidDive 専用のサイドチャットにまとめます。アプリの再起動や再接続後も同じチャットを使います。アプリのデータを消去したり再インストールしたりすると、新しいチャットになります。過去のメインチャットの履歴は移動しません。

**PayPay** を開いたことを検知すると、DroidDiveは自身のユーザー補助をオフにし、接続を停止します。制限が残る場合はPayPayを開き直してください。決済後は通知をタップするか、設定 → ユーザー補助 → DroidDive からオンに戻せます。

## Muse とペアリング

### Muse Pair の QR コードで接続（0.1.2 以降）

1. DroidDive で **Mac** または **Windows** を選びます。パソコンで Muse Pair（[Mac](https://museearth.ai/download/muse-pair): `Muse-Pair-macOS.dmg` / [Windows](https://museearth.ai/download/muse-pair-windows): `Muse-Pair-Windows.zip`）をダウンロードし、Bluetooth をオンにして Muse Pair を開き、最初に **DroidDive** を選びます。
2. Muse Pair に [SDK トークン](https://gadgets.muse.ai/settings/sdk-tokens)（`mgst_…`）を入力します（取得リンクは Muse Pair 内にもあります）。Muse アプリの「設定 → デバイス」で表示された端末を追加すると、スマホ用 QR コードが表示されます。
3. DroidDive で QR コードを読み取ります。Google Play 開発者サービスが必要です。認証情報が含まれるため撮影・共有しないでください。Android 実機での接続は未検証です。

次の方法を使う場合は「USB・Bluetooth・ファイルで接続」を選んでください。

**このスマホの Muse とつなぐ**

1. 初回だけ、Bluetooth が使える自分の Mac に USB でつなぎます。Android の開発者向けオプションで USB デバッグをオンにし、この Mac を許可します。周囲の端末が先に接続しないよう、人の少ない場所で行ってください。
2. Mac に Xcode Command Line Tools と Android SDK Platform Tools を用意し、[中継スクリプト](mac-relay/start.command)を開きます。求められたらスマホのシリアル番号を入力し、Bluetooth を許可します。
3. Android の DroidDive で「このスマホの Muse とつなぐ」を開き、[SDK トークン](https://gadgets.muse.ai/settings/sdk-tokens)をコピーし、「貼り付けて開始」を押します。
4. 案内が出たら同じスマホで Muse を開き、Devices で Allow community devices をオンにして MG-mac を追加します。Wi-Fi を聞かれたら Use current connection を選びます。
5. DroidDive に戻って登録先を確認します。中継が終了したら USB を抜き、今回オンにした USB デバッグをオフにします。必要に応じて接続を開始します。以降は Mac は不要です。

### Mac がない場合（上級者向け）

Muse に SSH と Android Debug Bridge（ADB）のアクセスを許可し、Mac なしでペアリングできたという報告が 1 件あります。利用した機器や接続方法、コマンドは不明で、開発側では再現できていません。アプリ内の自動設定機能ではなく、スマホだけで接続できるかも未確認です。

まずは権限を渡さず、自分の Muse にこう聞いてみてください。

> Mac なしで Android の DroidDive をペアリングしたい。必要な機器と権限、各コマンドの目的、アクセスの解除方法を先に教えて。私が承認するまで変更しないで。

SSH と ADB はパソコンやスマホを広く操作できる権限です。自分で管理する機器だけを使い、操作を一つずつ確認してください。デバッグ接続をインターネットに公開せず、秘密鍵、SDK トークン、ペアリングファイルはチャットに貼らないでください。接続後は DroidDive で登録先を確認します。失敗した場合も、一時的な SSH アクセスと ADB の許可を解除し、今回有効にしたデバッグをオフにしてください。

### ペアリングファイル

ペアリング用のスクリプトは MuseDive for iPhone のリポジトリ
[github.com/notef-neighbor/musedive-iphone](https://github.com/notef-neighbor/musedive-iphone) にあります。
Bluetooth のある Mac と `swiftc`（Xcode か Xcode Command Line Tools: `xcode-select --install`）が必要です。
そのリポジトリを clone して:

```sh
git clone https://github.com/notef-neighbor/musedive-iphone.git && cd musedive-iphone
bash Scripts/muse-pair.sh --token-file /path/to/sdk-token --out ~/muse-pairing-android.json
```

スクリプトの案内に合わせて Muse アプリでガジェットを追加し、できたファイルを電話にコピーして（例:
`adb push ~/muse-pairing-android.json /sdcard/Download/`）、**Muse とペアリング › ペアリングファイルを選ぶ**
で選びます。DroidDive は Muse に確かめてから Android Keystore で暗号化して保存し、コピーを消すか聞きます。
この電話用に新しいファイルを作ってください。iPhone のファイルを使い回すと、2 台が Muse の登録を取り合います。
ファイルには Muse のトークンが入っているので、コミットや共有はしないでください。

**Bluetooth（作ってあるが未検証）。** Muse アプリが別の電話やタブレットで動いているときに使います。
Muse の SDK トークンを貼り付けて **Bluetooth ペアリングを開始** を押し、別の端末の Muse アプリでガジェットを追加します。

## テスト

```sh
./gradlew test                       # 通信・指示・プラン・知らせ・OpenAI クライアントを JVM で
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest   # エミュレーター（android-35）で
```

端末上のテストは自分でユーザー補助をオンにし、デバッグ版だけにあるテスト画面を操作します: 文字と位置の読み取り、
パスワード欄、タップ、日本語と絵文字の入力、Enter、スワイプ、キー、スクリーンショット、プラン、アプリを開く、
ホーム。ユーザー補助の設定を変えるので、自分の電話ではなくエミュレーターで動かしてください。

## 構成

[docs/STRUCTURE.md](docs/STRUCTURE.md) を見てください。

## ライセンス

Apache License 2.0（[LICENSE](LICENSE)）。一部は Meta の Muse Gadget SDK を翻訳したものです。
[NOTICE](NOTICE) と [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) を参照。
