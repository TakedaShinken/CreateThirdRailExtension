# Phase 0 API Investigation Report

Decompiled inspection of upstream dependencies for Minecraft `1.21.1` / NeoForge `21.1.267`:
- `Create: Infinite Railways 0.3.1` (`infiniterailways`, Modrinth `vxjWPILz:ydCa8OFZ`)
- `Railways Untold 1.2.2` (`railwaysuntold`, Modrinth `R7r9n6Wu:guWxFvi4`)
- `Create: Electro Energetics 1.1.4` (`electroenergetics`, version string `1.21.1-1.1.4`, Modrinth `qYJdIoAx:ZMfRgLy5`)

---

## 1. Create: Electro Energetics (`1.21.1-1.1.4`)

### 1.1 Third Rail Architecture (Non-Block Span System)
Confirmed from `CEEWireTypes`, `CatenaryModule`, `RailContactShoeBlock`, `RailContactShoeMovementBehaviour`, and official Ponder NBT `assets/electroenergetics/ponder/third_rail.nbt`:

- **Support Block**: `electroenergetics:connector` (`CEEBlocks.CONNECTOR`, `ConnectorBlock`)
  - Official Ponder BlockState: `facing=up`, `style=short`, `logged_state=dry`
  - Node ID: `0` (`new InWorldNode(0, pos)`)
  - Node Local Position (`STYLE = SHORT`): `VecHelper.CENTER_OF_ORIGIN = (0.5, 0.5, 0.5)` -> world Y = `trackY + 0.5`
  - Placement relative to track center (`create:track` at `(tx, trackY, tz)`):
    - Lateral offset: **`2.0` blocks** perpendicular to track center (`pos=[0,1,2]` vs track `[0,1,4]`)
    - Vertical level: **same block Y as track (`trackY`)**
- **Third Rail Conductor Span (`WireType`)**: `CEEWireTypes.IRON_RAIL.get()` (`electroenergetics:iron_rail`)
  - `sag = 0.0F` (zero sag -> matched by `CatenaryModule.buildCircuit`: `wireType().getSag() == 0.0F || wireData instanceof CatenaryConnectionData`)
  - `thickness = 0.25F`
  - `maxLength = CEEConfigs.server().maxBusWireLength.get()` (default **`8` meters**)
  - `resistance = CEEConfigs.server().resistanceValues.ironRailResistance.get()` (default **`0.003` Ohms/m = `3.0 mΩ/m`**)
  - `maxTemperature = 15000.0`
- **Collector (`electroenergetics:rail_contact_shoe`)**:
  - `CEEPantographTypes.RAIL_CONTACT_SHOE = new PantographType(reach=1.0F, backOffset=0.0F, topOffset=-0.75F, sidewaysReach=0.5F)`
  - `CatenaryModule.buildCircuit` acceptance box around closest point on span segment:
    - `|distance.z| < 0.5` (lateral tolerance `±0.5` blocks)
    - `|distance.y| < 0.5` (vertical tolerance `±0.5` blocks)
    - `|distance.x| < (distance.y + 0.5) * 0.2 + 0.125` (`0.125..0.325` blocks longitudinal; continuous connected spans project with `t in [0,1]` giving `~0` longitudinal error)
  - Mounted on bogie-level carriage exterior (`y = trackY + 1`, lateral `±2`, `FACING` outward perpendicular to assembly direction via `isSidewaysPantograph() == true`).

### 1.2 Electrical Resistance & Voltage Comparison (Overhead vs Third Rail)

| WireType | Registry ID | Resistance (Ω/m) | Max Length (m) | Max Temp | Insulation Voltage | Usage |
| :--- | :--- | :---: | :---: | :---: | :---: | :--- |
| **Catenary (Overhead)** | `CatenaryConnectionData` (`COPPER`) | `0.005` (`5.0 mΩ/m`) | `64` (`maxCatenaryLength`) | `5000.0` | Bare (`0 V`) | Overhead lines |
| **Third Rail** | `electroenergetics:iron_rail` | `0.003` (`3.0 mΩ/m`) | `8` (`maxBusWireLength`) | `15000.0` | Bare (`0 V`) | Live third rail spans |
| **Standard Wire** | `electroenergetics:standard` | `0.005` (`5.0 mΩ/m`) | `128` | `3540.0` | `1500 V` (**INSUFFICIENT** for 1900-5000V trains!) | Do NOT use for train bypass |
| **Heavily Insulated** | `electroenergetics:heavily_insulated` | `0.005` (`5.0 mΩ/m`) | `32` | `5000.0` | **`20000 V`** (`660 kΩ` insul.) | **Selected for underground/bridge gap bypasses & parallel feeders** |

- Train operating voltage (`CVoltages`): `trainMinVoltage = 1900 V`, `trainMaxVoltage = 5000 V`, acceleration power `40 kW`, cruise power `20 kW`.
- Both catenary and third rail incur distance-proportional resistance (`WireAssemblerModule.loadLazyConnections`: `connectionData.resistance * connectionData.wireData.length`).
- **Mitigation hook**: `WireType.getResistance()` and `WireType.getMaxTemperature()` (via MixinExtras `@ModifyReturnValue`, scoped strictly to `this == CEEWireTypes.IRON_RAIL.get()`). Also supports optional physical parallel feeder cables using `CEEWireTypes.HEAVILY_INSULATED.get()`.

### 1.3 Server-Side Infrastructure API
- `InfrastructureSavedData sd = InfrastructureSavedData.load(ServerLevel level);`
- Register block nodes: `((ElectricalDeviceBlock) state.getBlock()).ensureNodesExist(level, pos, state);`
- Idempotency check: `sd.isConnected(new InWorldNode(0, posA), new InWorldNode(0, posB))`
- Connect span: `sd.connect(new InWorldNode(0, posA), new InWorldNode(0, posB), wireType)` (automatically registers in `WireSimulationState`, indexes 16x16x16 sections, syncs to clients via `WireSync`, and marks dirty).

---

## 2. Create: Infinite Railways (`0.3.1`) & Railways Untold (`1.2.2`)

### 2.1 Verified Mod IDs & Versions
- `infiniterailways`: `0.3.1`
- `railwaysuntold`: `1.2.2` (NOTE: no underscore)
- `electroenergetics`: `1.21.1-1.1.4`

### 2.2 Hook Points (Minimal Mixin Delegation)
1. **`com.infiniterailways.graph.LineTier#overheadWires()`** (`@ModifyReturnValue`):
   - Overrides per-tier overhead wire enablement directly from `ThirdRailConfig` (`mainLineOverhead` / `branchLineOverhead`), allowing independent ON/OFF and dual-electrification coexistence with third rail.
2. **`com.infiniterailways.placement.OverheadWires#string(...)`** (`@Inject(at = @At("TAIL"))`):
   - Always called by `SegmentTrackPlacer.placeSegment(...)` after `TrackSupportPlacer.clearAndSupport(...)` completes — even when overhead wires are disabled.
   - Provides `ServerLevel level`, `Waypoint p0`, `Waypoint p1`, `List<SegmentTrackPlacer.Laid> tracks` (1 for single, 2 for dual with full Bezier samples), `List<Integer> sides` (outer sign per dual track), and `List<SegmentTrackPlacer.Laid> laid` (includes crossover legs when `laid.size() > tracks.size()`).
   - Segment tier is obtained from `OverheadWires.SEGMENT_TIERS.get(ChunkTrackPlacer.segKey(p0, p1))`.
   - Running at `TAIL` guarantees that in dual-electrification mode, overhead masts/portals are already placed so our clearance checker avoids colliding with them.
3. **`com.infiniterailways.placement.OverheadWires#stringStation(ServerLevel, StationCatalog.Layout, boolean)`** (`@Inject(at = @At("TAIL"))`):
   - Always called by `StationPlacer` immediately after station schematic pasting and `configureStationBlocks`, even when `wired == false`.
   - Provides `StationCatalog.Layout` (`tracks()`, `trackLow()`, `trackHigh()`, `isNS()`, `buildingSide()`, `footprint()`, `trackBlock(lateral, at)`).
   - Station `LineTier` is captured via a minimal `StationPlacer` thread-local context around the `stringStation` call (or looked up from `LineTier.stationTier`).
4. **`com.infiniterailways.network.RouteNetwork#reset(MinecraftServer)`** (`@Inject(at = @At("TAIL"))`):
   - Clears `PendingConnectionSavedData` when `/railway reset confirm` is executed.
5. **`com.infiniterailways.placement.NetworkRepair#check(...)`** (`@Inject(at = @At("TAIL"))`):
   - Idempotently triggers third-rail gap/missing-span verification on already-built stations and segments during `/railway repair` even when track blocks themselves are intact.
