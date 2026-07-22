package com.fatigue.controller;

import javafx.application.Platform;
import javafx.stage.Stage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/**
 * 系统托盘管理器 — 后台运行支持
 *
 * <p>
 * 窗口最小化时隐藏到系统托盘，摄像头继续采集。 托盘右键菜单：恢复窗口 / 暂停监测 / 退出。
 * </p>
 *
 * <p>
 * 【李】此类是你负责的。使用 AWT SystemTray（JavaFX 不原生支持托盘）。
 * </p>
 *
 * <p>
 * 注意：右键菜单使用 Swing JPopupMenu 而非 AWT PopupMenu， 因为 Windows 上 AWT
 * 原生菜单不支持中文字体渲染（显示豆腐块）。
 * </p>
 */
public class SystemTrayManager {

    private static final Logger logger = LoggerFactory.getLogger(SystemTrayManager.class);

    private final Stage stage;
    private final Runnable onPauseToggle;
    private TrayIcon trayIcon;
    private boolean installed = false;

    /** 暂停状态 */
    private boolean paused = false;

    /** Swing 弹出菜单（替代 AWT PopupMenu，解决中文显示问题） */
    private JPopupMenu popupMenu;

    /** "暂停/继续" 菜单项引用（用于切换标签文字） */
    private JMenuItem pauseItem;

    /** 隐藏的 JFrame，作为 JPopupMenu.show() 的 owner（避免使用 null 的兼容性问题） */
    private JFrame hiddenFrame;

    /**
     * @param stage
     *            主窗口 Stage
     * @param onPauseToggle
     *            点击"暂停/继续"时执行的回调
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
            logger.info("当前系统不支持托盘");
            return;
        }

        try {
            // 生成托盘图标（16×16 靛蓝眼睛图标）
            Image iconImage = createTrayIconImage();

            // --- 创建 Swing 弹出菜单（Java 渲染，中文字体正常显示） ---
            Font zhFont = new Font("Microsoft YaHei", Font.PLAIN, 13);

            popupMenu = new JPopupMenu();
            popupMenu.setFont(zhFont);

            // 恢复窗口
            JMenuItem restoreItem = new JMenuItem("恢复窗口");
            restoreItem.setFont(zhFont);
            restoreItem.addActionListener(e -> Platform.runLater(this::restore));
            popupMenu.add(restoreItem);

            // 暂停/继续监测
            pauseItem = new JMenuItem("暂停监测");
            pauseItem.setFont(zhFont);
            pauseItem.addActionListener(e -> {
                paused = !paused;
                pauseItem.setText(paused ? "继续监测" : "暂停监测");
                if (onPauseToggle != null) {
                    Platform.runLater(onPauseToggle);
                }
            });
            popupMenu.add(pauseItem);

            popupMenu.addSeparator();

            // 退出
            JMenuItem exitItem = new JMenuItem("退出");
            exitItem.setFont(zhFont);
            exitItem.addActionListener(e -> {
                remove();
                Platform.exit();
            });
            popupMenu.add(exitItem);

            // 隐藏 JFrame：仅用于给 JPopupMenu 提供 owner，不显示任何内容
            hiddenFrame = new JFrame("TrayOwner");
            hiddenFrame.setUndecorated(true);
            hiddenFrame.setSize(1, 1);
            // 初始放到屏幕外
            hiddenFrame.setLocation(-100, -100);

            // 弹出菜单关闭时隐藏 owner 帧
            popupMenu.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {

                @Override
                public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {
                    hiddenFrame.setVisible(false);
                }
                @Override
                public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {
                    hiddenFrame.setVisible(false);
                }
                @Override
                public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
                }
            });

            // --- 创建托盘图标（不传 AWT PopupMenu，改用 mouseListener 手动弹出 Swing 菜单） ---
            trayIcon = new TrayIcon(iconImage, "人物疲劳监测系统");
            trayIcon.setImageAutoSize(true);

            trayIcon.addMouseListener(new java.awt.event.MouseAdapter() {

                @Override
                public void mouseReleased(java.awt.event.MouseEvent e) {
                    // 右键 → 弹出 Swing 菜单
                    if (e.isPopupTrigger()) {
                        // JPopupMenu.show() 要求 owner 必须在屏幕上可见，
                        // 所以先把 1×1 帧移到鼠标位置并 setVisible(true)
                        hiddenFrame.setLocation(e.getXOnScreen(), e.getYOnScreen());
                        hiddenFrame.setVisible(true);
                        popupMenu.show(hiddenFrame, 10, -10);
                    }
                }

                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    // 双击 → 恢复窗口
                    if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                        Platform.runLater(() -> restore());
                    }
                }
            });

            // 添加到系统托盘
            SystemTray tray = SystemTray.getSystemTray();
            tray.add(trayIcon);
            installed = true;

            logger.info("托盘图标已安装 (Swing 菜单)");
        } catch (AWTException e) {
            logger.error("安装托盘图标失败", e);
        }
    }

    /**
     * 隐藏主窗口，显示托盘提示。
     */
    public void hideToTray() {
        if (!installed)
            return;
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
        if (!installed)
            return;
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
            if (hiddenFrame != null) {
                hiddenFrame.dispose();
                hiddenFrame = null;
            }
            logger.info("托盘图标已移除");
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
