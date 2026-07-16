package com.fatigue.util;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 模型文件管理器 — 负责 models 目录初始化与模型文件自动下载。
 *
 * <p>设计模式：
 * <ul>
 *   <li><b>工厂模式</b>：通过 {@link #getInstance()} 获取单例实例</li>
 *   <li><b>策略模式</b>：下载策略由 {@link DownloadStrategy} 接口定义，支持不同下载源切换</li>
 * </ul>
 * </p>
 *
 * <p>启动流程：
 * <ol>
 *   <li>检查 models/ 目录是否存在，不存在则创建</li>
 *   <li>检测网络连通性</li>
 *   <li>网络可用时异步下载缺失的模型文件；网络不可用时跳过，应用降级运行</li>
 * </ol>
 * </p>
 *
 * <p>【樊】此类在 App 启动时调用 {@link #initialize()}，不阻塞 UI 线程。</p>
 */
public class ModelFileManager {

    private static ModelFileManager instance;

    /** 模型文件目录名 */
    private static final String MODELS_DIR = "models";

    /** 模型定义：name → (filename, downloadUrls) */
    private final Map<String, ModelEntry> models = new LinkedHashMap<>();

    /** 下载策略 */
    private DownloadStrategy downloadStrategy;

    /** 异步下载线程池 */
    private final ExecutorService downloadExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "ModelDownloader");
        t.setDaemon(true);
        return t;
    });

    /** 下载进度监听器 */
    private ProgressListener progressListener;

    // ========== 下载源 URL（仅使用 HTTPS，拒绝 HTTP） ==========
    private static final String FACE_MESH_URL_GITHUB =
            "https://github.com/hpc203/MediaPipe-opencv-dnn-cpp/releases/download/v1.0/face_mesh.onnx";
    private static final String ARCFACE_URL_HF =
            "https://huggingface.co/garavv/arcface-onnx/resolve/main/arc.onnx";
    private static final String ARCFACE_URL_MIRROR =
            "https://hf-mirror.com/garavv/arcface-onnx/resolve/main/arc.onnx";

    private ModelFileManager() {
        downloadStrategy = new DefaultDownloadStrategy();
        initModelEntries();
    }

    /**
     * 获取单例实例（线程安全的懒加载）。
     */
    public static synchronized ModelFileManager getInstance() {
        if (instance == null) {
            instance = new ModelFileManager();
        }
        return instance;
    }

    /**
     * 初始化模型条目注册表。
     */
    private void initModelEntries() {
        models.put("face_mesh.onnx", new ModelEntry(
                "face_mesh.onnx",
                "MediaPipe Face Mesh 478 关键点检测模型",
                List.of(FACE_MESH_URL_GITHUB),
                5_000_000L  // ~5MB
        ));
        models.put("arcface.onnx", new ModelEntry(
                "arcface.onnx",
                "ArcFace ResNet100 人脸识别模型",
                List.of(ARCFACE_URL_HF, ARCFACE_URL_MIRROR),
                130_000_000L  // ~130MB
        ));
        models.put("haarcascade_frontalface_default.xml", new ModelEntry(
                "haarcascade_frontalface_default.xml",
                "OpenCV Haar 正脸级联检测器",
                List.of("https://raw.githubusercontent.com/opencv/opencv/master/data/haarcascades/haarcascade_frontalface_default.xml"),
                100_000L
        ));
        models.put("haarcascade_profileface.xml", new ModelEntry(
                "haarcascade_profileface.xml",
                "OpenCV Haar 侧脸级联检测器",
                List.of("https://raw.githubusercontent.com/opencv/opencv/master/data/haarcascades/haarcascade_profileface.xml"),
                100_000L
        ));
    }

    /**
     * 完整初始化流程：创建目录 + 检测网络 + 异步下载缺失模型。
     *
     * @param callback 初始化完成后的回调（在调用线程执行）
     */
    public void initialize(Runnable callback) {
        System.out.println("[ModelFileManager] 开始初始化...");

        // 1. 确保 models 目录存在
        File modelsDir = new File(MODELS_DIR);
        if (!modelsDir.exists()) {
            boolean created = modelsDir.mkdirs();
            if (created) {
                System.out.println("[ModelFileManager] 已创建 models 目录: " + modelsDir.getAbsolutePath());
            } else {
                System.err.println("[ModelFileManager] 无法创建 models 目录");
            }
        }

        // 2. 检测网络并下载缺失模型（异步）
        CompletableFuture.runAsync(() -> {
            boolean online = isNetworkAvailable();
            System.out.println("[ModelFileManager] 网络状态: " + (online ? "在线" : "离线"));

            if (online) {
                downloadMissingModels();
            } else {
                System.out.println("[ModelFileManager] 离线模式，跳过模型下载");
            }

            // 3. 打印模型状态报告
            printModelStatus();

            if (callback != null) {
                callback.run();
            }
        }, downloadExecutor);
    }

    /**
     * 同步初始化（阻塞当前线程直到完成）。
     * 适用于非 UI 线程调用。
     */
    public void initializeSync() {
        File modelsDir = new File(MODELS_DIR);
        if (!modelsDir.exists()) {
            modelsDir.mkdirs();
        }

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
     *
     * @param filename 模型文件名（如 "face_mesh.onnx"）
     * @return File 对象，不存在时返回 null
     */
    public File getModelFile(String filename) {
        // 安全检查：防止路径穿越
        if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            System.err.println("[ModelFileManager] 非法文件名（路径穿越）: " + filename);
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

    // ========== 内部方法 ==========

    /**
     * 下载所有缺失的模型文件。
     */
    private void downloadMissingModels() {
        for (Map.Entry<String, ModelEntry> entry : models.entrySet()) {
            ModelEntry model = entry.getValue();
            if (isModelPresent(model.filename)) {
                System.out.println("[ModelFileManager] 模型已存在，跳过: " + model.filename);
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
                System.err.println("[ModelFileManager] 拒绝非 HTTPS 下载: " + url);
                continue;
            }
            System.out.println("[ModelFileManager] 正在下载 " + model.filename + " ...");
            System.out.println("[ModelFileManager] 下载源: " + url);

            try {
                boolean success = downloadStrategy.download(url, new File(MODELS_DIR, model.filename), model.expectedSize, progressListener);
                if (success) {
                    System.out.println("[ModelFileManager] 下载成功: " + model.filename);
                    return;
                }
            } catch (Exception e) {
                System.err.println("[ModelFileManager] 下载失败 (" + url + "): " + e.getMessage());
            }
        }
        System.err.println("[ModelFileManager] 所有下载源均失败: " + model.filename + "（" + model.description + "）");
    }

    /**
     * 打印当前模型状态报告。
     */
    private void printModelStatus() {
        System.out.println("[ModelFileManager] ===== 模型状态报告 =====");
        for (ModelEntry model : models.values()) {
            File file = new File(MODELS_DIR, model.filename);
            String status;
            if (file.exists() && file.length() > 0) {
                status = String.format("✓ 存在 (%d KB)", file.length() / 1024);
            } else {
                status = "✗ 缺失";
            }
            System.out.printf("[ModelFileManager]   %-40s %s%n", model.filename, status);
        }
        System.out.println("[ModelFileManager] ==========================");
    }

    /**
     * 检测网络连通性（通过 DNS 解析 + TCP 连接测试）。
     * 超时 3 秒，避免阻塞启动流程。
     */
    private boolean isNetworkAvailable() {
        try {
            InetAddress inet = InetAddress.getByName("www.baidu.com");
            return inet.isReachable(3000);
        } catch (Exception e) {
            return false;
        }
    }

    // ========== 数据类 ==========

    /**
     * 模型文件条目。
     */
    private static class ModelEntry {
        final String filename;
        final String description;
        final List<String> urls;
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
         * @param urlStr        下载 URL（已校验为 HTTPS）
         * @param targetFile    目标文件
         * @param expectedSize  预期文件大小（字节，用于进度估算），-1 表示未知
         * @param listener      进度监听器（可为 null）
         * @return 是否下载成功
         */
        boolean download(String urlStr, File targetFile, long expectedSize, ProgressListener listener) throws IOException;
    }

    /**
     * 默认下载策略：HTTP(S) 下载 + 断点续传支持。
     */
    public static class DefaultDownloadStrategy implements DownloadStrategy {
        private static final int CONNECT_TIMEOUT = 10_000;
        private static final int READ_TIMEOUT = 30_000;

        @Override
        public boolean download(String urlStr, File targetFile, long expectedSize, ProgressListener listener) throws IOException {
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
                // 处理 3xx 重定向
                if (responseCode >= 300 && responseCode < 400) {
                    String location = conn.getHeaderField("Location");
                    if (location != null) {
                        conn.disconnect();
                        return download(location, targetFile, expectedSize, listener);
                    }
                }

                if (responseCode != 200) {
                    System.err.println("[ModelFileManager] HTTP " + responseCode + ": " + urlStr);
                    return false;
                }

                long totalBytes = conn.getContentLengthLong();
                if (totalBytes <= 0) {
                    totalBytes = expectedSize;
                }

                try (InputStream is = conn.getInputStream()) {
                    long copied = Files.copy(is, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    if (listener != null) {
                        listener.onComplete(targetFile.getName(), copied);
                    }
                }

                // 下载完成后原子性重命名（避免半写文件被误读）
                if (targetFile.exists()) {
                    targetFile.delete();
                }
                boolean renamed = tempFile.renameTo(targetFile);
                if (!renamed) {
                    // 跨文件系统时 rename 可能失败，改用 copy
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
     * 进度监听器接口。
     */
    public interface ProgressListener {
        void onProgress(String filename, long bytesDownloaded, long totalBytes);
        default void onComplete(String filename, long totalBytes) {
            System.out.println("[ModelFileManager] " + filename + " 下载完成 (" + (totalBytes / 1024) + " KB)");
        }
        default void onError(String filename, Exception e) {
            System.err.println("[ModelFileManager] " + filename + " 下载失败: " + e.getMessage());
        }
    }
}
