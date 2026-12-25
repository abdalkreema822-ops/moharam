package com.muharram;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraftforge.event.entity.living.LivingEvent;

@Mod("muharram")
public class Muharram {
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "muharram");
    static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, "muharram");
    static final List<RegistryObject<Item>> DISCS = new ArrayList<>();
    static final Map<ServerLevel, Set<BlockPos>> JUKEBOXES = new WeakHashMap<>();

    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, "muharram");
    static final List<RegistryObject<Item>> TAB = new ArrayList<>();
    static final RegistryObject<Block> TABLE = block("table", () -> new Shaped(props(), Block.box(0,0,0,16,16,16)));
    static final RegistryObject<Block> PLATE = block("qeema", () -> new Plate(props()));
    static final RegistryObject<Block> POT = block("pot", () -> new Pot(props()));
    static {
        for (String c : new String[]{"black","red","green"})
            block("flag_" + c, () -> new Shaped(props(), Block.box(6,0,6,10,16,10)));
        TAB.add(ITEMS.register("tent", () -> new Tent(new Item.Properties())));
    }
    static BlockBehaviour.Properties props() { return BlockBehaviour.Properties.of().strength(1f).noOcclusion(); }
    static RegistryObject<Block> block(String id, java.util.function.Supplier<Block> sup) {
        RegistryObject<Block> b = BLOCKS.register(id, sup);
        TAB.add(ITEMS.register(id, () -> new BlockItem(b.get(), new Item.Properties())));
        return b;
    }

    static class Shaped extends Block {
        final VoxelShape shape;
        Shaped(Properties p, VoxelShape s) { super(p); shape = s; }
        @Override public VoxelShape getShape(BlockState st, BlockGetter l, BlockPos p, CollisionContext c) { return shape; }
    }
    static class Plate extends Shaped {
        Plate(Properties p) { super(p, Block.box(3,0,3,13,3,13)); }
        @Override public boolean canSurvive(BlockState st, LevelReader l, BlockPos p) { return l.getBlockState(p.below()).is(TABLE.get()); }
        @Override public BlockState updateShape(BlockState st, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
            return canSurvive(st, l, p) ? st : Blocks.AIR.defaultBlockState();
        }
    }
    static class Pot extends Shaped {
        Pot(Properties p) { super(p, Block.box(-16,0,-16,32,24,32)); }
        @Override public InteractionResult use(BlockState st, Level l, BlockPos p, Player pl, InteractionHand h, BlockHitResult hit) {
            if (!pl.getItemInHand(h).isEmpty()) return InteractionResult.PASS;
            if (!l.isClientSide) pl.setItemInHand(h, new ItemStack(PLATE.get(), 8));
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override public void animateTick(BlockState st, Level l, BlockPos p, RandomSource r) {
            for (int i = 0; i < 4; i++) {
                l.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.getX() - 0.5 + r.nextDouble() * 2, p.getY() + 1.6, p.getZ() - 0.5 + r.nextDouble() * 2, 0, 0.05, 0);
                l.addParticle(ParticleTypes.FLAME, p.getX() - 0.8 + r.nextDouble() * 2.6, p.getY() + 0.15, p.getZ() - 1.05, 0, 0.01, 0);
            }
        }
    }
    static class Tent extends Item {
        Tent(Properties p) { super(p); }
        @Override public InteractionResult useOn(UseOnContext c) {
            Level l = c.getLevel();
            if (l.isClientSide) return InteractionResult.SUCCESS;
            Direction f = c.getHorizontalDirection(), r = f.getClockWise();
            BlockPos base = c.getClickedPos().above();
            for (int d = 0; d < 7; d++) for (int w = -4; w <= 4; w++) for (int y = 0; y <= 4; y++) {
                BlockPos at = base.relative(f, d).relative(r, w).above(y);
                Block b = null;
                if (y == 4) b = Blocks.BLACK_WOOL;
                else if (d == 6 || Math.abs(w) == 4) b = y == 3 ? Blocks.GREEN_WOOL : Blocks.BLACK_WOOL;
                else if (y == 0) b = Blocks.RED_CARPET;
                else if (y == 3 && d == 3 && w == 0) b = Blocks.LANTERN;
                if (b == null || !l.getBlockState(at).canBeReplaced()) continue;
                BlockState st = b.defaultBlockState();
                if (b == Blocks.LANTERN) st = st.setValue(LanternBlock.HANGING, true);
                l.setBlockAndUpdate(at, st);
            }
            c.getItemInHand().shrink(1);
            return InteractionResult.CONSUME;
        }
    }

    private void onVillager(LivingEvent.LivingTickEvent e) {
        if (!(e.getEntity() instanceof Villager v) || !(v.level() instanceof ServerLevel level)) return;
        if ((v.tickCount % 10) != 0 || v.isSleeping()) return;
        var data = v.getPersistentData();
        long now = level.getGameTime(), until = data.getLong("qeemaUntil");
        if (until > 0) {
            if (now < until) return;
            v.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            data.putLong("qeemaUntil", 0);
            return;
        }
        BlockPos.findClosestMatch(v.blockPosition(), 10, 3, p -> level.getBlockState(p).is(PLATE.get())).ifPresent(p -> {
            if (v.distanceToSqr(p.getX() + 0.5, p.getY() - 0.5, p.getZ() + 0.5) < 5) {
                level.removeBlock(p, false);
                v.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(PLATE.get()));
                v.setDropChance(EquipmentSlot.MAINHAND, 0);
                data.putLong("qeemaUntil", now + 600);
            } else v.getNavigation().moveTo(p.getX() + 0.5, p.getY() - 1, p.getZ() + 0.5, 0.6);
        });
    }

    static {
        for (int i = 1; i <= 3; i++) {
            String id = "latmiya_" + i;
            RegistryObject<SoundEvent> s = SOUNDS.register(id,
                () -> SoundEvent.createVariableRangeEvent(new ResourceLocation("muharram", id)));
            DISCS.add(ITEMS.register("disc_" + i,
                () -> new RecordItem(1, s, new Item.Properties().stacksTo(1).rarity(Rarity.RARE), 6000)));
        }
    }

    public Muharram() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        SOUNDS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        MinecraftForge.EVENT_BUS.addListener(this::onVillager);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) { DISCS.forEach(d -> e.accept(d.get())); TAB.forEach(d -> e.accept(d.get())); }
        });
        MinecraftForge.EVENT_BUS.addListener(this::onUse);
        MinecraftForge.EVENT_BUS.addListener(this::onTick);
    }

    private void onUse(PlayerInteractEvent.RightClickBlock e) {
        if (e.getLevel() instanceof ServerLevel level && level.getBlockEntity(e.getPos()) instanceof JukeboxBlockEntity) {
            JUKEBOXES.computeIfAbsent(level, k -> new HashSet<>()).add(e.getPos().immutable());
        }
    }

    private void onTick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel level)) return;
        if (level.getGameTime() % 12 != 0) return;
        for (BlockPos pos : JUKEBOXES.getOrDefault(level, Set.of())) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof JukeboxBlockEntity box)) continue;
            if (!box.isRecordPlaying() || !DISCS.stream().anyMatch(d -> box.getFirstItem().is(d.get()))) continue;
            for (Villager v : level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(16))) {
                if (v.isSleeping()) continue;
                v.getNavigation().stop();
                v.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                v.getJumpControl().jump();
                level.playSound(null, v.blockPosition(), SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.NEUTRAL, 0.7f, 0.6f);
            }
        }
    }
}
