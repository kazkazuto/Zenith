package dev.zenith.feature.emote;

import dev.zenith.Keys;
import dev.zenith.Zenith;
import dev.zenith.feature.HideSpawnPlayers;
import dev.zenith.ui.FriendsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import static dev.zenith.ui.Draw.*;

final class JoinPrompt {
    private JoinPrompt() {}

    static double hit(Minecraft mc,Player player,Vec3 eye,Vec3 end) {
        if(player.isInvisibleTo(mc.player) || HideSpawnPlayers.hidden(player)) return Double.POSITIVE_INFINITY;
        float partial=mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        var box=player.getBoundingBox().move(player.getPosition(partial).subtract(player.position())).inflate(.12);
        var point=box.clip(eye,end).orElse(null);
        if(point==null || mc.level.clip(new ClipContext(eye,point,ClipContext.Block.VISUAL,
            ClipContext.Fluid.NONE,mc.player)).getType()!=HitResult.Type.MISS) return Double.POSITIVE_INFINITY;
        return eye.distanceToSqr(point);
    }

    static void draw(GuiGraphicsExtractor g,Minecraft mc,Player player,Move move) {
        float partial=mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 pos=player.getPosition(partial);
        Vec3 center=mc.gameRenderer.projectPointToScreen(pos.add(0,player.getBbHeight()*.6,0));
        Vec3 edge=mc.gameRenderer.projectPointToScreen(pos.add(0,player.getBbHeight(),0));
        int sw=g.guiWidth(), sh=g.guiHeight();
        var font=mc.font;
        String key=Keys.name(Zenith.EMOTE_KEY);
        String action="Press", join="to join";
        int keyWidth=font.width(key)+8;
        int width=14+Math.max(font.width(move.label()),font.width(action)+keyWidth+font.width(join)+8);
        int cx=(int)Math.round((1+center.x)*sw*.5);
        int offset=12+(int)Math.min(sw*.23,Math.abs(edge.y-center.y)*sh*.3);
        int x=cx+offset+width+4<=sw?cx+offset:cx-offset-width;
        x=Math.clamp(x,4,Math.max(4,sw-width-4));
        int y=Math.clamp((int)Math.round((1-center.y)*sh*.5)-16,4,Math.max(4,sh-36));
        int accent=FriendsScreen.accent(x,y);
        FriendsScreen.gradient(g,x,y,width,32,6,FriendsScreen.base(false),FriendsScreen.base(true));
        roundOutline(g,x,y,width,32,6,accent&0xffffff|0x88000000);
        text(g,font,move.label(),x+7,y+5,accent);
        text(g,font,action,x+7,y+18,0xFFF4F1FF);
        int k=x+11+font.width(action);
        round(g,k,y+15,keyWidth,13,3,accent);
        text(g,font,key,k+4,y+18,0xFF100F1C);
        text(g,font,join,k+keyWidth+4,y+18,0xFFF4F1FF);
    }
}
