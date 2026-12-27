# Configuration Reference (`infiniterailways_thirdrail-common.toml`)

設定ファイルは `<instance>/config/infiniterailways_thirdrail-common.toml` に自動生成されます。

## `[electrification]` — 電化方式の独立制御

本線（Main Line）と支線（Branch Line）それぞれについて、架線（Overhead）と第三軌条（Third Rail）を独立してオン／オフできます。

| キー | 型 | デフォルト | 説明 |
| :--- | :--- | :---: | :--- |
| `mainLineOverhead` | boolean | `false` | 本線に架線（架線柱＋架空電車線）を生成するか |
| `mainLineThirdRail` | boolean | `true` | 本線に第三軌条（`connector`＋`iron_rail`）を生成するか |
| `branchLineOverhead` | boolean | `true` | 支線に架線を生成するか |
| `branchLineThirdRail` | boolean | `false` | 支線に第三軌条を生成するか |

### 4通りの運用パターン

| `Overhead` | `ThirdRail` | 挙動 |
| :---: | :---: | :--- |
| `true` | `false` | 架線のみ（Infinite Railways 標準と同等） |
| `false` | `true` | 第三軌条のみ（架線柱・架線は抑止） |
| `true` | `true` | **両立（共存）**：架線柱＋架線と第三軌条を干渉回避しつつ同時敷設 |
| `false` | `false` | 非電化 |

---

## `[placement]` — 敷設位置・駅ルール

| キー | 型 | デフォルト | 許容値 | 説明 |
| :--- | :--- | :---: | :---: | :--- |
| `singleTrackSide` | enum | `"RIGHT"` | `LEFT`, `RIGHT` | 単線区間での進行方向に対するデフォルト設置側 |
| `dualTrackPlacement` | enum | `"OUTER"` | `OUTER`, `INNER` | 複線区間での設置側（外側／中央側） |
| `stationThirdRail` | boolean | `true` | `true` / `false` | 駅区間内にも途切れず第三軌条を連続敷設するか |
| `stationSideOverride` | boolean | `true` | `true` / `false` | 駅区間ではホーム反対側へ自動的に切り替えるか（両側ホーム時はホーム下クリアランスへ退避） |

---

## `[gaps]` — 分岐器・ギャップ・バイパス接続

| キー | 型 | デフォルト | 説明 |
| :--- | :--- | :---: | :--- |
| `skipJunctions` | boolean | `true` | 分岐器・渡り線（クロスオーバー）・平面交差区間で第三軌条の導体スパンを中断するか |
| `bridgeGapsWithUndergroundCable` | boolean | `true` | 中断した区間・駅ホーム側切替の前後を、`electroenergetics:heavily_insulated`（耐圧 20kV）による地中／橋桁下ケーブルで電気的にバイパス接続するか |

---

## `[electrical_mitigation]` — 電気抵抗・長距離電圧降下の救済措置

Create: Electro Energetics のデフォルト仕様では、`iron_rail`（第三軌条）は `0.003 Ω/m`（最大温度 `15000`）、`copper`（架線）は `0.005 Ω/m`（最大温度 `5000`）の導体抵抗を持ちます。長距離路線で変電所間隔を広げたい場合、以下の2系統の救済措置を組み合わせて利用できます。

| キー | 型 | デフォルト | 許容値 / 範囲 | 説明 |
| :--- | :--- | :---: | :---: | :--- |
| `resistanceMitigationMode` | enum | `"REDUCED"` | `VANILLA`, `REDUCED`, `LOSSLESS` | `iron_rail` の電気抵抗補正モード |
| `customResistanceMultiplier` | double | `0.25` | `0.01` ~ `1.0` | `REDUCED` 時に CEE の `ironRailResistance` へ掛ける倍率（`0.25` = 電圧降下 1/4） |
| `maxTemperatureMultiplier` | double | `1.0` | `1.0` ~ `10.0` | `iron_rail` の許容最大温度倍率（大電流時の過熱対策） |
| `enableParallelFeeder` | boolean | `false` | `true` / `false` | 物理的な並行地中／橋桁下き電線（`heavily_insulated`）を線路下に敷設し、一定間隔で第三軌条へタップ接続するか（`VANILLA` モードでも有効） |
| `feederTapInterval` | int | `32` | `12` ~ `128` | `enableParallelFeeder = true` 時のき電線タップ間隔（ブロック） |

### 抵抗補正モードの詳細

- **`VANILLA`**: CEE の標準値（`0.003 Ω/m`）をそのまま使用します。実物準拠の変電所配置や、`enableParallelFeeder = true` と併用する運用向けです。
- **`REDUCED`（デフォルト）**: `iron_rail` の抵抗値に `customResistanceMultiplier`（デフォルト `0.25`）を掛けます。他種ワイヤー（銅線・架線・高圧線等）の物理特性には一切影響しません。
- **`LOSSLESS`**: `iron_rail` の抵抗値を CEE ソルバー安全な最小値（`0.0001 Ω/m`）へクランプし、超長距離でも実質無損失で給電できるようにします。
