# AGENTS.md — Create: Infinite Railways - Third Rail Extension

このリポジトリで作業する AI エージェント・開発者向けのガイドラインと開発コマンドです。

## プロジェクト概要

- **Mod ID**: `infiniterailways_thirdrail`
- **パッケージ**: `net.irthirdrail`
- **ターゲット環境**: Minecraft `1.21.1` / NeoForge `21.1.267` / Java `21`
- **必須前提 Mod（JAR には絶対に同梱しない）**:
  - Create `6.0.10` (`create`)
  - Railways Untold `1.2.2` (`railwaysuntold`)
  - Create: Infinite Railways `0.3.1` (`infiniterailways`)
  - Create: Electro Energetics `1.21.1-1.1.4` (`electroenergetics`)

## アーキテクチャと境界

- **純粋 Java 層（テスト必須）**: `net.irthirdrail.geometry.*`, `net.irthirdrail.config.ThirdRailConfigDefaults`, `net.irthirdrail.compat.ThirdRailResistanceHelper`
  - Minecraft / NeoForge / 上流 Mod クラスに依存させない。
  - ModDevGradle の `testCompileClasspath` には NeoForge `ModConfigSpec` 等が含まれないため、単体テスト対象クラスは純粋 Java を維持する。
- **ワールド統合・永続化層**: `net.irthirdrail.compat.*`, `net.irthirdrail.persistence.*`, `net.irthirdrail.pipeline.*`
- **Mixin 層**: `net.irthirdrail.mixin.*`
  - `@Overwrite` は禁止。`@Inject` / `@Redirect` で最小限のフックのみを記述し、ロジックは `ThirdRailOrchestrator` / `ThirdRailResistanceHelper` へ委譲する。
- **詳細ドキュメント**:
  - [docs/API_INVESTIGATION.md](docs/API_INVESTIGATION.md) — 上流 Mod デコンパイル調査結果
  - [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — 全体構成と生成パイプライン
  - [docs/CONFIGURATION.md](docs/CONFIGURATION.md) — コンフィグ仕様

## よく使うコマンド

### 単体テスト & ビルド
```bash
CI=true ./gradlew test build --no-daemon < /dev/null
```

### 上流 Mod クラスの非同梱チェック
```bash
jar tf build/libs/infiniterailways_thirdrail-*.jar | grep -E '^(com/george_vi|com/simibubi|com/vodmordia|dev/infiniterailways)/' | wc -l
# 出力が 0 であること
```

### 開発クライアント / サーバー起動
```bash
# 専用サーバー（ポート競合を避けるため run/server.properties の server-port に注意）
CI=true ./gradlew runServer --no-daemon < /dev/null

# クライアント（Linux ARM64 では build/arm64-natives がある場合 build.gradle が自動で -Dorg.lwjgl.librarypath を付与）
CI=true ./gradlew runClient --no-daemon < /dev/null
```

## 重要な実装・保守ルール

1. **CEE 第三軌条仕様の厳守**
   - ブロック連続式ではなく `electroenergetics:connector`（`facing=up, style=short`, node `0`）＋ `CEEWireTypes.IRON_RAIL`（`sag=0.0F`, 最大長 `8.0m`）を使用する。
   - 地中／橋桁下バイパスおよび並行き電線は高圧列車（`1900V〜5000V`）に耐える `CEEWireTypes.HEAVILY_INSULATED`（耐圧 `20000V`, 最大長 `32m`）を使用する。
2. **抵抗補正のスコープ限定**
   - `WireTypeMixin` による抵抗・耐熱補正は `CEEWireTypes.IRON_RAIL` のみに適用し、銅線・架線・他種ワイヤーの物理挙動を変更しない。
3. **セキュリティとリポジトリ衛生**
   - `run/`, `build/`, `libs/` は `.gitignore` 対象。テスト用ツール JAR や認証用ファイル、ワールドセーブを絶対にコミット・出力しない。
