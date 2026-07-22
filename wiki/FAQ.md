# 常见问题

## 环境与构建

### Q: 启动报错 "JavaFX runtime components are missing"

A: 使用 `mvnw javafx:run` 启动，不要直接 `java -jar`。JavaFX 需要通过 Maven 插件注入模块路径。

### Q: 编译报错 "Unsupported JavaFX configuration"

A: 确保 JDK 版本为 17，且 `pom.xml` 中 `javafx-maven-plugin` 已配置 `--enable-native-access=ALL-UNNAMED`。

### Q: 模型文件下载失败

A: 从 `models/README.md` 获取下载地址。国内可使用 hf-mirror.com 镜像。模型文件不纳入 Git，必须手动下载。

### Q: Maven Wrapper 报错

A: 确保 `mvnw`（Linux/Mac）有执行权限：`chmod +x mvnw`。Windows 使用 `mvnw.cmd`。

## 摄像头与检测

### Q: 摄像头画面黑屏

A: 检查是否有其他程序占用摄像头。确认 `config.json` 中 `camera.index` 正确（通常为 0）。尝试切换到视频文件演示模式。

### Q: 检测不到人脸

A: 确保光线充足、面部正对摄像头。检查 `models/` 目录下模型文件是否存在。低光照环境下系统会自动调节曝光。

### Q: 多人脸检测时 ID 切换频繁

A: 已知限制。多人脸场景下 ID 基于面积排序，边缘裁剪脸已跳过 pitchJump 时序检查以减少污染。

### Q: 佩戴眼镜时 EAR 不准确

A: 已知限制。眼镜反光可能干扰眼部关键点检测。可尝试调整 `ear.threshold` 参数。

### Q: 仰视/俯视时眼部轮廓消失

A: 已优化。当 |yaw| > 45° 时远侧轮廓因透视收缩跳过绘制，|headPitch| > 15° 时切换宽松验证恢复绘制。

## 数据库

### Q: PostgreSQL 连接失败

A: 系统会自动降级为 H2 内存数据库。如需使用 PostgreSQL，确认容器/服务已启动，`config.json` 中数据库配置正确。

### Q: H2 数据库数据丢失

A: H2 为内存数据库（`MODE=PostgreSQL`），应用关闭后数据不保留。如需持久化请使用 PostgreSQL。

## AI 智能体

### Q: AI 智能体不工作

A: 默认关闭。需在设置面板中启用，填写 OpenAI 兼容 API 的 Key 和地址。支持 30 秒超时 + 2 次重试。

### Q: API Key 安全

A: 建议编辑 `secrets.properties` 文件填写 API Key，不要在界面上暴露。

## 主题与 UI

### Q: 主题切换不生效

A: 确认 `config.json` 中 `ui.theme` 字段正确。10 套主题：lavender / dark / forest / minimal / sunshine / techblue / morandi / cyber / earth / accessible。

### Q: 系统托盘不显示

A: 部分 Linux 桌面环境不支持 AWT SystemTray。Windows 10/11 正常支持。

## 已知问题

| ID | 问题 | 严重性 | 状态 |
|----|------|--------|------|
| KI-001 | 低光照检测成功率下降 | 中 | 已启用自动曝光缓解 |
| KI-002 | 佩戴眼镜时 EAR 不准确 | 中 | 已知限制 |
| KI-003 | 多人脸 ID 切换频繁 | 低 | 已优化 |
| KI-004 | ONNX 模型首次加载耗时 ~2s | 低 | 已知限制 |
| KI-005 | 半脸出画时眼眶可能消失 | 中 | 待增加降级逻辑 |
