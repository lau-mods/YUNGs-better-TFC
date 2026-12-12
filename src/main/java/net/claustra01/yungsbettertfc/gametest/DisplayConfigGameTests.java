package net.claustra01.yungsbettertfc.gametest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.claustra01.yungsbettertfc.YungsBetterTfc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(YungsBetterTfc.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DisplayConfigGameTests {
    private static final String BATCH = "display_config";

    private DisplayConfigGameTests() {}

    @GameTest(template = "empty", batch = BATCH)
    public static void yungDisplayEquipmentUsesConfig(GameTestHelper helper) {
        if (ModList.get().isLoaded("betterfortresses")) {
            ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
            Set<String> items = sample(nether, "betterfortresses:halls/room/armory_md_side_0",
                    "betterfortresses:main", "minecraft:item_frame", "ItemFrameProcessor");
            helper.assertTrue(items.equals(Set.of("minecraft:air", wroughtIron("sword"), wroughtIron("axe"),
                    wroughtIron("shield"))), "Fortress weapon frames must roll the migrated items: " + items);
        }
        if (ModList.get().isLoaded("betterstrongholds")) {
            ServerLevel overworld = helper.getLevel();
            Set<String> items = sample(overworld, "betterstrongholds:rooms/armoury_sm",
                    "betterstrongholds:rooms/armoury", "minecraft:item_frame", "ItemFrameProcessor");
            helper.assertTrue(items.equals(Set.of("minecraft:air", "minecraft:name_tag", "minecraft:arrow",
                    wroughtIron("axe"), wroughtIron("sword"), wroughtIron("shield"), wroughtIron("javelin"))),
                    "Stronghold armory frames must roll the migrated items and keep decorative entries: " + items);
            for (String room : List.of("rooms/armoury_sm", "rooms/cmd_acarii")) {
                Set<String> armor = sample(overworld, "betterstrongholds:" + room, "betterstrongholds:main",
                        "minecraft:armor_stand", "ArmorStandProcessor");
                helper.assertTrue(armor.equals(Set.of("minecraft:air", "minecraft:carved_pumpkin",
                        wroughtIron("boots"), wroughtIron("greaves"), wroughtIron("chestplate"), wroughtIron("helmet"))),
                        "Stronghold armor must roll and decode the migrated items in " + room + ": " + armor);
            }
        }
        helper.succeed();
    }

    private static Set<String> sample(ServerLevel level, String templateId, String processorListId,
            String entityId, String processorName) {
        StructureTemplate template = level.getStructureManager().get(ResourceLocation.parse(templateId))
                .orElseThrow(() -> new IllegalStateException("Missing template " + templateId));
        var entities = template.save(new CompoundTag()).getList("entities", Tag.TAG_COMPOUND);
        CompoundTag nbt = entities.stream().map(CompoundTag.class::cast).map(entity -> entity.getCompound("nbt"))
                .filter(entity -> entity.getString("id").equals(entityId)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing " + entityId + " in " + templateId));
        var processors = level.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST)
                .get(ResourceLocation.parse(processorListId)).list();
        var processor = processors.stream().filter(value -> value.getClass().getSimpleName().equals(processorName))
                .findFirst().orElseThrow(() -> new IllegalStateException("Missing " + processorName + " in " + processorListId));
        var settings = new StructurePlaceSettings().setRandom(RandomSource.create(731031L)).addProcessor(processor);
        var entity = new StructureTemplate.StructureEntityInfo(Vec3.ZERO, BlockPos.ZERO, nbt);
        Set<String> items = new HashSet<>();
        for (int roll = 0; roll < 512; roll++) {
            var processed = StructureTemplate.processEntityInfos(template, level, BlockPos.ZERO, settings, List.of(entity));
            if (processed.isEmpty()) {
                items.add("minecraft:air");
                continue;
            }
            CompoundTag result = processed.getFirst().nbt;
            if (entityId.equals("minecraft:item_frame")) {
                items.add(readItem(level, result.getCompound("Item")));
            } else {
                for (Tag armor : result.getList("ArmorItems", Tag.TAG_COMPOUND)) {
                    items.add(readItem(level, (CompoundTag) armor));
                }
            }
        }
        return items;
    }

    private static String readItem(ServerLevel level, CompoundTag item) {
        return BuiltInRegistries.ITEM.getKey(ItemStack.parseOptional(level.registryAccess(), item).getItem()).toString();
    }

    private static String wroughtIron(String shape) {
        return "tfc:metal/" + shape + "/wrought_iron";
    }
}
