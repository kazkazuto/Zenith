package dev.zenith.feature.scene;

import dev.zenith.Config;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pauses the music or video playing on your computer while a drop scene plays, and plays it again after. It asks Windows
 * which players are playing right now and pauses only those, so a player that was already paused isn't started.
 */
public final class MediaPause {
	private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "zenith-media");
		t.setDaemon(true);
		return t;
	});
	private static final String HEAD = "Add-Type -AssemblyName System.Runtime.WindowsRuntime\n"
			+ "$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]\n"
			+ "function Wait-Op($op, $type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $t.Wait(-1) | Out-Null; $t.Result }\n"
			+ "[void][Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]\n"
			+ "$manager = Wait-Op ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])\n";
	private static final String PAUSE = HEAD
			+ "foreach ($s in $manager.GetSessions()) { if ($s.GetPlaybackInfo().PlaybackStatus.ToString() -eq 'Playing') { [void](Wait-Op ($s.TryPauseAsync()) ([bool])); $s.SourceAppUserModelId } }\n";

	private static boolean wanted;
	/** The players this paused, to start again. Only the worker thread touches it. */
	private static List<String> paused = new ArrayList<>();

	private MediaPause() {
	}

	private static boolean usable() {
		return Config.get().sceneMedia && System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
	}

	/** A scene is starting. */
	public static void begin() {
		if (!usable()) return;
		wanted = true;
		WORK.submit(() -> {
			if (wanted && paused.isEmpty()) paused = new ArrayList<>(run(PAUSE));
		});
	}

	/** The scene is over (or about to start again: a start that follows keeps the music paused). */
	public static void end() {
		wanted = false;
		WORK.submit(() -> {
			if (wanted || paused.isEmpty()) return;
			StringBuilder only = new StringBuilder();
			for (String id : paused) {
				if (id.matches("[A-Za-z0-9._!\\-]+")) only.append('\'').append(id).append("',");
			}
			paused = new ArrayList<>();
			if (only.isEmpty()) return;
			run(HEAD + "$ids = @(" + only.substring(0, only.length() - 1) + ")\n"
					+ "foreach ($s in $manager.GetSessions()) { if ($ids -contains $s.SourceAppUserModelId) { [void](Wait-Op ($s.TryPlayAsync()) ([bool])) } }\n");
		});
	}

	private static List<String> run(String script) {
		List<String> out = new ArrayList<>();
		try {
			String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
			Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded)
					.redirectErrorStream(false).redirectError(ProcessBuilder.Redirect.DISCARD).start();
			try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = r.readLine()) != null) if (!line.isBlank()) out.add(line.strip());
			}
			p.waitFor(20, java.util.concurrent.TimeUnit.SECONDS);
		} catch (Exception ignored) {
		}
		return out;
	}
}
