# 测试覆盖率提升任务 — 未完成交接文档

## 任务概述

**目标**: 将 JaCoCo 行覆盖率从 18.1% 提升到 90% 以上  
**分支**: `2026-07-24-code-improvement`（基于 develop 的 `3fdeff9`）  
**远程**: Gitee `dekao_nous/team-emergency-Food`

---

## 当前进度

### 已完成

1. **pom.xml 修改**（已修改未提交）
   - 添加 JaCoCo 0.8.12 插件（配置了 ASCII 安全路径避免中文路径问题）
   - 添加 mockito-junit-jupiter 5.11.0 依赖

2. **第一轮测试编写** — 新增 53 个测试文件，覆盖所有包
   - model 包: FatigueStateTest, FatigueReportTest, DetectionResultTest, FaceLandmarksTest, BusinessExceptionTest, ErrorCodeTest
   - config 包: AppConfigTest, ThemeTest, ThemeManagerTest
   - service 包: AgentClientTest, OpenAiCompatibleProviderTest, FrameProcessingServiceTest, SessionServiceTest, FaceRecognitionServiceTest, PersonRegistryTest, AutoExposureServiceTest, HeadPoseEstimatorTest, IrisTrackerTest, MouthFeatureCalculatorTest, FrameProcessingResultTest, DemoServiceTest, DataExportServiceTest
   - util 包: FileResolverTest, ModelFileManagerTest, NetworkUtilsTest, FrameConverterTest
   - detection 包: SCRFDModelTest, MediaPipeFaceMeshModelTest, FaceDetectionModelTest
   - alarm 包: SoundAlarmHandlerTest
   - audit 包: AuditEventTest, AuditLoggerTest
   - controller 包: MainControllerTest, VideoRendererTest, FaceCardManagerTest, NetworkMonitorTest, AgentAdvisorTest, NotificationPopupTest, SessionDetailDialogTest, SettingsDialogTest, SystemTrayManagerTest
   - controller.settings 包: SettingsUtilsTest, SettingsContextTest, PanelSaveResultTest, AlarmPanelTest, DetectionPanelTest, AgentPanelTest, DemoPanelTest, NotificationPanelTest, AudioTrimDialogTest

3. **第二轮测试补充** — 针对低覆盖率类增强
   - FaceDetectorServiceTest (1091行, 65个测试)
   - FaceRecognitionServiceTest 增强 (1234行, 78个测试)
   - CameraServiceTest (301行, 12个测试)
   - VideoFileServiceTest (287行, 15个测试)
   - DefaultPromptBuilderTest (195行, 18个测试)
   - FaceDataRepositoryTest 增强 (679行, 42个测试)

4. **测试结果**: 1208+ 测试全部通过，BUILD SUCCESS

### 当前覆盖率（第二次测量）

| 包 | 总行数 | 未覆盖行 | 行覆盖率 |
|---|--------|---------|---------|
| com.fatigue.model | 361 | 26 | **93%** |
| com.fatigue.config | 326 | 31 | **90%** |
| com.fatigue.service.audit | 55 | 0 | **100%** |
| com.fatigue.exception | 38 | 0 | **100%** |
| com.fatigue.service.lifecycle | 60 | 2 | **97%** |
| com.fatigue.db.entity | 145 | 8 | **94%** |
| com.fatigue.service.alarm | 110 | 30 | 73% |
| com.fatigue.db | 546 | 209 | 62% |
| com.fatigue.service | 1980 | 1073 | 46% |
| com.fatigue.service.pipeline | 360 | 185 | 49% |
| com.fatigue.util | 499 | 285 | 43% |
| com.fatigue.service.detection | 314 | 219 | 30% |
| com.fatigue.service.agent | 37 | 30 | 19% |
| com.fatigue.controller | 1494 | 1388 | 7% |
| com.fatigue.controller.settings | 1108 | 1092 | 1% |
| com.fatigue.tools | 74 | 74 | 0% |
| com.fatigue (flat) | 85 | 85 | 0% |
| **总计** | **7592** | **4737** | **37.6%** |

---

## 未完成工作

### 需重点补充的类（按影响排序）

| 优先级 | 类 | 包 | 未覆盖行 | 当前覆盖率 | 说明 |
|--------|-----|-----|---------|-----------|------|
| 1 | **MainController** | controller | 485 | 0% | 大型JavaFX控制器，需mock所有service依赖，用反射设置@FXML字段 |
| 2 | **FaceDetectorService** | service | ~200 | ~57% | 第二轮已补充但仍有大量未覆盖分支（ONNX推理路径） |
| 3 | **ProfilePanel** | settings | 331 | 0% | 设置面板，需mock JavaFX控件+AppConfig |
| 4 | **FaceRecognitionService** | service | ~100 | ~68% | 第二轮已补充，剩余为ONNX推理/对齐等复杂路径 |
| 5 | **FaceCardManager** | controller | 268 | 5% | 多脸监控卡片管理，需mock JavaFX |
| 6 | **DetectionPipeline** | pipeline | 170 | 37% | 检测流水线，需mock模型依赖 |
| 7 | **SCRFDModel** | detection | 147 | 29% | SCRFD人脸检测模型，NMS/anchor逻辑可测 |
| 8 | **FaceDataRepository** | db | 111 | 74% | 需补充更多H2数据库测试 |
| 9 | **AlarmPanel** | settings | 183 | 0% | 报警设置面板 |
| 10 | **DetectionPanel** | settings | 153 | 0% | 检测参数设置面板 |
| 11 | **CameraService** | service | ~50 | ~53% | 第二轮已补充，剩余为OpenCV路径 |
| 12 | **SessionDetailDialog** | controller | 158 | 0% | 会话详情对话框 |
| 13 | **AudioTrimDialog** | settings | 102 | 2% | 音频裁剪对话框 |
| 14 | **AgentPanel** | settings | 104 | 0% | AI代理设置面板 |
| 15 | **ModelFileManager** | util | 179 | 18% | 模型文件管理，含文件遍历/链接解析 |
| 16 | **VideoRenderer** | controller | 165 | 19% | 眼部标注绘制，需mock Canvas |
| 17 | **DemoPanel** | settings | 77 | 0% | 演示模式面板 |
| 18 | **NotificationPanel** | settings | 50 | 0% | 通知设置面板 |
| 19 | **DefaultPromptBuilder** | agent | ~10 | ~64% | 提示词构建器 |
| 20 | **MediaPipeFaceMeshModel** | detection | 72 | 33% | MediaPipe模型包装 |

### 覆盖率差距分析

- **当前**: 37.6%（2855/7592 行已覆盖）
- **目标**: 90%（需覆盖 6833 行）
- **差距**: 还需覆盖约 **3978 行**
- **最大缺口**: controller + controller.settings 共 2480 行未覆盖（占缺口的 62%）

---

## 关键技术细节

### JaCoCo 中文路径问题
项目路径 `D:\实训\team-emergency-Food` 包含中文字符，导致 JaCoCo agent 写 exec 文件失败。已在 pom.xml 中配置 `${java.io.tmpdir}/jacoco.exec` 作为替代路径。JaCoCo 报告生成在 `target/site/jacoco/`。

### 测试运行命令
```bash
# 通过 Python subprocess 运行（避免 cmd.exe 编码问题）
python3 -c "
import subprocess, os
env = os.environ.copy()
env['JAVA_HOME'] = r'C:\Program Files\Zulu\zulu-17'
result = subprocess.run(
    [r'D:\实训\team-emergency-Food\mvnw.cmd', 'clean', 'test', '-q'],
    capture_output=True, text=True, encoding='utf-8', errors='replace',
    cwd=r'D:\实训\team-emergency-Food', env=env, timeout=300
)
print('RC:', result.returncode)
"
```

### 测试模式（已有4种模式）
- **(A) H2 集成测试**: 使用 TestDbHelper 通过反射注入 HikariDataSource
- **(B) Mockito 单元测试**: @ExtendWith(MockitoExtension.class) + @Mock
- **(C) 纯单元测试**: 手写 stub，无需框架
- **(D) 反射测试**: 通过反射访问私有字段/方法，测试 JavaFX 控制器逻辑

### 测试约定
- 所有测试类在 `com.fatigue` 扁平包中（无子包）
- 使用 `@DisplayName` 中文描述
- 使用 `@Nested` 分组
- 使用 `@TestMethodOrder(OrderAnnotation.class)` + `@Order(N)` 顺序执行

### 已有测试文件总数
65 个测试文件，总计约 18,000+ 行测试代码

---

## Git 状态

### 未提交修改
```
M  pom.xml                                    # JaCoCo + mockito-junit-jupiter
M  docs/CHANGELOG.md                          # 文档更新
M  src/test/java/com/fatigue/FaceDataRepositoryTest.java  # 增强
```

### 未跟踪的新文件（53个测试文件）
所有新增测试文件在 `src/test/java/com/fatigue/` 目录下，详见上方文件列表。

### 待清理的临时文件
- `jacoco-check.txt`, `jacoco-snippet.txt`, `test-output.txt`, `test-output2.txt`, `test-output3.txt`
- `C：Userszhiwu.qoderworkcnworkspacemrbrht0qkmxgpxxbfileresolver.patch`
- `C：Userszhiwu.qoderworkcnworkspacemrbrht0qkmxgpxxbmodelmanager.patch`

---

## 下一步建议

1. **优先处理 Controller 层**（占缺口 62%）
   - MainController: 用反射注入 mock service，测试 initialize()、事件处理、状态转换
   - FaceCardManager: 测试卡片生命周期管理
   - Settings 面板: 逐个测试 save/load 逻辑

2. **增强 Detection/Pipeline 测试**
   - DetectionPipeline: mock 模型对象，测试流水线各阶段
   - SCRFDModel: 测试 NMS、anchor 生成等纯计算逻辑

3. **增强 Util 测试**
   - ModelFileManager: 测试文件遍历、链接解析逻辑

4. **考虑排除不可测代码**
   - `com.fatigue.tools.GenSounds`（74行）是开发工具，可考虑从覆盖率计算中排除
   - `com.fatigue.App` 和 `com.fatigue.Launcher`（85行）是 JavaFX Application 入口，需要 TestFX 才能有效测试
   - 可在 pom.xml JaCoCo 配置中添加 exclude 规则

5. **运行验证**
   ```bash
   mvn clean test jacoco:report
   # 检查 target/site/jacoco/index.html
   ```

6. **最终提交**
   - 先提交 pom.xml 变更
   - 再分批提交测试文件
   - 或一次性提交所有变更
