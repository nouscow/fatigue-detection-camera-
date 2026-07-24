package com.fatigue.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 模型文件管理器 — 负责 models 目录初始化、系统级模型搜索与链接、模型文件自动下载。
 *
 * <p>
 * 设计模式：
 * <ul>
 * <li><b>策略模式</b>：下载策略由 {@link DownloadStrategy} 接口定义，支持不同下载源切换</li>
 * </ul>
 * </p>
 *
 * <p>
 * V2 启动流程：
 * <ol>
 * <li>检查 models/ 目录是否存在，不存在则创建</li>
 * <li>在系统中搜索已有模型文件（用户目录、磁盘常见子目录），找到后创建 .lnk 快捷方式并注册到 model-links.properties</li>
 * <li>检测网络连通性，网络可用时异步下载仍缺失的模型文件；离线时跳过，应用降级运行</li>
 * <li>输出模型状态报告，触发完成回调</li>
 * </ol>
 * </p>
 *
 * <p>
 * 模型文件解析链路：models/ 目录真实文件 → .lnk 快捷方式 → model-links.properties 注册表 → 网络下载。
 * {@link FileResolver#resolve(String)} 会依次尝试本地查找、项目根目录、链接注册表、classpath。
 * </p>
 *
 * <p>
 * 【樊】此类在 App 启动时调用 {@link #initialize()}，不阻塞 UI 线程。
 * </p>
 */
public class ModelFileManager {

    private static final Logger logger = LoggerFactory.getLogger(ModelFileManager.class);

    /** 模型文件目录名 */
    private static final String MODELS_DIR = "models";

    /** 模型链接注册表文件（记录 .lnk 快捷方式指向的实际路径） */
    private static final String LINKS_FILE = "model-links.properties";

    /** 已注册的模型条目注册表：key 为文件名，value 为包含下载源和元数据的 ModelEntry */
    private final Map<String, ModelEntry> models = new LinkedHashMap<>();

    /** 当前使用的下载策略，默认使用 HTTP(S) 直连下载 */
    private DownloadStrategy downloadStrategy;

    /** 异步下载线程池（守护线程，JVM 退出时自动终止） */
    private final ExecutorService downloadExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "ModelDownloader");
        t.setDaemon(true);
        return t;
    });

    /** 下载进度监听器，用于向 UI 层回报下载进度 */
    private ProgressListener progressListener;

    /** 异步初始化完成标志，其他线程可通过它等待下载完成 */
    private final CompletableFuture<Void> initFuture = new CompletableFuture<>();

    // ========== 下载源 URL（仅使用 HTTPS，拒绝 HTTP，避免中间人攻击） ==========
    private static final String FACE_MESH_URL_GITHUB = "https://github.com/hpc203/MediaPipe-opencv-dnn-cpp/releases/download/v1.0/face_mesh.onnx";
    private static final String ARCFACE_URL_HF = "https://huggingface.co/garavv/arcface-onnx/resolve/main/arc.onnx";
    private static final String ARCFACE_URL_MIRROR = "https://hf-mirror.com/garavv/arcface-onnx/resolve/main/arc.onnx";

    /**
     * 构造模型文件管理器。
     * <p>
     * 使用 {@link DefaultDownloadStrategy} 作为默认下载策略，并注册所有已知模型条目。
     * </p>
     */
    public ModelFileManager() {
        downloadStrategy = new DefaultDownloadStrategy();
        initModelEntries();
    }

    /**
     * 初始化模型条目注册表。
     * <p>
     * 注册所有已知模型：face_mesh（MediaPipe Face Mesh 478 点）、arcface（人脸识别）、
     * haarcascade（OpenCV Haar 级联检测器，正脸 + 侧脸）。
     * expectedSize 用于下载进度估算和完整性校验。
     * </p>
     */
    private void initModelEntries() {
        models.put("face_mesh.onnx", new ModelEntry("face_mesh.onnx", "MediaPipe Face Mesh 478 关键点检测模型",
                List.of(FACE_MESH_URL_GITHUB), 5_000_000L // ~5MB
        ));
        models.put("arcface.onnx", new ModelEntry("arcface.onnx", "ArcFace ResNet100 人脸识别模型",
                List.of(ARCFACE_URL_HF, ARCFACE_URL_MIRROR), 130_000_000L // ~130MB
        ));
        models.put("haarcascade_frontalface_default.xml",
                new ModelEntry("haarcascade_frontalface_default.xml", "OpenCV Haar 正脸级联检测器", List.of(
                        "https://raw.githubusercontent.com/opencv/opencv/master/data/haarcascades/haarcascade_frontalface_default.xml"),
                        100_000L));
        models.put("haarcascade_profileface.xml",
                new ModelEntry("haarcascade_profileface.xml", "OpenCV Haar 侧脸级联检测器", List.of(
                        "https://raw.githubusercontent.com/opencv/opencv/master/data/haarcascades/haarcascade_profileface.xml"),
                        100_000L));
    }

    /**
     * 完整初始化流程（V2）：创建目录 → 系统搜索已有模型 → 异步下载缺失模型。
     *
     * <p>
     * 执行步骤：
     * <ol>
     * <li>确保 models/ 目录存在</li>
     * <li>在系统中搜索已有模型文件，找到后创建 .lnk 快捷方式（避免重复下载）</li>
     * <li>异步：检测网络 → 下载仍缺失的模型 → 输出状态报告 → 触发回调</li>
     * </ol>
     * </p>
     *
     * @param callback
     *            初始化完成后的回调（在下载线程执行，如需更新 UI 请自行调度到 FX 线程）
     */
    public void initialize(Runnable callback) {
        logger.info("开始初始化...");

        // 1. 确保 models/ 目录存在（后续下载和 .lnk 创建均依赖此目录）
        File modelsDir = new File(MODELS_DIR);
        if (!modelsDir.exists()) {
            boolean created = modelsDir.mkdirs();
            if (created) {
                logger.info("已创建 models 目录: {}", modelsDir.getAbsolutePath());
            } else {
                logger.error("无法创建 models 目录");
            }
        }

        // 2. V2: 在系统中搜索已有模型，找到后创建 .lnk 快捷方式（避免重复下载大文件）
        searchSystemForModels();

        // 3. 异步：检测网络 → 下载仍缺失的模型 → 输出状态报告 → 触发回调
        CompletableFuture.runAsync(() -> {
            try {
                boolean online = isNetworkAvailable();
                logger.info("网络状态: {}", online ? "在线" : "离线");

                if (online) {
                    downloadMissingModels();
                } else {
                    logger.info("离线模式，跳过模型下载");
                }

                // 4. 打印模型状态报告
                printModelStatus();

                if (callback != null) {
                    callback.run();
                }
            } finally {
                initFuture.complete(null);
            }
        }, downloadExecutor);
    }

    /**
     * 阻塞等待异步初始化（模型下载）完成。
     * <p>
     * 用于需要确保模型就绪后才能继续的场景（如人脸识别服务初始化）。
     * 超时后返回 false，调用方可决定是否降级或重试。
     * </p>
     *
     * @param timeout  最大等待时间
     * @param unit     时间单位
     * @return 是否在超时前完成
     */
    public boolean waitForInitialization(long timeout, java.util.concurrent.TimeUnit unit) {
        try {
            initFuture.get(timeout, unit);
            return true;
        } catch (Exception e) {
            logger.warn("等待模型初始化超时（{} {}）", timeout, unit);
            return false;
        }
    }

    /**
     * 同步初始化（阻塞当前线程直到完成）。
     * <p>
     * 流程与 {@link #initialize(Runnable)} 相同，但所有步骤（包括下载）均在调用线程执行。
     * 适用于非 UI 线程或测试场景。
     * </p>
     */
    public void initializeSync() {
        File modelsDir = new File(MODELS_DIR);
        if (!modelsDir.exists()) {
            modelsDir.mkdirs();
        }

        // 在系统中搜索已有模型并创建 .lnk 链接
        searchSystemForModels();

        boolean online = isNetworkAvailable();
        if (online) {
            downloadMissingModels();
        }
        printModelStatus();
    }

    /**
     * 检查模型文件是否存在。
     */
    public boolean isModelPresent(String filename) {
        File file = new File(MODELS_DIR, filename);
        return file.exists() && file.length() > 0;
    }

    /**
     * 获取模型文件的 File 对象（路径校验通过后返回）。
     * <p>
     * 包含安全检查：拒绝包含 {@code ..}、{@code /}、{@code \} 的文件名，防止路径穿越攻击。
     * </p>
     *
     * @param filename
     *            模型文件名（如 "face_mesh.onnx"）
     * @return File 对象，不存在或文件名非法时返回 null
     */
    public File getModelFile(String filename) {
        // 安全检查：防止路径穿越
        if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            logger.warn("非法文件名（路径穿越）: {}", filename);
            return null;
        }
        File file = new File(MODELS_DIR, filename);
        return file.exists() ? file : null;
    }

    /**
     * 获取 models 目录的绝对路径。
     */
    public String getModelsDirPath() {
        return new File(MODELS_DIR).getAbsolutePath();
    }

    /**
     * 设置下载策略（策略模式入口）。
     */
    public void setDownloadStrategy(DownloadStrategy strategy) {
        this.downloadStrategy = strategy;
    }

    /**
     * 设置进度监听器。
     */
    public void setProgressListener(ProgressListener listener) {
        this.progressListener = listener;
    }

    /**
     * 关闭下载线程池。
     */
    public void shutdown() {
        downloadExecutor.shutdownNow();
    }

    // ========== V2: 系统级模型搜索 + .lnk 快捷方式链接 ==========

    /**
     * V2: 在系统中搜索已有模型文件，找到后在 models/ 目录创建 .lnk 快捷方式。
     *
     * <p>
     * 搜索策略：遍历常见用户目录和磁盘根目录，递归深度限制 4 层，跳过无关目录。
     * 使用 .lnk 快捷方式而非复制文件，避免大模型文件（如 arcface ~130MB）的磁盘浪费。
     * 搜索到的路径同时注册到 model-links.properties，供 {@link FileResolver} 解析。
     * </p>
     */
    private void searchSystemForModels() {
        File modelsDir = new File(MODELS_DIR);
        String modelsAbsPath = modelsDir.getAbsolutePath();

        for (Map.Entry<String, ModelEntry> entry : models.entrySet()) {
            String filename = entry.getValue().filename;

            // 若 models/ 下已有真实文件（非 .lnk），说明已下载或手动放置，无需搜索
            File existing = new File(modelsDir, filename);
            if (existing.exists() && existing.length() > 0 && !existing.getName().endsWith(".lnk")) {
                logger.info("模型已存在（本地），跳过搜索: {}", filename);
                continue;
            }

            logger.info("在系统中搜索模型: {}", filename);
            List<File> searchRoots = buildSearchRoots();
            File found = null;

            for (File root : searchRoots) {
                if (!root.exists() || !root.isDirectory()) {
                    continue;
                }
                found = findFileInDir(root, filename, modelsAbsPath, 0, 4);
                if (found != null) {
                    break;
                }
            }

            if (found != null) {
                logger.info("找到模型文件: {} -> {}", filename, found.getAbsolutePath());
                createLnkShortcut(filename, found.getAbsolutePath());
            } else {
                logger.info("系统中未找到: {}，将在网络可用时下载", filename);
            }
        }
    }

    /**
     * 构建搜索根目录列表。
     * <p>
     * 按优先级从高到低排列：当前工作目录 → 用户主目录及子目录（Downloads/Documents/Desktop）
     * → AppData（本地/漫游）→ 各磁盘根目录及常见项目子目录（实训/Program Files 等）。
     * </p>
     */
    private List<File> buildSearchRoots() {
        List<File> roots = new ArrayList<>();

        // 用户相关目录
        String userDir = System.getProperty("user.dir");
        String userHome = System.getProperty("user.home");
        if (userDir != null) {
            roots.add(new File(userDir));
        }
        if (userHome != null) {
            roots.add(new File(userHome));
            roots.add(new File(userHome, "Downloads"));
            roots.add(new File(userHome, "Documents"));
            roots.add(new File(userHome, "Desktop"));
            // AppData
            String appData = System.getenv("LOCALAPPDATA");
            if (appData != null) {
                roots.add(new File(appData));
            }
            String appDataRoaming = System.getenv("APPDATA");
            if (appDataRoaming != null) {
                roots.add(new File(appDataRoaming));
            }
        }

        // 各磁盘根目录下的常见子目录
        File[] driveRoots = File.listRoots();
        if (driveRoots != null) {
            for (File drive : driveRoots) {
                roots.add(drive);
                // 常见中文项目目录
                roots.add(new File(drive, "实训"));
                roots.add(new File(drive, "Program Files"));
                roots.add(new File(drive, "Program Files (x86)"));
                roots.add(new File(drive, "projects"));
                roots.add(new File(drive, "workspace"));
            }
        }

        return roots;
    }

    /**
     * 在指定目录中递归查找文件。
     *
     * <p>
     * 使用 {@link Files#walkFileTree} 实现深度受限的递归搜索。
     * 通过单元素数组 {@code result[0]} 在匿名内部类中传递找到的结果，
     * 找到后立即以 {@link FileVisitResult#TERMINATE} 终止遍历。
     * </p>
     *
     * @param rootDir        搜索根目录
     * @param filename       目标文件名（精确匹配）
     * @param skipDirAbsPath 需要跳过的目录绝对路径（避免 models 目录自引用）
     * @param depth          当前递归深度（初始调用传 0）
     * @param maxDepth       最大递归深度（推荐 4）
     * @return 找到的文件，或 null
     */
    private File findFileInDir(File rootDir, String filename, String skipDirAbsPath, int depth, int maxDepth) {
        if (depth > maxDepth) {
            return null;
        }

        final String targetName = filename;
        final String skipPath = skipDirAbsPath;
        final File[] result = new File[1];

        try {
            Path rootPath = rootDir.toPath();
            Files.walkFileTree(rootPath, java.util.EnumSet.of(java.nio.file.FileVisitOption.FOLLOW_LINKS),
                    maxDepth - depth + 1, new SimpleFileVisitor<Path>() {
                        @Override
                        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                            String dirName = dir.getFileName() != null ? dir.getFileName().toString() : "";
                            // 跳过构建产物、依赖缓存、版本控制、系统目录等无关目录
                            if ("target".equals(dirName) || "node_modules".equals(dirName)
                                    || ".git".equals(dirName) || "$RECYCLE.BIN".equals(dirName)
                                    || "Windows".equals(dirName) || ".qoderworkcn".equals(dirName)) {
                                return FileVisitResult.SKIP_SUBTREE;
                            }
                            // 跳过 models 目录自身，防止将已创建的 .lnk 误识别为搜索结果
                            try {
                                if (dir.toAbsolutePath().toString().equals(skipPath)) {
                                    return FileVisitResult.SKIP_SUBTREE;
                                }
                            } catch (Exception e) {
                                // 忽略路径解析异常
                            }
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                            if (file.getFileName() != null && file.getFileName().toString().equals(targetName)) {
                                result[0] = file.toFile();
                                return FileVisitResult.TERMINATE;
                            }
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFileFailed(Path file, IOException exc) {
                            return FileVisitResult.CONTINUE; // 跳过无权限文件
                        }
                    });
        } catch (IOException e) {
            logger.debug("搜索目录失败: {} ({})", rootDir, e.getMessage());
        }

        return result[0];
    }

    /**
     * 在 models/ 目录创建 .lnk 快捷方式指向找到的模型文件。
     *
     * <p>
     * 通过 PowerShell 调用 WScript.Shell COM 对象创建 Windows 快捷方式。
     * 路径中的单引号通过双写（{@code ''}）转义，防止 PowerShell 注入。
     * 创建成功后同步调用 {@link #registerLink(String, String)} 更新注册表。
     * </p>
     *
     * @param filename   模型文件名（如 face_mesh.onnx），用于生成 {@code filename.lnk}
     * @param targetPath 实际模型文件的绝对路径
     */
    private void createLnkShortcut(String filename, String targetPath) {
        File modelsDir = new File(MODELS_DIR);
        if (!modelsDir.exists()) {
            modelsDir.mkdirs();
        }

        String lnkName = filename + ".lnk";
        File lnkFile = new File(modelsDir, lnkName);

        try {
            // 通过 PowerShell 调用 WScript.Shell COM 创建 .lnk 快捷方式
            // 单引号双写转义（'' → '），防止路径中的特殊字符导致 PowerShell 注入
            String psCmd = String.format(
                    "$ws = New-Object -ComObject WScript.Shell; " + "$sc = $ws.CreateShortcut('%s'); "
                            + "$sc.TargetPath = '%s'; " + "$sc.Save()",
                    lnkFile.getAbsolutePath().replace("'", "''"),
                    targetPath.replace("'", "''"));

            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                    psCmd);
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            int exitCode = proc.waitFor();

            if (exitCode == 0 && lnkFile.exists()) {
                logger.info("已创建 .lnk 快捷方式: {} -> {}", lnkFile.getName(), targetPath);
                registerLink(filename, targetPath);
            } else {
                logger.warn("创建 .lnk 失败 (exit={}): {}", exitCode, filename);
            }
        } catch (Exception e) {
            logger.warn("创建 .lnk 异常: {} ({})", filename, e.getMessage());
        }
    }

    /**
     * 将模型文件名 → 实际路径 写入注册表文件（model-links.properties）。
     * <p>
     * 注册表采用 Java Properties 格式，key 为模型文件名，value 为实际文件的绝对路径。
     * 若注册表已存在则先加载再追加/覆盖，保证多次搜索的结果不会互相覆盖。
     * </p>
     */
    private void registerLink(String filename, String targetPath) {
        File modelsDir = new File(MODELS_DIR);
        File linksFile = new File(modelsDir, LINKS_FILE);
        Properties props = new Properties();

        // 读取已有注册表
        if (linksFile.exists()) {
            try (FileInputStream fis = new FileInputStream(linksFile)) {
                props.load(fis);
            } catch (IOException e) {
                logger.debug("读取链接注册表失败: {}", e.getMessage());
            }
        }

        props.setProperty(filename, targetPath);

        try (FileOutputStream fos = new FileOutputStream(linksFile)) {
            props.store(fos, "V2 Model Links - auto-generated");
        } catch (IOException e) {
            logger.warn("写入链接注册表失败: {}", e.getMessage());
        }
    }

    /**
     * 从链接注册表（model-links.properties）中解析模型文件的实际路径。
     * <p>
     * 由 {@link FileResolver#resolve(String)} 调用，用于将 models/ 下的 .lnk 快捷方式
     * 解析为实际文件路径。解析后会验证目标文件确实存在且非空，避免返回失效链接。
     * </p>
     *
     * @param filename 模型文件名（如 "face_mesh.onnx"）
     * @return 实际路径，未找到或文件不存在时返回 null
     */
    public static String resolveLinkedPath(String filename) {
        File modelsDir = new File(MODELS_DIR);
        File linksFile = new File(modelsDir, LINKS_FILE);
        if (!linksFile.exists()) {
            return null;
        }

        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(linksFile)) {
            props.load(fis);
        } catch (IOException e) {
            return null;
        }

        String path = props.getProperty(filename);
        if (path == null) {
            return null;
        }

        // 验证目标文件确实存在
        File target = new File(path);
        if (target.exists() && target.length() > 0) {
            return path;
        }
        return null;
    }

    // ========== 内部方法 ==========

    /**
     * 下载所有缺失的模型文件。
     */
    private void downloadMissingModels() {
        for (Map.Entry<String, ModelEntry> entry : models.entrySet()) {
            ModelEntry model = entry.getValue();
            if (isModelPresent(model.filename)) {
                logger.info("模型已存在，跳过: {}", model.filename);
                continue;
            }
            downloadModel(model);
        }
    }

    /**
     * 下载单个模型文件（按优先级尝试多个 URL）。
     */
    private void downloadModel(ModelEntry model) {
        for (String url : model.urls) {
            // 安全检查：仅允许 HTTPS
            if (!url.startsWith("https://")) {
                logger.warn("拒绝非 HTTPS 下载: {}", url);
                continue;
            }
            logger.info("正在下载 {} ...", model.filename);
            logger.info("下载源: {}", url);

            try {
                boolean success = downloadStrategy.download(url, new File(MODELS_DIR, model.filename),
                        model.expectedSize, progressListener);
                if (success) {
                    logger.info("下载成功: {}", model.filename);
                    return;
                }
            } catch (Exception e) {
                logger.error("下载失败 ({})", url, e);
            }
        }
        logger.error("所有下载源均失败: {}（{}）", model.filename, model.description);
    }

    /**
     * 打印当前模型状态报告。
     */
    private void printModelStatus() {
        logger.info("===== 模型状态报告 =====");
        for (ModelEntry model : models.values()) {
            File file = new File(MODELS_DIR, model.filename);
            String status;
            if (file.exists() && file.length() > 0) {
                status = String.format("✓ 存在 (%d KB)", file.length() / 1024);
            } else {
                status = "✗ 缺失";
            }
            logger.info("  %-40s {}", model.filename, status);
        }
        logger.info("==========================");
    }

    /**
     * 检测网络连通性。 委托给 {@link NetworkUtils#isNetworkAvailable()}（TCP Socket 连接 DNS，避免
     * ICMP 被防火墙拦截）。
     */
    private boolean isNetworkAvailable() {
        return NetworkUtils.isNetworkAvailable();
    }

    // ========== 数据类 ==========

    /**
     * 模型文件条目 — 描述一个模型文件的元数据。
     *
     * @see ModelFileManager#initModelEntries()
     */
    private static class ModelEntry {

        /** 模型文件名（如 face_mesh.onnx） */
        final String filename;
        /** 模型描述（用于日志输出） */
        final String description;
        /** 下载源 URL 列表，按优先级排列（第一个失败时尝试下一个） */
        final List<String> urls;
        /** 预期文件大小（字节），用于下载进度估算和完整性校验 */
        final long expectedSize;

        ModelEntry(String filename, String description, List<String> urls, long expectedSize) {
            this.filename = filename;
            this.description = description;
            this.urls = urls;
            this.expectedSize = expectedSize;
        }
    }

    // ========== 策略接口 ==========

    /**
     * 下载策略接口（策略模式）。
     */
    public interface DownloadStrategy {

        /**
         * 下载文件到目标路径。
         *
         * @param urlStr
         *            下载 URL（已校验为 HTTPS）
         * @param targetFile
         *            目标文件
         * @param expectedSize
         *            预期文件大小（字节，用于进度估算），-1 表示未知
         * @param listener
         *            进度监听器（可为 null）
         * @return 是否下载成功
         */
        boolean download(String urlStr, File targetFile, long expectedSize, ProgressListener listener)
                throws IOException;
    }

    /**
     * 默认下载策略：HTTP(S) 直连下载。
     * <p>
     * 采用「先写临时文件 → 原子性重命名」模式：下载时写入 {@code .tmp} 文件，
     * 完成后重命名为目标文件，避免半写文件被误读为有效模型。
     * 支持 3xx 重定向自动跟随（递归调用）。
     * </p>
     */
    public static class DefaultDownloadStrategy implements DownloadStrategy {

        private static final int CONNECT_TIMEOUT = 10_000;
        private static final int READ_TIMEOUT = 30_000;
        private static final int MAX_REDIRECTS = 5;
        /** 下载文件大小校验阈值：实际大小不得低于预期大小的此比例 */
        private static final double SIZE_VALIDATION_RATIO = 0.5;

        @Override
        public boolean download(String urlStr, File targetFile, long expectedSize, ProgressListener listener)
                throws IOException {
            return download(urlStr, targetFile, expectedSize, listener, 0);
        }

        private boolean download(String urlStr, File targetFile, long expectedSize,
                                 ProgressListener listener, int redirectCount) throws IOException {
            if (redirectCount > MAX_REDIRECTS) {
                logger.error("重定向次数超过上限({}): {}", MAX_REDIRECTS, urlStr);
                return false;
            }

            File tempFile = new File(targetFile.getParent(), targetFile.getName() + ".tmp");
            HttpURLConnection conn = null;
            try {
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(CONNECT_TIMEOUT);
                conn.setReadTimeout(READ_TIMEOUT);
                conn.setRequestProperty("User-Agent", "FatigueDetection/1.0");
                conn.setInstanceFollowRedirects(true);

                int responseCode = conn.getResponseCode();
                // 处理 3xx 重定向（带深度限制）
                if (responseCode >= 300 && responseCode < 400) {
                    String location = conn.getHeaderField("Location");
                    if (location != null) {
                        conn.disconnect();
                        return download(location, targetFile, expectedSize, listener, redirectCount + 1);
                    }
                }

                if (responseCode != 200) {
                    logger.error("HTTP {}: {}", responseCode, urlStr);
                    return false;
                }

                long contentLength = conn.getContentLengthLong();
                long totalBytes = contentLength > 0 ? contentLength : expectedSize;

                try (InputStream is = conn.getInputStream()) {
                    long copied = Files.copy(is, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    if (listener != null) {
                        listener.onComplete(targetFile.getName(), copied);
                    }
                }

                // 文件大小校验：防止截断下载或错误页面被当作有效模型
                if (expectedSize > 0 && tempFile.length() < expectedSize * SIZE_VALIDATION_RATIO) {
                    logger.error("下载文件过小: {} (实际 {} 字节, 预期 ~{} 字节), 视为失败",
                            targetFile.getName(), tempFile.length(), expectedSize);
                    tempFile.delete();
                    return false;
                }

                // 下载完成后原子性重命名：tmp → 目标文件，避免半写文件被误读
                if (targetFile.exists()) {
                    targetFile.delete();
                }
                boolean renamed = tempFile.renameTo(targetFile);
                if (!renamed) {
                    // 跨文件系统时 rename 可能失败（如不同磁盘分区），回退为 copy + delete
                    Files.copy(tempFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    tempFile.delete();
                }

                return targetFile.exists() && targetFile.length() > 0;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
                // 清理临时文件
                if (tempFile.exists()) {
                    tempFile.delete();
                }
            }
        }
    }

    /**
     * 下载进度监听器接口。
     * <p>
     * 提供三个回调：{@link #onProgress} 在下载过程中定期报告进度，
     * {@link #onComplete} 在下载完成时触发，{@link #onError} 在发生异常时触发。
     * 后两个方法提供默认实现（仅记录日志），可按需覆盖。
     * </p>
     */
    public interface ProgressListener {

        /** 下载进度更新（字节级别） */
        void onProgress(String filename, long bytesDownloaded, long totalBytes);
        /** 下载完成回调（默认实现仅记录日志） */
        default void onComplete(String filename, long totalBytes) {
            logger.info("{} 下载完成 ({} KB)", filename, totalBytes / 1024);
        }
        /** 下载异常回调（默认实现仅记录日志） */
        default void onError(String filename, Exception e) {
            logger.error("{} 下载失败", filename, e);
        }
    }
}
