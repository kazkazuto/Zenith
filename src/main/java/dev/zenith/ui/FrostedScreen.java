package dev.zenith.ui;

import dev.zenith.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Common surface and fields for Zenith's standalone editors and pickers. */
public abstract class FrostedScreen extends Screen {
	protected FrostedScreen(Component title) { super(title); }

	@Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {
		if (minecraft.level == null) super.extractBackground(g,mx,my,tick);
		else Draw.rect(g,0,0,width,height,0x35050A17);
	}

	protected void glassPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		glassPanel(g,x,y,w,h,Config.get().friendsGlass / 100f);
	}

	protected void glassPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity) {
		FriendsScreen.panel(g,x,y,w,h,FriendsScreen.base(false),FriendsScreen.base(true),
				minecraft.level != null, minecraft.level == null ? 1f : opacity);
	}

	protected EditBox glassField(int x, int y, int w, int h, Component label) {
		int padding = (h-8)/2;
		var box = new EditBox(font,x+5,y+padding,w-10,9,label) {
			@Override public void setHint(Component hint) {
				super.setHint(hint == null ? null : hint.copy().withColor(0xAAB9D4));
			}
			@Override public boolean isMouseOver(double mx, double my) {
				return visible && active && Draw.inside(mx,my,getX()-5,getY()-padding,getWidth()+10,h);
			}
			@Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
				int bx=getX()-5, by=getY()-padding;
				Draw.round(g,bx,by,getWidth()+10,h,5,isMouseOver(mx,my) ? 0x90303B58 : 0x880A1022);
				Draw.roundOutline(g,bx,by,getWidth()+10,h,5,isFocused() ? FriendsScreen.accent(bx,by) : 0x38FFFFFF);
				super.extractWidgetRenderState(g,mx,my,tick);
			}
		};
		box.setBordered(false);
		box.setTextShadow(false);
		box.setTextColor(0xFFF6F8FF);
		return box;
	}

	@Override public void removed() {
		FriendsScreen.unfrost();
		super.removed();
	}
}
