package dev.zenith.feature.item;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.feature.auction.AuctionSearch;
import dev.zenith.feature.item.AccessoryBook.Quote;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.MenuTooltip;
import dev.zenith.ui.FriendsScreen;
import dev.zenith.ui.Anim;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class MissingAccessories extends Feature {
	private static final Path FILE = AccessoryBook.DIR.resolve("accessories.json");
	private static final int WHITE = 0xfff1f4ff, SOFT = 0xffb1bad1, MINT = 0xff72e6c1, GOLD = 0xffffd180, BLUE = 0xffa4bcff;
	private static MissingAccessories instance;
	private final BoolSetting next = add(new BoolSetting("next", "Next upgrade only", "Show the first missing tier in each family.", true));
	private final BoolSetting uncraftable = add(new BoolSetting("uncraftable", "Include other sources", "Include drops, purchases and items without recipes.", true));
	private final BoolSetting npcOther = add(new BoolSetting("npcOther", "All NPC sources", "Show gray dye entries even when no recipe is available.", true));
	private final BoolSetting cheapest = add(new BoolSetting("cheapest", "Cheapest first", "Compare complete raw crafting costs and live Buy It Now prices.", false));
	private final BoolSetting showRecomb = add(new BoolSetting("showRecomb", "Highlight recombobulated accessories", "Mark recombobulated bag slots with a gold star.", false));
	private final BoolSetting showMagic = add(new BoolSetting("showMagic", "Highlight Magic Find enrichments", "Mark normal and Divine enrichments in the bag with one or two diamonds.", false));
	private final AccessoryBook book = new AccessoryBook();
	private final AccessoryScan scan = new AccessoryScan(book);
	private final AccessoryPower power = new AccessoryPower();
	private final Map<String, List<String>> pages = new HashMap<>();
	private final Map<String, Quote> quotes = new HashMap<>();
	private final Map<String, AccessoryBook.Offer> offers = new HashMap<>();
	private record Page(String name, int scroll, boolean raw) {}
	private final Deque<Page> history = new ArrayDeque<>();
	private boolean resizing, styling;
	private final List<Hit> hits = new ArrayList<>();
	private List<String> listed = List.of();
	private Map<String, Integer> inventory = Map.of();
	private record Hit(int x, int y, int w, int h, MenuTooltip tip, Runnable action) {
		Hit(int x, int y, int w, int h, String tip, Runnable action) {
			this(x, y, w, h, tip.isBlank() ? null : MenuTooltip.plain(tip), action);
		}
		boolean contains(double mx, double my) { return Draw.inside(mx, my, x, y, w, h); }
	}
	private AbstractContainerScreen<?> panel;
	private String open;
	private boolean npc, raw, dragging, expanded, collapsed;
	private int scroll, maxScroll, grabX, grabY, pageCount, revision;
	private int x, y, w, h, mx, my;
	private long refresh;
	private Font font;

	public MissingAccessories() {
		super("missingAccessories", "Missing Accessories", "Compare crafting and auction prices beside your bag or the Thaumaturgy NPC. Scan pages and open recipes to update the list.", Category.INVENTORY, true);
		instance = this;
		add(new ActionSetting("forget", "Forget my bag", "Read your bag again without losing scanned recipes.", "Clear", () -> {
			pages.clear();
			var player = Minecraft.getInstance().player;
			if (player != null) scan.player(player.getUUID());
			scan.clear();
			pageCount = 0;
			save();
		}));
	}

	/** Every accessory on the bag pages seen so far, so recipes can count the ones already in the bag. */
	public static List<String> bag() {
		return instance == null ? List.of() : instance.pages.values().stream().flatMap(List::stream).toList();
	}

	/** With the panel off, the bag's pages are still remembered: recipes count what's in them. */
	private void remember(AbstractContainerScreen<?> menu) {
		var match = AccessoryScan.BAG.matcher(Text.plain(menu.getTitle()).strip());
		var player = Minecraft.getInstance().player;
		if (!match.matches() || player == null) return;
		scan.player(player.getUUID());
		scan.entered(false);
		String page = match.group(1) == null ? "1" : match.group(1);
		int count = match.group(2) == null ? 1 : Integer.parseInt(match.group(2));
		ScreenEvents.afterTick(menu).register(s -> {
			if (enabled()) return;
			List<String> names = scan.tick(menu, false, true);
			if (names == null || names.equals(pages.get(page))) return;
			pages.put(page, names);
			pages.keySet().removeIf(k -> k.matches("\\d+") && Integer.parseInt(k) > count);
			save();
		});
	}

	public static boolean active(AbstractContainerScreen<?> menu) {
		return instance != null && instance.enabled() && instance.panel == menu;
	}

	/** Draw after the item and before tooltips. Both marks fit on a single 16px slot. */
	public static void mark(AbstractContainerScreen<?> menu, GuiGraphicsExtractor g, Slot slot) {
		if (!active(menu) || instance.npc || !(instance.showRecomb.on() || instance.showMagic.on())) return;
		var mark = instance.scan.upgrades.mark(slot);
		if (mark == null) return;
		int a = slot.x, b = slot.y;
		if (instance.showRecomb.on() && mark.recombed()) {
			Draw.round(g,a-1,b-1,8,8,3,0xeb39220d);
			Draw.rect(g,a+2,b,1,5,GOLD);
			Draw.rect(g,a,b+2,5,1,GOLD);
			Draw.rect(g,a+2,b+2,1,1,WHITE);
		}
		if (instance.showMagic.on() && mark.bonus() > 0) {
			int count = mark.bonus();
			int color = count == 2 ? 0xff64eaff : MINT;
			Draw.round(g,a+15-count*5,b+10,2+count*5,7,3,0xf0082537);
			for (int i=0; i<count; i++) {
				int center = a+13-5*i;
				Draw.rect(g,center,b+11,1,5,color);
				Draw.rect(g,center-1,b+12,3,3,color);
				Draw.rect(g,center,b+12,1,1,WHITE);
			}
		}
	}

	@Override
	public void init() {
		book.load();
		load();
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			panel = null;
			if (!enabled() || !(screen instanceof AbstractContainerScreen<?> menu)) {
				scan.stop("");
				if (!enabled() && screen instanceof AbstractContainerScreen<?> menu) remember(menu);
				return;
			}
			String title = Text.plain(screen.getTitle()).strip();
			var match = AccessoryScan.BAG.matcher(title);
			boolean bag = match.matches();
			npc = AccessoryScan.npc(title);
			if (bag || npc || title.toLowerCase(Locale.ROOT).contains("sim menu")) {
				if (mc.player != null) power.player(mc.player.getUUID());
				ScreenEvents.afterTick(screen).register(s -> {
					if (enabled()) power.read(menu);
				});
			}
			scan.entered(npc);
			if (!bag && !npc) {
				// Recipe windows are named after the output, including newly discovered items.
				if (menu.getMenu().slots.size() >= 81) ScreenEvents.afterTick(screen).register(s -> {
					if (enabled()) scan.tick(menu, false, false);
				});
				return;
			}
			panel = menu;
			ScreenEvents.remove(screen).register(s -> { if (panel == menu) { panel = null; scan.upgrades.clearSlots(); FriendsScreen.unfrost(); } });
			if (mc.player != null) scan.player(mc.player.getUUID());
			String page = bag && match.group(1) != null ? match.group(1) : "1";
			if (bag) pageCount = match.group(2) == null ? 1 : Integer.parseInt(match.group(2));
			book.sync();
			history.clear();
			resizing = styling = false;
			open = null;
			scroll = 0;
			refresh = 0;
			dragging = expanded = collapsed = false;
			hits.clear();
			ScreenEvents.afterTick(screen).register(s -> {
				if (!enabled() || panel != menu) return;
				book.sync();
				List<String> names = scan.tick(menu, npc, bag);
				if (names != null) scan.upgrades.finish(Integer.parseInt(page), pageCount);
				if (names != null && !names.equals(pages.get(page))) {
					pages.put(page, names);
					pages.keySet().removeIf(k -> k.matches("\\d+") && Integer.parseInt(k) > pageCount);
					save();
					refresh = 0;
				}
				if (revision != book.revision || System.currentTimeMillis() >= refresh) update();
			});
			ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
				if (active(menu)) draw(g, menu, mouseX, mouseY, width, height);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
				if (!active(menu) || !Draw.inside(click.x(), click.y(), x, y, w, h)) return true;
				if (click.button() == 0) {
					var hit = hit(click.x(), click.y());
					if (hit != null) hit.action.run();
				} else if (click.button() == 1 && (styling || open != null)) back();
				return false;
			});
			ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> {
				if (!dragging && !resizing) return true;
				dragging = resizing = false;
				Config.save();
				return false;
			});
			ScreenMouseEvents.allowMouseScroll(screen).register((s, a, b, dx, dy) -> {
				if (!active(menu) || !Draw.inside(a,b,x,y,w,h)) return true;
				scroll = Math.clamp(scroll - (int)Math.signum(dy) * 2, 0, maxScroll);
				return false;
			});
		});
	}

	private double price(String name) {
		Quote q = quotes.get(name);
		double unit = offer(name).each();
		return Math.min(unit <= 0 ? Double.POSITIVE_INFINITY : unit,
				q.unknown() == 0 && q.cost() > 0 ? q.cost() : Double.POSITIVE_INFINITY);
	}

	private void update() {
		revision = book.revision;
		refresh = System.currentTimeMillis() + 1500;
		inventory = carried();
		for (var names : pages.values()) for (String name : names) inventory.merge(name, 1, Integer::sum);
		Set<String> owned = new HashSet<>(inventory.keySet());
		scan.apply(owned,npc);
		listed = book.missing(owned, next.on(), (npc ? npcOther : uncraftable).on(), npc ? scan.knownMissing() : null);
		quotes.clear();
		offers.clear();
		for (String name : listed) quotes.put(name, book.quote(name));
		if (cheapest.on()) listed.sort(Comparator.comparingDouble(this::price));
	}

	private void toggle(BoolSetting setting) {
		setting.toggle();
		dev.zenith.core.Features.save();
		scroll = 0;
		update();
	}

	private Hit hit(double a, double b) {
		for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).contains(a,b)) return hits.get(i);
		return null;
	}

	private void button(GuiGraphicsExtractor g, int a, int b, int width, String label, boolean on, String tip, Runnable action) {
		button(g, new Hit(a,b,width,16,tip,action), label, on, FriendsScreen.accent(a,b));
	}

	private void button(GuiGraphicsExtractor g, Hit hit, String label, boolean on, int accent) {
		int a = hit.x, b = hit.y, width = hit.w;
		hits.add(hit);
		boolean hover = hit.contains(mx,my);
		Draw.round(g,a,b,width,16,5,on ? Anim.withAlpha(accent,hover ? .53f : .36f) : hover ? 0x35FFFFFF : 0x60060C18);
		Draw.roundOutline(g,a,b,width,16,5,on ? accent : 0x28FFFFFF);
		Draw.textCentered(g,font,Draw.fit(font,label,width-4),a+width/2,b+4,on || hover ? WHITE : SOFT);
	}

	private void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int mouseX, int mouseY, int width, int height) {
		font = Minecraft.getInstance().font;
		mx = mouseX;
		my = mouseY;
		hits.clear();
		var a = (ContainerScreenAccess)menu;
		var c = Config.get();
		int homeX = a.zenith$leftPos()+183, homeY = a.zenith$topPos();
		int room = width-homeX-3;
		g.nextStratum();
		if (collapsed || room < 208 && !expanded) {
			FriendsScreen.unfrost();
			w = Math.clamp(room, 34, 109);
			h = 16;
			x = Math.min(homeX,width-w-2);
			y = Math.max(2,homeY);
			button(g,x,y,w,w >= 97 ? "Accessories" : "Acc",true,"Open missing accessories", () -> {
				expanded = true;
				collapsed = false;
			});
			return;
		}
		// Fit the space beside the chest before applying the saved size.
		int available = room < 208 ? width-5 : Math.min(width-5,room-Math.min(c.accessoryPanelX,0));
		w = Math.clamp(c.accessoryWidth,208,Math.max(208,available));
		h = Math.clamp(c.accessoryHeight,Math.min(222,height-6),height-6);
		if (resizing) {
			c.accessoryWidth = w = Math.clamp(mx-x+grabX,208,Math.max(208,width-x-2));
			c.accessoryHeight = h = Math.clamp(my-y+grabY,Math.min(222,height-y-2),height-y-2);
		}
		if (dragging) {
			c.accessoryPanelX = mx-grabX-homeX;
			c.accessoryPanelY = my-grabY-homeY;
		}
		x = Math.clamp(homeX+c.accessoryPanelX,2,width-w-2);
		y = Math.clamp(homeY+c.accessoryPanelY,2,height-h-2);
		FriendsScreen.sidePanel(g,x,y,w,h,c.accessoryGlass);
		Draw.rect(g,x+9,y+26,w-18,1,0x29FFFFFF);
		hits.add(new Hit(x,y,w,25,"Drag to move",() -> { dragging=true; grabX=mx-x; grabY=my-y; }));
		button(g,x+w-23,y+6,16,"–",false,"Minimize",() -> collapsed=true);
		if (styling) style(g);
		else if (open == null) list(g);
		else detail(g);
		for (int i=0;i<3;i++) Draw.rect(g,x+w-7-3*i,y+h-7,2,2,SOFT);
		for (int i=0;i<2;i++) Draw.rect(g,x+w-7-3*i,y+h-10,2,2,SOFT);
		Draw.rect(g,x+w-7,y+h-13,2,2,SOFT);
		hits.add(new Hit(x+w-16,y+h-16,16,16,"Drag to resize",() -> {
			resizing=true; grabX=x+w-mx; grabY=y+h-my;
		}));
		var focus = hit(mx,my);
		if (focus != null && !dragging && !resizing && focus.tip != null)
			focus.tip.beside(g, font, mx, my, width, height, x + w, focus.y, focus.y + focus.h);
	}

	private int window(GuiGraphicsExtractor g, int top, int bottom, int row, int size) {
		int visible = Math.max(1,(bottom-top)/row);
		maxScroll = Math.max(0,size-visible);
		scroll = Math.clamp(scroll,0,maxScroll);
		if (maxScroll > 0) {
			dev.zenith.ui.Scrollbar.draw(g,x+w-5,top,visible*row,size*row,scroll*row,v -> scroll=Math.round(v/(float)row));
		}
		return Math.min(size,scroll+visible);
	}

	private ItemStack picture(String name) {
		ItemStack stack = scan.icons.get(name);
		return stack == null ? icon(name) : stack;
	}

	private static String craft(Quote q) {
		return q.cost() <= 0 ? "—" : Text.compact(q.cost()) + (q.unknown() == 0 ? "" : "+");
	}

	private AccessoryBook.Offer offer(String name) {
		return offers.computeIfAbsent(name,book::offer);
	}

	private void choice(GuiGraphicsExtractor g, int top, String label, String first, String second, boolean selected, Runnable change) {
		Draw.text(g,font,label,x+10,top+4,SOFT);
		int half=(w-59)/2;
		button(g,x+47,top,half,first,!selected,"",() -> { if (selected) change.run(); });
		button(g,x+51+half,top,half,second,selected,"",() -> { if (!selected) change.run(); });
	}

	private void style(GuiGraphicsExtractor g) {
		var c=Config.get();
		button(g,x+7,y+5,36,"Back",false,"Return to accessories",this::back);
		Draw.text(g,font,"Appearance",x+51,y+9,WHITE);
		choice(g,y+36,"View","List","Grid",c.accessoryGrid,() -> {
			c.accessoryGrid=!c.accessoryGrid; scroll=0; Config.save();
		});
		choice(g,y+57,"Panel","Solid","Glass",c.accessoryGlass,() -> {
			c.accessoryGlass=!c.accessoryGlass; Config.save();
		});
		Draw.text(g,font,"Size",x+10,y+88,SOFT);
		Draw.text(g,font,w+" × "+h,x+48,y+88,WHITE);
		int top=y+108;
		for (String line : Draw.wrap(font,"Drag the title to move. Drag the lower right corner to resize.",w-22)) {
			Draw.text(g,font,line,x+10,top,SOFT);
			top+=11;
		}
		button(g,x+10,y+h-34,w-20,"Reset size and position",false,"",() -> {
			c.accessoryWidth=252; c.accessoryHeight=312;
			c.accessoryPanelX=c.accessoryPanelY=0;
			Config.save();
		});
	}

	/** What's up for sale now, in words. */
	private static String none(AccessoryBook.Offer offer) {
		return offer.listed() ? "Bids only" : "0 on auction";
	}

	private static MenuTooltip.Value priceRow(AccessoryBook.Offer offer, long count) {
		if (offer.sold()) return new MenuTooltip.Value("Last sold (" + (offer.listed() ? "bids only" : "0 on auction") + ")", Text.compact(offer.each() * count), GOLD);
		String label = switch (offer.market()) {
			case "AH" -> "Auction House";
			case "BZ" -> "Bazaar";
			default -> offer.market();
		};
		if (offer.each() <= 0) return new MenuTooltip.Value(label, none(offer), SOFT);
		return new MenuTooltip.Value(label, Text.compact(offer.each() * count), GOLD);
	}

	private void list(GuiGraphicsExtractor g) {
		Draw.text(g,font,"Missing accessories",x+10,y+10,WHITE);
		Draw.textRight(g,font,String.valueOf(listed.size()),x+w-78,y+10,MINT);
		button(g,x+w-71,y+6,44,"Style",false,"Layout and glass",() -> styling=true);
		var all = npc ? npcOther : uncraftable;
		int from = y+32;
		var mine = power.seen;
		if (mine.power() > 0) {
			String number = String.format(Locale.US,"%,d",mine.power());
			Draw.text(g,font,"Magical Power",x+10,from+2,SOFT);
			Draw.text(g,font,number,x+16+font.width("Magical Power"),from+2,0xffff77ff);
			String more = mine.all() > 0 ? mine.have()+"/"+mine.all() : "";
			int room = w-34-font.width("Magical Power")-font.width(number);
			if (!more.isEmpty()) {
				String owned = more+" owned";
				Draw.textRight(g,font,font.width(owned) <= room ? owned : font.width(more) <= room ? more : "",x+w-10,from+2,MINT);
			}
			var values = new ArrayList<MenuTooltip.Value>();
			values.add(new MenuTooltip.Value("Magical Power",number,0xffff77ff));
			if (mine.all() > 0) values.add(new MenuTooltip.Value("Accessories",more,MINT));
			if (!mine.times().isEmpty()) values.add(new MenuTooltip.Value("Multiplier",mine.times(),GOLD));
			hits.add(new Hit(x+8,from-1,w-16,13,new MenuTooltip("Magical Power","As of the last time you opened the DragSim menu or the Thaumaturgy NPC.","",values.toArray(MenuTooltip.Value[]::new)),() -> {}));
			from += 15;
		}
		choice(g,from,"Tiers","All tiers","Next only",next.on(),() -> toggle(next));
		choice(g,from+19,"Show","Craftable","All items",all.on(),() -> toggle(all));
		choice(g,from+38,"Sort","A to Z","Cheapest",cheapest.on(),() -> toggle(cheapest));
		boolean grid = Config.get().accessoryGrid;
		int cols = grid ? Math.max(2,(w-16)/100) : 1;
		int pitch = grid ? 54 : 31, cell = (w-14)/cols;
		int end = window(g,from+61,y+h-(npc ? 29 : 49),pitch,(listed.size()+cols-1)/cols);
		for (int i=scroll*cols; i<Math.min(end*cols,listed.size()); i++) {
			String name = listed.get(i);
			int left=x+8+i%cols*cell, top=from+61+(i/cols-scroll)*pitch;
			int width=cell-3;
			boolean recipe=book.recipe(name)!=null;
			var q=quotes.get(name);
			var market=offer(name);
			String source=book.source(name).replaceFirst("(?i)^Drops from ", "");
			String label=recipe ? "Craft "+craft(q) : source.isBlank() ? "Source unknown" : source;
			boolean buy=market.listed();
			String action=buy ? "Click to see in Auction House" : recipe ? "Click for recipe" : "Click for details";
			String details = recipe ? "" : label;
			if (book.dungeon(name)) details += (details.isEmpty() ? "" : "\n") + AccessoryBook.DUNGEON_NOTE;
			var price = priceRow(market, 1);
			var values = recipe ? new MenuTooltip.Value[]{new MenuTooltip.Value("Raw craft", craft(q), MINT), price}
					: new MenuTooltip.Value[]{price};
			var row = new Hit(left,top,width,pitch-3,new MenuTooltip(name, details, action, values),
					() -> { if (buy) AuctionSearch.forItem(name); else visit(name); });
			hits.add(row);
			boolean hover=row.contains(mx,my);
			Draw.round(g,left,top,width,pitch-3,5,hover ? 0x35FFFFFF : 0x66060C18);
			Draw.round(g,left+3,top+3,22,22,4,0x20FFFFFF);
			g.item(picture(name),left+6,top+6);
			if (grid) {
				Draw.text(g,font,Draw.fit(font,name,width-8),left+4,top+27,WHITE);
				Draw.textScaled(g,font,Draw.fit(font,market.price(1),(int)((width-8)/.85)),left+4,top+39,.85f,GOLD);
			} else {
				Draw.text(g,font,Draw.fit(font,name,width-35),left+30,top+5,WHITE);
				String info=market.each()>0 || buy ? market.price(1) : "—";
				Draw.textRight(g,font,info,left+width-6,top+16,market.each()>0 ? GOLD : SOFT);
			}
			int sx=left+(grid ? 28 : 30), sy=top+(grid ? 5 : 14);
			int sw=grid ? width-32 : width-42-font.width(market.each()>0 || buy ? market.price(1) : "—");
			if (buy) {
				var info=new Hit(sx,sy,sw,grid ? 18 : 13,new MenuTooltip(name, details, recipe ? "Click for recipe" : "How to obtain", values),() -> visit(name));
				hits.add(info);
				Draw.round(g,sx,sy,sw,info.h,4,info.contains(mx,my) ? 0x5072E6C1 : 0x2372E6C1);
				label=recipe ? label+" ›" : "Details ›";
			}
			Draw.textScaled(g,font,Draw.fit(font,label,(int)((sw-5)/.84f)),sx+2,sy+(grid ? 5 : 3),.84f,recipe || buy ? MINT : SOFT);
		}
		if (listed.isEmpty()) Draw.textCentered(g,font,npc && scan.scanned()==0 ? "Reading Thaumaturgy…" : "No matches",x+w/2,from+61+(y+h-from-(npc ? 93 : 113))/2,SOFT);
		int footer=y+h-23;
		Draw.rect(g,x+9,footer-(npc ? 4 : 24),w-18,1,0x28FFFFFF);
		if (npc) {
			button(g,x+8,footer,68,scan.walking() ? "Stop" : "Scan pages",true,
					"Scan from this page forward. Open recipe previews to save their grids.",() -> {
				if (scan.walking()) scan.stop("Stopped"); else scan.start();
			});
			String msg=scan.status.isBlank() ? scan.scanned()+" scanned" : scan.status;
			Draw.text(g,font,Draw.fit(font,msg,w-105),x+81,footer+4,SOFT);
		} else bagFooter(g,footer);
	}

	private void bagFooter(GuiGraphicsExtractor g, int footer) {
		var upgrades = scan.upgrades;
		var c = upgrades.counts;
		int half = (w-22)/2;
		var gold = new MenuTooltip("Recombobulated", "A gold star marks each recombobulated accessory.",
				showRecomb.on() ? "Click to hide stars" : "Click to show stars");
		var magic = new MenuTooltip("Magic Find enrichments", "One diamond for normal, two for Divine. Built-in Magic Find is excluded.",
				showMagic.on() ? "Click to hide diamonds" : "Click to show diamonds",
				new MenuTooltip.Value("Normal (+1)", String.valueOf(c.normal()), MINT),
				new MenuTooltip.Value("Divine (+2)", String.valueOf(c.divine()), 0xff64eaff));
		button(g,new Hit(x+9,footer-19,half,16,gold,() -> switchMark(showRecomb)),
				"Recomb  "+c.recombed()+"/"+c.total(),showRecomb.on(),GOLD);
		String ratio = "  "+c.enriched()+"/"+c.total();
		String label = font.width("Magic Find"+ratio) <= half-6 ? "Magic Find" : "MF";
		button(g,new Hit(x+13+half,footer-19,half,16,magic,() -> switchMark(showMagic)),
				label+ratio,showMagic.on(),MINT);
		boolean partial = upgrades.scanned() < pageCount;
		Draw.text(g,font,"Bag pages  "+upgrades.scanned()+"/"+pageCount,x+10,footer+4,SOFT);
		Draw.textRight(g,font,partial ? "Open all pages" : c.divine()+" Divine",x+w-19,footer+4,partial ? GOLD : MINT);
	}

	private void switchMark(BoolSetting setting) {
		setting.toggle();
		dev.zenith.core.Features.save();
	}

	private void visit(String name) {
		if (name.equals(open)) return;
		history.push(new Page(open,scroll,raw));
		open=name;
		raw=false;
		scroll=0;
	}

	private void back() {
		if (styling) { styling=false; return; }
		Page previous=history.isEmpty() ? new Page(null,0,false) : history.pop();
		open=previous.name;
		scroll=previous.scroll;
		raw=previous.raw;
	}

	private void ingredient(int a,int b,int width,int height,String name,long count,boolean buy) {
		var market=offer(name);
		boolean craftable=!buy && book.recipe(name)!=null && !name.equals(open);
		String action=craftable ? "Click for recipe" : market.listed() ? "Click to see in Auction House" : "";
		var owned = new MenuTooltip.Value("Bag and inventory", String.valueOf(inventory.getOrDefault(name, 0)), WHITE);
		var price = priceRow(market, count);
		var tip = count > 1 && market.each() > 0
				? new MenuTooltip(count+" × "+name, "", action, owned, price, new MenuTooltip.Value("Each", Text.compact(market.each()), GOLD))
				: new MenuTooltip(count+" × "+name, "", action, owned, price);
		hits.add(new Hit(a,b,width,height,tip,() -> {
			if (craftable) visit(name);
			else if (market.listed()) AuctionSearch.forItem(name);
		}));
	}

	private void detail(GuiGraphicsExtractor g) {
		String name=open;
		Quote q=quotes.computeIfAbsent(name,book::quote);
		var recipe=book.recipe(name);
		var market=offer(name);
		button(g,x+7,y+5,36,"Back",true,"Previous page or right-click",this::back);
		g.item(picture(name),x+48,y+5);
		Draw.text(g,font,Draw.fit(font,name,w-99),x+69,y+9,WHITE);
		int col=(w-20)/2;
		int right=x+12+col;
		Draw.round(g,x+8,y+31,col,29,5,0x3072e6c1);
		Draw.round(g,right,y+31,col,29,5,0x30ffd180);
		Draw.text(g,font,"Raw craft",x+14,y+35,SOFT);
		Draw.text(g,font,craft(q),x+14,y+47,MINT);
		Draw.text(g,font,market.sold() ? "Last sold" : "BZ".equals(market.market()) ? "Bazaar" : "Lowest BIN",right+6,y+35,SOFT);
		Draw.text(g,font,market.each()>0 ? Text.compact(market.each()) : market.listed() ? "Bids only" : "—",right+6,y+47,GOLD);
		hits.add(new Hit(x+47,y+4,w-73,18,new MenuTooltip(name, "", market.listed() ? "Click to see in Auction House" : "", priceRow(market, 1)),
				() -> { if (market.listed()) AuctionSearch.forItem(name); }));
		int top=y+65;
		if (market.listed()) {
			String hint=market.price(1)+"\nClick to see in Auction House";
			if (market.market().equals("AH")) hits.add(new Hit(right,y+31,col,29,hint,() -> AuctionSearch.forItem(name)));
			button(g,x+8,y+h-24,w-29,"Search Auction House",true,hint,() -> AuctionSearch.forItem(name));
		} else Draw.textCentered(g,font,"BZ".equals(market.market()) ? "Sold on the bazaar" : "0 on auction right now",x+w/2,y+h-19,SOFT);
		if (recipe == null) {
			String source=book.source(name);
			Draw.text(g,font,"How to obtain",x+10,top+6,BLUE);
			var lines=Draw.wrap(font,source.isBlank() ? "Source unknown" : source,w-24);
			int notice=lines.size();
			if (book.dungeon(name)) {
				lines.add("");
				lines.addAll(Draw.wrap(font,AccessoryBook.DUNGEON_NOTE,w-24));
			}
			int end=window(g,top+24,y+h-28,11,lines.size());
			for (int i=scroll;i<end;i++) Draw.text(g,font,lines.get(i),x+10,top+24+(i-scroll)*11,i>=notice ? GOLD : WHITE);
			return;
		}
		button(g,x+8,top,col,recipe.ingredientsOnly() ? "Ingredients" : recipe.forge() ? "Forge" : "Recipe",!raw,"Direct ingredients",() -> { raw=false; scroll=0; });
		button(g,right,top,col,"Raw materials",raw,"Total for one craft including intermediate recipes",() -> { raw=true; scroll=0; });
		top+=21;
		if (!raw && !recipe.forge() && !recipe.ingredientsOnly() && h >= 214) {
			int left=x+w/2-33;
			for (int i=0;i<Math.min(9,recipe.parts().size());i++) {
				int a=left+i%3*22,b=top+i/3*22;
				Draw.round(g,a,b,20,20,4,Draw.inside(mx,my,a,b,20,20) ? 0x55ffffff : 0x820a1022);
				var part=recipe.parts().get(i);
				if (part==null) continue;
				var stack=picture(part.name());
				g.item(stack,a+2,b+2);
				g.itemDecorations(font,stack,a+2,b+2,part.count()==1 ? "" : String.valueOf(part.count()));
				ingredient(a,b,20,20,part.name(),part.count(),false);
			}
			top+=69;
		} else {
			String note=raw ? (q.unknown()==0 ? "Bazaar / lowest BIN / last sold" : q.unknown()+" unpriced · partial total")
					: (recipe.time()+"  "+recipe.requirement()).strip();
			Draw.text(g,font,Draw.fit(font,note,w-22),x+10,top+2,SOFT);
			if (font.width(note)>w-22) hits.add(new Hit(x+8,top,w-16,14,note,() -> {}));
			top+=16;
		}
		var entries=new ArrayList<>((raw ? book.materials(name) : AccessoryBook.needs(recipe)).entrySet());
		int end=window(g,top,y+h-27,28,entries.size());
		for (int i=scroll;i<end;i++) {
			var part=entries.get(i);
			int at=top+(i-scroll)*28;
			String item=part.getKey();
			long count=part.getValue();
			var value=offer(item);
			int got=inventory.getOrDefault(item,0);
			String quantity=got+"/"+count;
			boolean hover=Draw.inside(mx,my,x+7,at,w-16,26);
			Draw.round(g,x+7,at,w-16,26,5,hover ? 0x35ffffff : 0x66060c18);
			g.item(picture(item),x+10,at+5);
			Draw.text(g,font,Draw.fit(font,item,w-47-font.width(quantity)),x+30,at+4,WHITE);
			Draw.textRight(g,font,quantity,x+w-13,at+4,got>=count ? MINT : SOFT);
			String label=book.recipe(item)!=null ? "Recipe ›" : value.listed() ? "Auction ›" : value.market().equals("AH") ? "0 on auction" : "Required";
			Draw.textScaled(g,font,label,x+30,at+15,.85f,BLUE);
			String total=value.price(count);
			Draw.textRight(g,font,total,x+w-13,at+15,value.each()>0 ? GOLD : SOFT);
			ingredient(x+7,at,w-16,26,item,count,false);
			if (value.listed()) ingredient(x+w-16-font.width(total),at+13,font.width(total)+6,13,item,count,true);
		}
	}

	private static Map<String, Integer> carried() {
		Map<String, Integer> out = new HashMap<>();
		var player = Minecraft.getInstance().player;
		if (player == null) return out;
		var inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			var stack = inv.getItem(i);
			if (!stack.isEmpty()) out.merge(Items.name(stack).strip(), stack.getCount(), Integer::sum);
		}
		return out;
	}

	private static final Map<String, net.minecraft.world.item.ItemStack> ICONS = new HashMap<>();

	/** The picture for an ingredient: the server's look for it, or the plain game item of that name. */
	private static net.minecraft.world.item.ItemStack icon(String name) {
		var known = dev.zenith.profile.ProfileItems.icon(name);
		if (known != null && !known.is(net.minecraft.world.item.Items.GRAY_DYE)
					&& !known.is(net.minecraft.world.item.Items.LIGHT_GRAY_DYE)) return known;
		return ICONS.computeIfAbsent(name, n -> {
			boolean enchanted = n.startsWith("Enchanted ");
			String path = (enchanted ? n.substring(10) : n).toLowerCase(java.util.Locale.ROOT).replace("'", "").replace(' ', '_');
			var id = net.minecraft.resources.Identifier.tryParse(path);
			var item = id == null ? net.minecraft.world.item.Items.AIR : net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id);
			var made = new net.minecraft.world.item.ItemStack(item == net.minecraft.world.item.Items.AIR ? net.minecraft.world.item.Items.PAPER : item);
			if (enchanted && item != net.minecraft.world.item.Items.AIR) made.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			return made;
		});
	}

	private void load() {
		if (!Files.exists(FILE)) return;
		try {
			Map<String, List<String>> saved = new Gson().fromJson(Files.readString(FILE), new TypeToken<Map<String, List<String>>>() {
			}.getType());
			if (saved != null) pages.putAll(saved);
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read {}", FILE, e);
		}
	}

	private void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, new Gson().toJson(pages));
		} catch (IOException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't save {}", FILE, e);
		}
	}
}
