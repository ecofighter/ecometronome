# ecometronome

自分専用のAndroidメトロノーム。Android 17（API 37）以降のみを対象とし、互換性は保証しない。

## 構成

| 層 | 場所 | 役割 |
|---|---|---|
| UI | `ui/`（Jetpack Compose） | 楽譜の編集と、鳴っている拍の表示 |
| 再生の維持 | `playback/PlaybackService` | フォアグラウンドサービス、メディア通知、着信やイヤホン抜けでの停止 |
| 制御 | `audio/Metronome` | 状態の保持。AAudioの操作を専用スレッドで順に実行 |
| モデル | `model/` | `Score` → `Part` → `Bar` → `Beat`。`Program.compile`でステップ列に展開 |
| エンジン | `cpp/`（C++ / AAudio） | ステップ列をサンプル単位で発音 |

### タイミングの考え方

- 時計はサンプル数だけ。タイマーやスレッドの起床時刻は発音位置に影響しない。
- オーディオスレッドはロック、メモリ確保、JNI呼び出しをしない。UIからの変更はアトミックなポインタ交換で渡す。
- UIはエンジンが記録した発音時刻を毎フレーム読むだけで、オーディオ側を待たせない。

### 変拍子・複合拍子・パート展開

モデルとエンジンは対応済みで、足りないのは編集UIだけ。`Beat.units`で拍の長さ、`Tempo.reference`で基準音符
（付点4分など）、`Part`の並びで途中の拍子・テンポ変更を表す。

## コマンド

```powershell
.\gradlew installRelease          # 端末にインストール
.\gradlew testDebugUnitTest       # モデルのテスト
.\gradlew connectedDebugAndroidTest   # 出力波形のタイミング検証（端末が必要）
adb logcat -s ecometronome        # バッファ量と音切れ回数の確認
```
