package com.fatigue;

import com.fatigue.config.Theme;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Theme 枚举单元测试
 *
 * <p>
 * 覆盖所有 9 个主题枚举值的属性验证、getter 方法、DEFAULT 别名、getStylesheetUrl 行为。
 * </p>
 */
@DisplayName("Theme 枚举测试")
@TestMethodOrder(org.junit.jupiter.api.MethodOrderer.OrderAnnotation.class)
class ThemeTest {

    // ========== 枚举值数量与 DEFAULT 别名 ==========

    @Nested
    @DisplayName("枚举基本属性")
    class EnumBasics {

        @Test
        @Order(1)
        @DisplayName("应包含 9 个枚举值")
        void shouldHaveNineValues() {
            assertEquals(9, Theme.values().length, "Theme 枚举应包含 9 个值");
        }

        @Test
        @Order(2)
        @DisplayName("DEFAULT 别名应指向 LAVENDER")
        void defaultAliasShouldPointToLavender() {
            assertSame(Theme.LAVENDER, Theme.DEFAULT, "DEFAULT 应与 LAVENDER 为同一实例");
        }

        @Test
        @Order(3)
        @DisplayName("valueOf 能正确反序列化所有枚举名称")
        void valueOfShouldResolveAllNames() {
            for (Theme theme : Theme.values()) {
                assertSame(theme, Theme.valueOf(theme.name()),
                        "valueOf(" + theme.name() + ") 应返回同一实例");
            }
        }
    }

    // ========== 各枚举值的 displayName ==========

    @Nested
    @DisplayName("getDisplayName — 主题显示名称")
    class DisplayNameTest {

        @Test
        @Order(1)
        @DisplayName("LAVENDER 显示名称为「薰衣草暖阳」")
        void lavenderDisplayName() {
            assertEquals("薰衣草暖阳", Theme.LAVENDER.getDisplayName());
        }

        @Test
        @Order(2)
        @DisplayName("DARK 显示名称为「简约清爽」")
        void darkDisplayName() {
            assertEquals("简约清爽", Theme.DARK.getDisplayName());
        }

        @Test
        @Order(3)
        @DisplayName("FOREST 显示名称为「森林清新」")
        void forestDisplayName() {
            assertEquals("森林清新", Theme.FOREST.getDisplayName());
        }

        @Test
        @Order(4)
        @DisplayName("MINIMAL 显示名称为「极简纯净」")
        void minimalDisplayName() {
            assertEquals("极简纯净", Theme.MINIMAL.getDisplayName());
        }

        @Test
        @Order(5)
        @DisplayName("SUNSHINE 显示名称为「活力橙黄」")
        void sunshineDisplayName() {
            assertEquals("活力橙黄", Theme.SUNSHINE.getDisplayName());
        }

        @Test
        @Order(6)
        @DisplayName("TECHBLUE 显示名称为「科技蓝境」")
        void techblueDisplayName() {
            assertEquals("科技蓝境", Theme.TECHBLUE.getDisplayName());
        }

        @Test
        @Order(7)
        @DisplayName("MORANDI 显示名称为「莫兰迪灰粉」")
        void morandiDisplayName() {
            assertEquals("莫兰迪灰粉", Theme.MORANDI.getDisplayName());
        }

        @Test
        @Order(8)
        @DisplayName("CYBER 显示名称为「赛博霓虹」")
        void cyberDisplayName() {
            assertEquals("赛博霓虹", Theme.CYBER.getDisplayName());
        }

        @Test
        @Order(9)
        @DisplayName("ACCESSIBLE 显示名称为「高对比无障碍」")
        void accessibleDisplayName() {
            assertEquals("高对比无障碍", Theme.ACCESSIBLE.getDisplayName());
        }

        @ParameterizedTest
        @EnumSource(Theme.class)
        @Order(10)
        @DisplayName("所有主题的 displayName 不为空")
        void allDisplayNamesNotNull(Theme theme) {
            assertNotNull(theme.getDisplayName(), theme.name() + " 的 displayName 不应为 null");
            assertFalse(theme.getDisplayName().isEmpty(), theme.name() + " 的 displayName 不应为空串");
        }
    }

    // ========== 各枚举值的 stylesheetPath ==========

    @Nested
    @DisplayName("getStylesheetPath — CSS 样式表路径")
    class StylesheetPathTest {

        @Test
        @Order(1)
        @DisplayName("LAVENDER 样式表路径为 /css/theme-lavender.css")
        void lavenderPath() {
            assertEquals("/css/theme-lavender.css", Theme.LAVENDER.getStylesheetPath());
        }

        @Test
        @Order(2)
        @DisplayName("DARK 样式表路径为 /css/theme-dark.css")
        void darkPath() {
            assertEquals("/css/theme-dark.css", Theme.DARK.getStylesheetPath());
        }

        @Test
        @Order(3)
        @DisplayName("FOREST 样式表路径为 /css/theme-forest.css")
        void forestPath() {
            assertEquals("/css/theme-forest.css", Theme.FOREST.getStylesheetPath());
        }

        @Test
        @Order(4)
        @DisplayName("MINIMAL 样式表路径为 /css/theme-minimal.css")
        void minimalPath() {
            assertEquals("/css/theme-minimal.css", Theme.MINIMAL.getStylesheetPath());
        }

        @Test
        @Order(5)
        @DisplayName("SUNSHINE 样式表路径为 /css/theme-sunshine.css")
        void sunshinePath() {
            assertEquals("/css/theme-sunshine.css", Theme.SUNSHINE.getStylesheetPath());
        }

        @Test
        @Order(6)
        @DisplayName("TECHBLUE 样式表路径为 /css/theme-techblue.css")
        void techbluePath() {
            assertEquals("/css/theme-techblue.css", Theme.TECHBLUE.getStylesheetPath());
        }

        @Test
        @Order(7)
        @DisplayName("MORANDI 样式表路径为 /css/theme-morandi.css")
        void morandiPath() {
            assertEquals("/css/theme-morandi.css", Theme.MORANDI.getStylesheetPath());
        }

        @Test
        @Order(8)
        @DisplayName("CYBER 样式表路径为 /css/theme-cyber.css")
        void cyberPath() {
            assertEquals("/css/theme-cyber.css", Theme.CYBER.getStylesheetPath());
        }

        @Test
        @Order(9)
        @DisplayName("ACCESSIBLE 样式表路径为 /css/theme-accessible.css")
        void accessiblePath() {
            assertEquals("/css/theme-accessible.css", Theme.ACCESSIBLE.getStylesheetPath());
        }

        @ParameterizedTest
        @EnumSource(Theme.class)
        @Order(10)
        @DisplayName("所有样式表路径以 /css/theme- 开头且以 .css 结尾")
        void allPathsFollowConvention(Theme theme) {
            String path = theme.getStylesheetPath();
            assertTrue(path.startsWith("/css/theme-"),
                    theme.name() + " 的路径应以 /css/theme- 开头，实际: " + path);
            assertTrue(path.endsWith(".css"),
                    theme.name() + " 的路径应以 .css 结尾，实际: " + path);
        }
    }

    // ========== 各枚举值的 primaryColor ==========

    @Nested
    @DisplayName("getPrimaryColor — 主题主色调")
    class PrimaryColorTest {

        @Test
        @Order(1)
        @DisplayName("LAVENDER 主色调为 #C3AED6")
        void lavenderColor() {
            assertEquals("#C3AED6", Theme.LAVENDER.getPrimaryColor());
        }

        @Test
        @Order(2)
        @DisplayName("DARK 主色调为 #0969DA")
        void darkColor() {
            assertEquals("#0969DA", Theme.DARK.getPrimaryColor());
        }

        @Test
        @Order(3)
        @DisplayName("FOREST 主色调为 #66BB6A")
        void forestColor() {
            assertEquals("#66BB6A", Theme.FOREST.getPrimaryColor());
        }

        @Test
        @Order(4)
        @DisplayName("MINIMAL 主色调为 #616161")
        void minimalColor() {
            assertEquals("#616161", Theme.MINIMAL.getPrimaryColor());
        }

        @Test
        @Order(5)
        @DisplayName("SUNSHINE 主色调为 #FFB74D")
        void sunshineColor() {
            assertEquals("#FFB74D", Theme.SUNSHINE.getPrimaryColor());
        }

        @Test
        @Order(6)
        @DisplayName("TECHBLUE 主色调为 #2563EB")
        void techblueColor() {
            assertEquals("#2563EB", Theme.TECHBLUE.getPrimaryColor());
        }

        @Test
        @Order(7)
        @DisplayName("MORANDI 主色调为 #B4928E")
        void morandiColor() {
            assertEquals("#B4928E", Theme.MORANDI.getPrimaryColor());
        }

        @Test
        @Order(8)
        @DisplayName("CYBER 主色调为 #161628")
        void cyberColor() {
            assertEquals("#161628", Theme.CYBER.getPrimaryColor());
        }

        @Test
        @Order(9)
        @DisplayName("ACCESSIBLE 主色调为 #0057B7")
        void accessibleColor() {
            assertEquals("#0057B7", Theme.ACCESSIBLE.getPrimaryColor());
        }

        @ParameterizedTest
        @EnumSource(Theme.class)
        @Order(10)
        @DisplayName("所有主色调以 # 开头且为有效十六进制色值")
        void allColorsAreValidHex(Theme theme) {
            String color = theme.getPrimaryColor();
            assertNotNull(color, theme.name() + " 的 primaryColor 不应为 null");
            assertTrue(color.startsWith("#"),
                    theme.name() + " 的 primaryColor 应以 # 开头，实际: " + color);
            // 去掉 # 后应为合法十六进制字符串
            String hex = color.substring(1);
            assertTrue(hex.matches("[0-9A-Fa-f]+"),
                    theme.name() + " 的 primaryColor 应为合法十六进制，实际: " + color);
        }
    }

    // ========== getStylesheetUrl ==========

    @Nested
    @DisplayName("getStylesheetUrl — CSS 资源 URL")
    class StylesheetUrlTest {

        @ParameterizedTest
        @EnumSource(Theme.class)
        @Order(1)
        @DisplayName("所有主题的 getStylesheetUrl 在测试环境下返回 null（CSS 文件不在 classpath 中）")
        void stylesheetUrlReturnsNullWhenResourceNotFound(Theme theme) {
            // 测试环境中 CSS 文件不存在于 classpath，应返回 null
            String url = theme.getStylesheetUrl();
            // 如果 CSS 文件确实不在 classpath 中，应返回 null
            // 如果存在则返回非 null URL — 两种情况都合法
            if (theme.getClass().getResource(theme.getStylesheetPath()) == null) {
                assertNull(url, "资源不存在时 getStylesheetUrl 应返回 null");
            } else {
                assertNotNull(url, "资源存在时 getStylesheetUrl 应返回非 null URL");
                assertTrue(url.endsWith(theme.getStylesheetPath()),
                        "URL 应以样式表路径结尾");
            }
        }

        @Test
        @Order(2)
        @DisplayName("getStylesheetUrl 内部使用 getResource 查找资源")
        void stylesheetUrlConsistentWithGetResource() {
            for (Theme theme : Theme.values()) {
                java.net.URL resource = theme.getClass().getResource(theme.getStylesheetPath());
                String expectedUrl = resource != null ? resource.toExternalForm() : null;
                assertEquals(expectedUrl, theme.getStylesheetUrl(),
                        theme.name() + " 的 getStylesheetUrl 应与 getResource 结果一致");
            }
        }
    }

    // ========== 枚举顺序与完整性 ==========

    @Nested
    @DisplayName("枚举完整性")
    class EnumCompleteness {

        @Test
        @Order(1)
        @DisplayName("枚举值顺序正确")
        void enumOrderIsCorrect() {
            Theme[] themes = Theme.values();
            assertEquals("LAVENDER", themes[0].name());
            assertEquals("DARK", themes[1].name());
            assertEquals("FOREST", themes[2].name());
            assertEquals("MINIMAL", themes[3].name());
            assertEquals("SUNSHINE", themes[4].name());
            assertEquals("TECHBLUE", themes[5].name());
            assertEquals("MORANDI", themes[6].name());
            assertEquals("CYBER", themes[7].name());
            assertEquals("ACCESSIBLE", themes[8].name());
        }

        @Test
        @Order(2)
        @DisplayName("每个枚举值的三个属性均不为 null")
        void allPropertiesNonNull() {
            for (Theme theme : Theme.values()) {
                assertNotNull(theme.getDisplayName(), theme.name() + ".displayName 不应为 null");
                assertNotNull(theme.getStylesheetPath(), theme.name() + ".stylesheetPath 不应为 null");
                assertNotNull(theme.getPrimaryColor(), theme.name() + ".primaryColor 不应为 null");
            }
        }

        @Test
        @Order(3)
        @DisplayName("每个枚举值的 displayName 互不相同")
        void displayNamesAreUnique() {
            Theme[] themes = Theme.values();
            for (int i = 0; i < themes.length; i++) {
                for (int j = i + 1; j < themes.length; j++) {
                    assertNotEquals(themes[i].getDisplayName(), themes[j].getDisplayName(),
                            themes[i].name() + " 和 " + themes[j].name() + " 的 displayName 不应相同");
                }
            }
        }

        @Test
        @Order(4)
        @DisplayName("每个枚举值的 stylesheetPath 互不相同")
        void stylesheetPathsAreUnique() {
            Theme[] themes = Theme.values();
            for (int i = 0; i < themes.length; i++) {
                for (int j = i + 1; j < themes.length; j++) {
                    assertNotEquals(themes[i].getStylesheetPath(), themes[j].getStylesheetPath(),
                            themes[i].name() + " 和 " + themes[j].name() + " 的 stylesheetPath 不应相同");
                }
            }
        }
    }
}
