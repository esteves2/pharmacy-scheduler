package com.farmacia.scheduler;

import com.farmacia.scheduler.backup.DatabaseBackup;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

@SpringBootApplication
public class PharmacySchedulerApplication {

	public static void main(String[] args) {
		String dbPath = resolveDbPath();
		// Snapshot the database before Flyway migrates it (decision 045).
		DatabaseBackup.runBeforeStartup(Paths.get(dbPath));
		System.setProperty("app.db.path", dbPath);
		SpringApplication.run(PharmacySchedulerApplication.class, args);
	}

	@EventListener(ApplicationReadyEvent.class)
	public void openBrowser() {
		// Only open automatically when running as a packaged app, not during dev
		if (System.getProperty("app.packaged") == null) return;
		// 127.0.0.1, not localhost: the server listens on IPv4 loopback only (decision 047), and
		// Windows may resolve localhost to the IPv6 address first.
		String url = "http://127.0.0.1:8080";
		// Prefer a Chromium browser in --app mode: a plain window with no tabs or
		// address bar, so it doesn't read as a browser. Falls back to the default
		// browser (full chrome) only if none is found. (decisions/028)
		if (launchAppWindow(url)) return;
		try {
			if (Desktop.isDesktopSupported()) {
				Desktop.getDesktop().browse(URI.create(url));
			}
		} catch (IOException e) {
			// Non-fatal — user can open the browser manually
		}
	}

	/** Launches Edge (preferred on Windows) or Chrome in app mode — a chromeless
	 *  window pointing at the app. Returns false if no such browser is found. */
	private static boolean launchAppWindow(String url) {
		List<String> candidates = new ArrayList<>(List.of(
				"C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
				"C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
				"C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
				"C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe"));
		String localAppData = System.getenv("LOCALAPPDATA");
		if (localAppData != null) {
			candidates.add(localAppData + "\\Google\\Chrome\\Application\\chrome.exe");
		}
		for (String path : candidates) {
			if (new File(path).isFile()) {
				try {
					new ProcessBuilder(path, "--app=" + url).start();
					return true;
				} catch (IOException e) {
					// Try the next candidate.
				}
			}
		}
		return false;
	}

	private static String resolveDbPath() {
		// On Windows: C:\Users\<user>\AppData\Roaming\PharmaciaScheduler\pharmacy.db
		// On Mac/Linux (dev): ~/.PharmaciaScheduler/pharmacy.db
		String appData = System.getenv("APPDATA");
		Path dir = (appData != null)
				? Paths.get(appData, "PharmaciaScheduler")
				: Paths.get(System.getProperty("user.home"), ".PharmaciaScheduler");

		try {
			Files.createDirectories(dir);
		} catch (IOException e) {
			throw new RuntimeException("Could not create data directory: " + dir, e);
		}

		return dir.resolve("pharmacy.db").toString();
	}

}
