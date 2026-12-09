package dev.zenith.test;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Config;
import dev.zenith.ui.ZenithScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;

public class ZenithClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		{
			var p = dev.zenith.feature.Advent.parse("Present Day 2", java.util.List.of("December 2", "", "DAILY PRESENT", "NORMAL REWARD POOL", "", "Your daily quests",
					"Special Zealots spawned ■■■■■■■■■■ 2/5", "Enderman slain ■■■■■■■■■■ 11/3,000", "Endstone Protectors slain ■■■■■■■■■■ 1/25", "Time to complete: 5 extra days",
					"", "Featured rewards", "• 1x giants core (0.0333%)", "Complete all three quests by December 7."));
			StringBuilder b = new StringBuilder("ADVENTTEST " + p.key + " type=" + p.type + " by=" + p.deadline + " day=" + p.day);
			for (var q : p.quests) b.append(" | ").append(q.name).append(" ").append(q.cur).append("/").append(q.target).append(" -> ").append(dev.zenith.feature.Advent.target(q.name));
			var t = dev.zenith.feature.Advent.parse("Next day in 09:05:43", java.util.List.of("Today's quests:", "Zealot kills: ■■■■■■■■■■ 11/2,500", "Dragons slain: ■■■■ 0/50", "Presents claimed: 0/31"));
			b.append(" || ").append(t.key);
			for (var q : t.quests) b.append(" | ").append(q.name).append(" ").append(q.cur).append("/").append(q.target).append(" -> ").append(dev.zenith.feature.Advent.target(q.name));
			b.append(" || clean=").append(dev.zenith.feature.Advent.clean("[Lv55] Zealot Bruiser 13000/13000❤"));
			b.append(" || rift=").append(dev.zenith.feature.Advent.clean("❤0003/0003 tolaeZ ]55vL["));
			b.append(" || rift2=").append(dev.zenith.feature.Advent.clean("[Lv55] rednefeD naidisbO 10000/10000"));
			org.slf4j.LoggerFactory.getLogger("ZenithTest").info(b.toString());
		}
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
			// One-off look at the game's own model and render classes (printed to the log).
			context.runOnClient(mc -> {
				try {
					var src = net.minecraft.client.renderer.entity.layers.CapeLayer.class.getProtectionDomain().getCodeSource().getLocation();
					System.out.println("[ZDUMP] jar " + src);
					java.util.List<String> names = new java.util.ArrayList<>();
					try (var jar = new java.util.jar.JarFile(new java.io.File(src.toURI()))) {
						var en = jar.entries();
						while (en.hasMoreElements()) {
							String n = en.nextElement().getName();
							if (n.startsWith("net/minecraft/client/") && n.endsWith(".class") && n.matches(".*/(Abstract)?(Cat|Fox|Wolf|Feline|Canine|Parrot|Chicken|Baby)[A-Za-z]*(Model|RenderState)\\.class")) names.add(n.replace('/', '.').replace(".class", ""));
						}
					}
					java.util.Collections.sort(names);
					System.out.println("[ZDUMP] classes " + names);
					for (var m : Minecraft.class.getDeclaredMethods()) if (m.getReturnType().getSimpleName().equals("EntityModelSet")) System.out.println("[ZDUMP] mcGetter " + m);
					for (var f : Minecraft.class.getDeclaredFields()) if (f.getType().getSimpleName().equals("EntityModelSet")) System.out.println("[ZDUMP] mcField " + f);
					var set = net.minecraft.client.model.geom.EntityModelSet.vanilla();
					try (var jar2 = new java.util.jar.JarFile(new java.io.File(src.toURI()))) {
						var en2 = jar2.entries();
						java.util.List<String> sub = new java.util.ArrayList<>();
						while (en2.hasMoreElements()) {
							String n = en2.nextElement().getName();
							if (n.matches("net/minecraft/client/model/animal/(feline|wolf|chicken|fox|parrot)/[A-Za-z]+\\.class")) sub.add(n.replace('/', '.').replace(".class", ""));
						}
						java.util.Collections.sort(sub);
						System.out.println("[ZDUMP] subs " + sub);
					}
					for (String cn : new String[]{"net.minecraft.client.model.animal.feline.AdultCatModel", "net.minecraft.client.model.animal.wolf.AdultWolfModel", "net.minecraft.client.model.animal.chicken.AdultChickenModel", "net.minecraft.client.model.animal.feline.CatModel", "net.minecraft.client.model.animal.wolf.AdultWolfModel", "net.minecraft.client.model.EntityModel", "net.minecraft.client.model.Model", "net.minecraft.client.renderer.entity.state.LivingEntityRenderState", "net.minecraft.client.renderer.entity.state.EntityRenderState", "net.minecraft.client.renderer.entity.CatRenderer", "net.minecraft.client.renderer.entity.state.ParrotRenderState"}) dumpClass(cn);
					System.out.println("[ZDUMP] pose " + java.util.Arrays.toString(net.minecraft.client.model.animal.parrot.ParrotModel.Pose.values()));
					
					
					dumpClass("net.minecraft.client.model.Model");
					dumpClass("net.minecraft.client.renderer.texture.OverlayTexture");
				} catch (Throwable e) {
					System.out.println("[ZDUMP] failed " + e);
				}
			});
			// Pets that sit on the head: each kind from the front and the back, plus a custom skin.
			context.runOnClient(mc -> {
				try (var in = ZenithClientTest.class.getResourceAsStream("/Miku1.png")) {
					Path dir = dev.zenith.feature.Pets.folder();
					Files.createDirectories(dir);
					if (in != null) Files.write(dir.resolve("Miku1.png"), in.readAllBytes());
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				dev.zenith.feature.Pets.reload();
				Config.get().capeId = "";
			});
			context.waitTicks(20);
			for (String kind : new String[]{"cat", "dragon", "sleepy", "parrot", "chick", "chicken", "fox", "wolf", "cat:cat_calico", "fox:fox_snow", "bobble:local:Miku1.png", "skin:local:Miku1.png"}) {
				context.runOnClient(mc -> {
					Config.get().headPet = kind;
					Config.get().headPetSize = 350;
					dev.zenith.feature.HeadPets.wake();
					mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
				});
				context.waitTicks(8);
				context.takeScreenshot("headpet-" + kind.replace(':', '_'));
				if (kind.equals("cat") || kind.equals("dragon") || kind.equals("fox") || kind.equals("wolf")) {
					context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
					context.waitTicks(6);
					context.takeScreenshot("headpet-" + kind + "-back");
				}
				if (kind.equals("sleepy") || kind.equals("fox") || kind.equals("parrot")) {
					context.waitTicks(130);
					context.takeScreenshot("headpet-" + kind + "-idle");
				}
			}
			context.runOnClient(mc -> {
				Config.get().headPet = "";
				Config.get().headPetSize = 100;
			});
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
			context.runOnClient(mc -> {
				var roar = net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("entity.wither.spawn")), 1f);
				Config.get().witherSound = 0;
				Config.get().witherVolume = 100;
				boolean kept = dev.zenith.feature.WitherSound.replace(roar);
				Config.get().witherSound = 1;
				Config.get().witherVolume = 40;
				boolean swapped = dev.zenith.feature.WitherSound.replace(roar);
				Config.get().witherSound = 0;
				Config.get().witherVolume = 100;
				System.out.println("WITHERTEST kept=" + kept + " swapped=" + swapped + " (want false true)");
			});
			System.out.println("SCROLLTEST up@0=" + got[0] + " down=" + got[1] + " down@8=" + got[2] + " unlockedWrap=" + got[3] + " (want 0 1 8 0)");
			for (String theme : new String[]{"DEFAULT", "SAKURA", "AURORA", "RAINBOW", "GALAXY", "OCEAN", "MIDNIGHT", "NEW_YEAR", "NY_FORMING", "EASTER", "VALENTINES", "SUMMER",
					"HALLOWEEN", "CHRISTMAS", "SUNSET", "EMBER", "CUSTOM", "FIRESTARTER", "ELYSIA", "ELYSIA_ELF", "ELYSIA_PLAIN"}) {
				context.runOnClient(mc -> {
					try {
						var f = ZenithScreen.class.getDeclaredField("page");
						f.setAccessible(true);
						f.set(null, Enum.valueOf((Class) f.getType(), "MENUTHEME"));
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
					Config.get().menuTheme = Config.MenuTheme.valueOf(theme.equals("NY_FORMING") ? "NEW_YEAR" : theme.startsWith("ELYSIA") ? "ELYSIA" : theme);
					dev.zenith.cape.ThemeVideo.useBase("https://raw.githubusercontent.com/kazkazuto/zenith-data/next/themes/");
					Config.get().elysiaVariant = theme.equals("ELYSIA_ELF") ? 1 : 0;
					Config.get().elysiaVideo = !theme.equals("ELYSIA_PLAIN");
					Config.get().seasonalTheme = false;
					// A moment when the comet, the golden egg and the bats are in view; New Year's greeting formed, and forming.
					dev.zenith.ui.ThemeFx.fixedTime = theme.equals("NEW_YEAR") ? 13000 : theme.equals("RAINBOW") ? 7000 : theme.equals("NY_FORMING") ? 10200 : theme.equals("FIRESTARTER") || theme.startsWith("ELYSIA") ? -1 : 3500;
					mc.setScreen(new ZenithScreen());
				});
				context.waitTicks(theme.equals("FIRESTARTER") ? 120 : theme.equals("ELYSIA") || theme.equals("ELYSIA_ELF") ? 400 : 25);
				context.takeScreenshot("theme-" + theme.toLowerCase());
			}
			context.runOnClient(mc -> dev.zenith.ui.ThemeFx.fixedTime = -1);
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
					f.set(null, Enum.valueOf((Class) f.getType(), "UTILITIES"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(20);
			context.takeScreenshot("menu-controls");
			context.runOnClient(mc -> {
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "AFK"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(20);
			context.takeScreenshot("menu-afk");
			// Staff tools, as staff would see them.
			context.runOnClient(mc -> {
				dev.zenith.core.Staff.force = true;
				dev.zenith.staff.WatchList.add("Steve", "test");
				mc.setScreen(new dev.zenith.staff.PunishScreen("Steve"));
			});
			context.waitTicks(30);
			context.runOnClient(mc -> {
				try {
					var f = dev.zenith.staff.PunishScreen.class.getDeclaredField("historyPanel");
					f.setAccessible(true);
					((dev.zenith.staff.HistoryPanel) f.get(mc.screen)).seed("Steve", 2, 4, java.util.List.of(
							"§7[12/01/26] §cBanned §f30d §7by §fDragSim §8- §7Cheating", "§7[11/20/26] §6Muted §f7d §7by §ffcxxv §8- §7Chat abuse",
							"§7[11/02/26] §eWarned §7by §fDragSim §8- §7Spam", "§7[10/15/26] §6Muted §f1d §7by §ffcxxv §8- §7Toxicity"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(5);
			context.takeScreenshot("staff-punish");
			context.runOnClient(mc -> {
				if (mc.screen instanceof dev.zenith.staff.PunishScreen ps) {
					try {
						var m = dev.zenith.staff.PunishScreen.class.getDeclaredMethod("pick", dev.zenith.staff.Punish.Action.class);
						m.setAccessible(true);
						m.invoke(ps, dev.zenith.staff.Punish.Action.BAN);
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				}
			});
			context.waitTicks(10);
			context.takeScreenshot("staff-punish-ban");
			context.runOnClient(mc -> {
				try {
					var f = dev.zenith.staff.PunishScreen.class.getDeclaredField("card");
					f.setAccessible(true);
					var card = (dev.zenith.staff.PunishCard) f.get(mc.screen);
					for (String ch : "3d12h".split("")) card.charTyped(ch);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(5);
			context.takeScreenshot("staff-punish-custom");
			context.runOnClient(mc -> {
				try {
					var f = dev.zenith.staff.PunishScreen.class.getDeclaredField("card");
					f.setAccessible(true);
					var card = (dev.zenith.staff.PunishCard) f.get(mc.screen);
					var m = dev.zenith.staff.PunishCard.class.getDeclaredMethod("editCommand");
					m.setAccessible(true);
					m.invoke(card);
					for (String ch : " -s".split("")) card.charTyped(ch);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(5);
			context.takeScreenshot("staff-punish-edited");
			context.runOnClient(mc -> {
				var lines = java.util.List.of("§7Scanning all known players... §a[Online] §7[Offline] §c[Banned]",
						"§eScanned 7872 players (141 online). 64 matching groups. Page 1/8",
						"§c» Banned account linked Banned IP", "§c83hp_§7, §aLil_Stich",
						"§c» Banned account linked", "§79ive§7, §cpv69soldmeCp§7, §7Ticarofangirl§7, §ab2cplover",
						"§c» Banned account linked Banned IP", "§79ive§7, §c34h5§7, §ab2cplover§7, §7LooksMatter§7, §cPatrikTheStar§7, §7Teaminferno§7, §7vy3x",
						"§c» Banned account linked", "§7Aegleseer§7, §cImCert§7, §7sklekng_",
						"§eNext: /checkalts 2");
				var page = dev.zenith.staff.CheckAlts.parse(lines, 1);
				System.out.println("ALTSTEST page=" + page.page() + "/" + page.pages() + " groups=" + page.list().size() + " first=" + page.list().get(0));
				dev.zenith.staff.CheckAltsScreen.seed(page);
				mc.setScreen(new dev.zenith.staff.CheckAltsScreen(1));
			});
			context.waitTicks(20);
			context.takeScreenshot("staff-checkalts");
			context.runOnClient(mc -> {
				try {
					var c = dev.zenith.staff.CheckAltsScreen.class;
					var picked = c.getDeclaredField("picked");
					picked.setAccessible(true);
					picked.set(mc.screen, "pv69soldmeCp");
					var show = c.getDeclaredField("showHistory");
					show.setAccessible(true);
					show.set(mc.screen, true);
					var hp = c.getDeclaredField("historyPanel");
					hp.setAccessible(true);
					((dev.zenith.staff.HistoryPanel) hp.get(mc.screen)).seed("pv69soldmeCp", 1, 3, java.util.List.of(
							"§7[12/03/26] §cBanned §fperm §7by §fDragSim §8- §7Ban evasion", "§7[11/28/26] §cBanned §f14d §7by §ffcxxv §8- §7Alt abuse"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(10);
			context.takeScreenshot("staff-checkalts-history");
			context.runOnClient(mc -> {
				mc.setScreen(new dev.zenith.ui.LeaderboardScreen());
			});
			context.waitTicks(60);
			context.takeScreenshot("leaderboard");
			context.runOnClient(mc -> {
				mc.setScreen(null);
				dev.zenith.profile.ProfileViewer.show("DragSim");
			});
			context.waitTicks(120);
			context.takeScreenshot("profile-viewer");
			context.runOnClient(mc -> {
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "STAFFTOOLS"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(20);
			context.takeScreenshot("menu-stafftools");
			context.runOnClient(mc -> {
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "NAMETAGS"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(20);
			context.takeScreenshot("menu-nametags");
			context.runOnClient(mc -> {
				mc.setScreen(null);
				mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			});
			context.waitTicks(20);
			context.takeScreenshot("own-nametag");
			// The Dungeons page folded, then with the terminal solvers opened.
			context.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "DUNGEONS"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(20);
			context.takeScreenshot("menu-dungeons-folded");
			context.runOnClient(mc -> {
				dev.zenith.Config.get().unfoldedSections.add("dungeons/Terminal Solvers");
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(20);
			context.takeScreenshot("menu-terminals");
			for (int part = 1; part <= 3; part++) {
				final int pp = part;
				context.runOnClient(mc -> {
					try {
						var f = ZenithScreen.class.getDeclaredField("scroll");
						f.setAccessible(true);
						f.set(null, 170f * pp + 60f);
						var f2 = ZenithScreen.class.getDeclaredField("scrollShown");
						f2.setAccessible(true);
						f2.set(mc.screen, 170f * pp + 60f);
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				});
				context.waitTicks(10);
				context.takeScreenshot("menu-terminals-" + pp);
			}
			context.runOnClient(mc -> dev.zenith.Config.get().unfoldedSections.remove("dungeons/Terminal Solvers"));
			// Search without spaces finds the auto clicker, and its ▸ opens every one of its settings.
			context.runOnClient(mc -> {
				var scr = new ZenithScreen();
				try {
					var f = ZenithScreen.class.getDeclaredField("search");
					f.setAccessible(true);
					f.set(scr, "autoclicker");
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(scr);
			});
			context.waitTicks(15);
			context.takeScreenshot("search-autoclicker");
			context.runOnClient(mc -> {
				try {
					var f = ZenithScreen.class.getDeclaredField("unfolded");
					f.setAccessible(true);
					((java.util.Set<String>) f.get(mc.screen)).add("ac");
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(15);
			context.takeScreenshot("search-autoclicker-open");
			// Enchantment outlines: a pack with them, an enchanted sword and pickaxe, and a diamond that only shines.
			context.runOnClient(mc -> {
				try (var in = ZenithClientTest.class.getResourceAsStream("/outline-test-pack.zip")) {
					java.nio.file.Files.copy(in, mc.getResourcePackDirectory().resolve("outline-test.zip"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				var repo = mc.getResourcePackRepository();
				repo.reload();
				var ids = new java.util.ArrayList<>(repo.getSelectedIds());
				ids.add("file/outline-test.zip");
				repo.setSelected(ids);
				mc.reloadResourcePacks();
			});
			context.waitTicks(120);
			sp.getServer().runCommand("clear @a");
			sp.getServer().runCommand("give @a diamond_sword[enchantments={sharpness:1}]");
			sp.getServer().runCommand("give @a diamond_pickaxe[enchantments={efficiency:1}]");
			sp.getServer().runCommand("give @a diamond[enchantment_glint_override=true]");
			sp.getServer().runCommand("give @a diamond_sword");
			sp.getServer().runCommand("give @a bow[enchantments={power:1}]");
			sp.getServer().runCommand("give @a diamond_helmet[enchantments={protection:1}]");
			context.waitTicks(10);
			context.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			context.waitTicks(10);
			context.takeScreenshot("outlines");
			context.runOnClient(mc -> Config.get().outlineRainbow = true);
			context.waitTicks(10);
			context.takeScreenshot("outlines-rainbow");
			context.runOnClient(mc -> {
				Config.get().outlineRainbow = false;
				Config.get().glintCountsEnchanted = false;
			});
			context.waitTicks(10);
			context.takeScreenshot("outlines-glint-off");
			context.runOnClient(mc -> {
				Config.get().glintCountsEnchanted = true;
				mc.setScreen(null);
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				mc.player.getInventory().setSelectedSlot(4);
				mc.player.setXRot(10);
			});
			sp.getServer().runCommand("item replace entity @a weapon.offhand with diamond_sword[enchantments={sharpness:1}]");
			context.waitTicks(15);
			context.takeScreenshot("outlines-hand");
			context.runOnClient(mc -> Config.get().outlineRainbow = true);
			context.waitTicks(6);
			context.takeScreenshot("outlines-hand-rainbow");
			context.waitTicks(9);
			context.takeScreenshot("outlines-hand-rainbow2");
			context.runOnClient(mc -> {
				Config.get().outlineRainbow = false;
				mc.player.getInventory().setSelectedSlot(0);
			});
			// The AFK banner, as it shows while AFK mode is on.
			context.runOnClient(mc -> {
				try {
					var f = dev.zenith.feature.Afk.class.getDeclaredField("active");
					f.setAccessible(true);
					f.set(null, true);
					var t = dev.zenith.feature.Afk.class.getDeclaredField("since");
					t.setAccessible(true);
					t.set(null, net.minecraft.util.Util.getMillis() - 754_000L);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(null);
			});
			context.waitTicks(10);
			context.takeScreenshot("afk-banner");
			context.runOnClient(mc -> {
				try {
					var f = dev.zenith.feature.Afk.class.getDeclaredField("active");
					f.setAccessible(true);
					f.set(null, false);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			// Funny Map's block picker, searched.
			context.runOnClient(mc -> {
				var scr = new dev.zenith.feature.dungeon.BlockPickerScreen(null);
				mc.setScreen(scr);
			});
			context.waitTicks(10);
			context.takeScreenshot("fmap-blocks");
			context.runOnClient(mc -> {
				try {
					var f = dev.zenith.feature.dungeon.BlockPickerScreen.class.getDeclaredField("search");
					f.setAccessible(true);
					((net.minecraft.client.gui.components.EditBox) f.get(mc.screen)).setValue("glass");
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(10);
			context.takeScreenshot("fmap-blocks-glass");
			context.runOnClient(mc -> mc.setScreen(null));
			// The new General page under Visuals, opened up.
			context.runOnClient(mc -> {
				var cfg = dev.zenith.Config.get();
				cfg.unfoldedSections.add("vgeneral/Hide armor");
				cfg.unfoldedSections.add("vgeneral/Discord");
				cfg.unfoldedSections.add("vgeneral/Anti-debuff");
				cfg.antiDebuff = true;
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "VGENERAL"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(20);
			context.takeScreenshot("menu-vgeneral");
			// Anti-debuff: blindness on, and seen through.
			context.runOnClient(mc -> {
				mc.setScreen(null);
				mc.player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS, 400));
				mc.player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NAUSEA, 400));
			});
			context.waitTicks(40);
			context.takeScreenshot("antidebuff-on");
			context.runOnClient(mc -> dev.zenith.Config.get().antiDebuff = false);
			context.waitTicks(20);
			context.takeScreenshot("antidebuff-off");
			context.runOnClient(mc -> {
				mc.player.removeAllEffects();
				for (String k : new String[]{"vgeneral/Hide armor", "vgeneral/Discord", "vgeneral/Anti-debuff"}) dev.zenith.Config.get().unfoldedSections.remove(k);
			});
			// The terminal simulator: every kind, fresh and part solved.
			String[] simNames = {"numbers", "redgreen", "startswith", "colors", "rubix", "melody"};
			for (int k = 0; k < 6; k++) {
				final int kk = k;
				final dev.zenith.feature.dungeon.TerminalSimScreen[] sim = new dev.zenith.feature.dungeon.TerminalSimScreen[1];
				context.runOnClient(mc -> {
					sim[0] = dev.zenith.feature.dungeon.TerminalSimScreen.of(null, kk, 150);
					mc.setScreen(sim[0]);
				});
				context.waitTicks(15);
				context.takeScreenshot("termsim-" + simNames[k]);
				if (k < 5) {
					context.runOnClient(mc -> {
						sim[0].clickHint();
						sim[0].clickHint();
					});
					context.waitTicks(3);
					context.takeScreenshot("termsim-" + simNames[k] + "-clicked");
				}
			}
			// The Warden Heart and Judgement Core scenes, caught at a few moments each.
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			String[][] scenes = {{"Warden Heart", "4", "heart"}, {"Judgement Core", "5", "judgement"}};
			for (String[] sc : scenes) {
				net.minecraft.world.item.ItemStack[] item = new net.minecraft.world.item.ItemStack[1];
				context.runOnClient(mc -> item[0] = dev.zenith.ui.DropPreviewScreen.stand(Integer.parseInt(sc[1])));
				context.waitTicks(40); // let the head's skin download
				for (int at : new int[]{450, 900, 1150, 1350, 1700, 2600}) {
					context.runOnClient(mc -> {
						dev.zenith.feature.scene.DropScenes.preview("CRAZY RARE", sc[0], () -> item[0]);
						try {
							var c = dev.zenith.feature.scene.DropScenes.class;
							var started = c.getDeclaredField("startedAt");
							started.setAccessible(true);
							var until = c.getDeclaredField("until");
							until.setAccessible(true);
							long now = System.currentTimeMillis();
							started.setLong(null, now - at);
							until.setLong(null, now - at + 3_600);
						} catch (Exception e) {
							throw new RuntimeException(e);
						}
					});
					context.takeScreenshot("scene-" + sc[2] + "-" + at);
				}
			}
			context.runOnClient(mc -> dev.zenith.feature.scene.DropScenes.stop());
			context.runOnClient(mc -> {
				mc.setScreen(null);
				dev.zenith.staff.WatchList.remove("Steve");
				dev.zenith.core.Staff.force = false;
				System.out.println("NAMESTEST " + dev.zenith.core.Names.all());
				var opened = dev.zenith.feature.Advent.parse("Present Day 7", java.util.List.of("December 7", "", "\u2714 PRESENT OPENED", "NORMAL REWARD POOL", "",
						"Your daily quests", "Enderman slain \u25a0\u25a0\u25a0 3,000/3,000", "Watchers slain \u25a0\u25a0 1,000/1,000", "Special Zealots spawned \u25a0 5/5",
						"", "This present is already yours."));
				System.out.println("ADVENTTEST opened=" + (opened != null && opened.claimed) + " quests=" + (opened == null ? -1 : opened.quests.size()));
			});
			// A command Zenith sends by itself is logged with where it came from.
			context.runOnClient(mc -> dev.zenith.feature.Friends.refresh());
			context.runOnClient(mc -> {
				mc.setScreen(null);
				dev.zenith.feature.Waypoints.save("Test spot");
				System.out.println("WAYPOINTTEST saved=" + dev.zenith.feature.Waypoints.savedNames());
			});
			context.waitTicks(5);
			context.takeScreenshot("waypoint-saved");
			context.runOnClient(mc -> System.out.println("WAYPOINTTEST removed=" + dev.zenith.feature.Waypoints.remove("Test spot") + " left=" + dev.zenith.feature.Waypoints.savedNames()));
			// Special capes from the test list, and the storage colors picker.
			context.runOnClient(mc -> dev.zenith.cape.Capes.useData("https://raw.githubusercontent.com/kazkazuto/zenith-data/next/capes/"));
			for (String[] sc : new String[][]{{"ahri_1", "special-blurred"}, {"akali_1_zoomed", "special-zoomed"}, {"ahri_1_upright", "special-upright"}}) {
				context.runOnClient(mc -> {
					try {
						var f = ZenithScreen.class.getDeclaredField("page");
						f.setAccessible(true);
						f.set(null, Enum.valueOf((Class) f.getType(), "SPECIALCAPES"));
						var sc0 = ZenithScreen.class.getDeclaredField("scroll");
						sc0.setAccessible(true);
						sc0.set(null, 0f);
						var scr = new ZenithScreen();
						var p = ZenithScreen.class.getDeclaredField("capePreviewId");
						p.setAccessible(true);
						p.set(scr, sc[0]);
						var yaw = ZenithScreen.class.getDeclaredField("previewYaw");
						yaw.setAccessible(true);
						if (yaw.getType() == float.class) yaw.setFloat(java.lang.reflect.Modifier.isStatic(yaw.getModifiers()) ? null : scr, 160f);
						mc.setScreen(scr);
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				});
				context.waitTicks(sc[1].equals("special-blurred") ? 400 : 120);
				context.takeScreenshot(sc[1]);
			}
			context.runOnClient(mc -> {
				try {
					var sc0 = ZenithScreen.class.getDeclaredField("scroll");
					sc0.setAccessible(true);
					sc0.set(null, 200f);
					mc.setScreen(new ZenithScreen());
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(30);
			context.takeScreenshot("special-cards");
			context.runOnClient(mc -> {
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "STORAGE"));
					var sc0 = ZenithScreen.class.getDeclaredField("scroll");
					sc0.setAccessible(true);
					sc0.set(null, 560f);
					var scr = new ZenithScreen();
					var d = ZenithScreen.class.getDeclaredField("storageDrop");
					d.setAccessible(true);
					d.set(scr, 0);
					mc.setScreen(scr);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(20);
			context.takeScreenshot("storage-picker");
			for (int sc = 0; sc < 4; sc++) {
				final int k = sc;
				context.runOnClient(mc -> {
					mc.setScreen(null);
					String[] names = {"Necron's Handle", "Phoenix", "Golden Egg", "Void Core"};
					net.minecraft.world.item.ItemStack st = dev.zenith.ui.DropPreviewScreen.stand(k);
					dev.zenith.feature.scene.DropScenes.preview("RNGESUS", names[k], () -> st);
				});
				context.waitTicks(36);
				context.takeScreenshot("scene-" + k);
				context.runOnClient(mc -> dev.zenith.feature.scene.DropScenes.stop());
			}
			context.runOnClient(mc -> {
				Config.get().meowMode = true;
				dev.zenith.ui.Celebration.start();
			});
			context.waitTicks(22);
			context.takeScreenshot("meow-fireworks");
			context.runOnClient(mc -> Config.get().meowMode = false);
			context.waitTicks(60);
			context.runOnClient(mc -> {
				dev.zenith.feature.fun.FxVideo.useBase("https://raw.githubusercontent.com/kazkazuto/zenith-data/next/fx/");
				Config.get().pirateToken = true;
			});
			context.waitTicks(400);
			context.runOnClient(mc -> dev.zenith.feature.fun.PirateToken.find());
			// A frame every 1/30 s of the animation, for a preview video.
			for (int f = 0; f < 230; f++) {
				final long ft = Math.round(f * 1000 / 30.0);
				context.runOnClient(mc -> dev.zenith.feature.fun.PirateToken.fixedT = ft);
				context.waitTicks(1);
				context.takeScreenshot(String.format("pv%03d", f));
			}
			context.runOnClient(mc -> {
				dev.zenith.feature.fun.PirateToken.fixedT = -1;
				dev.zenith.feature.fun.PirateToken.stop();
			});
			context.runOnClient(mc -> {
				Config.get().dopamine = true;
				Config.get().dopamineDvd = true;
			});
			context.waitTicks(40);
			context.takeScreenshot("dopamine-dvd");
			context.runOnClient(mc -> {
				Config.get().dopamineAllSounds = true;
				var sm = mc.getSoundManager();
				float[] p = new float[3];
				sm.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1f));
				p[0] = dev.zenith.feature.Dopamine.lastPitch;
				sm.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.PLAYER_HURT, 1f));
				p[1] = dev.zenith.feature.Dopamine.lastPitch;
				sm.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.ZOMBIE_AMBIENT, 1f));
				p[2] = dev.zenith.feature.Dopamine.lastPitch;
				int before = dev.zenith.feature.Dopamine.replaced;
				sm.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forMusic(net.minecraft.sounds.SoundEvents.MUSIC_DISC_CAT.value()));
				System.out.println("DOPATEST replaced=" + dev.zenith.feature.Dopamine.replaced + " pitches=" + p[0] + "," + p[1] + "," + p[2]
						+ " musicLeftAlone=" + (dev.zenith.feature.Dopamine.replaced == before) + " (want 3 replaced, 3 pitches, music left alone)");
			});
			// Meowmere: at full strength every sound meows, at low strength only some kinds do; music is left alone.
			for (int strength : new int[]{100, 15}) {
				context.runOnClient(mc -> {
					Config.get().dopamine = false;
					Config.get().meowmere = true;
					Config.get().meowmereStrength = strength;
					var sm = mc.getSoundManager();
					String[] ids = {"entity.player.hurt", "entity.zombie.ambient", "entity.skeleton.ambient", "block.chest.open", "entity.player.levelup", "entity.experience_orb.pickup", "entity.item.pickup", "entity.player.attack.strong", "entity.player.attack.sweep", "entity.creeper.primed", "entity.enderman.teleport", "entity.generic.explode", "entity.arrow.shoot", "block.anvil.land", "entity.villager.ambient", "entity.cow.ambient", "entity.pig.ambient", "entity.sheep.ambient", "entity.wolf.ambient", "entity.blaze.shoot"};
					var events = new net.minecraft.sounds.SoundEvent[ids.length];
					for (int q = 0; q < ids.length; q++) events[q] = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace(ids[q]));
					int before = dev.zenith.feature.Meowmere.replaced;
					for (int round = 0; round < 5; round++)
						for (var e : events) sm.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(e, 1f));
					int meowed = dev.zenith.feature.Meowmere.replaced - before;
					sm.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forMusic(net.minecraft.sounds.SoundEvents.MUSIC_DISC_CAT.value()));
					System.out.println("MEOWTEST strength=" + strength + " meowed=" + meowed + "/100 musicLeftAlone=" + (dev.zenith.feature.Meowmere.replaced - before == meowed)
							+ " (want 100/100 at 100, a few at 15)");
				});
				context.waitTicks(5);
			}
			context.runOnClient(mc -> {
				Config.get().meowmereStrength = 50;
				Config.get().meowmereDvd = true;
				Config.get().meowmerePicture = 1;
			});
			context.waitTicks(40);
			context.takeScreenshot("meowmere-cat");
			context.runOnClient(mc -> {
				Config.get().meowmere = false;
				mc.getSoundManager().stop();
			});
			// Staff nick: the server's message is recognised, rank and name both.
			context.runOnClient(mc -> {
				try {
					var f = Class.forName("dev.zenith.feature.StaffTools").getDeclaredField("NICKED");
					f.setAccessible(true);
					var m = ((java.util.regex.Pattern) f.get(null)).matcher("You are now nicked as [VIP] ieatgooddonuts! Use /nick reset to go back.");
					var m2 = ((java.util.regex.Pattern) f.get(null)).matcher("You are now nicked as [MVP+] Some_Name12! Use /nick reset to go back.");
					System.out.println("NICKTEST " + (m.matches() ? m.group(1) + "|" + m.group(2) : "no") + " " + (m2.matches() ? m2.group(1) + "|" + m2.group(2) : "no") + " (want VIP|ieatgooddonuts MVP+|Some_Name12)");
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.runOnClient(mc -> {
				try {
					var f = Class.forName("dev.zenith.feature.Advent").getDeclaredField("QUEST_DONE");
					f.setAccessible(true);
					var m = ((java.util.regex.Pattern) f.get(null)).matcher("❄ Advent quest complete: Wardens slain (Day 3)");
					System.out.println("QUESTDONETEST " + (m.find() ? m.group(1) + "|" + m.group(2) : "no") + " (want Wardens slain|3)");
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			// Off-hand blocking: the off hand never swings, so it can't take over the main hand's swing.
			context.runOnClient(mc -> {
				Config.get().offhandBlock = true;
				var p = mc.player;
				p.swing(net.minecraft.world.InteractionHand.OFF_HAND);
				boolean offSwung = p.swinging;
				p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
				p.swing(net.minecraft.world.InteractionHand.OFF_HAND);
				var offUse = net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker().interact(p, mc.level, net.minecraft.world.InteractionHand.OFF_HAND);
				var mainUse = net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker().interact(p, mc.level, net.minecraft.world.InteractionHand.MAIN_HAND);
				System.out.println("OFFHANDTEST offSwung=" + offSwung + " arm=" + p.swingingArm + " offUse=" + offUse + " mainUse=" + mainUse + " (want false MAIN_HAND Fail Pass)");
				Config.get().offhandBlock = false;
			});
			// Never GG: an announcement with a listed word is skipped, others still match.
			context.runOnClient(mc -> {
				try {
					Config.get().autoGgNever = "enchanted book, Sharkie_8";
					var m = Class.forName("dev.zenith.feature.AutoGG").getDeclaredMethod("never", String.class);
					m.setAccessible(true);
					System.out.println("NEVERTEST book=" + m.invoke(null, "WOW! [MVP+] Bob found an Enchanted Book from the Atoned Horror!")
							+ " player=" + m.invoke(null, "WOW! sharkie_8 found a Warden Heart!")
							+ " other=" + m.invoke(null, "WOW! Bob found a Warden Heart!") + " (want true true false)");
					Config.get().autoGgNever = "";
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			// The storage view with a theme of its own: the theme's animated backdrop must show behind the pages.
			for (String th : new String[]{"RAINBOW", "VALENTINES", "ELYSIA", "CHRISTMAS", "MENU", "NONE"}) {
				context.runOnClient(mc -> {
					Config.get().storageTheme = th;
					Config.get().storageNoneDark = 100;
					Config.get().storagePreview = true;
					Config.get().storageOverview = true;
					Config.get().dopamine = false;
					mc.options.guiScale().set(1);
					mc.resizeGui();
					var snaps = dev.zenith.storage.StoragePreview.snapshots();
					if (snaps.size() < 20) for (int pg = 0; pg <= 20; pg++) {
						var items = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
						for (int k = 0; k < 54; k++) items.add(k % 7 == pg % 7 ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD_BLOCK, 1 + k) : net.minecraft.world.item.ItemStack.EMPTY);
						snaps.put(pg, new dev.zenith.storage.PageSnapshot(pg, 20, items, System.currentTimeMillis()));
					}
					var menu = net.minecraft.world.inventory.ChestMenu.sixRows(1, mc.player.getInventory());
					mc.setScreen(new net.minecraft.client.gui.screens.inventory.ContainerScreen(menu, mc.player.getInventory(),
							net.minecraft.network.chat.Component.literal("Storage")));
					System.out.println("STORTEST " + th + " active=" + dev.zenith.storage.LiveStorageView.active(mc.screen)
							+ " themeDecorations=" + Config.get().themeDecorations + " storageDecorations=" + Config.get().storageDecorations
							+ " drawAlpha=" + dev.zenith.ui.Draw.alpha);
				});
				context.waitTicks(20);
				context.takeScreenshot("storage-theme-" + th.toLowerCase());
			}
			// Frame rate with the storage view open, per theme (the CI draws on the CPU, so compare the numbers, not their size).
			for (String th : new String[]{"OFF", "GALAXY", "VALENTINES", "AURORA", "OCEAN", "RAINBOW", "SUNSET", "SAKURA", "EMBER", "FIRESTARTER", "CHRISTMAS", "HALLOWEEN", "SUMMER", "EASTER", "NEW_YEAR", "MIDNIGHT", "ELYSIA", "OFF"}) {
				context.runOnClient(mc -> {
					mc.options.framerateLimit().set(260);
					mc.options.enableVsync().set(false);
					Config.get().storageDecorations = !th.equals("OFF");
					Config.get().storageTheme = th.equals("OFF") ? "RAINBOW" : th;
				});
				context.waitTicks(30);
				long[] ft = new long[2];
				context.runOnClient(mc -> {
					dev.zenith.storage.LiveStorageView.statBuildNs = 0;
					dev.zenith.storage.LiveStorageView.statFxNs = 0;
					dev.zenith.storage.LiveStorageView.statFrames = 0;
				});
				for (int k = 0; k < 40; k++) {
					context.waitTick();
					context.runOnClient(mc -> { ft[0] += mc.getFrameTimeNs(); ft[1]++; });
				}
				context.runOnClient(mc -> {
					long n = Math.max(1, dev.zenith.storage.LiveStorageView.statFrames);
					System.out.println(String.format("STORFPS %s fps=%d frame=%.2fms build=%.3fms fx=%.3fms frames=%d", th, mc.getFps(), ft[0] / 1e6 / ft[1],
							dev.zenith.storage.LiveStorageView.statBuildNs / 1e6 / n, dev.zenith.storage.LiveStorageView.statFxNs / 1e6 / n, n));
				});
			}
			context.runOnClient(mc -> Config.get().storageDecorations = true);
			context.runOnClient(mc -> { mc.setScreen(null); mc.options.guiScale().set(2); mc.resizeGui(); });
			// Collectibles: the pirate set unlocked, the pirate capes on the preview (recorded frame by frame), the aura in the world.
			context.runOnClient(mc -> {
				Config.get().dopamine = false;
				if (!Config.get().unlocks.contains("pirate")) Config.get().unlocks.add("pirate");
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "COLLECTIBLES"));
					var sc0 = ZenithScreen.class.getDeclaredField("scroll");
					sc0.setAccessible(true);
					sc0.set(null, 150f);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(30);
			context.takeScreenshot("collectibles-top");
			for (String cape : new String[]{"pirate_hoard", "pirate_gilded", "pirate_dragon"}) {
				context.runOnClient(mc -> {
					try {
						var sc0 = ZenithScreen.class.getDeclaredField("scroll");
						sc0.setAccessible(true);
						sc0.set(null, 300f);
						var scr = new ZenithScreen();
						var p = ZenithScreen.class.getDeclaredField("capePreviewId");
						p.setAccessible(true);
						p.set(scr, cape);
						mc.setScreen(scr);
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				});
				context.waitTicks(cape.equals("pirate_hoard") ? 300 : 120);
				for (int f = 0; f < 75; f++) {
					final int ff = f;
					context.runOnClient(mc -> {
						dev.zenith.cape.Capes.previewClock = 100_000L + Math.round(ff * 1000 / 30.0);
						ZenithScreen.previewYaw = 150f + ff * 0.8f;
					});
					context.waitTicks(1);
					context.takeScreenshot(String.format("cp_%s_%03d", cape, f));
				}
			}
			context.runOnClient(mc -> {
				dev.zenith.cape.Capes.previewClock = -1;
				ZenithScreen.previewYaw = 0f;
				mc.setScreen(null);
			});
			context.waitTicks(60);
			context.takeScreenshot("aura");
			context.runOnClient(mc -> { Config.get().seeThrough = true; Config.get().seeThroughCrosshair = true; });
			context.waitTicks(5);
			context.takeScreenshot("crosshair-bold");
			context.runOnClient(mc -> Config.get().seeThrough = false);
			// Arcade
			context.runOnClient(mc -> mc.setScreen(new dev.zenith.arcade.ArcadeScreen(null)));
			context.waitTicks(30);
			context.takeScreenshot("arcade-hub");
			String[] games = {"snake", "2048", "flappy", "wordle", "garden", "clicker"};
			for (String gid : games) {
				context.runOnClient(mc -> {
					var scr = new dev.zenith.arcade.ArcadeScreen(null);
					mc.setScreen(scr);
					scr.start(gid);
					var gm = scr.game();
					switch (gid) {
						case "snake" -> gm.key(262);
						case "2048" -> {
							for (int k : new int[]{262, 264, 263, 264, 262, 265, 264, 262}) gm.key(k);
						}
						case "flappy" -> gm.key(32);
						case "wordle" -> {
							gm.key(258);
							for (String wd : new String[]{"crane", "plots"}) {
								for (char ch : wd.toCharArray()) gm.chr(ch);
								gm.key(257);
							}
							for (char ch : "mig".toCharArray()) gm.chr(ch);
						}
						case "garden" -> ((dev.zenith.arcade.GardenGame) gm).demo();
						case "clicker" -> {
							var d = dev.zenith.arcade.ArcadeData.get().clicker;
							d.blocks = 123456;
							d.total = 6_000_000;
							d.owned.put("villager", 12);
							d.owned.put("golem", 5);
							d.owned.put("cart", 2);
						}
						default -> {
						}
					}
				});
				context.waitTicks(gid.equals("garden") ? 70 : gid.equals("wordle") ? 50 : 30);
				context.takeScreenshot("arcade-" + gid);
				if (gid.equals("snake")) {
					context.runOnClient(mc -> {
						var gm = ((dev.zenith.arcade.ArcadeScreen) mc.screen).game();
						gm.key(264);
					});
					context.waitTicks(30);
					context.takeScreenshot("arcade-snake2");
				}
				if (gid.equals("clicker")) {
					context.runOnClient(mc -> {
						var scr = (dev.zenith.arcade.ArcadeScreen) mc.screen;
						var gm = scr.game();
						// switch to the casino tab and spin
						gm.click(scr.width - 86 + 30, 22 + 4 + 8, 0);
						dev.zenith.arcade.ArcadeData.get().clicker.reels = 5;
						gm.key(32);
					});
					context.waitTicks(14);
					context.takeScreenshot("arcade-casino-spin");
					context.waitTicks(50);
					context.takeScreenshot("arcade-casino");
				}
			}
			context.runOnClient(mc -> mc.setScreen(null));
			context.runOnClient(mc -> dev.zenith.feature.DropAlerts.testLines());
			context.waitTicks(10);
			context.takeScreenshot("popup-lines");

			context.runOnClient(mc -> Config.get().dopamine = false);
			for (var k : dev.zenith.feature.fun.Jumpscare.Kind.values()) {
				context.runOnClient(mc -> dev.zenith.feature.fun.Jumpscare.scare(k));
				context.waitTicks(6);
				context.takeScreenshot("scare-" + k.name().toLowerCase());
				context.runOnClient(mc -> dev.zenith.feature.fun.Jumpscare.stop());
			}
			context.runOnClient(mc -> {
				Config.get().headPet = "sleepy:cat_calico";
				Config.get().headPetSize = 100;
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "PETS"));
					var g = ZenithScreen.class.getDeclaredField("open");
					g.setAccessible(true);
					g.set(null, Enum.valueOf((Class) g.getType(), "SOCIAL"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				var scr = new ZenithScreen();
				try {
					var d = ZenithScreen.class.getDeclaredField("petDrop");
					d.setAccessible(true);
					d.setInt(scr, -1);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				scrollTo(0f);
				mc.setScreen(scr);
			});
			context.waitTicks(25);
			context.takeScreenshot("menu-pets");
			context.runOnClient(mc -> {
				try {
					var d = ZenithScreen.class.getDeclaredField("petDrop");
					d.setAccessible(true);
					d.setInt(mc.screen, 0);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				scrollTo(290f);
			});
			context.waitTicks(5);
			context.takeScreenshot("menu-pets-lower");
			context.runOnClient(mc -> scrollTo(0f));
			context.runOnClient(mc -> Config.get().headPet = "");
			context.runOnClient(mc -> {
				Config.get().zenithFriends = false;
				dev.zenith.ui.FriendsScreen.open(Config.get().friendsStyle);
			});
			context.waitTicks(20);
			context.takeScreenshot("friends-server-tab");
			context.runOnClient(mc -> dev.zenith.ui.ZenithFriendsScreen.open());
			context.waitTicks(15);
			context.takeScreenshot("zfriends-intro");
			context.runOnClient(mc -> {
				try {
					Config.get().zenithFriends = true;
					Class<?> z = dev.zenith.feature.ZenithFriends.class;
					set(z, "connected", true);
					set(z, "myUuid", "me");
					set(z, "myName", "dragsim");
					set(z, "friends", java.util.List.of(new dev.zenith.feature.ZenithFriends.Person("u1", "Notch", true), new dev.zenith.feature.ZenithFriends.Person("u2", "jeb_", false), new dev.zenith.feature.ZenithFriends.Person("u3", "Dinnerbone", true)));
					set(z, "incoming", java.util.List.of(new dev.zenith.feature.ZenithFriends.Person("u4", "Grumm", true)));
					set(z, "outgoing", java.util.List.of(new dev.zenith.feature.ZenithFriends.Person("u5", "Steve", false)));
					set(z, "unread", java.util.Map.of("u3", 2));
					var chats = (java.util.Map<String, java.util.List<dev.zenith.feature.ZenithFriends.Msg>>) get(z, "CHATS");
					long now = System.currentTimeMillis();
					chats.put("u1", new java.util.ArrayList<>(java.util.List.of(
							new dev.zenith.feature.ZenithFriends.Msg(1, "u1", "me", "hey, are you on dragsim?", now - 600000),
							new dev.zenith.feature.ZenithFriends.Msg(2, "me", "u1", "yeah, grinding the mining guide stuff", now - 500000),
							new dev.zenith.feature.ZenithFriends.Msg(3, "u1", "me", "nice, want to party up in a bit? I found a really long lobby that lets us wrap text onto two lines", now - 100000))));
					var sel = dev.zenith.ui.ZenithFriendsScreen.class.getDeclaredField("selected");
					sel.setAccessible(true);
					sel.set(null, "u1");
					mc.setScreen(new dev.zenith.ui.ZenithFriendsScreen());
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(15);
			context.takeScreenshot("zfriends-chat");
			context.runOnClient(mc -> mc.setScreen(new dev.zenith.ui.FriendsSettingsScreen(null)));
			context.waitTicks(15);
			context.takeScreenshot("friends-settings");
			context.runOnClient(mc -> mc.screen.mouseScrolled(mc.screen.width / 2.0, mc.screen.height / 2.0, 0, -30));
			context.waitTicks(15);
			context.takeScreenshot("friends-settings-scrolled");
			context.runOnClient(mc -> mc.setScreen(new dev.zenith.ui.HudEditorScreen(null)));
			context.waitTicks(10);
			context.takeScreenshot("hud-editor");
			context.runOnClient(mc -> {
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "SOCIAL"));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(25);
			context.takeScreenshot("menu-social");
			context.runOnClient(mc -> mc.setScreen(new dev.zenith.ui.HudEditorScreen(null)));
			context.waitTicks(10);
			context.takeScreenshot("hud-editor-media");
			// The player with a real cover: a made-up track whose cover file is a gradient, themed from the cover.
			context.runOnClient(mc -> {
				try {
					var img = new com.mojang.blaze3d.platform.NativeImage(96, 96, false);
					for (int yy = 0; yy < 96; yy++)
						for (int xx = 0; xx < 96; xx++) img.setPixel(xx, yy, 0xFF000000 | (40 + xx) << 16 | (20 + yy / 2) << 8 | 200);
					var file = java.nio.file.Files.createTempFile("zcover", ".png");
					img.writeToFile(file);
					img.close();
					var mp = Class.forName("dev.zenith.feature.MediaPlayer");
					var running = mp.getDeclaredField("running");
					running.setAccessible(true);
					running.set(null, true);
					var read = mp.getDeclaredMethod("read", com.google.gson.JsonObject.class);
					read.setAccessible(true);
					var o = com.google.gson.JsonParser.parseString("{\"title\":\"Blinding Lights\",\"artist\":\"The Weeknd\",\"app\":\"Spotify.exe\",\"playing\":true,\"pos\":83000,\"dur\":200000,\"canPrev\":true,\"canNext\":true,\"art\":\""
							+ file.toString().replace("\\", "\\\\") + "\"}").getAsJsonObject();
					read.invoke(null, o);
					Config.get().mediaPlayer = true;
					Config.get().mediaTheme = "COVER";
					Config.get().mediaStyle = 1;
					Config.get().mediaOutline = true;
					mc.setScreen(null);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(10);
			context.takeScreenshot("media-cover");
			context.runOnClient(mc -> {
				Config.get().mediaTheme = "RAINBOW";
				Config.get().mediaStyle = 2;
			});
			context.waitTicks(5);
			context.takeScreenshot("media-rainbow-glass");
			context.runOnClient(mc -> Config.get().mediaPlayer = false);
			context.runOnClient(mc -> {
				Config.get().menuTheme = Config.MenuTheme.CUSTOM;
				Config.get().customBlack = true;
				dev.zenith.ui.Theme.refresh();
			});
			context.waitTicks(10);
			context.takeScreenshot("menu-custom-black");
			context.runOnClient(mc -> {
				Config.get().customBlack = false;
				Config.get().menuTheme = Config.MenuTheme.DEFAULT;
				dev.zenith.ui.Theme.refresh();
			});
			context.runOnClient(mc -> {
				try {
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "ARRAYLIST"));
					Config.get().arrayList = true;
					mc.setScreen(new ZenithScreen());
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(10);
			context.runOnClient(mc -> mc.screen.mouseScrolled(mc.screen.width * 0.7, mc.screen.height / 2.0, 0, -100));
			context.waitTicks(25);
			context.takeScreenshot("menu-arraylist-chips");
			// Favorites: starred toggles only, one of them unfolded to its settings.
			context.runOnClient(mc -> {
				try {
					Config.get().favoriteToggles.clear();
					Config.get().favoriteToggles.addAll(java.util.List.of("meowmere", "highfive", "al", "fc"));
					Config.get().meowmere = true;
					var f = ZenithScreen.class.getDeclaredField("page");
					f.setAccessible(true);
					f.set(null, Enum.valueOf((Class) f.getType(), "FAVORITES"));
					ZenithScreen z = new ZenithScreen();
					var u = ZenithScreen.class.getDeclaredField("unfolded");
					u.setAccessible(true);
					((java.util.Set<String>) u.get(z)).add("meowmere");
					var sc = ZenithScreen.class.getDeclaredField("scroll");
					sc.setAccessible(true);
					sc.set(null, 0f);
					mc.setScreen(z);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(25);
			context.takeScreenshot("menu-favorites");
			context.runOnClient(mc -> mc.screen.mouseScrolled(mc.screen.width * 0.7, mc.screen.height / 2.0, 0, -6));
			context.waitTicks(20);
			context.takeScreenshot("menu-favorites-scrolled");
			// With a star on nothing that exists, Favorites must be empty: anything drawn is a leak.
			context.runOnClient(mc -> {
				Config.get().favoriteToggles.clear();
				Config.get().favoriteToggles.add("nothing-here");
				mc.setScreen(new ZenithScreen());
			});
			context.waitTicks(15);
			context.takeScreenshot("menu-favorites-leaks");
			context.runOnClient(mc -> {
				Config.get().meowmere = false;
				Config.get().favoriteToggles.clear();
			});
			context.runOnClient(mc -> {
				Config.get().zenithFriends = false;
				mc.setScreen(null);
			});
		}
	}

	private static void set(Class<?> c, String name, Object v) throws Exception {
		var f = c.getDeclaredField(name);
		f.setAccessible(true);
		f.set(null, v);
	}

	private static Object get(Class<?> c, String name) throws Exception {
		var f = c.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(null);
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

	private static void dumpClass(String name) {
		try {
			Class<?> k = Class.forName(name);
			StringBuilder b = new StringBuilder("[ZDUMP] ").append(k.toGenericString()).append(" extends ").append(k.getGenericSuperclass());
			for (var f : k.getDeclaredFields()) if (name.endsWith("ModelLayers") ? f.getName().matches(".*(CAT|PARROT|CHICKEN|FOX|WOLF|BEE|AXOLOTL|FROG|ALLAY|BABY).*") : true) b.append("\n   F ").append(f.toGenericString());
			for (var c : k.getDeclaredConstructors()) b.append("\n   C ").append(c.toGenericString());
			for (var m : k.getDeclaredMethods()) b.append("\n   M ").append(m.toGenericString());
			System.out.println(b);
		} catch (Throwable e) {
			System.out.println("[ZDUMP] missing " + name + " " + e);
		}
	}

	private static void dumpPart(net.minecraft.client.model.geom.ModelPart p, String name, int depth, StringBuilder sb) {
		sb.append("   ".repeat(depth)).append(name).append(" pos=").append(p.x).append(',').append(p.y).append(',').append(p.z).append(" rot=").append(p.xRot).append(',').append(p.yRot).append(',').append(p.zRot).append('\n');
		try {
			var f = net.minecraft.client.model.geom.ModelPart.class.getDeclaredField("children");
			f.setAccessible(true);
			for (var e : ((java.util.Map<String, net.minecraft.client.model.geom.ModelPart>) f.get(p)).entrySet()) dumpPart(e.getValue(), e.getKey(), depth + 1, sb);
		} catch (Throwable e) {
			sb.append("   ".repeat(depth)).append("? ").append(e).append('\n');
		}
	}
}
