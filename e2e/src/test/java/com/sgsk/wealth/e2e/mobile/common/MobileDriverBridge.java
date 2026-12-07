package com.sgsk.wealth.e2e.mobile.common;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.sgsk.wealth.e2e.core.context.TestContext;
import com.sgsk.wealth.e2e.core.support.ApiRouteMocker;
import com.sgsk.wealth.e2e.core.support.AppiumManager;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.AppiumDriver;
import io.appium.java_client.android.AndroidDriver;
import io.cucumber.spring.ScenarioScope;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Component
@ScenarioScope(proxyMode = ScopedProxyMode.NO)
public class MobileDriverBridge {
    public static final Duration WAIT_TIMEOUT = Duration.ofSeconds(15);

    private static final Pattern DATA_TAB_PATTERN = Pattern.compile("\\[data-tab=['\"]([^'\"]+)['\"]\\]");

    private static final Map<String, String> LEGACY_TO_NATIVE_ID = Map.ofEntries(
            Map.entry("#mobile-dashboard-hero", "dashboard-view"),
            Map.entry("#mobile-holdings-hero", "holdings-view"),
            Map.entry("#mobile-analytics-segment", "analytics-view"),
            Map.entry("#mobile-dividends-hero", "dividends-view"),
            Map.entry("#mobile-tx-list", "tx-history-container"),
            Map.entry("#mobile-tools-segment", "tools-view"),
            Map.entry("#mobile-auth-modal", "auth-screen"),
            Map.entry("#mobile-tab-bar", "dashboard-view"),
            Map.entry("#loading-state", "loading-state")
    );

    private final TestContext context;
    private final ApiRouteMocker apiRouteMocker;
    private final AppiumManager appiumManager;

    @Autowired
    public MobileDriverBridge(
            TestContext context,
            ApiRouteMocker apiRouteMocker,
            AppiumManager appiumManager
    ) {
        this.context = context;
        this.apiRouteMocker = apiRouteMocker;
        this.appiumManager = appiumManager;
    }

    public boolean isAppiumActive() {
        return context.getAppiumDriver() != null;
    }

    public AppiumDriver appium() {
        return context.getAppiumDriver();
    }

    public Page webView() {
        return context.getPage();
    }

    public TestContext context() {
        return context;
    }

    public ApiRouteMocker apiRouteMocker() {
        return apiRouteMocker;
    }

    public AppiumManager appiumManager() {
        return appiumManager;
    }

    public By resolveNativeLocator(String selector) {
        String trimmed = selector.trim();
        if (trimmed.startsWith("accessibility:")) {
            return AppiumBy.accessibilityId(trimmed.substring("accessibility:".length()));
        }
        if (trimmed.startsWith("uiautomator:")) {
            return AppiumBy.androidUIAutomator(trimmed.substring("uiautomator:".length()));
        }

        String nativeId = normalizeNativeId(trimmed);
        if (appium() instanceof AndroidDriver) {
            List<WebElement> byAccessibility = appium().findElements(AppiumBy.accessibilityId(nativeId));
            if (!byAccessibility.isEmpty()) {
                return AppiumBy.accessibilityId(nativeId);
            }
            String escaped = nativeId.replace("\"", "\\\"");
            By uiSelector = AppiumBy.androidUIAutomator(
                    "new UiSelector().resourceIdMatches(\".*:id/" + escaped + "$|^" + escaped + "$\")"
            );
            if (!appium().findElements(uiSelector).isEmpty()) {
                return uiSelector;
            }
        }
        return AppiumBy.accessibilityId(nativeId);
    }

    private String normalizeNativeId(String selector) {
        String mapped = LEGACY_TO_NATIVE_ID.get(selector);
        if (mapped != null) {
            return mapped;
        }
        Matcher tabMatcher = DATA_TAB_PATTERN.matcher(selector);
        if (tabMatcher.matches()) {
            return "tab-" + tabMatcher.group(1);
        }
        if (selector.startsWith("#")) {
            return selector.substring(1).split("\\s+")[0];
        }
        return selector;
    }

    private String resolveWebFallbackSelector(String selector) {
        String trimmed = selector.trim();
        if (trimmed.startsWith("#") || trimmed.startsWith("[") || trimmed.startsWith(".")) {
            return trimmed;
        }
        return "#" + trimmed;
    }

    public void launchApp() {
        if (isAppiumActive()) {
            waitForVisible("dashboard-view");
            return;
        }
        webView().navigate("/");
        waitForVisible("[data-hydrated='true']");
        waitForVisible("#view-toggle");
    }

    public void tap(String selector) {
        waitForVisible(selector);
        if (isAppiumActive()) {
            WebDriverWait wait = new WebDriverWait(appium(), WAIT_TIMEOUT);
            wait.until(ExpectedConditions.elementToBeClickable(resolveNativeLocator(selector))).click();
            return;
        }
        webView().locator(resolveWebFallbackSelector(selector)).first().click();
    }

    public void tapFirst(String selector) {
        tap(selector);
    }

    public void fillInput(String selector, String value) {
        waitForVisible(selector);
        if (isAppiumActive()) {
            WebDriverWait wait = new WebDriverWait(appium(), WAIT_TIMEOUT);
            WebElement input = wait.until(ExpectedConditions.visibilityOfElementLocated(resolveNativeLocator(selector)));
            input.clear();
            input.sendKeys(value);
            return;
        }
        webView().locator(resolveWebFallbackSelector(selector)).first().fill(value);
    }

    public void fillSearchbar(String searchbarSelector, String text) {
        if (isAppiumActive()) {
            fillInput(searchbarSelector, text);
            return;
        }
        fillInput(resolveWebFallbackSelector(searchbarSelector) + " input", text);
    }

    public void waitForVisible(String selector) {
        if (isAppiumActive()) {
            WebDriverWait wait = new WebDriverWait(appium(), WAIT_TIMEOUT);
            wait.until(ExpectedConditions.visibilityOfElementLocated(resolveNativeLocator(selector)));
            return;
        }
        webView().locator(resolveWebFallbackSelector(selector)).first()
                .waitFor(new Locator.WaitForOptions().setTimeout(15000));
    }

    public void waitForHidden(String selector) {
        if (isAppiumActive()) {
            WebDriverWait wait = new WebDriverWait(appium(), WAIT_TIMEOUT);
            wait.until(ExpectedConditions.invisibilityOfElementLocated(resolveNativeLocator(selector)));
            return;
        }
        webView().locator(resolveWebFallbackSelector(selector)).waitFor(
                new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN).setTimeout(10000));
    }

    public boolean isVisible(String selector) {
        if (isAppiumActive()) {
            By locator = resolveNativeLocator(selector);
            List<WebElement> elements = appium().findElements(locator);
            return !elements.isEmpty() && elements.get(0).isDisplayed();
        }
        return webView().locator(resolveWebFallbackSelector(selector)).first().isVisible();
    }

    public void assertVisible(String selector) {
        waitForVisible(selector);
        if (isAppiumActive()) {
            assertTrue(appium().findElement(resolveNativeLocator(selector)).isDisplayed(), "Expected visible: " + selector);
            return;
        }
        assertTrue(webView().locator(resolveWebFallbackSelector(selector)).first().isVisible(), "Expected visible: " + selector);
    }

    public void assertTextContains(String selector, String expected) {
        waitForVisible(selector);
        if (isAppiumActive()) {
            WebDriverWait wait = new WebDriverWait(appium(), WAIT_TIMEOUT);
            wait.until(ExpectedConditions.textToBePresentInElementLocated(resolveNativeLocator(selector), expected));
            return;
        }
        assertThat(webView().locator(resolveWebFallbackSelector(selector)).first()).containsText(expected);
    }

    public String getText(String selector) {
        waitForVisible(selector);
        if (isAppiumActive()) {
            return appium().findElement(resolveNativeLocator(selector)).getText();
        }
        return webView().locator(resolveWebFallbackSelector(selector)).first().innerText();
    }

    public String getHtmlAttribute(String attribute) {
        if (isAppiumActive()) {
            return context.getMobilePlatform();
        }
        return webView().locator("html").getAttribute(attribute);
    }

    public boolean hasClass(String selector, String cssClass) {
        waitForVisible(selector);
        if (isAppiumActive()) {
            String value = appium().findElement(resolveNativeLocator(selector)).getAttribute("value");
            return value != null && value.contains(cssClass);
        }
        String cls = webView().locator(resolveWebFallbackSelector(selector)).first().getAttribute("class");
        return cls != null && java.util.Arrays.asList(cls.trim().split("\\s+")).contains(cssClass);
    }

    public void assertNotPresent(String selector) {
        if (isAppiumActive()) {
            assertTrue(appium().findElements(resolveNativeLocator(selector)).isEmpty(),
                    "Expected element not present: " + selector);
            return;
        }
        assertTrue(webView().locator(resolveWebFallbackSelector(selector)).count() == 0,
                "Expected element not present: " + selector);
    }
}
