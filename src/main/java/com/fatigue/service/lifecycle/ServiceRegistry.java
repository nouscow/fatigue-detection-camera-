package com.fatigue.service.lifecycle;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务注册表 — 统一管理所有服务的生命周期。
 *
 * <p>核心职责：
 * <ul>
 *   <li>服务注册：按名称注册任意服务实例</li>
 *   <li>批量生命周期：startAll / stopAll / shutdownAll 按注册顺序执行</li>
 *   <li>批量重置：resetAll 自动调用 Resettable.reset()</li>
 *   <li>类型安全检索：get(name, Class) 提供类型转换</li>
 * </ul>
 *
 * <p>新增服务时只需在 MainController.initialize() 中调用 register()，
 * 无需修改 shutdown() / onToggleMonitor() 中的逐个清理逻辑。</p>
 *
 * <p>【樊】这是 OCP 重构的核心组件，消除 MainController 中的 new 硬编码。</p>
 */
public class ServiceRegistry {

    /** 按注册顺序存储服务（LinkedHashMap 保证迭代顺序 = 注册顺序） */
    private final Map<String, Object> services = new LinkedHashMap<>();

    /**
     * 注册服务。
     *
     * @param name    服务名称（唯一标识，用于检索和日志）
     * @param service 服务实例（可实现 Lifecycle / Resettable 的任意类型）
     */
    public void register(String name, Object service) {
        if (service == null) {
            System.err.println("[ServiceRegistry] 忽略 null 服务: " + name);
            return;
        }
        services.put(name, service);
    }

    /**
     * 检索服务并转换为指定类型。
     *
     * @param name  服务名称
     * @param type  期望类型
     * @return 转换后的服务实例，不存在或类型不匹配返回 null
     */
    @SuppressWarnings("unchecked")
    public <T> T get(String name, Class<T> type) {
        Object svc = services.get(name);
        if (svc != null && type.isInstance(svc)) {
            return (T) svc;
        }
        return null;
    }

    /**
     * 获取服务实例（不做类型检查）。
     */
    public Object get(String name) {
        return services.get(name);
    }

    /** 服务是否已注册 */
    public boolean contains(String name) {
        return services.containsKey(name);
    }

    /** 已注册服务数量 */
    public int size() {
        return services.size();
    }

    /** 所有已注册服务名称（按注册顺序） */
    public List<String> getNames() {
        return new ArrayList<>(services.keySet());
    }

    // ========== 批量生命周期操作 ==========

    /**
     * 按注册顺序启动所有 Lifecycle 服务。
     * 非 Lifecycle 服务自动跳过（静默忽略）。
     */
    public void startAll() {
        System.out.println("[ServiceRegistry] 启动所有服务 (" + services.size() + " 个)...");
        for (Map.Entry<String, Object> entry : services.entrySet()) {
            if (entry.getValue() instanceof Lifecycle lc) {
                try {
                    lc.start();
                    System.out.println("[ServiceRegistry] ✓ " + entry.getKey() + " 已启动");
                } catch (Exception e) {
                    System.err.println("[ServiceRegistry] ✗ " + entry.getKey() + " 启动失败: " + e.getMessage());
                }
            }
        }
    }

    /**
     * 停止所有 Lifecycle 服务（逆序，先启动的后停止）。
     */
    public void stopAll() {
        System.out.println("[ServiceRegistry] 停止所有服务...");
        List<Map.Entry<String, Object>> entries = new ArrayList<>(services.entrySet());
        for (int i = entries.size() - 1; i >= 0; i--) {
            Map.Entry<String, Object> entry = entries.get(i);
            if (entry.getValue() instanceof Lifecycle lc) {
                try {
                    lc.stop();
                    System.out.println("[ServiceRegistry] ✓ " + entry.getKey() + " 已停止");
                } catch (Exception e) {
                    System.err.println("[ServiceRegistry] ✗ " + entry.getKey() + " 停止失败: " + e.getMessage());
                }
            }
        }
    }

    /**
     * 释放所有 Lifecycle 服务（逆序，先启动的后释放）。
     */
    public void shutdownAll() {
        System.out.println("[ServiceRegistry] 释放所有服务...");
        List<Map.Entry<String, Object>> entries = new ArrayList<>(services.entrySet());
        for (int i = entries.size() - 1; i >= 0; i--) {
            Map.Entry<String, Object> entry = entries.get(i);
            if (entry.getValue() instanceof Lifecycle lc) {
                try {
                    lc.shutdown();
                    System.out.println("[ServiceRegistry] ✓ " + entry.getKey() + " 已释放");
                } catch (Exception e) {
                    System.err.println("[ServiceRegistry] ✗ " + entry.getKey() + " 释放失败: " + e.getMessage());
                }
            }
        }
    }

    /**
     * 重置所有 Resettable 服务。
     * 非 Resettable 服务自动跳过。
     */
    public void resetAll() {
        System.out.println("[ServiceRegistry] 重置所有服务...");
        for (Map.Entry<String, Object> entry : services.entrySet()) {
            if (entry.getValue() instanceof Resettable r) {
                try {
                    r.reset();
                    System.out.println("[ServiceRegistry] ✓ " + entry.getKey() + " 已重置");
                } catch (Exception e) {
                    System.err.println("[ServiceRegistry] ✗ " + entry.getKey() + " 重置失败: " + e.getMessage());
                }
            }
        }
    }
}
