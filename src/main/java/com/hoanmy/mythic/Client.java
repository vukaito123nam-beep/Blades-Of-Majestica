package com.hoanmy.mythic;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;
import java.util.HashMap;
import java.util.Map;

public class Client {
    static final KeyMapping[] KEYS = new KeyMapping[5];
    private static final Map<String, long[]> CD = new HashMap<>();
    private static long ticks;

    static {
        int[] codes = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_B};
        for (int i = 0; i < 5; i++)
            KEYS[i] = new KeyMapping("key.hoanmy.skill" + (i + 1), InputConstants.Type.KEYSYM, codes[i], "key.categories.hoanmy");
    }

    static void setCooldown(String weapon, int slot, int length) {
        CD.put(weapon + slot, new long[]{ticks + length, length});
    }

    @Mod.EventBusSubscriber(modid = Main.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            for (KeyMapping k : KEYS) e.register(k);
        }

        @SubscribeEvent
        public static void overlay(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("skills", (gui, g, partial, width, height) -> draw(g, width, height));
        }
    }

    @Mod.EventBusSubscriber(modid = Main.ID, value = Dist.CLIENT)
    public static class Input {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            ticks++;
            for (int i = 0; i < 5; i++)
                while (KEYS[i].consumeClick())
                    if (Minecraft.getInstance().player != null) Main.NET.sendToServer(new Main.Cast(i));
        }
    }

    private static void draw(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        var key = ForgeRegistries.ITEMS.getKey(mc.player.getMainHandItem().getItem());
        if (key == null || !key.getNamespace().equals(Main.ID)) return;
        Skills.Weapon w = Skills.ALL.get(key.getPath());
        if (w == null) return;
        int color = 0xFF000000 | (int) (w.r() * 255) << 16 | (int) (w.g() * 255) << 8 | (int) (w.b() * 255);
        int x = width - 132, y = height / 2 - 70;
        g.drawString(mc.font, "§lMYTHIC", x, y - 12, color);
        for (int i = 0; i < 5; i++, y += 28) {
            g.fill(x - 1, y - 1, x + 129, y + 25, color);
            g.fill(x, y, x + 128, y + 24, 0xE0181826);
            g.fill(x + 3, y + 3, x + 21, y + 21, 0xFF2E2E44);
            g.drawCenteredString(mc.font, KEYS[i].getTranslatedKeyMessage(), x + 12, y + 8, 0xFFFFFF);
            String name = w.skills().get(i).name();
            g.drawString(mc.font, mc.font.plainSubstrByWidth(name, 100), x + 25, y + 4, 0xFFFFFF);
            long[] c = CD.get(key.getPath() + i);
            long left = c == null ? 0 : c[0] - ticks;
            if (left > 0) {
                g.drawString(mc.font, (left + 19) / 20 + "s", x + 25, y + 14, 0xFF7777);
                g.fill(x, y + 22, x + (int) (128 * left / c[1]), y + 24, color);
            } else g.drawString(mc.font, "Sẵn sàng", x + 25, y + 14, 0x77FF99);
        }
    }
}
