package dev.zenith.test;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Config;
import dev.zenith.ui.ZenithScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;

import java.nio.file.Files;
import java.nio.file.Path;

public class ZenithClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientLevel().waitForChunksRender();
			context.runOnClient(mc -> {
				Config c = Config.get();
				c.arrayList = true;
				c.chatCommandsEnabled = true;
				c.autoGgEnabled = true;
				c.highFive = true;
				c.arrayList = true;
				mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
				mc.options.guiScale().set(2);
			});
			context.waitTicks(30);
			context.runOnClient(mc -> {
				Config.get().capeId = "aurora";
				Config.get().capeLong = true;
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				Config.get().hotbarScrollLock = true;
			});
			context.waitTicks(30);
			context.takeScreenshot("cape-aurora");
			for (String theme : new String[]{"DEFAULT", "SUMMER", "VALENTINES", "CHRISTMAS", "HALLOWEEN", "EASTER", "NEW_YEAR", "GALAXY", "OCEAN", "SUNSET", "AURORA", "SAKURA", "EMBER", "RAINBOW", "FIRESTARTER"}) {
				context.runOnClient(mc -> {
					try {
						var f = ZenithScreen.class.getDeclaredField("page");
						f.setAccessible(true);
						f.set(null, Enum.valueOf((Class) f.getType(), "MENUTHEME"));
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
					Config.get().menuTheme = Config.MenuTheme.valueOf(theme);
					Config.get().seasonalTheme = false;
					mc.setScreen(new ZenithScreen());
				});
				context.waitTicks(theme.equals("FIRESTARTER") ? 120 : 25);
				context.takeScreenshot("theme-" + theme.toLowerCase());
			}
			for (String font : new String[]{"POPPINS", "AUDIOWIDE", "UBUNTU"}) {
				context.runOnClient(mc -> {
					Config.get().menuFont = Config.MenuFont.valueOf(font);
					Config.get().menuBlur = 10;
					Config.get().menuTheme = Config.MenuTheme.DEFAULT;
				});
				context.waitTicks(20);
				context.takeScreenshot("font-" + font.toLowerCase());
			}
			context.runOnClient(mc -> {
				Config.get().menuFont = Config.MenuFont.DEFAULT;
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "CONTROLS"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(20);
			context.takeScreenshot("menu-controls");
			context.runOnClient(mc -> mc.setScreen(null));
		}
	}
}
