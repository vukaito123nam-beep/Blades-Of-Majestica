package com.hoanmy.mythic;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.*;
import java.util.LinkedHashMap;
import java.util.Map;

@Mod(Main.ID)
public class Main {
    public static final String ID = "hoanmy";
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final Map<String, RegistryObject<Item>> WEAPONS = new LinkedHashMap<>();
    public static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ID, "main"), () -> "1", "1"::equals, "1"::equals);

    static {
        for (String id : Skills.ALL.keySet())
            WEAPONS.put(id, ITEMS.register(id, () -> new SwordItem(Tiers.NETHERITE, 7, -2.4F,
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant())));
        TABS.register("mythic", () -> CreativeModeTab.builder()
                .title(Component.literal("Vũ Khí Mythic"))
                .icon(() -> new ItemStack(WEAPONS.get("excalibur").get()))
                .displayItems((params, out) -> WEAPONS.values().forEach(w -> out.accept(w.get())))
                .build());
    }

    /** Client gửi slot lên server. */
    public record Cast(int slot) {}
    /** Server báo hồi chiêu về client. */
    public record Cooldown(String weapon, int slot, int ticks) {}

    public Main() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        TABS.register(bus);
        NET.registerMessage(0, Cast.class,
                (m, b) -> b.writeVarInt(m.slot()),
                b -> new Cast(b.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p != null) Combat.cast(p, m.slot());
                    });
                    ctx.get().setPacketHandled(true);
                });
        NET.registerMessage(1, Cooldown.class,
                (Cooldown m, FriendlyByteBuf b) -> { b.writeUtf(m.weapon()); b.writeVarInt(m.slot()); b.writeVarInt(m.ticks()); },
                b -> new Cooldown(b.readUtf(), b.readVarInt(), b.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> Client.setCooldown(m.weapon(), m.slot(), m.ticks()));
                    ctx.get().setPacketHandled(true);
                });
    }
}
