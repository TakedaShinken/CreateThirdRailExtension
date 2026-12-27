# Architecture Overview

`Create: Infinite Railways - Third Rail Extension`（`infiniterailways_thirdrail`）は、上流 Mod の JAR を一切改変・再同梱せず、最小限の Mixin フックと独立した幾何計算・敷設・永続化パイプラインで構成される NeoForge 1.21.1 アドオン Mod です。

## 設計原則

1. **非ブロック式・CEE 標準第三軌条アーキテクチャへの完全準拠**
   - Create: Electro Energetics 1.1.4 の第三軌条は連続ブロックではなく、線路脇（中心から横 `2.0` ブロック・線路と同 Y 座標）に離散配置した `electroenergetics:connector`（`facing=up, style=short`, node `0`）間を `CEEWireTypes.IRON_RAIL`（`sag=0.0F`, 最大スパン `8.0m`）で結線する構造です。
   - 車両側の `electroenergetics:rail_contact_shoe`（`reach=1.0`, `topOffset=-0.75`, `sidewaysReach=0.5`）の集電判定に正確に収まるよう、直線・斜め・ベジェ曲線・勾配すべてでスパン長と弦誤差（sagitta）を制約します。
2. **最小限の Mixin フックとロジック分離**
   - Mixin クラス（`net.irthirdrail.mixin.*`）は `@Inject` / `@Redirect`（`@Overwrite` 不使用）による最小限の委譲のみを担当し、ビジネスロジックは `net.irthirdrail.{geometry,pipeline,compat,persistence}` に分離しています。
3. **純粋 Java 幾何層の単体テスト可能性**
   - `net.irthirdrail.geometry.*` および `ThirdRailResistanceHelper` / `ThirdRailConfigDefaults` は Minecraft / NeoForge クラスに依存しない純粋 Java で実装されており、JUnit 5 で高速に検証できます。

## パッケージ構成

```text
src/main/java/net/irthirdrail/
├── ThirdRailExtensionMod.java          # Mod エントリポイント、Config 登録、チャンクイベント登録
├── config/
│   ├── ThirdRailConfigDefaults.java    # デフォルト値・列挙型（純粋 Java）
│   └── ThirdRailConfig.java            # NeoForge ModConfigSpec 定義
├── geometry/                           # 純粋 Java 幾何計算・ポリシー層（JUnit 5 テスト対象）
│   ├── TrackPoint.java                 # 路線サンプル点（座標・進行方向・勾配・駅/分岐器フラグ）
│   ├── GridPos.java                    # 整数ブロック座標
│   ├── PlacementPolicy.java            # 単線/複線/駅/架線共存の設置側決定ルール
│   ├── ThirdRailSpanPlanner.java       # 曲線弦誤差・最大スパン長（<=7.8m）・分岐ギャップ対応ノード計画
│   ├── BypassPathPlanner.java          # 地中／橋桁下バイパス経路（最大 30m/スパン、耐圧 20kV）
│   └── FeederLinePlanner.java          # 並行き電線＋周期タップ計画
├── compat/
│   ├── ElectroEnergeticsAdapter.java   # CEE InfrastructureSavedData 接続・ノード登録アダプタ
│   ├── InfiniteRailwaysBridge.java     # Infinite Railways 内部データ構造アクセス・修復/リセット連携
│   └── ThirdRailResistanceHelper.java  # IRON_RAIL 限定の抵抗・耐熱補正ロジック
├── persistence/
│   ├── PendingConnectionSavedData.java # チャンク境界跨ぎの未結線エッジ永続化（SavedData）
│   └── ChunkConnectionHandler.java     # ChunkEvent.Load / ServerTickEvent による遅延再結線
├── pipeline/
│   ├── StructureClearanceChecker.java  # 建築限界（線路・トンネル壁・橋梁欄干・架線柱）干渉チェック
│   ├── StationPlatformDetector.java    # 駅ホーム配置検出・ホーム反対側／下クリアランス判定
│   ├── ThirdRailBuilder.java           # ブロック配置・CEE 結線・バイパス・き電線の実構築
│   └── ThirdRailOrchestrator.java      # ルート単位／駅単位／修復時の統合オーケストレーション
└── mixin/
    ├── LineTierMixin.java              # 本線／支線ごとの架線有効化フラグ制御
    ├── OverheadWiresMixin.java         # OverheadWires.string / stringStation への RETURN フック
    ├── StationPlacerMixin.java         # 駅配置完了後の第三軌条接続確認
    ├── NetworkRepairMixin.java         # /railway repair 連動
    ├── RouteNetworkMixin.java          # /railway reset 時のペンディングキュー初期化
    └── WireTypeMixin.java              # IRON_RAIL 限定の電気抵抗・耐熱補正フック
```

## 生成パイプラインの流れ

```mermaid
flowchart LR
    A["Infinite Railways<br/>Route / Station Builder"] --> B["LineTierMixin<br/>(Overhead ON/OFF判定)"]
    A --> C["OverheadWires.string / stringStation"]
    C --> D["OverheadWiresMixin (@Inject RETURN)"]
    D --> E["ThirdRailOrchestrator"]
    E --> F["PlacementPolicy &<br/>StationPlatformDetector"]
    F --> G["ThirdRailSpanPlanner<br/>(<=7.8m, 曲線弦誤差制御)"]
    G --> H["StructureClearanceChecker<br/>(建築限界・架線柱干渉回避)"]
    H --> I["ThirdRailBuilder"]
    I --> J["ElectroEnergeticsAdapter<br/>(connector + IRON_RAIL / HEAVILY_INSULATED)"]
    I --> K["PendingConnectionSavedData<br/>(未ロードチャンク遅延結線)"]
```

## 電気ネットワーク接続と安全性

- **第三軌条導体**: `CEEWireTypes.IRON_RAIL`（`sag=0.0F`, `maxBusWireLength=8m`）を使用し、計画段階の上限を `7.8m`（曲線部はさらに高密度サンプリング）に制限して確実に結線します。
- **ギャップバイパス・並行き電線**: Create 電動列車の動作電圧は `1900V〜5000V`（標準 3000V）であるため、耐圧 `1500V` の通常ケーブルではなく耐圧 `20000V`・最大長 `32m` の `CEEWireTypes.HEAVILY_INSULATED` を使用します。
- **チャンク境界耐性**: 接続先チャンクが未ロードの場合は `PendingConnectionSavedData`（`infiniterailways_thirdrail_pending.dat`）へ永続保存し、`ChunkEvent.Load` および定期ティックで自動再結線します。
