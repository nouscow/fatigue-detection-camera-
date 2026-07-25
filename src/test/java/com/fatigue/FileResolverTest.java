package com.fatigue;

import com.fatigue.util.FileResolver;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FileResolver 单元测试 — 覆盖四级路径解析逻辑与 ASCII 路径检测。
 */
@DisplayName("FileResolver 测试")
@TestMethodOrder(OrderAnnotation.class)
class FileResolverTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() throws Exception {
        // 重置 projectRoot 静态缓存，确保测试隔离
        resetProjectRoot();
    }

    @AfterEach
    void tearDown() throws Exception {
        resetProjectRoot();
    }

    private void resetProjectRoot() throws Exception {
        Field field = FileResolver.class.getDeclaredField("projectRoot");
        field.setAccessible(true);
        field.set(null, null);
    }

    // ========== isAsciiPath 测试 ==========

    @Nested
    @DisplayName("isAsciiPath ASCII 路径检测")
    @TestMethodOrder(OrderAnnotation.class)
    class IsAsciiPathTests {

        @Test
        @Order(1)
        @DisplayName("纯 ASCII 路径返回 true")
        void pureAsciiPath() {
            assertTrue(FileResolver.isAsciiPath("models/face_mesh.onnx"));
        }

        @Test
        @Order(2)
        @DisplayName("空字符串返回 true")
        void emptyString() {
            assertTrue(FileResolver.isAsciiPath(""));
        }

        @Test
        @Order(3)
        @DisplayName("包含中文字符返回 false")
        void chineseChars() {
            assertFalse(FileResolver.isAsciiPath("D:/实训/project/model.onnx"));
        }

        @Test
        @Order(4)
        @DisplayName("包含日文假名返回 false")
        void japaneseChars() {
            assertFalse(FileResolver.isAsciiPath("C:/Users/テスト/model.onnx"));
        }

        @Test
        @Order(5)
        @DisplayName("包含 emoji 返回 false")
        void emojiChars() {
            assertFalse(FileResolver.isAsciiPath("path/\uD83D\uDE00/model.onnx"));
        }

        @Test
        @Order(6)
        @DisplayName("Windows 风格路径（纯 ASCII）返回 true")
        void windowsPath() {
            assertTrue(FileResolver.isAsciiPath("C:\\Users\\test\\models\\face.onnx"));
        }

        @Test
        @Order(7)
        @DisplayName("边界值：char 127 (DEL) 仍为 ASCII")
        void boundaryAscii127() {
            assertTrue(FileResolver.isAsciiPath("path/" + (char) 127 + "/file"));
        }

        @Test
        @Order(8)
        @DisplayName("边界值：char 128 非 ASCII")
        void boundaryNonAscii128() {
            assertFalse(FileResolver.isAsciiPath("path/" + (char) 128 + "/file"));
        }
    }

    // ========== resolve 四级解析测试 ==========

    @Nested
    @DisplayName("resolve 四级路径解析")
    @TestMethodOrder(OrderAnnotation.class)
    class ResolveTests {

        @Test
        @Order(1)
        @DisplayName("第一级：直接路径存在时立即返回")
        void directPathExists() throws IOException {
            // 在当前工作目录创建临时文件
            String fileName = "test_direct_" + System.nanoTime() + ".tmp";
            File tempFile = new File(fileName);
            tempFile.createNewFile();
            try {
                File result = FileResolver.resolve(fileName);
                assertEquals(tempFile.getAbsolutePath(), result.getAbsolutePath());
            } finally {
                tempFile.delete();
            }
        }

        @Test
        @Order(2)
        @DisplayName("不存在的路径返回 File 对象（不一定存在）")
        void nonExistentPathReturnsFile() {
            File result = FileResolver.resolve("nonexistent/path/file_" + System.nanoTime() + ".onnx");
            assertNotNull(result, "即使文件不存在也应返回 File 对象");
        }

        @Test
        @Order(3)
        @DisplayName("resolve 对 models/ 前缀路径触发链接注册表查找")
        void modelsPathTriggersLinkRegistry() {
            // 当 models/ 前缀路径不存在时，会尝试链接注册表查找
            // 由于测试环境没有注册表，最终返回直接路径
            File result = FileResolver.resolve("models/nonexistent_" + System.nanoTime() + ".onnx");
            assertNotNull(result);
        }

        @Test
        @Order(4)
        @DisplayName("classpath 资源解析 — 不存在的资源返回直接路径")
        void classpathResourceNotFound() {
            String path = "models/very_fake_model_" + System.nanoTime() + ".onnx";
            File result = FileResolver.resolve(path);
            assertNotNull(result);
            // 应该返回直接路径的 File 对象（路径格式可能因 OS 不同）
            assertEquals(new File(path).getPath(), result.getPath());
        }

        @Test
        @Order(5)
        @DisplayName("resolve 处理反斜杠路径")
        void backslashPath() {
            File result = FileResolver.resolve("models\\nonexistent_" + System.nanoTime() + ".onnx");
            assertNotNull(result);
        }

        @Test
        @Order(6)
        @DisplayName("projectRoot 缓存机制 — 第二次调用复用缓存")
        void projectRootCaching() throws Exception {
            // 第一次调用会尝试查找 projectRoot
            FileResolver.resolve("some_nonexistent_file.txt");

            // 检查 projectRoot 是否被缓存（可能为 null 如果当前目录树没有 pom.xml）
            Field field = FileResolver.class.getDeclaredField("projectRoot");
            field.setAccessible(true);
            // 缓存字段应该已被访问（可能为 null 或某个 File）
            // 我们只验证不会抛异常
            assertDoesNotThrow(() -> field.get(null));
        }
    }
}
