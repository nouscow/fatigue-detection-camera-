package com.fatigue;

import com.fatigue.model.FatigueState;
import com.fatigue.service.alarm.AlarmHandler;
import com.fatigue.service.alarm.AlarmService;
import com.fatigue.service.lifecycle.Lifecycle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AlarmService 单元测试 — 覆盖 Handler 管理、状态分发、生命周期、异常隔离。
 */
@DisplayName("AlarmService 测试")
class AlarmServiceTest {

    private AlarmService alarmService;

    @BeforeEach
    void setUp() {
        alarmService = new AlarmService();
    }

    // ========== 辅助 Mock ==========

    /** 可追踪调用的 AlarmHandler 存根 */
    private static class TrackingHandler implements AlarmHandler {

        final String name;
        final List<String> calls = new ArrayList<>();
        boolean shouldThrow = false;
        boolean returnTriggered = false;

        TrackingHandler(String name) {
            this.name = name;
        }

        @Override
        public boolean onStateChange(FatigueState previous, FatigueState current) {
            calls.add(previous + "->" + current);
            if (shouldThrow)
                throw new RuntimeException("模拟异常");
            return returnTriggered;
        }

        @Override
        public void reload() {
            calls.add("reload");
        }
        @Override
        public void shutdown() {
            calls.add("shutdown");
        }
        @Override
        public String getName() {
            return name;
        }
    }

    /** 同时实现 Lifecycle 的 Handler */
    private static class LifecycleHandler extends TrackingHandler implements Lifecycle {

        boolean started = false, stopped = false;

        LifecycleHandler(String name) {
            super(name);
        }

        @Override
        public void start() {
            started = true;
        }
        @Override
        public void stop() {
            stopped = true;
        }
    }

    // ========== Handler 管理 ==========

    @Nested
    @DisplayName("Handler 注册与移除")
    class HandlerManagement {

        @Test
        @DisplayName("addHandler 注册成功，getHandlers 返回对应 Handler")
        void addAndGetHandlers() {
            TrackingHandler h = new TrackingHandler("H1");
            AlarmService result = alarmService.addHandler(h);

            assertSame(alarmService, result, "addHandler 应返回 this（链式调用）");
            assertEquals(1, alarmService.getHandlers().size());
            assertEquals("H1", alarmService.getHandlers().get(0).getName());
        }

        @Test
        @DisplayName("addHandler 忽略 null")
        void addNullHandler() {
            alarmService.addHandler(null);
            assertTrue(alarmService.getHandlers().isEmpty());
        }

        @Test
        @DisplayName("addHandler 去重 — 同一实例不重复注册")
        void addDuplicateHandler() {
            TrackingHandler h = new TrackingHandler("H1");
            alarmService.addHandler(h);
            alarmService.addHandler(h);
            assertEquals(1, alarmService.getHandlers().size());
        }

        @Test
        @DisplayName("removeHandler 移除已注册的 Handler")
        void removeHandler() {
            TrackingHandler h1 = new TrackingHandler("H1");
            TrackingHandler h2 = new TrackingHandler("H2");
            alarmService.addHandler(h1);
            alarmService.addHandler(h2);
            assertEquals(2, alarmService.getHandlers().size());

            alarmService.removeHandler(h1);
            assertEquals(1, alarmService.getHandlers().size());
            assertEquals("H2", alarmService.getHandlers().get(0).getName());
        }

        @Test
        @DisplayName("getHandlers 返回副本 — 修改返回列表不影响内部")
        void getHandlersReturnsCopy() {
            alarmService.addHandler(new TrackingHandler("H1"));
            List<AlarmHandler> handlers = alarmService.getHandlers();
            handlers.clear();
            assertEquals(1, alarmService.getHandlers().size());
        }
    }

    // ========== 状态分发 ==========

    @Nested
    @DisplayName("状态分发")
    class StateDispatch {

        @Test
        @DisplayName("update 将状态变化分发给所有 Handler")
        void updateDispatchesToAll() {
            TrackingHandler h1 = new TrackingHandler("H1");
            TrackingHandler h2 = new TrackingHandler("H2");
            alarmService.addHandler(h1);
            alarmService.addHandler(h2);

            alarmService.update(FatigueState.YELLOW);

            assertEquals(1, h1.calls.size());
            assertEquals("NORMAL->YELLOW", h1.calls.get(0));
            assertEquals(1, h2.calls.size());
            assertEquals("NORMAL->YELLOW", h2.calls.get(0));
        }

        @Test
        @DisplayName("update 后 lastAlertState 更新为当前状态")
        void lastAlertStateUpdated() {
            assertEquals(FatigueState.NORMAL, alarmService.getLastAlertState());

            alarmService.update(FatigueState.RED);
            assertEquals(FatigueState.RED, alarmService.getLastAlertState());

            alarmService.update(FatigueState.YELLOW);
            assertEquals(FatigueState.YELLOW, alarmService.getLastAlertState());
        }

        @Test
        @DisplayName("连续 update：previous 为上次状态")
        void consecutiveUpdates() {
            TrackingHandler h = new TrackingHandler("H1");
            alarmService.addHandler(h);

            alarmService.update(FatigueState.YELLOW);
            alarmService.update(FatigueState.RED);

            assertEquals(2, h.calls.size());
            assertEquals("NORMAL->YELLOW", h.calls.get(0));
            assertEquals("YELLOW->RED", h.calls.get(1));
        }

        @Test
        @DisplayName("Handler 返回 true 时触发 onRedTrigger 回调")
        void onRedTriggerFires() {
            TrackingHandler h = new TrackingHandler("H1");
            h.returnTriggered = true;
            alarmService.addHandler(h);

            AtomicBoolean triggered = new AtomicBoolean(false);
            alarmService.setOnRedTrigger(() -> triggered.set(true));

            alarmService.update(FatigueState.RED);
            assertTrue(triggered.get(), "onRedTrigger 应被调用");
        }

        @Test
        @DisplayName("Handler 返回 false 时不触发 onRedTrigger")
        void onRedTriggerNotFired() {
            TrackingHandler h = new TrackingHandler("H1");
            h.returnTriggered = false;
            alarmService.addHandler(h);

            AtomicBoolean triggered = new AtomicBoolean(false);
            alarmService.setOnRedTrigger(() -> triggered.set(true));

            alarmService.update(FatigueState.RED);
            assertFalse(triggered.get());
        }

        @Test
        @DisplayName("无 Handler 触发时 onRedTrigger 不执行")
        void noHandlersNoTrigger() {
            AtomicBoolean triggered = new AtomicBoolean(false);
            alarmService.setOnRedTrigger(() -> triggered.set(true));

            alarmService.update(FatigueState.RED);
            assertFalse(triggered.get());
        }
    }

    // ========== 启用/禁用 ==========

    @Nested
    @DisplayName("启用/禁用")
    class EnableDisable {

        @Test
        @DisplayName("默认启用")
        void defaultEnabled() {
            assertTrue(alarmService.isEnabled());
        }

        @Test
        @DisplayName("禁用后 update 不调用 Handler，但更新 lastAlertState")
        void disabledSkipsHandlers() {
            TrackingHandler h = new TrackingHandler("H1");
            alarmService.addHandler(h);
            alarmService.setEnabled(false);

            alarmService.update(FatigueState.RED);

            assertTrue(h.calls.isEmpty(), "禁用时不应调用 Handler");
            assertEquals(FatigueState.RED, alarmService.getLastAlertState());
        }

        @Test
        @DisplayName("重新启用后 Handler 恢复正常调用")
        void reEnableRestores() {
            TrackingHandler h = new TrackingHandler("H1");
            alarmService.addHandler(h);

            alarmService.setEnabled(false);
            alarmService.update(FatigueState.RED);
            assertTrue(h.calls.isEmpty());

            alarmService.setEnabled(true);
            alarmService.update(FatigueState.YELLOW);
            assertEquals(1, h.calls.size());
            // lastAlertState 在禁用期间已被更新为 RED
            assertEquals("RED->YELLOW", h.calls.get(0));
        }
    }

    // ========== 异常隔离 ==========

    @Nested
    @DisplayName("异常隔离")
    class ExceptionIsolation {

        @Test
        @DisplayName("单个 Handler 抛异常不影响其他 Handler")
        void handlerExceptionIsolated() {
            TrackingHandler bad = new TrackingHandler("BAD");
            bad.shouldThrow = true;
            TrackingHandler good = new TrackingHandler("GOOD");

            alarmService.addHandler(bad);
            alarmService.addHandler(good);

            assertDoesNotThrow(() -> alarmService.update(FatigueState.RED));
            assertEquals(1, good.calls.size(), "GOOD handler 应被正常调用");
        }

        @Test
        @DisplayName("异常 Handler 后 lastAlertState 仍正常更新")
        void lastStateUpdatedAfterException() {
            TrackingHandler bad = new TrackingHandler("BAD");
            bad.shouldThrow = true;
            alarmService.addHandler(bad);

            alarmService.update(FatigueState.YELLOW);
            assertEquals(FatigueState.YELLOW, alarmService.getLastAlertState());
        }
    }

    // ========== 生命周期 ==========

    @Nested
    @DisplayName("生命周期传播")
    class LifecyclePropagation {

        @Test
        @DisplayName("start() 传播给 Lifecycle Handler")
        void startPropagates() {
            LifecycleHandler lh = new LifecycleHandler("LC");
            TrackingHandler th = new TrackingHandler("Plain");
            alarmService.addHandler(lh);
            alarmService.addHandler(th);

            alarmService.start();
            assertTrue(lh.started);
        }

        @Test
        @DisplayName("stop() 传播给 Lifecycle Handler")
        void stopPropagates() {
            LifecycleHandler lh = new LifecycleHandler("LC");
            alarmService.addHandler(lh);

            alarmService.stop();
            assertTrue(lh.stopped);
        }

        @Test
        @DisplayName("shutdown() 传播给所有 Handler（含非 Lifecycle）")
        void shutdownPropagatesToAll() {
            LifecycleHandler lh = new LifecycleHandler("LC");
            TrackingHandler th = new TrackingHandler("Plain");
            alarmService.addHandler(lh);
            alarmService.addHandler(th);

            alarmService.shutdown();
            assertTrue(lh.calls.contains("shutdown"));
            assertTrue(th.calls.contains("shutdown"));
        }
    }

    // ========== Reset ==========

    @Nested
    @DisplayName("重置")
    class Reset {

        @Test
        @DisplayName("resetLastAlertState 重置为 NORMAL")
        void resetToNormal() {
            alarmService.update(FatigueState.RED);
            assertEquals(FatigueState.RED, alarmService.getLastAlertState());

            alarmService.resetLastAlertState();
            assertEquals(FatigueState.NORMAL, alarmService.getLastAlertState());
        }
    }

    // ========== 链式调用 ==========

    @Nested
    @DisplayName("链式调用")
    class Chaining {

        @Test
        @DisplayName("addHandler 支持链式注册多个 Handler")
        void chainAddHandlers() {
            TrackingHandler h1 = new TrackingHandler("H1");
            TrackingHandler h2 = new TrackingHandler("H2");
            TrackingHandler h3 = new TrackingHandler("H3");

            alarmService.addHandler(h1).addHandler(h2).addHandler(h3);
            assertEquals(3, alarmService.getHandlers().size());
        }
    }
}
