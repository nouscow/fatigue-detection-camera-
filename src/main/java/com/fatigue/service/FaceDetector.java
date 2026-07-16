package com.fatigue.service;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.model.FaceQuality;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.RectVector;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 人脸检测服务 — 基于 ONNX Runtime + MediaPipe Face Mesh ONNX 模型
 *
 * <p>技术方案：使用 ONNX Runtime Java API 加载 MediaPipe Face Mesh 的 ONNX 模型，
 * 原生支持 NHWC 输入布局，无需修改模型图结构。</p>
 *
 * <p>【模型文件】
 * 需要手动下载 face_mesh.onnx 放入项目根目录的 models/ 文件夹。
 * 模型输入：NHWC [1, 256, 256, 3] RGB 图像，像素值 0–1。
 * 模型输出：478 个面部关键点的 (x, y, z) 坐标。
 * </p>
 *
 * <p>【李】这是整个项目最核心的模块。实现步骤：
 * <ol>
 *   <li>将 Frame 转为 OpenCV Mat（BGR），再转为 NHWC float 数组（RGB, 归一化）</li>
 *   <li>通过 ONNX Runtime 推理，获取关键点坐标</li>
 *   <li>构造 FaceLandmarks 返回</li>
 * </ol>
 * </p>
 *
 * <p>【樊】在 MainController 的画面叠加层中用 {@link FaceLandmarks#getAllPoints()} 绘制关键点。</p>
 */
public class FaceDetector {

    /** 模型文件路径（相对于项目根目录） */
    private static final String FACE_MESH_MODEL = "models/face_mesh.onnx";

    /** Face Mesh 模型的输入尺寸：256×256 */
    private static final int INPUT_SIZE = 256;

    /** ONNX Runtime 环境 */
    private OrtEnvironment ortEnv;

    /** ONNX Runtime 推理会话 */
    private OrtSession session;

    /** 模型输入 tensor 的名称（从模型中读取） */
    private String inputName;

    /** Haar 级联人脸检测器（用于 detectAll 多人脸检测） */
    private CascadeClassifier faceCascade;

    /** Haar 侧面级联人脸检测器（与正脸级联并行检测，取并集，提升侧脸检出率） */
    private CascadeClassifier profileCascade;

    /** Haar 级联文件路径（相对于项目根目录） */
    private static final String HAAR_CASCADE = "models/haarcascade_frontalface_default.xml";

    /** Haar 侧面级联文件路径（用于检测侧脸） */
    private static final String HAAR_PROFILE_CASCADE = "models/haarcascade_profileface.xml";

    /** Frame ↔ Mat 转换器（复用 JavaCV 的摄像头采集能力） */
    private final OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();

    /** 项目根目录缓存（启动时自动探测） */
    private static File projectRoot;

    /**
     * 智能解析项目文件路径 — 兼容 IDEA / Maven / 命令行等不同运行环境。
     *
     * <p>查找顺序：
     * <ol>
     *   <li>当前工作目录下的相对路径</li>
     *   <li>从当前目录向上逐级查找项目根目录（通过 pom.xml 定位）</li>
     * </ol>
     * </p>
     *
     * @param relativePath 相对于项目根目录的路径（如 "models/face_mesh.onnx"）
     * @return 解析后的 File 对象（不一定存在，调用方需自行检查 exists()）
     */
    private static File resolveProjectFile(String relativePath) {
        // 1. 先试当前工作目录
        File direct = new File(relativePath);
        if (direct.exists()) {
            return direct;
        }

        // 2. 从当前目录向上查找项目根（含 pom.xml 的目录）
        if (projectRoot == null) {
            File dir = new File(System.getProperty("user.dir"));
            for (int i = 0; i < 10 && dir != null; i++) {
                if (new File(dir, "pom.xml").exists()) {
                    projectRoot = dir;
                    System.out.println("[FaceDetector] 项目根目录: " + projectRoot.getAbsolutePath());
                    break;
                }
                dir = dir.getParentFile();
            }
        }

        if (projectRoot != null) {
            File resolved = new File(projectRoot, relativePath);
            if (resolved.exists()) {
                return resolved;
            }
        }

        // 3. 从 classpath 加载（打包后模型文件在 JAR 内部）
        String resourcePath = "/" + relativePath.replace("\\", "/");
        try (java.io.InputStream is = FaceDetector.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                File tempFile = new File(System.getProperty("java.io.tmpdir"),
                        relativePath.replace("/", "_").replace("\\", "_"));
                java.nio.file.Files.copy(is, tempFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                System.out.println("[FaceDetector] 从 JAR 提取资源到临时文件: " + tempFile.getAbsolutePath());
                return tempFile;
            }
        } catch (Exception e) {
            System.err.println("[FaceDetector] 从 classpath 提取资源失败: " + e.getMessage());
        }

        // 4. 兜底：返回原始相对路径（让调用方报 "文件未找到" 错误）
        return direct;
    }

    /**
     * 初始化人脸关键点模型。
     *
     * <p>检查模型文件 → 创建 ONNX Runtime Session → 预热模型。</p>
     */
    public void init() {
        System.out.println("[FaceDetector] 模型初始化 (ONNX Runtime)...");
        System.out.println("[FaceDetector] 当前工作目录: " + new File(".").getAbsolutePath());

        // Step 1: 检查模型文件（从 AppConfig 读取路径，支持用户自选模型）
        String modelRelPath = AppConfig.getInstance().getModelPath();
        File modelFile = resolveProjectFile(modelRelPath);
        if (!modelFile.exists()) {
            System.err.println("[FaceDetector] ⚠️ 模型文件未找到: " + modelFile.getAbsolutePath());
            System.err.println("[FaceDetector] 当前配置路径: " + modelRelPath);
            System.err.println("[FaceDetector] 请将 .onnx 模型文件放入对应路径，或在设置中重新选择");
            return;
        }

        try {
            // Step 2: 创建 ONNX Runtime 环境和会话
            ortEnv = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            session = ortEnv.createSession(modelFile.getAbsolutePath(), opts);

            // Step 3: 读取模型输入名称
            inputName = session.getInputNames().iterator().next();
            System.out.println("[FaceDetector] 模型输入名称: " + inputName);

            // 打印输入 shape 信息
            Map<String, NodeInfo> inputInfos = session.getInputInfo();
            for (Map.Entry<String, NodeInfo> entry : inputInfos.entrySet()) {
                System.out.println("[FaceDetector] 输入 '" + entry.getKey() + "': " + entry.getValue());
            }

            // 打印输出名称
            System.out.println("[FaceDetector] 模型输出: " + session.getOutputNames());

            // Step 4: 预热
            warmup();

            System.out.println("[FaceDetector] 模型初始化完成 ✓");

            // Step 5: 加载 Haar 级联人脸检测器（用于 detectAll）
            File cascadeFile = resolveProjectFile(HAAR_CASCADE);
            if (cascadeFile.exists()) {
                // OpenCV 在 Windows 上无法处理含中文字符的文件路径，
                // 需要将 XML 复制到临时目录（纯 ASCII 路径）再加载
                File loadFile = cascadeFile;
                if (!isAsciiPath(cascadeFile.getAbsolutePath())) {
                    try {
                        File tempCascade = new File(System.getProperty("java.io.tmpdir"),
                                "haarcascade_frontalface_default.xml");
                        java.nio.file.Files.copy(cascadeFile.toPath(), tempCascade.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        loadFile = tempCascade;
                        System.out.println("[FaceDetector] Haar 级联已复制到临时目录（规避中文路径）: "
                                + loadFile.getAbsolutePath());
                    } catch (Exception copyEx) {
                        System.err.println("[FaceDetector] 复制 Haar 级联到临时目录失败: " + copyEx.getMessage());
                    }
                }

                faceCascade = new CascadeClassifier(loadFile.getAbsolutePath());
                if (faceCascade.empty()) {
                    System.err.println("[FaceDetector] ⚠️ Haar 级联文件加载失败（文件可能损坏）: "
                            + loadFile.getAbsolutePath());
                    faceCascade = null;
                } else {
                    System.out.println("[FaceDetector] Haar 级联加载完成 ✓");
                }
            } else {
                System.err.println("[FaceDetector] ⚠️ Haar 级联文件未找到: " + cascadeFile.getAbsolutePath());
                System.err.println("[FaceDetector] detectAll() 将不可用，请放入 models/ 目录");
            }

            // Step 6: 加载侧面级联检测器（可选，提升侧脸检出率）
            File profileCascadeFile = resolveProjectFile(HAAR_PROFILE_CASCADE);
            if (profileCascadeFile.exists()) {
                File profileLoadFile = profileCascadeFile;
                if (!isAsciiPath(profileCascadeFile.getAbsolutePath())) {
                    try {
                        File tempProfile = new File(System.getProperty("java.io.tmpdir"),
                                "haarcascade_profileface.xml");
                        java.nio.file.Files.copy(profileCascadeFile.toPath(), tempProfile.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        profileLoadFile = tempProfile;
                    } catch (Exception copyEx) {
                        System.err.println("[FaceDetector] 复制侧面级联到临时目录失败: " + copyEx.getMessage());
                    }
                }
                profileCascade = new CascadeClassifier(profileLoadFile.getAbsolutePath());
                if (profileCascade.empty()) {
                    System.err.println("[FaceDetector] ⚠️ 侧面级联文件加载失败: " + profileLoadFile.getAbsolutePath());
                    profileCascade = null;
                } else {
                    System.out.println("[FaceDetector] 侧面级联加载完成 ✓");
                }
            } else {
                System.out.println("[FaceDetector] 侧面级联文件未找到（侧脸检测可能受限）: "
                        + profileCascadeFile.getAbsolutePath());
            }
        } catch (Exception e) {
            System.err.println("[FaceDetector] 模型加载失败: " + e.getMessage());
            e.printStackTrace();
            session = null;
            ortEnv = null;
        }
    }

    /**
     * 从帧中检测人脸并提取关键点。
     *
     * @param frame 摄像头采集的原始帧
     * @return 人脸关键点数据，未检测到人脸或模型未加载时返回 null
     */
    public FaceLandmarks detect(Frame frame) {
        if (session == null) {
            return null;
        }

        // Step 1: Frame → Mat (BGR)
        Mat bgr = converter.convert(frame);
        if (bgr == null || bgr.empty()) {
            return null;
        }

        // Step 1.5: 亮度补偿
        int brightness = AppConfig.getInstance().getCameraBrightness();
        if (brightness != 0) {
            Mat adjusted = new Mat();
            bgr.convertTo(adjusted, -1, 1.0, (double) brightness);
            bgr.release();
            bgr = adjusted;
        }

        int imgW = bgr.cols();
        int imgH = bgr.rows();

        // Step 2: 预处理 — resize + BGR→RGB + 归一化 → NHWC float 数组
        Mat resized = new Mat();
        opencv_imgproc.resize(bgr, resized, new Size(INPUT_SIZE, INPUT_SIZE));
        float[] nhwcData = matToNHWC(resized);
        resized.release();

        try {
            // Step 3: 创建 ONNX 输入 tensor — NHWC [1, 256, 256, 3]
            long[] shape = {1, INPUT_SIZE, INPUT_SIZE, 3};
            OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(nhwcData), shape);

            // Step 4: 推理
            OrtSession.Result result = session.run(Map.of(inputName, inputTensor));

            // Step 5: 解析输出 → 关键点列表
            List<Point> points = parseOutput(result);

            // Step 6: 释放资源
            inputTensor.close();
            result.close();

            if (points.isEmpty()) {
                return null;
            }

            // 验证关键点是否构成真实人脸（模型无人时也会输出 478 点，但会聚集）
            if (!hasFace(points)) {
                return null;
            }

            return new FaceLandmarks(points, imgW, imgH);
        } catch (Exception e) {
            System.err.println("[FaceDetector] 推理失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 验证关键点是否构成真实人脸。
     *
     * <p>MediaPipe Face Mesh 无论画面中是否有人脸，都会输出 478 个关键点。
     * 当无人脸时，关键点会聚集在很小区域内（接近原点）。
     * 此方法通过检查关键点的空间分布范围和鼻子位置来判断是否有真实人脸。</p>
     *
     * @param points 关键点列表（归一化坐标 0–1）
     * @return true 表示检测到真实人脸
     */
    public static boolean hasFace(List<Point> points) {
        if (points == null || points.size() < 10) return false;

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (Point p : points) {
            double x = p.x();
            double y = p.y();
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }

        double spreadX = maxX - minX;
        double spreadY = maxY - minY;

        // 真实人脸在归一化坐标中宽度通常 > 0.1，高度 > 0.1
        // 无人脸时关键点聚集，spread 通常 < 0.05
        if (spreadX < 0.05 || spreadY < 0.05) {
            return false;
        }

        // 检查鼻子位置（landmark 1）是否在合理范围内
        // 鼻子应在面部中心附近
        if (points.size() > 1) {
            double noseX = points.get(1).x();
            double noseY = points.get(1).y();
            // 鼻子 x 应在关键点范围的中间 80% 内（放宽以支持侧脸检测）
            if (noseX < minX + spreadX * 0.1 || noseX > maxX - spreadX * 0.1) {
                return false;
            }
            // 鼻子 y 应在关键点范围的上半部分到中间
            if (noseY < minY || noseY > minY + spreadY * 0.8) {
                return false;
            }
        }

        return true;
    }

    /**
     * 验证单眼关键点是否构成可见的眼睛。
     *
     * <p>用于处理单眼可见（侧脸）、闭眼、或遮挡等场景。
     * 检查眼部关键点的空间分布范围、归一化坐标范围和 z 深度一致性。</p>
     *
     * <p>【Issue #2 修复】增加密度检查和分布合理性验证，防止遮挡时模型错误输出关键点：
     * - 检查 spreadX 和 spreadY 的上限，防止关键点过度分散
     * - 检查关键点密度，防止关键点过度聚集（遮挡时的典型表现）</p>
     *
     * @param eyePoints 单眼的 6、8 或 16 个关键点（归一化坐标 0–1）
     * @return true 表示该眼可见且关键点有效
     */
    public static boolean isValidEye(Point[] eyePoints) {
        if (eyePoints == null || eyePoints.length < 4) return false;

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (Point p : eyePoints) {
            double x = p.x();
            double y = p.y();
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }

        double spreadX = maxX - minX;
        double spreadY = maxY - minY;

        // 眼睛宽度在归一化坐标中通常 0.02–0.08
        // 侧脸/远距离时可能更小，但不能太宽松（否则遮挡时产生错误 EAR）
        if (spreadX < 0.005 || spreadY < 0.003) {
            // 输出诊断信息帮助判断问题类型
            System.out.printf("[FaceDetector] 眼部验证失败: spread 过小 (spreadX=%.4f, spreadY=%.4f)%n", spreadX, spreadY);
            return false;
        }
        
        // 【Issue #2 修复】增加 spread 上限检查，防止关键点过度分散
        // 正常情况下，眼部关键点不应该分散得过开
        if (spreadX > 0.15 || spreadY > 0.10) {
            System.out.printf("[FaceDetector] 眼部验证失败: spread 过大 (spreadX=%.4f, spreadY=%.4f)%n", spreadX, spreadY);
            return false;
        }

        // 宽高比检查：正常眼部轮廓 height/width 约 0.15–0.55
        // 如果比例过高（>0.65），说明轮廓扩展到了眉毛区域
        double aspectRatio = spreadY / spreadX;
        if (aspectRatio > 0.65) {
            System.out.printf("[FaceDetector] 眼部验证失败: 宽高比异常 (ratio=%.3f, spreadX=%.4f, spreadY=%.4f)%n", aspectRatio, spreadX, spreadY);
            return false;
        }

        // 【Issue #2 修复】检查关键点密度，防止过度聚集（遮挡时的表现）
        // 计算平均点间距离，如果过于密集则认为不合理
        if (eyePoints.length > 1) {
            double totalDistance = 0;
            int distanceCount = 0;
            
            for (int i = 0; i < eyePoints.length; i++) {
                for (int j = i + 1; j < eyePoints.length; j++) {
                    double dx = eyePoints[i].x() - eyePoints[j].x();
                    double dy = eyePoints[i].y() - eyePoints[j].y();
                    double distance = Math.sqrt(dx * dx + dy * dy);
                    totalDistance += distance;
                    distanceCount++;
                }
            }
            
            if (distanceCount > 0) {
                double avgDistance = totalDistance / distanceCount;
                // 如果平均距离过小，说明关键点过度聚集，可能是遮挡造成的
                if (avgDistance < 0.001) {
                    System.out.printf("[FaceDetector] 眼部验证失败: 关键点过度聚集 (avgDistance=%.4f)%n", avgDistance);
                    return false;
                }
            }
        }

        // 检查关键点是否在合理范围内（留余量）
        for (Point p : eyePoints) {
            if (p.x() < -0.05 || p.x() > 1.05 || p.y() < -0.05 || p.y() > 1.05) {
                System.out.printf("[FaceDetector] 眼部验证失败: 关键点越界 (%.4f, %.4f)%n", p.x(), p.y());
                return false;
            }
        }

        return true;
    }

    /**
     * 释放模型资源。
     */
    public void release() {
        try {
            if (session != null) {
                session.close();
                session = null;
            }
            // OrtEnvironment 是全局单例，不需要 close
            ortEnv = null;
            if (faceCascade != null) {
                faceCascade.close();
                faceCascade = null;
            }
            if (profileCascade != null) {
                profileCascade.close();
                profileCascade = null;
            }
        } catch (Exception e) {
            System.err.println("[FaceDetector] 释放资源失败: " + e.getMessage());
        }
        System.out.println("[FaceDetector] 资源已释放");
    }

    /**
     * 运行时切换模型 — 从 AppConfig 读取新的模型路径并重新加载。
     *
     * <p>释放旧的 ONNX 会话，加载新模型并预热。
     * Haar 级联检测器不受影响（它独立于关键点模型）。</p>
     *
     * @return true 如果新模型加载成功，false 如果失败（旧模型已被释放）
     */
    public boolean reloadModel() {
        System.out.println("[FaceDetector] 重新加载模型...");

        // 释放旧的 ONNX 会话（保留 OrtEnvironment，它是全局单例）
        try {
            if (session != null) {
                session.close();
                session = null;
            }
        } catch (Exception e) {
            System.err.println("[FaceDetector] 释放旧会话失败: " + e.getMessage());
        }

        // 从 AppConfig 读取新路径
        String modelRelPath = AppConfig.getInstance().getModelPath();
        File modelFile = resolveProjectFile(modelRelPath);
        if (!modelFile.exists()) {
            System.err.println("[FaceDetector] ⚠️ 新模型文件未找到: " + modelFile.getAbsolutePath());
            return false;
        }

        try {
            if (ortEnv == null) {
                ortEnv = OrtEnvironment.getEnvironment();
            }
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            session = ortEnv.createSession(modelFile.getAbsolutePath(), opts);

            inputName = session.getInputNames().iterator().next();
            System.out.println("[FaceDetector] 新模型输入名称: " + inputName);

            warmup();
            System.out.println("[FaceDetector] 模型切换完成 ✓ → " + modelRelPath);
            return true;
        } catch (Exception e) {
            System.err.println("[FaceDetector] 新模型加载失败: " + e.getMessage());
            session = null;
            return false;
        }
    }

    /**
     * 检测帧中的所有人脸并提取关键点。
     *
     * <p>流程：Haar 级联（正脸+侧面）检测人脸区域 → NMS 去重 → 对每个区域裁剪+resize+推理
     * → 质量评估 → 关键点映射回原图坐标 → 按质量+面积排序。</p>
     *
     * @param frame 摄像头原始帧
     * @return 所有检测到的人脸关键点列表（按质量优先、面积其次排序），未检测到时返回空列表
     */
    public List<FaceLandmarks> detectAll(Frame frame) {
        List<FaceLandmarks> results = new ArrayList<>();

        if (session == null || faceCascade == null || faceCascade.empty()) {
            return results;
        }

        // Step 1: Frame → Mat
        Mat bgr = converter.convert(frame);
        if (bgr == null || bgr.empty()) {
            return results;
        }

        // Step 1.5: 亮度补偿（与 FrameConverter 保持一致，改善眼睛识别效果）
        int brightness = AppConfig.getInstance().getCameraBrightness();
        if (brightness != 0) {
            Mat adjusted = new Mat();
            bgr.convertTo(adjusted, -1, 1.0, (double) brightness);
            bgr.release();
            bgr = adjusted;
        }

        int imgW = bgr.cols();
        int imgH = bgr.rows();

        // Step 2: Haar 级联检测人脸区域（正脸 + 侧面双级联）
        Mat gray = new Mat();
        RectVector frontalFaces = new RectVector();
        RectVector profileFaces = new RectVector();
        Size minSize = new Size(80, 80);
        Size maxSize = new Size();
        Mat resized = new Mat();
        Size inputSize = new Size(INPUT_SIZE, INPUT_SIZE);

        try {
            opencv_imgproc.cvtColor(bgr, gray, opencv_imgproc.COLOR_BGR2GRAY);

            // 正脸级联检测
            faceCascade.detectMultiScale(gray, frontalFaces, 1.1, 3, 0, minSize, maxSize);

            // 侧面级联检测（如果已加载）
            if (profileCascade != null && !profileCascade.empty()) {
                profileCascade.detectMultiScale(gray, profileFaces, 1.1, 3, 0, minSize, maxSize);
            }

            // 合并两次检测结果并 NMS 去重
            List<int[]> allRects = new ArrayList<>();
            for (long i = 0; i < frontalFaces.size(); i++) {
                Rect r = frontalFaces.get(i);
                allRects.add(new int[]{r.x(), r.y(), r.width(), r.height()});
            }
            frontalFaces.close();
            for (long i = 0; i < profileFaces.size(); i++) {
                Rect r = profileFaces.get(i);
                allRects.add(new int[]{r.x(), r.y(), r.width(), r.height()});
            }
            profileFaces.close();

            if (allRects.isEmpty()) {
                return results;
            }

            // NMS 去重（IoU > 0.3 视为同一张脸）
            List<int[]> faceRects = nonMaxSuppression(allRects, 0.3);

            // Step 3: 对每张人脸裁剪+推理+映射坐标
            for (int[] fr : faceRects) {
                int fx = fr[0], fy = fr[1], fw = fr[2], fh = fr[3];

                // 扩大裁剪区域 30%（确保面部完整）
                int expandX = (int) (fw * 0.15);
                int expandY = (int) (fh * 0.15);
                int x = Math.max(0, fx - expandX);
                int y = Math.max(0, fy - expandY);
                int w = Math.min(imgW - x, fw + expandX * 2);
                int h = Math.min(imgH - y, fh + expandY * 2);

                if (w < 40 || h < 40) continue;

                // A3: 检测 ROI 是否贴边（边缘裁剪检测）
                boolean isEdgeClipped = (fx <= 0 || fy <= 0 ||
                        fx + fw >= imgW || fy + fh >= imgH);
                double clipRatio = 0;
                if (isEdgeClipped) {
                    int clipLeft = Math.max(0, -expandX);
                    int clipRight = Math.max(0, (fx + fw + expandX) - imgW);
                    int clipTop = Math.max(0, -expandY);
                    int clipBottom = Math.max(0, (fy + fh + expandY) - imgH);
                    int clippedArea = (clipLeft + clipRight) * fh + (clipTop + clipBottom) * fw;
                    clipRatio = (double) clippedArea / (fw * fh);
                }

                Mat faceROI = new Mat(bgr, new Rect(x, y, w, h));
                opencv_imgproc.resize(faceROI, resized, inputSize);
                float[] nhwcData = matToNHWC(resized);
                faceROI.release();

                try {
                    long[] shape = {1, INPUT_SIZE, INPUT_SIZE, 3};
                    OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(nhwcData), shape);
                    OrtSession.Result result = session.run(Map.of(inputName, inputTensor));
                    List<Point> rawPoints = parseOutput(result);
                    inputTensor.close();
                    result.close();

                    if (rawPoints.isEmpty() || !hasFace(rawPoints)) {
                        continue;
                    }

                    // 将归一化坐标映射回原图像素坐标
                    List<Point> mappedPoints = new ArrayList<>();
                    for (Point p : rawPoints) {
                        double mappedX = (x + p.x() * w) / imgW;
                        double mappedY = (y + p.y() * h) / imgH;
                        mappedPoints.add(new Point(mappedX, mappedY, p.z()));
                    }

                    FaceLandmarks face = new FaceLandmarks(mappedPoints, imgW, imgH);

                    // B1: 质量评估
                    FaceQuality quality = assessQuality(mappedPoints, imgW, imgH,
                            isEdgeClipped, clipRatio);
                    face.setQuality(quality);

                    // 边缘裁剪严重的人脸标记为低质量
                    if (clipRatio > 0.3) {
                        face.setQuality(FaceQuality.LOW);
                    }

                    results.add(face);
                    System.out.println("[FaceDetector] 人脸 #" + results.size()
                            + " (" + w + "x" + h + "): " + mappedPoints.size()
                            + " 关键点, 质量=" + quality);
                } catch (Exception e) {
                    System.err.println("[FaceDetector] 人脸推理失败: " + e.getMessage());
                }
            }

            // C4: 按质量优先排序（质量相同时按面积排序）
            results.sort((a, b) -> {
                int qualityDiff = a.getQuality().ordinal() - b.getQuality().ordinal();
                if (qualityDiff != 0) return qualityDiff; // 质量优先（HIGH < LOW 按 ordinal）
                // 质量相同时按面积降序
                double areaA = a.getImageWidth() * a.getImageHeight(); // 近似用图像面积
                double areaB = b.getImageWidth() * b.getImageHeight();
                return Double.compare(areaB, areaA);
            });
        } finally {
            // 确保所有原生资源被释放（防止泄漏）
            gray.release();
            frontalFaces.close();
            profileFaces.close();
            minSize.close();
            maxSize.close();
            resized.release();
            inputSize.close();
        }

        return results;
    }

    /**
     * B1: 综合评估人脸关键点质量。
     *
     * <p>基于关键点展开度、贴边情况、眼部对称性等因素综合评定。</p>
     *
     * @param points 映射后的归一化关键点列表
     * @param imgW 图像宽度
     * @param imgH 图像高度
     * @param isEdgeClipped 是否贴边
     * @param clipRatio 贴边面积占比
     * @return 质量等级
     */
    private FaceQuality assessQuality(List<Point> points, int imgW, int imgH,
                                       boolean isEdgeClipped, double clipRatio) {
        // 1. 关键点展开度（排除坍塌）
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (Point p : points) {
            if (p.x() < minX) minX = p.x();
            if (p.x() > maxX) maxX = p.x();
            if (p.y() < minY) minY = p.y();
            if (p.y() > maxY) maxY = p.y();
        }
        double spreadX = maxX - minX;
        double spreadY = maxY - minY;
        if (spreadX < 0.03 || spreadY < 0.03) return FaceQuality.INVALID;

        // 2. 眼部关键点展开度
        double leftEyeSpread = computeEyeSpreadFromPoints(points, FaceLandmarks.LEFT_EYE_INDICES);
        double rightEyeSpread = computeEyeSpreadFromPoints(points, FaceLandmarks.RIGHT_EYE_INDICES);

        if (leftEyeSpread < 0.005 && rightEyeSpread < 0.005) return FaceQuality.INVALID;

        // 3. 双眼对称性（正脸时两眼 spread 应接近）
        double symmetry = 1.0;
        if (leftEyeSpread > 0 && rightEyeSpread > 0) {
            symmetry = Math.min(leftEyeSpread, rightEyeSpread) /
                       Math.max(leftEyeSpread, rightEyeSpread);
        }

        // 4. 综合评分
        if (isEdgeClipped && clipRatio > 0.3) return FaceQuality.LOW;
        if (symmetry < 0.3) return FaceQuality.LOW;

        if (leftEyeSpread < 0.005 || rightEyeSpread < 0.005 || symmetry < 0.6) {
            return FaceQuality.MEDIUM;
        }

        // Issue #3: 检测抬头/低头导致的关键点偏移
        // 当用户抬头时，眼部关键点可能跳到鼻孔位置（y 偏大）
        // 当用户低头时，眼部关键点可能跳到额头位置（y 偏小）
        // 通过检查眼睛重心与鼻子(index 1)的垂直关系来判定
        if (points.size() > 1) {
            double noseY = points.get(1).y();
            double leftEyeCenterY = computeEyeCenterY(points, FaceLandmarks.LEFT_EYE_INDICES);
            double rightEyeCenterY = computeEyeCenterY(points, FaceLandmarks.RIGHT_EYE_INDICES);
            double avgEyeY = (leftEyeCenterY + rightEyeCenterY) / 2.0;
            double eyeNoseDist = avgEyeY - noseY; // 负值=眼睛在鼻子上方(正常)

            // D6 修复：升级为硬拒绝（INVALID），不再仅降级为 LOW
            // 仰视跳点到鼻孔：eyeNoseDist ≈ 0 或正值
            // 俯视跳点到额头：eyeNoseDist 绝对值过大
            // 阈值与 FaceLandmarks.checkEyeNoseRelationship() 保持一致
            // 下限 -0.40：正常低头 dist 可达 -0.35，需留足余量避免误拒
            if (eyeNoseDist > 0.03 || eyeNoseDist < -0.40) {
                return FaceQuality.INVALID;
            }
        }

        return FaceQuality.HIGH;
    }

    /**
     * 从关键点列表中计算指定眼部索引的 X 方向展开度。
     */
    private double computeEyeSpreadFromPoints(List<Point> points, int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 2) return 0;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        for (int idx : eyeIndices) {
            if (idx >= points.size()) continue;
            double x = points.get(idx).x();
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
        }
        return maxX - minX;
    }

    /**
     * 从关键点列表中计算指定眼部索引的平均 Y 坐标（重心）。
     *
     * <p>用于 Issue #3 的抬头/低头检测：正常正脸时眼睛重心应在鼻子上方（y 更小），
     * 抬头时关键点跳到鼻孔导致重心下移，低头时关键点跳到额头导致重心上移。</p>
     */
    private double computeEyeCenterY(List<Point> points, int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length == 0) return 0;
        double sumY = 0;
        int count = 0;
        for (int idx : eyeIndices) {
            if (idx >= points.size()) continue;
            sumY += points.get(idx).y();
            count++;
        }
        return count > 0 ? sumY / count : 0;
    }

    /**
     * A2: 非极大值抑制（NMS）去重 — 合并正脸和侧面级联的重叠检测结果。
     *
     * @param rects 所有候选矩形框 [x, y, w, h]
     * @param iouThreshold IoU 阈值，超过此值的视为同一张脸
     * @return 去重后的矩形框列表
     */
    private List<int[]> nonMaxSuppression(List<int[]> rects, double iouThreshold) {
        if (rects.size() <= 1) return new ArrayList<>(rects);

        // 按面积降序排列
        rects.sort((a, b) -> (b[2] * b[3]) - (a[2] * a[3]));

        boolean[] suppressed = new boolean[rects.size()];
        List<int[]> kept = new ArrayList<>();

        for (int i = 0; i < rects.size(); i++) {
            if (suppressed[i]) continue;
            kept.add(rects.get(i));

            for (int j = i + 1; j < rects.size(); j++) {
                if (suppressed[j]) continue;
                if (computeIoU(rects.get(i), rects.get(j)) > iouThreshold) {
                    suppressed[j] = true;
                }
            }
        }

        return kept;
    }

    /**
     * 计算两个矩形框的 IoU（Intersection over Union）。
     */
    private double computeIoU(int[] a, int[] b) {
        int x1 = Math.max(a[0], b[0]);
        int y1 = Math.max(a[1], b[1]);
        int x2 = Math.min(a[0] + a[2], b[0] + b[2]);
        int y2 = Math.min(a[1] + a[3], b[1] + b[3]);

        if (x2 <= x1 || y2 <= y1) return 0;

        double intersection = (x2 - x1) * (y2 - y1);
        double areaA = a[2] * a[3];
        double areaB = b[2] * b[3];
        double union = areaA + areaB - intersection;

        return union > 0 ? intersection / union : 0;
    }

    /**
     * 预热模型：用空白图跑一次推理，避免首帧卡顿。
     */
    private void warmup() {
        if (session == null) return;
        try {
            float[] dummy = new float[INPUT_SIZE * INPUT_SIZE * 3];
            long[] shape = {1, INPUT_SIZE, INPUT_SIZE, 3};
            OnnxTensor tensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(dummy), shape);
            OrtSession.Result result = session.run(Map.of(inputName, tensor));
            tensor.close();
            result.close();
            System.out.println("[FaceDetector] 模型预热完成");
        } catch (Exception e) {
            System.err.println("[FaceDetector] 预热失败（不影响运行）: " + e.getMessage());
        }
    }

    /**
     * 将 BGR Mat 转换为 NHWC 格式的 float 数组（RGB, 归一化到 0–1）。
     *
     * <p>MediaPipe Face Mesh 模型期望 RGB 输入，而摄像头采集的是 BGR，
     * 此方法同时完成通道转换和归一化。</p>
     *
     * @param bgrMat BGR 格式的 Mat（已 resize 到 INPUT_SIZE × INPUT_SIZE）
     * @return float 数组，长度 = INPUT_SIZE × INPUT_SIZE × 3，布局为 NHWC
     */
    private float[] matToNHWC(Mat bgrMat) {
        // 转为 float32 以便精确读取
        Mat floatMat = new Mat();
        bgrMat.convertTo(floatMat, opencv_core.CV_32F);

        // 获取直接缓冲区（避免额外拷贝）
        FloatBuffer buffer = floatMat.createBuffer();
        int pixelCount = INPUT_SIZE * INPUT_SIZE;
        float[] nhwc = new float[pixelCount * 3];

        // BGR → RGB + 归一化到 [0, 1]
        for (int i = 0; i < pixelCount; i++) {
            nhwc[i * 3]     = buffer.get(i * 3 + 2) / 255.0f; // R
            nhwc[i * 3 + 1] = buffer.get(i * 3 + 1) / 255.0f; // G
            nhwc[i * 3 + 2] = buffer.get(i * 3)     / 255.0f; // B
        }

        floatMat.release();
        return nhwc;
    }

    /**
     * 解析 ONNX Runtime 的输出，提取面部关键点。
     *
     * <p>MediaPipe Face Mesh 的输出格式：
     * 主输出包含 478 个关键点的 (x, y, z) 坐标，
     * 可能以 [1, 1, 1, 1434] 或 [1, 478, 3] 等形状返回。</p>
     *
     * @param result ONNX Runtime 推理结果
     * @return 关键点列表，可能为空
     */
    private List<Point> parseOutput(OrtSession.Result result) {
        List<Point> points = new ArrayList<>();

        try {
            // 遍历所有输出，找到包含关键点数据的那个
            for (Map.Entry<String, OnnxValue> entry : result) {
                OnnxValue value = entry.getValue();
                if (!(value instanceof OnnxTensor tensor)) {
                    continue;
                }
                long[] tensorShape = tensor.getInfo().getShape();

                System.out.println("[FaceDetector] 输出 '" + entry.getKey()
                        + "' shape=" + java.util.Arrays.toString(tensorShape));

                // 计算总元素数
                long totalElements = 1;
                for (long dim : tensorShape) {
                    totalElements *= dim;
                }

                // 面部关键点数据通常是最大的那个输出
                // 1434 = 478 × 3
                if (totalElements >= 478 * 3) {
                    // getValue() 返回的 Java 类型取决于 tensor 维度：
                    //   4D [1,1,1,N] → float[][][][]
                    //   2D [1,N]     → float[][]
                    // 也可能返回 FloatBuffer，需要兼容处理
                    float[] data = new float[(int) totalElements];
                    Object rawValue = tensor.getValue();
                    flattenFloatArray(rawValue, data);

                    int numLandmarks = (int) (totalElements / 3);
                    System.out.println("[FaceDetector] 解析到 " + numLandmarks + " 个关键点");

                    for (int i = 0; i < numLandmarks; i++) {
                        float x = data[i * 3]     / INPUT_SIZE; // 归一化到 0–1
                        float y = data[i * 3 + 1] / INPUT_SIZE; // 归一化到 0–1
                        float z = data[i * 3 + 2];
                        points.add(new Point(x, y, z));
                    }
                    break; // 找到主输出后停止
                }
            }
        } catch (Exception e) {
            System.err.println("[FaceDetector] 输出解析失败: " + e.getMessage());
            e.printStackTrace();
        }

        return points;
    }

    /**
     * 判断路径是否只包含 ASCII 字符（code point ≤ 127）。
     *
     * <p>OpenCV 的 CascadeClassifier 在 Windows 上无法打开含中文等非 ASCII 字符的路径，
     * 此方法用于检测是否需要将文件复制到临时目录再加载。</p>
     *
     * @param path 文件路径
     * @return true 表示路径全部为 ASCII 字符，OpenCV 可直接加载
     */
    private static boolean isAsciiPath(String path) {
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) > 127) {
                return false;
            }
        }
        return true;
    }

    /**
     * 将 OnnxTensor.getValue() 返回的任意维度 float 数组展平为一维 float[]。
     *
     * <p>ONNX Runtime 的 getValue() 根据 tensor 维度返回不同 Java 类型：
     * <ul>
     *   <li>4D → float[][][][]</li>
     *   <li>3D → float[][][]</li>
     *   <li>2D → float[][]</li>
     *   <li>1D → float[]</li>
     *   <li>也可能返回 FloatBuffer</li>
     * </ul>
     *
     * @param raw   getValue() 的原始返回值
     * @param dest  目标一维数组（长度须与 tensor 元素总数一致）
     */
    private void flattenFloatArray(Object raw, float[] dest) {
        int[] offset = {0};
        flattenRecursive(raw, dest, offset);
    }

    private void flattenRecursive(Object obj, float[] dest, int[] offset) {
        if (obj instanceof float[] arr) {
            System.arraycopy(arr, 0, dest, offset[0], arr.length);
            offset[0] += arr.length;
        } else if (obj instanceof Object[] arr) {
            for (Object element : arr) {
                flattenRecursive(element, dest, offset);
            }
        } else if (obj instanceof FloatBuffer fb) {
            fb.rewind();
            fb.get(dest, offset[0], dest.length - offset[0]);
            offset[0] = dest.length;
        } else {
            throw new IllegalArgumentException("无法展平的 tensor 值类型: "
                    + (obj == null ? "null" : obj.getClass().getName()));
        }
    }
}
