package com.fatigue.controller.settings;

import com.fatigue.db.AppConfigRepository;
import com.fatigue.db.DatabaseManager;
import com.fatigue.service.FaceDetectorService;
import com.fatigue.service.PersonRegistry;
import javafx.stage.Window;

/**
 * 面板构造所需的共享依赖。
 *
 * <p>
 * 避免每个面板单独传递一堆参数，统一封装为一个 record。
 * </p>
 *
 * @param owner
 *            父窗口（用于弹出对话框/文件选择器）
 * @param faceDetectorService
 *            人脸检测服务（检测面板用于重载模型）
 * @param personRegistry
 *            人脸注册管理器（个人档案面板使用，可为 null）
 * @param dbManager
 *            数据库管理器（个人档案面板使用，可为 null）
 * @param appConfigRepo
 *            配置仓储（智能体面板用于持久化 agent 配置到数据库，可为 null）
 */
public record SettingsContext(Window owner, FaceDetectorService faceDetectorService, PersonRegistry personRegistry,
        DatabaseManager dbManager, AppConfigRepository appConfigRepo) {
}
