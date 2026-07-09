package com.fatigue.controller;

import javafx.application.Platform;
import javafx.stage.Stage;

import java.awt.*;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;

/**
 * 系统托盘管理器 — 后台运行支持
 *
 * <p>窗口最小化时隐藏到系统托盘，摄像头继续采集。
 * 托盘右键菜单：恢复窗口 / 暂停监测 / 退出。</p>
 *
 * <p>【李】此类是你负责的。使用 AWT SystemTray（JavaFX 不原生支持托盘）。</p>
 */
public class SystemTrayManager {

    private final Stage stage;
    private final Runnable onPauseToggle;
    private TrayIcon trayIcon;
    private boolean installed = false;

    /** 暂停状态回调（由 App 传入，用于切换监测状态） */
    private boolean paused = false;

    /**
     * @param stage          主窗口 Stage
     * @param onPauseToggle  点击"暂停/继续"时执行的回调
     */
    public SystemTrayManager(Stage stage, Runnable onPauseToggle) {
        this.stage = stage;
        this.onPauseToggle = onPauseToggle;
    }

    /**
     * 系统是否支持托盘。
     */
    public static boolean isSupported() {
        return SystemTray.isSupported();
    }

    /**
     * 安装托盘图标（在应用启动时调用一次）。
     */
    public void install() {
        if (!isSupported()) {
            System.out.println("[SystemTray] 当前系统不支持托盘");
            return;
        }

        try {
            // 生成托盘图标（16×16 靛蓝眼睛图标）
            Image iconImage = createTrayIconImage();

            // 创建弹出菜单
            PopupMenu popup = new PopupMenu();

            // 恢复窗口
            MenuItem restoreItem = new MenuItem("恢复窗口");
            restoreItem.addActionListener(e -> Platform.runLater(this::restore));
            popup.add(restoreItem);

            // 暂停/继续监测
            MenuItem pauseItem = new MenuItem("暂停监测");
            pauseItem.addActionListener(e -> {
                paused = !paused;
                pauseItem.setLabel(paused ? "继续监测" : "暂停监测");
                if (onPauseToggle != null) {
                    Platform.runLater(onPauseToggle);
                }
            });
            popup.add(pauseItem);

            popup.addSeparator();

            // 退出
            MenuItem exitItem = new MenuItem("退出");
            exitItem.addActionListener(e -> {
                remove();
                Platform.exit();
            });
            popup.add(exitItem);

            // 创建托盘图标
            trayIcon = new TrayIcon(iconImage, "人物疲劳监测系统", popup);
            trayIcon.setImageAutoSize(true);

            // 双击托盘图标 → 恢复窗口
            trayIcon.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    if (e.getClickCount() == 2) {
                        Platform.runLater(() -> restore());
                    }
                }
            });

            // 添加到系统托盘
            SystemTray tray = SystemTray.getSystemTray();
            tray.add(trayIcon);
            installed = true;

            System.out.println("[SystemTray] 托盘图标已安装");
        } catch (AWTException e) {
            System.err.println("[SystemTray] 安装托盘图标失败: " + e.getMessage());
        }
    }

    /**
     * 隐藏主窗口，显示托盘提示。
     */
    public void hideToTray() {
        if (!installed) return;
        Platform.runLater(() -> {
            stage.hide();
            if (trayIcon != null) {
                trayIcon.displayMessage("疲劳监测", "程序正在后台运行", TrayIcon.MessageType.INFO);
            }
        });
    }

    /**
     * 从托盘恢复主窗口。
     */
    public void restore() {
        if (!installed) return;
        stage.show();
        stage.setIconified(false);
        stage.toFront();
    }

    /**
     * 移除托盘图标（退出时调用）。
     */
    public void remove() {
        if (trayIcon != null && installed) {
            SystemTray.getSystemTray().remove(trayIcon);
            trayIcon = null;
            installed = false;
            System.out.println("[SystemTray] 托盘图标已移除");
        }
    }

    /**
     * 生成托盘图标 — 16×16 靛蓝眼睛图案。
     */
    private static Image createTrayIconImage() {
        int size = 16;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // 背景：透明
        g.setColor(new Color(0, 0, 0, 0));
        g.fillRect(0, 0, size, size);

        // 眼睛外框：靛蓝色椭圆
        g.setColor(new Color(91, 111, 181));
        g.setStroke(new BasicStroke(1.5f));
        g.drawOval(1, 4, 13, 8);

        // 瞳孔：实心圆
        g.fillOval(5, 5, 6, 6);

        // 高光：白色小点
        g.setColor(Color.WHITE);
        g.fillOval(7, 6, 2, 2);

        g.dispose();
        return img;
    }
}
