# Create: Infinite Railways - Third Rail Extension

**Create: Infinite Railways** の自動路線生成パイプラインに対して、**Create: Electro Energetics** の第三軌条（`electroenergetics:rail_contact_shoe` 対応の `connector` ＋ `iron_rail` 導体スパン）を自動敷設・電気接続する独立した NeoForge アドオン Mod です。

## 特徴と解決する課題

Create: Infinite Railways は標準で架空電車線（架線柱＋架線）のみを自動生成します。本アドオンを導入することで、既存 Mod の JAR を改変することなく以下を実現します。

- **架線・第三軌条の独立設定と両立（共存）**: 本線／支線ごとに架線と第三軌条をそれぞれ独立して ON/OFF 可能。架線のみ・第三軌条のみ・**架線＋第三軌条の共存**・非電化の全 4 パターンに対応します。
- **CEE 標準の非ブロック第三軌条仕様に完全準拠**: 線路中心から横 2 ブロック・同 Y 座標へ `electroenergetics:connector`（`facing=up, style=short`）を離散配置し、`CEEWireTypes.IRON_RAIL`（最大 8m、たるみ 0）で直線・斜め・ベジェ曲線・勾配すべてを `rail_contact_shoe` の集電判定内に収めて自動結線します。
- **駅構内の連続敷設**: 停車中の電動列車が電源を失わないよう、駅構内にも第三軌条を連続敷設します。ホーム反対側への自動切替（両側ホーム時はクリアランス退避）および駅前後との自動接続に対応します。
- **分岐器・渡り線ギャップの絶縁地中バイパス**: 分岐器やクロスオーバーで第三軌条を中断した区間を、高圧列車（1900V〜5000V）に耐える `CEEWireTypes.HEAVILY_INSULATED`（耐圧 20kV）で地中／橋桁下バイパス接続します。
- **長距離の電気抵抗・電圧降下への救済措置**: `iron_rail` 限定の抵抗／耐熱補正（`VANILLA` / `REDUCED` / `LOSSLESS`）に加え、物理的な並行地中き電線＋周期タップ（`enableParallelFeeder`）を選択可能です。
- **チャンク境界耐性とコマンド連動**: 未ロードチャンクを跨ぐ結線を `SavedData` に永続化して遅延再結線し、`/railway build`・`/railway repair`・`/railway reset` に自動連動します。

## 動作環境・必須前提 Mod

- **Minecraft**: `1.21.1`
- **NeoForge**: `21.1.267` 以上（Java 21）
- **必須前提 Mod**（配布 JAR には同梱されません）:
  - [Create](https://modrinth.com/mod/create) `6.0.10`
  - [Railways Untold](https://modrinth.com/mod/railways-untold) `1.2.2`
  - [Create: Infinite Railways](https://modrinth.com/mod/create-infinite-railways) `0.3.1`
  - [Create: Electro Energetics](https://modrinth.com/mod/create-electro-energetics) `1.21.1-1.1.4`

## インストール・クイックスタート

### プレイヤー向け

1. 上記の必須前提 Mod 一式とともに、ビルド済み JAR（`infiniterailways_thirdrail-1.0.0-mc1.21.1-neoforge.jar`）を `mods/` フォルダへ配置します。
2. ゲームを起動すると `config/infiniterailways_thirdrail-common.toml` が生成されます。
3. デフォルト設定では「本線＝第三軌条のみ、支線＝架線のみ、駅内連続敷設 ON、抵抗補正 `REDUCED (0.25)`」で動作します。必要に応じて `mainLineOverhead` / `mainLineThirdRail` / `branchLineOverhead` / `branchLineThirdRail` を設定してください。
4. ワールド上で自動生成された第三軌条の任意の 1 箇所の `connector` へ電源（例: 変電所または 2500V〜3000V の電源＋接地）を接続するだけで、`rail_contact_shoe` 装備の電動列車が走行できます。

### 開発者向けビルド・テスト

```bash
# 単体テストと Mod JAR ビルド
./gradlew test build --no-daemon

# 出力先
ls build/libs/infiniterailways_thirdrail-*.jar
```

## ドキュメント・サポート

- [コンフィグ仕様書 (docs/CONFIGURATION.md)](docs/CONFIGURATION.md)
- [アーキテクチャ設計 (docs/ARCHITECTURE.md)](docs/ARCHITECTURE.md)
- [上流 Mod API 調査記録 (docs/API_INVESTIGATION.md)](docs/API_INVESTIGATION.md)
- [開発者・エージェント向けガイド (AGENTS.md)](AGENTS.md)

不具合報告・機能要望は [GitHub Issues](https://github.com/TakedaShinken/CreateThirdRailExtension/issues) よりお知らせください。

## メンテナ・ライセンス

- **License**: [MIT License](LICENSE)
- **Maintainer**: [TakedaShinken](https://github.com/TakedaShinken)
