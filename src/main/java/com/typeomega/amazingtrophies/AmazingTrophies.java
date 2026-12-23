package com.typeomega.amazingtrophies;

import com.mojang.logging.LogUtils;
import com.typeomega.amazingtrophies.condition.Conditions;
import com.typeomega.amazingtrophies.trophy.BlockTrophy;
import com.typeomega.amazingtrophies.trophy.ItemBlockTrophy;
import com.typeomega.amazingtrophies.trophy.TileEntityTrophy;
import java.nio.file.Path;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

@Mod(AmazingTrophies.MOD_ID)
public final class AmazingTrophies {
    public static final String MOD_ID = "amazingtrophies";
    public static final String MODID = MOD_ID;
    public static final String MODNAME = "Amazing Trophies";
    public static final Path CONFIG_DIR = FMLPaths.CONFIGDIR.get().resolve(MOD_ID);
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MOD_ID);

    public static final RegistryObject<Block> TROPHY = BLOCKS.register("trophy", BlockTrophy::new);
    public static final RegistryObject<Item> TROPHY_ITEM = ITEMS.register("trophy", () -> new ItemBlockTrophy(TROPHY.get()));
    public static final RegistryObject<BlockEntityType<TileEntityTrophy>> TROPHY_ENTITY = ENTITIES.register("trophy",
            () -> BlockEntityType.Builder.of(TileEntityTrophy::new, TROPHY.get()).build(null));

    public AmazingTrophies() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(this::commonSetup);
        bus.addListener(this::creativeContents);
        Conditions.register();
        MinecraftForge.EVENT_BUS.addListener(Definitions::addReloadListener);
        MinecraftForge.EVENT_BUS.addListener(Definitions::sync);
        MinecraftForge.EVENT_BUS.addListener(CommandTrophy::register);
        MinecraftForge.EVENT_BUS.addListener(Definitions::serverStopped);
        TrophyNetwork.register();
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(Definitions::loadLocal);
    }

    private void creativeContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.FUNCTIONAL_BLOCKS)) {
            for (String id : com.typeomega.amazingtrophies.api.AmazingTrophiesAPI.getTrophyIDs()) {
                event.accept(com.typeomega.amazingtrophies.api.AmazingTrophiesAPI.getTrophyWithNBT(id, null));
            }
        }
    }
}
