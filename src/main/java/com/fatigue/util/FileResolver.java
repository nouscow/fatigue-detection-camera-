package com.fatigue.util;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * 项目文件路径解析器 — 统一模型文件、级联文件等资源的查找策略。
 *
 * <p>
 * 查找优先级（按顺序尝试，命中即返回）：
 * <ol>
 * <li>相对工作目录直接查找</li>
 * <li>向上遍历父目录查找 pom.xml 确定项目根目录，再在根目录下查找</li>
 * <li>从 classpath 加载（提取到临时文件，避免中文路径问题）</li>
 * </ol>
 * </p>
 *
 * <p>
 * 消除 FaceDetectorService 与 FaceRecognitionService 中的重复 resolveProjectFile 逻辑。
 * </p>
 */
public final class FileResolver {

    /** 项目根目录缓存（首次解析后复用） */
    private static File projectRoot;

    private FileResolver() {
    }

    /**
     * 解析项目资源文件。
     * <p>
     * 按四级优先级依次查找：直接路径 → 项目根目录 → 模型链接注册表（V2）→ classpath。
     * 任一步骤命中即返回，不再继续查找。
     * </p>
     *
     * @param relativePath
     *            相对路径（如 "models/face_mesh.onnx"）
     * @return 解析后的 File 对象（不一定存在，classpath 步骤会提取临时文件）
     */
    public static File resolve(String relativePath) {
        // 1. 直接查找：相对路径在当前工作目录下是否可达
        File direct = new File(relativePath);
        if (direct.exists()) {
            return direct;
        }

        // 2. 项目根目录查找：向上遍历直到找到包含 pom.xml 的目录（即 Maven 项目根）
        if (projectRoot == null) {
            File dir = new File(System.getProperty("user.dir"));
            for (int i = 0; i < 10 && dir != null; i++) {
                if (new File(dir, "pom.xml").exists()) {
                    projectRoot = dir;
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

        // 3. classpath 加载：从 JAR 或 classes 目录提取到临时文件（解决中文路径导致 OpenCV/ONNX 加载失败的问题）
        String resourcePath = "/" + relativePath.replace("\\", "/");
        try (InputStream is = FileResolver.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                File tempFile = new File(System.getProperty("java.io.tmpdir"),
                        relativePath.replace("/", "_").replace("\\", "_"));
                Files.copy(is, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                return tempFile;
            }
        } catch (Exception e) {
            // 忽略，返回直接路径
        }

        return direct;
    }

    /**
     * 检查路径是否为纯 ASCII（用于判断是否需要复制到临时目录）。
     * <p>
     * OpenCV CascadeClassifier 和 ONNX Runtime 的本地库在包含中文等非 ASCII 字符的路径下
     * 可能加载失败，此时需先将文件复制到 {@code java.io.tmpdir}（通常为纯 ASCII 路径）再加载。
     * </p>
     */
    public static boolean isAsciiPath(String path) {
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) > 127) {
                return false;
            }
        }
        return true;
    }

    /**
     * 解析项目根目录（包含 pom.xml 的目录）。
     * <p>
     * 从当前工作目录向上遍历，找到包含 {@code pom.xml} 的目录作为项目根。
     * 结果会缓存，后续调用直接返回。
     * </p>
     *
     * @return 项目根目录，未找到时返回 null
     */
    public static File resolveProjectRoot() {
        if (projectRoot == null) {
            File dir = new File(System.getProperty("user.dir"));
            for (int i = 0; i < 10 && dir != null; i++) {
                if (new File(dir, "pom.xml").exists()) {
                    projectRoot = dir;
                    break;
                }
                dir = dir.getParentFile();
            }
        }
        return projectRoot;
    }
}
