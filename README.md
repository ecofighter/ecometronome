# ecometronome

自分専用のAndroidメトロノーム。Android 17（API 37）以降のみを対象とし、互換性は保証しない。

## 構成

| 層 | 場所 | 役割 |
|---|---|---|
| UI | `ui/`（Jetpack Compose） | 通常のメトロノーム、曲構成の再生、パート編集の3画面。編集の操作は`PartControls`で共通 |
| 保存 | `data/`（DataStore） | 設定の唯一の持ち主。JSONで保存し、起動時に復元 |
| 再生の維持 | `playback/PlaybackService` | フォアグラウンドサービス、メディア通知、着信やイヤホン抜けでの停止 |
| 制御 | `audio/Metronome` | 状態の保持。AAudioの操作を専用スレッドで順に実行 |
| モデル | `model/` | 曲は`Part`の並び。`Program.compile`でステップ列に展開 |
| エンジン | `cpp/`（C++ / AAudio） | ステップ列をサンプル単位で発音 |

### タイミングの考え方

- 時計はサンプル数だけ。タイマーやスレッドの起床時刻は発音位置に影響しない。
- オーディオスレッドはロック、メモリ確保、JNI呼び出しをしない。UIからの変更はアトミックなポインタ交換で渡す。
- UIはエンジンが記録した発音時刻を毎フレーム読むだけで、オーディオ側を待たせない。

### 拍子とパート

`Part`は、アクセントの並び（個数が分子）、分母、BPM、繰り返し回数だけを持つ。分母の音符1つが1拍で、BPMはその拍の速さ。
6/8や7/8のまとまりはアクセントの置き方で表し、途中の拍子・テンポ変更はパートを並べて表す。

再生中に内容が変わると、エンジンは`Step.position`で同じ拍を探して続ける。拍が消えていれば、鳴らし終えて次の位置へ進む。

### 保存とライフサイクル

- `App`がプロセスと同じ寿命のスコープを持ち、`SettingsRepository`とメトロノームをつなぐ。画面の再生成には影響されない。
- 変更は0.5秒落ち着いたら書き込み、画面が隠れるときにも書き込む。
- 読み込めない形式の設定は捨てて初期値に戻す。移行処理は書かない。

## コマンド

```powershell
.\gradlew assembleRelease         # 配布用APKを app/build/outputs/apk/release/ に作る
.\gradlew installRelease          # 端末にインストール
.\gradlew testDebugUnitTest       # モデルのテスト
.\gradlew connectedDebugAndroidTest   # 出力波形のタイミング検証（端末が必要。保存データが別のデバッグ版を使う）
adb logcat -s ecometronome        # バッファ量と音切れ回数の確認
```

## 署名

リリース版の署名鍵は `~/.android/ecometronome/` に置く（`release.jks` と `signing.properties`）。
この鍵をなくすと、配布済みのアプリを上書き更新できなくなる。
