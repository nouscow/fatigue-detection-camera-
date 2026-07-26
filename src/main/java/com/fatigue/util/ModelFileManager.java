package com.fatigue.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.fatigue.util.FileResolver.resolveProjectRoot;

/**
 * 模型文件管理器 — 负责 models 目录初始化与模型文件自动下载。
 *
 * <p>
 * 设计模式：
 * <ul>
 * <li><b>策略模式</b>：下载策略由 {@link DownloadStrategy} 接口定义，支持不同下载源切换</li>
 * </ul>
 * </p>
 *
 * <p>
 * 启动流程：
 * <ol>
 * <li>检查 models/ 目录是否存在，不存在则创建</li>
 * <li>检测网络连通性，网络可用时异步下载缺失的模型文件；离线时跳过，应用降级运行</li>
 * <li>输出模型状态报告，触发完成回调</li>
 * </ol>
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
    // Gitee 自托管仓库：face_mesh.onnx 为 256×256 版本（~4.9MB）
    private static final String FACE_MESH_URL_GITEE = "https://gitee.com/dekao_nous/team-emergency-Food/raw/main/models/face_mesh.onnx";
    // HuggingFace 备用源：该仓库的 FaceMesh.onnx 为 192×192 版本（~2.3MB），与代码不兼容，仅作兜底
    private static final String FACE_MESH_URL_HF = "https://huggingface.co/hayashiLin/deepfacelivemodels/resolve/main/FaceMesh.onnx";
    private static final String FACE_MESH_URL_MIRROR = "https://hf-mirror.com/hayashiLin/deepfacelivemodels/resolve/main/FaceMesh.onnx";
    private static final String ARCFACE_URL_HF = "https://huggingface.co/garavv/arcface-onnx/resolve/main/arc.onnx";
    private static final String ARCFACE_URL_MIRROR = "https://hf-mirror.com/garavv/arcface-onnx/resolve/main/arc.onnx";

    // Haar 级联下载源：GitHub raw + jsdelivr CDN + ghproxy 镜像（后两者对国内网络更友好）
    private static final String HAAR_FRONTAL_GITHUB = "https://raw.githubusercontent.com/opencv/opencv/master/data/haarcascades/haarcascade_frontalface_default.xml";
    private static final String HAAR_FRONTAL_JSDELIVR = "https://cdn.jsdelivr.net/gh/opencv/opencv@master/data/haarcascades/haarcascade_frontalface_default.xml";
    private static final String HAAR_FRONTAL_GHPROXY = "https://mirror.ghproxy.com/https://raw.githubusercontent.com/opencv/opencv/master/data/haarcascades/haarcascade_frontalface_default.xml";
    private static final String HAAR_PROFILE_GITHUB = "https://raw.githubusercontent.com/opencv/opencv/master/data/haarcascades/haarcascade_profileface.xml";
    private static final String HAAR_PROFILE_JSDELIVR = "https://cdn.jsdelivr.net/gh/opencv/opencv@master/data/haarcascades/haarcascade_profileface.xml";
    private static final String HAAR_PROFILE_GHPROXY = "https://mirror.ghproxy.com/https://raw.githubusercontent.com/opencv/opencv/master/data/haarcascades/haarcascade_profileface.xml";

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
     * 注册所有已知模型：face_mesh（MediaPipe Face Mesh 478 点，供 EAR 使用）、
     * arcface（人脸识别）、haarcascade（OpenCV Haar 级联检测器，正脸 + 侧脸）。
     * expectedSize 用于下载进度估算和完整性校验。
     * </p>
     */
    private void initModelEntries() {
        // Gitee 自托管优先（256×256 版本），HuggingFace 备用（192×192 版本，大小校验会拒绝）
        models.put("face_mesh.onnx", new ModelEntry("face_mesh.onnx", "MediaPipe Face Mesh 478 关键点检测模型",
                List.of(FACE_MESH_URL_GITEE, FACE_MESH_URL_MIRROR, FACE_MESH_URL_HF), 4_900_000L // ~4.9MB（256×256 版本）
        ));
        models.put("arcface.onnx", new ModelEntry("arcface.onnx", "ArcFace ResNet100 人脸识别模型",
                List.of(ARCFACE_URL_MIRROR, ARCFACE_URL_HF), 130_000_000L // ~130MB
        ));
        models.put("haarcascade_frontalface_default.xml",
                new ModelEntry("haarcascade_frontalface_default.xml", "OpenCV Haar 正脸级联检测器",
                        List.of(HAAR_FRONTAL_JSDELIVR, HAAR_FRONTAL_GHPROXY, HAAR_FRONTAL_GITHUB),
                        900_000L)); // ~908KB
        models.put("haarcascade_profileface.xml",
                new ModelEntry("haarcascade_profileface.xml", "OpenCV Haar 侧脸级联检测器",
                        List.of(HAAR_PROFILE_JSDELIVR, HAAR_PROFILE_GHPROXY, HAAR_PROFILE_GITHUB),
                        900_000L)); // ~828KB
    }

    /**
     * 完整初始化流程：创建目录 → 异步下载缺失模型。
     *
     * <p>
     * 执行步骤：
     * <ol>
     * <li>确保 models/ 目录存在</li>
     * <li>异步：检测网络 → 下载仍缺失的模型 → 输出状态报告 → 触发回调</li>
     * </ol>
     * </p>
     *
     * @param callback
     *            初始化完成后的回调（在下载线程执行，如需更新 UI 请自行调度到 FX 线程）
     */
    public void initialize(Runnable callback) {
        logger.info("开始初始化...");

        // 1. 确保 models/ 目录存在（基于项目根目录，不依赖 cwd）
        File modelsDir = getModelsDir();
        if (!modelsDir.exists()) {
            boolean created = modelsDir.mkdirs();
            if (created) {
                logger.info("已创建 models 目录: {}", modelsDir.getAbsolutePath());
            } else {
                logger.error("无法创建 models 目录: {}", modelsDir.getAbsolutePath());
            }
        } else {
            logger.info("models 目录已存在: {}", modelsDir.getAbsolutePath());
        }

        // 2. 异步：检测网络 → 下载仍缺失的模型 → 输出状态报告 → 触发回调
        CompletableFuture.runAsync(() -> {
            try {
                boolean online = isNetworkAvailable();
                logger.info("网络状态: {}", online ? "在线" : "离线");

                if (online) {
                    downloadMissingModels();
                } else {
                    logger.info("离线模式，跳过模型下载");
                }

                // 3. 打印模型状态报告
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
        File modelsDir = getModelsDir();
        if (!modelsDir.exists()) {
            modelsDir.mkdirs();
        }

        boolean online = isNetworkAvailable();
        if (online) {
            downloadMissingModels();
        }
        printModelStatus();
        initFuture.complete(null);
    }

    /**
     * 检查模型文件是否存在。
     */
    public boolean isModelPresent(String filename) {
        File file = new File(getModelsDir(), filename);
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
        File file = new File(getModelsDir(), filename);
        return file.exists() ? file : null;
    }

    /**
     * 获取 models 目录的绝对路径。
     */
    public String getModelsDirPath() {
        return getModelsDir().getAbsolutePath();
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

    /** 每个下载源的最大尝试次数（含首次） */
    private static final int MAX_RETRIES = 3;
    /** 重试基础等待时间（毫秒），实际等待 = base * 2^(attempt-1) */
    private static final long RETRY_BASE_DELAY_MS = 1_000;

    /**
     * 下载单个模型文件（按优先级尝试多个 URL，每个 URL 支持重试）。
     */
    private void downloadModel(ModelEntry model) {
        for (String url : model.urls) {
            // 安全检查：仅允许 HTTPS
            if (!url.startsWith("https://")) {
                logger.warn("拒绝非 HTTPS 下载: {}", url);
                continue;
            }

            for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
                logger.info("正在下载 {} （第 {}/{} 次尝试）...", model.filename, attempt, MAX_RETRIES);
                logger.info("下载源: {}", url);

                try {
                    boolean success = downloadStrategy.download(url, new File(getModelsDir(), model.filename),
                            model.expectedSize, progressListener);
                    if (success) {
                        logger.info("下载成功: {}", model.filename);
                        return;
                    }
                } catch (Exception e) {
                    logger.error("下载失败 ({}, 第 {} 次): {}", url, attempt, e.getMessage());
                }

                // 非最后一次尝试时，指数退避后重试
                if (attempt < MAX_RETRIES) {
                    long delay = RETRY_BASE_DELAY_MS * (1L << (attempt - 1));
                    logger.info("{} 将在 {}ms 后重试...", model.filename, delay);
                    try {
                        Thread.sleep(delay);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        logger.warn("下载重试被中断: {}", model.filename);
                        return;
                    }
                }
            }
            logger.warn("下载源 {} 已用尽 {} 次尝试", url, MAX_RETRIES);
        }
        logger.error("所有下载源均失败: {}（{}）", model.filename, model.description);
        if (progressListener != null) {
            progressListener.onError(model.filename,
                    new IOException("所有下载源均失败: " + model.filename));
        }
    }

    /**
     * 打印当前模型状态报告。
     */
    private void printModelStatus() {
        logger.info("===== 模型状态报告 =====");
        for (ModelEntry model : models.values()) {
            File file = new File(getModelsDir(), model.filename);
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

    /**
     * 获取 models 目录（基于项目根目录解析，不依赖 cwd）。
     * <p>
     * 先向上遍历查找 pom.xml 定位项目根目录，再在其下查找 models/。
     * 找不到项目根时回退到 cwd 下的 models/。
     * </p>
     */
    private static File getModelsDir() {
        File projectRoot = resolveProjectRoot();
        if (projectRoot != null) {
            return new File(projectRoot, MODELS_DIR);
        }
        return new File(MODELS_DIR);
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

        private static final int CONNECT_TIMEOUT = 5_000;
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

                try (InputStream is = conn.getInputStream();
                     java.io.OutputStream os = Files.newOutputStream(tempFile.toPath())) {
                    byte[] buffer = new byte[8192];
                    long bytesDownloaded = 0;
                    long lastProgressTime = System.currentTimeMillis();
                    int bytesRead;
                    while ((bytesRead = is.read(buffer)) != -1) {
                        os.write(buffer, 0, bytesRead);
                        bytesDownloaded += bytesRead;
                        // 每 200ms 或下载完成时回报一次进度，避免过于频繁的 UI 更新
                        long now = System.currentTimeMillis();
                        if (listener != null && (now - lastProgressTime >= 200)) {
                            listener.onProgress(targetFile.getName(), bytesDownloaded, totalBytes);
                            lastProgressTime = now;
                        }
                    }
                    os.flush();
                    if (listener != null) {
                        listener.onProgress(targetFile.getName(), bytesDownloaded, totalBytes);
                        listener.onComplete(targetFile.getName(), bytesDownloaded);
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
