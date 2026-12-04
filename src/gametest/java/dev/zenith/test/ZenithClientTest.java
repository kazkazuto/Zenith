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
			for (String[] cfg : new String[][]{{"sakura", "true"}, {"lava", "false"}, {"galaxy", "true"}}) {
				context.runOnClient(mc -> {
					Config.get().capeId = cfg[0];
					Config.get().capeLong = Boolean.parseBoolean(cfg[1]);
				});
				context.waitTicks(20);
				context.takeScreenshot("cape-" + cfg[0] + (cfg[1].equals("true") ? "-long" : "-classic"));
			}
			for (float yaw : new float[]{0f, 90f, 180f}) {
				context.runOnClient(mc -> {
					try {
						var f = ZenithScreen.class.getDeclaredField("page");
						f.setAccessible(true);
						f.set(null, Enum.valueOf((Class) f.getType(), "CAPES"));
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
					Config.get().capeId = "sakura";
					Config.get().capeLong = true;
					ZenithScreen.previewYaw = yaw;
					scrollTo(250f);
					mc.setScreen(new ZenithScreen());
				});
				context.waitTicks(25);
				context.takeScreenshot("preview-long-" + (int) yaw);
			}
			context.runOnClient(mc -> {
				Config.get().capeLong = false;
				Config.get().capeId = "lava";
				ZenithScreen.previewYaw = 90f;
				scrollTo(250f);
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(25);
			context.takeScreenshot("preview-classic-90");
			context.runOnClient(mc -> mc.setScreen(null));
			// Hotbar lock through the real scroll handler: at slot 0 scrolling up must stay put, at slot 8 scrolling down too.
			int[] got = new int[4];
			context.runOnClient(mc -> {
				try {
					var m = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onScroll", long.class, double.class, double.class);
					m.setAccessible(true);
					long w = mc.getWindow().handle();
					Config.get().hotbarScrollLock = true;
					mc.player.getInventory().setSelectedSlot(0);
					m.invoke(mc.mouseHandler, w, 0.0, 1.0);
					got[0] = mc.player.getInventory().getSelectedSlot();
					m.invoke(mc.mouseHandler, w, 0.0, -1.0);
					got[1] = mc.player.getInventory().getSelectedSlot();
					mc.player.getInventory().setSelectedSlot(8);
					m.invoke(mc.mouseHandler, w, 0.0, -1.0);
					got[2] = mc.player.getInventory().getSelectedSlot();
					Config.get().hotbarScrollLock = false;
					m.invoke(mc.mouseHandler, w, 0.0, -1.0);
					got[3] = mc.player.getInventory().getSelectedSlot();
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			System.out.println("SCROLLTEST up@0=" + got[0] + " down=" + got[1] + " down@8=" + got[2] + " unlockedWrap=" + got[3] + " (want 0 1 8 0)");
			for (String theme : new String[]{"DEFAULT", "SUMMER", "FIRESTARTER", "OCEAN"}) {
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
			for (String font : new String[]{"POPPINS"}) {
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

	private static void scrollTo(float v) {
		try {
			var f = ZenithScreen.class.getDeclaredField("scroll");
			f.setAccessible(true);
			f.setFloat(null, v);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}
