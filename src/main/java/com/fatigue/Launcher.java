package com.fatigue;

/**
 * 应用启动器 — 解决 JavaFX 11+ "缺少 JavaFX 运行时组件" 的问题
 *
 * <p>JavaFX 11+ 将 JavaFX 从 JDK 中剥离为独立模块。
 * 当 main() 方法所在的类同时 extends Application 时，
 * JVM 会在 Application.launch() 中检查 JavaFX 模块是否在 module-path 上，
 * 如果不在就会报 "Error: JavaFX runtime components are missing"。</p>
 *
 * <p>解决方案：用一个不继承 Application 的类作为入口，
 * 间接调用 App.main() → Application.launch()。</p>
 *
 * <p>【樊】此类不需要修改。IDE 中运行项目时选择此类作为 Main Class。</p>
 */
public class Launcher {
    public static void main(String[] args) {
        App.main(args);
    }
}
