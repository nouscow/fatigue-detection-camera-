package com.fatigue;

import com.fatigue.util.ModelFileManager;
import com.fatigue.util.ModelFileManager.DownloadStrategy;
import com.fatigue.util.ModelFileManager.ProgressListener;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ModelFileManager 单元测试 — 覆盖模型管理、链接注册表、下载策略等核心逻辑。
 */
@DisplayName("ModelFileManager 测试")
@TestMethodOrder(OrderAnnotation.class)
class ModelFileManagerTest {

    @TempDir
    Path tempDir;

    private ModelFileManager manager;

    @BeforeEach
    void setUp() {
        manager = new ModelFileManager();
    }

    @AfterEach
    void tearDown() {
        manager.shutdown();
    }

    // ========== 基本属性测试 ==========

    @Nested
    @DisplayName("基本属性")
    @TestMethodOrder(OrderAnnotation.class)
    class BasicProperties {

        @Test
        @Order(1)
        @DisplayName("getModelsDirPath 返回非空路径")
        void getModelsDirPath() {
            String path = manager.getModelsDirPath();
            assertNotNull(path);
            assertFalse(path.isEmpty());
            assertTrue(path.contains("models"));
        }

        @Test
        @Order(2)
        @DisplayName("getModelsDirPath 返回绝对路径")
        void modelsDirPathIsAbsolute() {
            String path = manager.getModelsDirPath();
            File file = new File(path);
            assertTrue(file.isAbsolute());
        }
    }

    // ========== isModelPresent 测试 ==========

    @Nested
    @DisplayName("isModelPresent 模型存在性检查")
    @TestMethodOrder(OrderAnnotation.class)
    class IsModelPresentTests {

        @Test
        @Order(1)
        @DisplayName("不存在的模型返回 false")
        void nonExistentModel() {
            assertFalse(manager.isModelPresent("nonexistent_model_" + System.nanoTime() + ".onnx"));
        }

        @Test
        @Order(2)
        @DisplayName("空文件名检查")
        void emptyFilename() {
            assertFalse(manager.isModelPresent(""));
        }
    }

    // ========== getModelFile 测试 ==========

    @Nested
    @DisplayName("getModelFile 模型文件获取")
    @TestMethodOrder(OrderAnnotation.class)
    class GetModelFileTests {

        @Test
        @Order(1)
        @DisplayName("不存在的文件返回 null")
        void nonExistentFileReturnsNull() {
            assertNull(manager.getModelFile("nonexistent_" + System.nanoTime() + ".onnx"));
        }

        @Test
        @Order(2)
        @DisplayName("路径穿越攻击 — 包含 .. 返回 null")
        void pathTraversalDotDot() {
            assertNull(manager.getModelFile("../../etc/passwd"));
        }

        @Test
        @Order(3)
        @DisplayName("路径穿越攻击 — 包含 / 返回 null")
        void pathTraversalSlash() {
            assertNull(manager.getModelFile("subdir/model.onnx"));
        }

        @Test
        @Order(4)
        @DisplayName("路径穿越攻击 — 包含 \\ 返回 null")
        void pathTraversalBackslash() {
            assertNull(manager.getModelFile("subdir\\model.onnx"));
        }

        @Test
        @Order(5)
        @DisplayName("合法文件名但文件不存在返回 null")
        void legalNameButNotExists() {
            assertNull(manager.getModelFile("legal_name.onnx"));
        }
    }

    // ========== resolveLinkedPath 静态方法测试 ==========

    @Nested
    @DisplayName("resolveLinkedPath 链接注册表解析")
    @TestMethodOrder(OrderAnnotation.class)
    class ResolveLinkedPathTests {

        @Test
        @Order(1)
        @DisplayName("注册表文件不存在时返回 null")
        void noLinksFile() {
            // 确保 models/model-links.properties 不存在
            assertNull(ModelFileManager.resolveLinkedPath("nonexistent_" + System.nanoTime() + ".onnx"));
        }

        @Test
        @Order(2)
        @DisplayName("注册表中没有对应条目返回 null")
        void noEntryInRegistry() {
            assertNull(ModelFileManager.resolveLinkedPath("unknown_model_" + System.nanoTime() + ".onnx"));
        }
    }

    // ========== DownloadStrategy 策略模式测试 ==========

    @Nested
    @DisplayName("下载策略")
    @TestMethodOrder(OrderAnnotation.class)
    class DownloadStrategyTests {

        @Test
        @Order(1)
        @DisplayName("setDownloadStrategy 可替换下载策略")
        void setCustomStrategy() {
            DownloadStrategy mockStrategy = (url, target, size, listener) -> true;
            assertDoesNotThrow(() -> manager.setDownloadStrategy(mockStrategy));
        }

        @Test
        @Order(2)
        @DisplayName("DefaultDownloadStrategy 实例化不抛异常")
        void defaultStrategyInstantiation() {
            assertDoesNotThrow(() -> new ModelFileManager.DefaultDownloadStrategy());
        }
    }

    // ========== ProgressListener 测试 ==========

    @Nested
    @DisplayName("进度监听器")
    @TestMethodOrder(OrderAnnotation.class)
    class ProgressListenerTests {

        @Test
        @Order(1)
        @DisplayName("setProgressListener 设置监听器不抛异常")
        void setProgressListener() {
            ProgressListener listener = new ProgressListener() {
                @Override
                public void onProgress(String filename, long bytesDownloaded, long totalBytes) {
                    // no-op
                }
            };
            assertDoesNotThrow(() -> manager.setProgressListener(listener));
        }

        @Test
        @Order(2)
        @DisplayName("ProgressListener 默认 onComplete 方法可调用")
        void defaultOnComplete() {
            ProgressListener listener = new ProgressListener() {
                @Override
                public void onProgress(String filename, long bytesDownloaded, long totalBytes) {
                }
            };
            // 默认实现仅记录日志，不应抛异常
            assertDoesNotThrow(() -> listener.onComplete("test.onnx", 1024));
        }

        @Test
        @Order(3)
        @DisplayName("ProgressListener 默认 onError 方法可调用")
        void defaultOnError() {
            ProgressListener listener = new ProgressListener() {
                @Override
                public void onProgress(String filename, long bytesDownloaded, long totalBytes) {
                }
            };
            assertDoesNotThrow(() -> listener.onError("test.onnx", new IOException("模拟失败")));
        }
    }

    // ========== waitForInitialization 测试 ==========

    @Nested
    @DisplayName("初始化等待")
    @TestMethodOrder(OrderAnnotation.class)
    class WaitForInitTests {

        @Test
        @Order(1)
        @DisplayName("waitForInitialization 超时返回 false")
        void waitForInitTimeout() {
            // 未调用 initialize，等待应该超时
            boolean result = manager.waitForInitialization(100, TimeUnit.MILLISECONDS);
            assertFalse(result);
        }
    }

    // ========== shutdown 测试 ==========

    @Nested
    @DisplayName("关闭资源")
    @TestMethodOrder(OrderAnnotation.class)
    class ShutdownTests {

        @Test
        @Order(1)
        @DisplayName("shutdown 不抛异常")
        void shutdownNoException() {
            assertDoesNotThrow(() -> manager.shutdown());
        }

        @Test
        @Order(2)
        @DisplayName("多次 shutdown 不抛异常")
        void multipleShutdown() {
            assertDoesNotThrow(() -> {
                manager.shutdown();
                manager.shutdown();
            });
        }
    }
}
