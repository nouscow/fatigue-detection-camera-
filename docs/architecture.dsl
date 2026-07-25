workspace "疲劳监测摄像头" "基于人脸特征的疲劳检测系统架构模型" {

    model {
        // === People ===
        user = person "系统用户" "使用摄像头进行疲劳监测的操作员" "Person"
        admin = person "系统管理员" "管理人脸注册、查看会话记录、配置系统参数" "Admin"

        // === Software System ===
        fatigueSystem = softwareSystem "疲劳监测摄像头系统" "基于 JavaFX + OpenCV + ONNX Runtime 的实时疲劳检测桌面应用" "System" {
            // --- Container: JavaFX Desktop Client ---
            javafxApp = container "JavaFX 桌面客户端" "Java 17 + JavaFX 17, 提供可视化界面、视频渲染、系统托盘" "JavaFX" "Desktop" {
                // --- Components: Controller Layer ---
                mainController = component "MainController" "核心控制器, 协调所有服务, 处理帧回调与 UI 更新" "Controller"
                settingsDialog = component "SettingsDialog" "设置对话框, 管理各 SettingsPanel 子面板" "Controller"
                videoRenderer = component "VideoRenderer" "视频渲染器, 在 Canvas 上绘制人脸关键点与疲劳指标" "Controller"
                faceCardManager = component "FaceCardManager" "人脸卡片管理器, 动态展示检测到的人脸信息" "Controller"
                systemTrayManager = component "SystemTrayManager" "系统托盘管理, 最小化后继续监控" "Controller"
                networkMonitor = component "NetworkMonitor" "网络状态监控, 实时显示网络连接状态" "Controller"
                notificationPopup = component "NotificationPopup" "通知弹窗, 展示疲劳告警通知" "Controller"
                agentAdvisor = component "AgentAdvisor" "AI 建议栏, 展示 Agent 返回的疲劳缓解建议" "Controller"

                // --- Components: Service Layer ---
                cameraService = component "CameraService" "摄像头服务, 通过 JavaCV/OpenCV 采集 12fps 视频帧" "FrameSource"
                videoFileService = component "VideoFileService" "视频文件服务, 支持离线视频回放演示" "FrameSource"
                faceDetectorService = component "FaceDetectorService" "人脸检测服务, 以 SCRFD 500M (ONNX) 做主区域检测, MediaPipe Face Mesh (ONNX) 提供 478 关键点, SCRFD 不可用时回退 Haar 级联" "Detection"
                earCalculator = component "EarCalculator" "EAR 计算器, 基于眼部关键点计算眼睛纵横比" "Feature"
                mouthFeatureCalculator = component "MouthFeatureCalculator" "MAR 计算器, 基于嘴部关键点计算嘴巴纵横比" "Feature"
                headPoseEstimator = component "HeadPoseEstimator" "头部姿态估计器, 估算 yaw/pitch/roll 三轴角度" "Feature"
                irisTracker = component "IrisTracker" "虹膜追踪器, 追踪视线方向与注视区域" "Feature"
                fatigueJudge = component "FatigueJudge" "疲劳判定引擎, 加权滑动窗口 + 多维评分, 输出四级疲劳状态" "Decision"
                autoExposureService = component "AutoExposureService" "自动曝光服务, 动态调节帧亮度补偿" "Preprocess"
                frameProcessingService = component "FrameProcessingService" "帧处理服务, 组合 DetectionPipeline 与 AutoExposure" "Orchestration"
                faceRecognitionService = component "FaceRecognitionService" "人脸识别服务, ArcFace 512维嵌入 + 余弦相似度匹配" "Recognition"
                personRegistry = component "PersonRegistry" "人员注册表, 管理已注册人员的面部特征库" "Registry"
                demoService = component "DemoService" "演示模式服务, 模拟疲劳数据用于无摄像头环境" "Demo"
                sessionService = component "SessionService" "会话管理服务, 追踪监控会话的统计信息" "Session"

                // --- Components: Agent Layer ---
                agentClient = component "AgentClient" "AI Agent 客户端, 调用 OpenAI 兼容 API 获取疲劳缓解建议" "Agent"

                // --- Components: Infrastructure Layer ---
                detectionPipeline = component "DetectionPipeline" "检测流水线, 串联曝光→检测→特征→判定的完整处理链" "Pipeline"
                alarmService = component "AlarmService" "告警服务, 责任链模式, 支持多种告警处理器" "Alarm"
                soundAlarmHandler = component "SoundAlarmHandler" "声音告警处理器, 播放 WAV 告警音频" "Alarm"
                serviceRegistry = component "ServiceRegistry" "服务注册表, 统一管理服务生命周期 (start/stop/shutdown/reset)" "Lifecycle"

                // --- Components: Data Layer ---
                databaseManager = component "DatabaseManager" "数据库管理器, HikariCP 连接池, PostgreSQL 主库 + H2 降级" "Database"
                faceDataRepository = component "FaceDataRepository" "人脸数据仓储, 管理人脸嵌入向量的 CRUD" "Repository"
                appConfigRepository = component "AppConfigRepository" "配置仓储, 持久化应用配置到数据库" "Repository"
                auditLogger = component "AuditLogger" "审计日志, 记录 15+ 种系统事件" "Logging"

                // --- Components: Config ---
                appConfig = component "AppConfig" "应用配置 (单例), JSON 文件驱动, 支持热重载" "Config"
                themeManager = component "ThemeManager" "主题管理器, 支持 10 种 CSS 主题动态切换" "Config"

                // --- Components: Utility ---
                frameConverter = component "FrameConverter" "帧转换器, JavaCV Frame ↔ JavaFX Image 格式转换" "Util"
                landmarkValidator = component "LandmarkValidator" "关键点校验器, 验证人脸关键点的有效性" "Util"
            }
        }

        // === External Systems ===
        postgresql = softwareSystem "PostgreSQL 16" "持久化数据库, 存储人脸数据、会话记录、配置" "Database" {
            postgresContainer = container "PostgreSQL" "Docker 容器, 端口 5432" "PostgreSQL 16"
        }
        h2 = softwareSystem "H2 Database" "文件数据库, 当 PostgreSQL 不可用时自动降级（本地持久化）" "Database" {
            h2Container = container "H2 File" "嵌入式文件数据库（本地持久化）" "H2"
        }
        onnxModels = softwareSystem "ONNX Runtime" "机器学习推理引擎" "ML" {
            scrfdModel = container "scrfd_500m.onnx" "SCRFD 500M 端到端人脸检测模型, 主区域检测器 (WIDER FACE Easy 95.2%)" "Model"
            faceMeshModel = container "face_mesh.onnx" "MediaPipe Face Mesh 模型, 478 关键点 (关键点引擎)" "Model"
            arcfaceModel = container "arcface.onnx" "ArcFace 人脸识别模型, 512 维嵌入" "Model"
        }
        javacv = softwareSystem "JavaCV / OpenCV" "视频采集与图像处理" "CV" {
            opencvGrabber = container "OpenCVFrameGrabber" "摄像头帧采集器" "CV"
            opencvImgproc = container "opencv_imgproc" "图像预处理 (灰度、均衡化等)" "CV"
        }
        agentApi = softwareSystem "OpenAI 兼容 API" "AI 推理服务, 提供疲劳缓解建议" "External API"
        audioDevice = softwareSystem "音频设备" "播放告警声音" "Hardware"

        // === Relationships: System Context ===
        user -> fatigueSystem "使用摄像头进行疲劳检测"
        admin -> fatigueSystem "管理配置、注册人脸、查看记录"
        fatigueSystem -> postgresql "持久化存储人脸与会话数据"
        fatigueSystem -> onnxModels "加载 ML 模型进行推理"
        fatigueSystem -> javacv "采集视频帧并进行图像处理"
        fatigueSystem -> agentApi "调用 AI 服务获取疲劳缓解建议"

        // === Relationships: Container Level ===
        user -> javafxApp "通过 GUI 交互"
        admin -> javafxApp "通过设置界面管理"

        // === Relationships: Controller Layer ===
        mainController -> cameraService "切换摄像头源"
        mainController -> videoFileService "切换视频文件源"
        mainController -> frameProcessingService "提交帧处理"
        mainController -> sessionService "管理监控会话"
        mainController -> demoService "启用演示模式"
        mainController -> systemTrayManager "注册托盘回调"
        mainController -> networkMonitor "注册网络状态回调"
        mainController -> agentAdvisor "更新 AI 建议"
        mainController -> settingsDialog "打开设置对话框"

        videoRenderer -> earCalculator "获取 EAR 值"
        videoRenderer -> frameProcessingService "获取检测结果"
        videoRenderer -> detectionPipeline "获取关键点用于绘制"

        faceCardManager -> earCalculator "获取 EAR 值"
        faceCardManager -> fatigueJudge "获取疲劳状态"
        faceCardManager -> frameProcessingService "获取检测结果"

        // === Relationships: Service Layer ===
        cameraService -> opencvGrabber "采集视频帧"
        videoFileService -> opencvGrabber "读取视频文件"

        faceDetectorService -> faceMeshModel "执行 ONNX 推理"
        faceDetectorService -> landmarkValidator "校验关键点"

        detectionPipeline -> faceDetectorService "检测人脸"
        detectionPipeline -> earCalculator "计算 EAR"
        detectionPipeline -> mouthFeatureCalculator "计算 MAR"
        detectionPipeline -> headPoseEstimator "估计头部姿态"
        detectionPipeline -> irisTracker "追踪虹膜"
        detectionPipeline -> fatigueJudge "判定疲劳状态"
        detectionPipeline -> autoExposureService "自动曝光调节"
        detectionPipeline -> faceRecognitionService "识别人员身份"
        detectionPipeline -> personRegistry "查询人员库"

        frameProcessingService -> detectionPipeline "执行完整检测流水线"
        frameProcessingService -> autoExposureService "调节曝光"

        faceRecognitionService -> arcfaceModel "生成人脸嵌入向量"
        faceRecognitionService -> faceDataRepository "查询/存储人脸数据"
        faceRecognitionService -> personRegistry "匹配已注册人员"

        personRegistry -> faceDataRepository "加载人员特征"

        sessionService -> databaseManager "记录会话数据"

        agentClient -> agentApi "HTTP 请求"
        agentClient -> appConfigRepository "读取 Agent 配置"

        alarmService -> soundAlarmHandler "责任链分发"
        alarmService -> audioDevice "播放告警音频"

        // === Relationships: Infrastructure Layer ===
        detectionPipeline -> appConfig "读取阈值参数"

        databaseManager -> postgresContainer "连接 PostgreSQL"
        databaseManager -> h2Container "降级到 H2"
        databaseManager -> appConfig "读取数据库配置"

        serviceRegistry -> alarmService "注册并管理生命周期"

        appConfigRepository -> databaseManager "获取连接"

        // === Relationships: Config & Utility ===
        mainController -> appConfig "读写配置"
        mainController -> themeManager "切换主题"
        mainController -> auditLogger "记录操作审计"
        mainController -> frameConverter "转换帧格式"

        faceDetectorService -> opencvImgproc "图像预处理"

        // === Relationships: Settings Panels ===
        settingsDialog -> appConfig "读写配置"
        settingsDialog -> mainController "热重载配置"
    }

    views {
        // === System Context Diagram ===
        systemContext fatigueSystem "SystemContext" {
            include *
            autolayout lr
            title "疲劳监测系统 - 系统上下文图"
            description "系统与外部参与者和系统的交互关系"
        }

        // === Container Diagram ===
        container javafxApp "Container" {
            include *
            autolayout tb
            title "疲劳监测系统 - 容器图"
            description "JavaFX 桌面客户端内部的主要组件划分"
        }

        // === Component Diagram: Controller Layer ===
        components mainController "ControllerLayer" {
            include mainController settingsDialog videoRenderer faceCardManager
            include systemTrayManager networkMonitor notificationPopup agentAdvisor
            autolayout lr
            title "控制器层 - 组件图"
            description "负责 UI 交互、事件分发和视图更新的控制器组件"
        }

        // === Component Diagram: Service Layer ===
        components detectionPipeline "ServiceLayer" {
            include cameraService videoFileService faceDetectorService
            include earCalculator mouthFeatureCalculator headPoseEstimator irisTracker
            include fatigueJudge autoExposureService frameProcessingService
            include faceRecognitionService personRegistry demoService sessionService
            include agentClient
            autolayout lr
            title "服务层 - 组件图"
            description "核心业务逻辑: 视频采集、人脸检测、特征计算、疲劳判定、AI 建议"
        }

        // === Component Diagram: Pipeline ===
        components detectionPipeline "PipelineDetail" {
            include detectionPipeline
            include faceDetectorService earCalculator mouthFeatureCalculator
            include headPoseEstimator irisTracker fatigueJudge autoExposureService
            include faceRecognitionService personRegistry
            autolayout lr
            title "检测流水线 - 详细视图"
            description "DetectionPipeline 串联的完整处理链: 曝光→检测→特征→判定"
        }

        // === Component Diagram: Infrastructure Layer ===
        components databaseManager "InfrastructureLayer" {
            include databaseManager faceDataRepository appConfigRepository
            include alarmService soundAlarmHandler
            include serviceRegistry auditLogger
            include appConfig themeManager
            include frameConverter landmarkValidator
            autolayout lr
            title "基础设施层 - 组件图"
            description "数据库、告警、日志、配置等横切关注点"
        }

        // === Component Diagram: Data Flow ===
        dynamic mainController "FrameProcessingFlow" "帧处理数据流" {
            cameraService -> mainController "Frame"
            mainController -> frameProcessingService "processFrame(frame)"
            frameProcessingService -> detectionPipeline "processFrame(frame)"
            detectionPipeline -> autoExposureService "adjustBrightness(frame)"
            detectionPipeline -> faceDetectorService "detectFaces(frame)"
            detectionPipeline -> earCalculator "calculate(faces)"
            detectionPipeline -> mouthFeatureCalculator "calculate(faces)"
            detectionPipeline -> headPoseEstimator "estimate(faces, frame)"
            detectionPipeline -> irisTracker "track(faces)"
            detectionPipeline -> fatigueJudge "update(ear, threshold, confidence)"
            detectionPipeline -> faceRecognitionService "identify(frame, face)"
            detectionPipeline -> mainController "PipelineResult"
            mainController -> videoRenderer "updateVideo(frame, result)"
            mainController -> faceCardManager "updateCards(result)"
            autolayout lr
            title "帧处理数据流 - 时序图"
            description "从摄像头采集到 UI 渲染的完整数据处理链路"
        }

        // === Style Definitions ===
        styles {
            element "Person" {
                shape Person
                background #08427B
                color #ffffff
                fontSize 22
            }
            element "Admin" {
                shape Person
                background #1168BD
                color #ffffff
                fontSize 22
            }
            element "System" {
                background #1168BD
                color #ffffff
                fontSize 22
            }
            element "Desktop" {
                shape Box
                background #2D9B27
                color #ffffff
                fontSize 18
            }
            element "Database" {
                shape Cylinder
                background #438DD5
                color #ffffff
                fontSize 18
            }
            element "ML" {
                shape Box
                background #E07713
                color #ffffff
                fontSize 18
            }
            element "CV" {
                shape Box
                background #9FE0F6
                color #000000
                fontSize 18
            }
            element "External API" {
                shape Box
                background #DDA600
                color #ffffff
                fontSize 18
            }
            element "Hardware" {
                shape Box
                background #666666
                color #ffffff
                fontSize 16
            }
            element "Controller" {
                shape Component
                background #59C18F
                color #ffffff
                fontSize 16
            }
            element "Detection" {
                shape Component
                background #E07713
                color #ffffff
                fontSize 16
            }
            element "Feature" {
                shape Component
                background #F5A623
                color #ffffff
                fontSize 16
            }
            element "Decision" {
                shape Component
                background #D4351C
                color #ffffff
                fontSize 16
            }
            element "Pipeline" {
                shape Component
                background #B7282E
                color #ffffff
                fontSize 16
            }
            element "Orchestration" {
                shape Component
                background #7B68EE
                color #ffffff
                fontSize 16
            }
            element "Recognition" {
                shape Component
                background #9B59B6
                color #ffffff
                fontSize 16
            }
            element "Registry" {
                shape Component
                background #8E44AD
                color #ffffff
                fontSize 16
            }
            element "Alarm" {
                shape Component
                background #E74C3C
                color #ffffff
                fontSize 16
            }
            element "Lifecycle" {
                shape Component
                background #34495E
                color #ffffff
                fontSize 16
            }
            element "Repository" {
                shape Component
                background #2980B9
                color #ffffff
                fontSize 16
            }
            element "Config" {
                shape Component
                background #7F8C8D
                color #ffffff
                fontSize 16
            }
            element "Util" {
                shape Component
                background #95A5A6
                color #ffffff
                fontSize 14
            }
            element "Logging" {
                shape Component
                background #1ABC9C
                color #ffffff
                fontSize 16
            }
            element "Session" {
                shape Component
                background #E67E22
                color #ffffff
                fontSize 16
            }
            element "Demo" {
                shape Component
                shape Component
                background #16A085
                color #ffffff
                fontSize 16
            }
            element "Agent" {
                shape Component
                background #F39C12
                color #ffffff
                fontSize 16
            }
            element "Preprocess" {
                shape Component
                background #27AE60
                color #ffffff
                fontSize 16
            }
            element "FrameSource" {
                shape Component
                background #2ECC71
                color #ffffff
                fontSize 16
            }
            element "Model" {
                shape Cylinder
                background #E07713
                color #ffffff
                fontSize 14
            }
        }
    }

    configuration {
        styles {
            element "Person" {
                shape Person
                background #08427B
                color #ffffff
            }
        }
    }
}
