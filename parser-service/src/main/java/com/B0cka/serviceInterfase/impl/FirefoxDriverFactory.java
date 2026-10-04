package com.B0cka.serviceInterfase.impl;

import io.github.bonigarcia.wdm.WebDriverManager;
import lombok.extern.slf4j.Slf4j;
import org.openqa.selenium.PageLoadStrategy;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Component
@Slf4j
public class FirefoxDriverFactory {

    @Value("${HEADLESS:true}")
    private boolean headless;

    public WebDriver create() {
        setupGeckoDriver();

        FirefoxOptions options = new FirefoxOptions();

        if (headless) {
            options.addArguments("-headless");
            options.addArguments("-width=1920");
            options.addArguments("-height=1080");
            options.setPageLoadStrategy(PageLoadStrategy.EAGER);
        }

        options.addPreference("dom.webdriver.enabled", false);
        options.addPreference("intl.accept_languages", "ru-RU, ru");
        options.addPreference("browser.sessionstore.resume_from_crash", false);
        options.addPreference("browser.shell.checkDefaultBrowser", false);

        setFirefoxBinaryIfFound(options);

        WebDriver driver = new FirefoxDriver(options);

        if (!headless) {
            try {
                driver.manage().window().maximize();
            } catch (Exception ignored) {
                // не критично
            }
        }

        return driver;
    }

    private void setupGeckoDriver() {
        try {
            WebDriverManager.firefoxdriver().setup();
        } catch (Exception e) {
            log.warn("⚠️ WebDriverManager не смог настроить geckodriver: {}", e.getMessage());

            Path systemGecko = Path.of("/usr/bin/geckodriver");
            if (Files.exists(systemGecko)) {
                System.setProperty("webdriver.gecko.driver", systemGecko.toString());
                log.info("Используем системный geckodriver: {}", systemGecko);
            } else {
                throw e;
            }
        }
    }

    private void setFirefoxBinaryIfFound(FirefoxOptions options) {
        List.of(
                        "/usr/bin/firefox",
                        "/usr/local/bin/firefox",
                        "/snap/bin/firefox"
                )
                .stream()
                .map(Path::of)
                .filter(Files::exists)
                .findFirst()
                .ifPresent(path -> options.setBinary(path.toString()));
    }
}