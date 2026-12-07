package com.sgsk.wealth.e2e.core.support;

import com.sgsk.wealth.e2e.core.config.E2eProperties;
import io.appium.java_client.AppiumDriver;
import io.appium.java_client.android.AndroidDriver;
import io.appium.java_client.android.nativekey.AndroidKey;
import io.appium.java_client.android.nativekey.KeyEvent;
import io.appium.java_client.android.options.UiAutomator2Options;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import org.springframework.stereotype.Component;

import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.time.Duration;

@Component
public class AppiumManager {
    private final E2eProperties properties;

    public AppiumManager(E2eProperties properties) {
        this.properties = properties;
    }

    public boolean isAppiumServerAvailable() {
        String appiumUrl = properties.mobile().appiumUrl();
        try {
            String statusEndpoint = appiumUrl.endsWith("/") ? appiumUrl + "status" : appiumUrl + "/status";
            URL url = URI.create(statusEndpoint).toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(1000);
            conn.setReadTimeout(1000);
            conn.setRequestMethod("GET");
            return conn.getResponseCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    public AppiumDriver createMobileDriver() {
        return createMobileDriver(properties.mobile().platform());
    }

    public AppiumDriver createMobileDriver(String targetPlatform) {
        E2eProperties.MobileConfig mobile = properties.mobile();
        String platform = (targetPlatform != null && !targetPlatform.isBlank()) ? targetPlatform : mobile.platform();
        try {
            URL serverUrl = URI.create(mobile.appiumUrl()).toURL();

            if ("IOS".equalsIgnoreCase(platform)) {
                XCUITestOptions options = new XCUITestOptions()
                        .setDeviceName(mobile.deviceName())
                        .setPlatformVersion(mobile.platformVersion())
                        .setAutoAcceptAlerts(true)
                        .setNewCommandTimeout(Duration.ofSeconds(120));
                if (!mobile.appPath().isBlank()) {
                    options.setApp(mobile.appPath());
                } else {
                    options.setBundleId(mobile.bundleId());
                }
                return new IOSDriver(serverUrl, options);
            }

            UiAutomator2Options options = new UiAutomator2Options()
                    .setDeviceName(mobile.deviceName())
                    .setPlatformVersion(mobile.platformVersion())
                    .setAutoGrantPermissions(true)
                    .setNewCommandTimeout(Duration.ofSeconds(120));
            if (!mobile.appPath().isBlank()) {
                options.setApp(mobile.appPath());
            } else {
                options.setAppPackage(mobile.appPackage());
                options.setAppActivity(mobile.appActivity());
            }
            return new AndroidDriver(serverUrl, options);
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize AppiumDriver for platform " + platform, e);
        }
    }

    public void pressAndroidBack(AppiumDriver driver) {
        if (driver instanceof AndroidDriver androidDriver) {
            androidDriver.pressKey(new KeyEvent(AndroidKey.BACK));
        }
    }
}
