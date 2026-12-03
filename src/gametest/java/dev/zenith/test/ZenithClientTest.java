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
			String[][] capes = {{"ocean", "false"}, {"aurora", "true"}, {"lava", "true"}, {"galaxy", "false"}, {"armor", "false"}};
			for (String[] cp : capes) {
				context.runOnClient(mc -> {
					Config.get().capeId = cp[0];
					Config.get().capeLong = Boolean.parseBoolean(cp[1]);
					mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				});
				context.waitTicks(40);
				context.takeScreenshot("cape-" + cp[0]);
			}
			for (String page : new String[]{"CAPES", "SPECIALCAPES", "MENUTHEME", "GENERAL", "FRIENDS"}) {
				context.runOnClient(mc -> {
					try {
						var f = ZenithScreen.class.getDeclaredField("page");
						f.setAccessible(true);
						f.set(null, Enum.valueOf((Class) f.getType(), page));
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
					mc.setScreen(new ZenithScreen());
				});
				context.waitTicks(40);
				context.takeScreenshot("menu-" + page.toLowerCase());
				if (page.contains("CAPES")) {
					context.runOnClient(mc -> {
						try {
							var f = ZenithScreen.class.getDeclaredField("scroll");
							f.setAccessible(true);
							f.setFloat(mc.screen, 330f);
						} catch (Exception e) {
							throw new RuntimeException(e);
						}
					});
					context.waitTicks(30);
					context.takeScreenshot("menu-" + page.toLowerCase() + "-preview");
				}
			}
			context.runOnClient(mc -> {
				Config.get().menuTheme = Config.MenuTheme.FIRESTARTER;
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(40);
			context.takeScreenshot("menu-firestarter");
			context.runOnClient(mc -> mc.setScreen(null));
		}
	}
}
