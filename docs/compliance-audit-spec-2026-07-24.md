# 合规自查报告：specmd 开发标准落实情况

- 审计日期：2026-07-24
- 审计对象：2026-07-24 落地的 P1 人脸识别重启失效修复（方案 A–E）
- 对照基准：`docs/spec.md` 第九章（§9.2–§9.5）

> 说明：本次修复（方案 A–E）涉及 `DetectionPipeline.java`、`FaceRecognitionService.java`、`DatabaseManager.java`、`AppConfig.java`、`config.json` 及 `docs/*`。以下逐条核对 spec.md §9 的要求，区分「已合规」「未验证」「偏差」「spec.md 自身问题」。

---

## 一、§9.3 AI 开发标准

| 条目 | 状态 | 证据 / 说明 |
|------|------|------------|
| 生成代码必须通过编译和类型检查 | ⚠️ 未验证 | 本机环境仅有 `maven-wrapper.properties`，无 `maven-wrapper.jar`，且 `~/.m2` 未缓存 `onnxruntime` 等依赖，`mvnw compile` 实际无法跑通。已改用静态引用检查（grep 确认 `eyePositionValid`、`shutdown()`、`AUTO_SERVER` 移除、`asyncFaceIdentities.set` 引用一致、无断链）。该限制已在 `diagnosis-face-recognition-restart.md` §9 明示。**属环境限制，非代码错误，但严格意义上「编译通过」未获实证。** |
| 新增公共方法必须包含 Javadoc | ✅ 合规 | `DetectionPipeline.shutdown()` 为 public 方法，已加 Javadoc（`DetectionPipeline.java:720-722`）。`FaceRecognitionService.eyePositionValid()` 为 private 方法，按标准本可不写，但同样补了 Javadoc（`FaceRecognitionService.java:678-681`），超出要求。 |
| 算法相关代码必须附带公式说明 | ✅ 合规 | 方案 B 未引入新算法公式，仅放宽五官门控（`passCount>=3` 或 `passCount>=2 且眼位可靠`）；其几何判定复用既有 `isInNoseRegion` / `checkLeftRightEyePosition` / `checkEyeNoseRelationship` / `computePointSpread`，判定逻辑均有行内注释。 |
| 配置项变更必须同步更新 config.json 和本文档 | ⚠️ 部分合规 | `config.json` 已同步：`fallbackUrl`（line 47）移除 `AUTO_SERVER`，保留 `MODE=PostgreSQL`。**但 spec.md §5.1 的 config.json 样例根本没有 `database` 块 / `database.fallbackUrl` 字段**——数据库配置是后加功能，spec.md 从未收录。因此「本文档」无可同步之处，属 spec.md 自身文档债务（见第四节）。（注：2026-07-24 已据本审计在 spec.md §5.1 补入 database 配置块，该债务已消除。） |
| 模型文件不纳入版本控制 | ✅ 合规 | 未改动模型纳入策略；`arcface.onnx` 本就由 `.gitignore` 排除。 |

## 二、§9.4 代码风格

| 条目 | 状态 | 说明 |
|------|------|------|
| 缩进 4 空格 / 行宽 120 / 命名规范 | ✅ 合规 | 本次新增代码沿用既有 4 空格缩进与命名约定。 |
| import 禁止 `*` 通配符 | ⚠️ 未恶化（历史债务） | 本次新增代码**未引入**任何 `*` import（合规）。但 grep 显示代码库内早已大量存在 `import java.util.*;` 等（`AppConfig.java:12`、`MainController.java:7`、`SCRFDModel.java:18`、`FaceRecognitionService.java:22` 自身即是）。这是历史债务，非本次引入。 |

## 三、§9.5 分支策略 & §9.2 提交规范

| 条目 | 状态 | 说明 |
|------|------|------|
| §9.5 修复应在 `fix/*` 分支 | ⚠️ 偏差 | 改动目前落在 `develop` 工作区，尚未提交，也未另开 `fix/face-recognition-restart` 分支。 |
| §9.2 提交格式 `<type>(<scope>): <desc>` | ⚠️ 偏差（轻微） | `CHANGELOG.md` 使用 `## 2026-07-24 — ...` 标题，而非 `<type>(<scope>):` 格式。提交规范本针对 commit message，CHANGELOG 属变更记录，格式可商榷；若要求严格一致，提交时应采用规范格式。 |

## 四、spec.md 自身不准确（反向发现，影响合规判定）

1. **技术栈版本冲突**：spec.md §1.2 标注 JavaFX 21 / ONNX 1.15.0 / SQLite，与实际代码（JavaFX 17 / ONNX 1.17.0 / PostgreSQL+H2 文件模式）不符。
2. **缺少 database 配置文档**：§5.1 的 config.json 完整样例无 `database` 块，而实际 `config.json` 与代码均已使用 `database.fallbackUrl`。
3. **状态标记失真**：spec.md 标「状态: 有效」，但上述两处已与实际脱节，使「有效」名不副实。

---

## 五、结论

- **确已合规**：公共方法 Javadoc、config.json 同步（运行时覆盖项）、未新增 `*` import、代码风格一致。
- **未能验证**：编译/类型检查（环境限制，已披露于 diagnosis.md §9）。
- **可控偏差（可立即修正）**：未开 `fix/*` 分支、CHANGELOG 格式、spec.md §5.1 缺 database 块。
- **非本次引入、但影响合规判断**：spec.md 技术栈过时、缺 database 文档——属文档债务。

## 六、建议补救项（待确认后执行）

1. 开 `fix/face-recognition-restart` 分支并提交方案 A–E（用规范 commit 格式）。
2. 在 spec.md §5.1 补 `database` 配置块（含 `fallbackUrl` 说明）。
3. 在可编译环境中跑 `mvn test` 做回归实证。
4. （可选）清理历史 `*` import 债务。
