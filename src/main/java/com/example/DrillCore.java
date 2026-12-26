package com.example;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.math.Transformation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3f;

// The drill: builds itself part by part from the ground, turns to metal, spins up,
// digs down to level 0 (or 4 blocks below the ground) and explodes.
public final class DrillCore {

	private static final List<DrillCore> ACTIVE = new ArrayList<>();

	// Metal blocks the parts turn into (taken from Blocks, since block items are not all in Items)
	private static final Item[] GROUP_ITEMS = {
		Blocks.DIAMOND_BLOCK.asItem(), Blocks.IRON_BLOCK.asItem(), Blocks.POLISHED_DEEPSLATE.asItem(),
		BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("yellow_concrete")).asItem(), Blocks.NETHERITE_BLOCK.asItem()
	};

	private final ServerLevel level;
	private double mx, my, mz;
	private final int stop;
	private int age = 0;
	private int boomAge = -1;
	private final List<Part> parts = new ArrayList<>();

	private static class Part {
		final Display.ItemDisplay display;
		final double x, z;
		final double[] row;
		double yaw = 0;
		double y;
		Part(Display.ItemDisplay display, double x, double y, double z, double[] row) {
			this.display = display; this.x = x; this.y = y; this.z = z; this.row = row;
		}
	}

	private DrillCore(ServerLevel level, double x, double z) {
		this.level = level;
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
		this.mx = bx + 0.5;
		this.mz = bz + 0.5;
		this.my = top + 5.0;
		int s = (int) Math.min(0, Math.floor(this.my - 9));
		this.stop = s <= -63 ? -62 : s;
	}

	public static boolean isActive() {
		return !ACTIVE.isEmpty();
	}

	public static void start(ServerLevel level, double x, double z) {
		ACTIVE.add(new DrillCore(level, x, z));
		level.playSound(null, x, 64, z, SoundEvents.BEACON_ACTIVATE, SoundSource.MASTER, 6.0f, 0.8f);
	}

	public static void tick(MinecraftServer server) {
		Iterator<DrillCore> it = ACTIVE.iterator();
		while (it.hasNext()) {
			DrillCore d = it.next();
			if (d.step()) it.remove();
		}
	}

	// Returns true when the drill is completely finished
	private boolean step() {
		age++;
		if (boomAge >= 0) {
			boomAge++;
			return aftermath();
		}

		for (double[] row : DrillTable.PARTS) {
			if ((int) row[0] == age) createPart(row);
		}
		if (age == 118) transform();
		if (age >= 119 && age <= 138) { spin(8); engine(); }
		if (age >= 139 && age <= 157) { spin(24); engine(); }
		if (age >= 158) dig();
		return false;
	}

	// Creates one part: a block of the ground at its spot, raised by its amount, with its transform
	private void createPart(double[] row) {
		double x = mx + row[1];
		double z = mz + row[2];
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
		BlockState under = level.getBlockState(new BlockPos(bx, top - 1, bz));
		Item item = under.isAir() ? Items.STONE : under.getBlock().asItem();

		Display.ItemDisplay d = makeDisplay(level, item);
		double y = top + row[3];
		d.setPos(x, y, z);
		d.setTransformation(new Transformation(
				new Vector3f((float) row[5], (float) row[6], (float) row[7]),
				new Quaternionf((float) row[8], (float) row[9], (float) row[10], (float) row[11]),
				new Vector3f((float) row[12], (float) row[13], (float) row[14]),
				new Quaternionf((float) row[15], (float) row[16], (float) row[17], (float) row[18])));
		level.addFreshEntity(d);
		parts.add(new Part(d, x, y, z, row));
		level.playSound(null, x, y, z, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.MASTER, 3.0f, 1.1f);
	}

	// At age 118 the parts turn into their metal blocks
	private void transform() {
		for (Part p : parts) {
			int g = (int) p.row[4];
			if (g < GROUP_ITEMS.length) p.display.setItemStack(new ItemStack(GROUP_ITEMS[g]));
		}
		level.sendParticles(ParticleTypes.END_ROD, mx, my + 7, mz, 150, 1.5, 4.0, 1.5, 0.15);
		level.playSound(null, mx, my, mz, SoundEvents.ANVIL_USE, SoundSource.MASTER, 6.0f, 0.7f);
		level.playSound(null, mx, my, mz, SoundEvents.BEACON_POWER_SELECT, SoundSource.MASTER, 6.0f, 1.2f);
	}

	private void spin(double degrees) {
		for (Part p : parts) {
			p.yaw += degrees;
			p.display.setYRot((float) p.yaw);
		}
	}

	private void engine() {
		if (age % 4 == 0) {
			level.playSound(null, mx, my, mz, SoundEvents.GRINDSTONE_USE, SoundSource.MASTER, 6.0f, 0.5f);
		}
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, mx, my + 15.5, mz, 1, 0.4, 0.2, 0.4, 0.02);
	}

	// Digs down: parts and the core move down 0.5 blocks per tick, a cross-shaped hole is carved
	private void dig() {
		for (Part p : parts) {
			p.yaw += 30;
			p.y -= 0.5;
			p.display.setYRot((float) p.yaw);
			p.display.setPos(p.x, p.y, p.z);
		}
		my -= 0.5;

		int bx = (int) Math.floor(mx), by = (int) Math.floor(my), bz = (int) Math.floor(mz);
		carve(bx - 1, bx + 1, by - 1, by, bz - 3, bz - 3);
		carve(bx - 2, bx + 2, by - 1, by, bz - 2, bz - 2);
		carve(bx - 3, bx + 3, by - 1, by, bz - 1, bz + 1);
		carve(bx - 2, bx + 2, by - 1, by, bz + 2, bz + 2);
		carve(bx - 1, bx + 1, by - 1, by, bz + 3, bz + 3);

		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
				mx, my + 1, mz, 30, 1.8, 0.5, 1.8, 0.2);
		level.sendParticles(ParticleTypes.CRIT, mx, my + 0.5, mz, 8, 1.5, 0.3, 1.5, 0.4);
		if (age % 4 == 0) {
			level.playSound(null, mx, my, mz, SoundEvents.DEEPSLATE_BREAK, SoundSource.MASTER, 6.0f, 0.6f);
		}
		engine();

		if (my <= stop) explode();
	}

	private void carve(int x1, int x2, int y1, int y2, int z1, int z2) {
		for (int x = x1; x <= x2; x++) {
			for (int y = y1; y <= y2; y++) {
				for (int z = z1; z <= z2; z++) {
					level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
				}
			}
		}
	}

	// The drill breaks apart and the big explosions go off
	private void explode() {
		boomAge = 0;
		level.explode(null, mx, my, mz, 12.0f, Level.ExplosionInteraction.TNT);
		level.explode(null, mx + 5, my + 1, mz, 8.0f, Level.ExplosionInteraction.TNT);
		level.explode(null, mx - 5, my + 1, mz, 8.0f, Level.ExplosionInteraction.TNT);
		level.explode(null, mx, my + 1, mz + 5, 8.0f, Level.ExplosionInteraction.TNT);
		level.explode(null, mx, my + 1, mz - 5, 8.0f, Level.ExplosionInteraction.TNT);

		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, mx, my + 2, mz, 25, 4.0, 2.0, 4.0, 0.0);
		level.sendParticles(ParticleTypes.FLAME, mx, my + 3, mz, 400, 2.0, 2.0, 2.0, 0.4);
		level.sendParticles(ParticleTypes.LAVA, mx, my + 2, mz, 100, 3.0, 2.0, 3.0, 0.0);
		level.playSound(null, mx, my, mz, SoundEvents.GENERIC_EXPLODE, SoundSource.MASTER, 16.0f, 0.5f);
		level.playSound(null, mx, my, mz, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.MASTER, 16.0f, 0.8f);
		level.playSound(null, mx, my, mz, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.MASTER, 16.0f, 0.6f);

		// The parts fly apart to their explosion positions
		for (Part p : parts) {
			double[] r = p.row;
			p.display.setTransformationInterpolationDuration(10);
			p.display.setTransformation(new Transformation(
					new Vector3f((float) r[19], (float) r[20], (float) r[21]),
					new Quaternionf((float) r[8], (float) r[9], (float) r[10], (float) r[11]),
					new Vector3f((float) r[12], (float) r[13], (float) r[14]),
					new Quaternionf((float) r[15], (float) r[16], (float) r[17], (float) r[18])));
		}
	}

	// Plumes of smoke and fire after the explosion, then everything is removed
	private boolean aftermath() {
		int b = boomAge;
		if (b == 1 || b == 7 || b == 13 || b == 19 || b == 25 || b == 31) {
			for (int h = 0; h <= 84; h += 6) {
				level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, mx, my + h, mz, 2, 1.5, 2.0, 1.5, 0.01);
				level.sendParticles(ParticleTypes.FLAME, mx, my + h, mz, 8, 1.5, 2.0, 1.5, 0.08);
			}
		}
		if (b == 12) {
			for (Part p : parts) p.display.discard();
			parts.clear();
		}
		return b >= 40;
	}

	private static Display.ItemDisplay makeDisplay(ServerLevel level, Item item) {
		Display.ItemDisplay d = new Display.ItemDisplay(displayType("item_display"), level);
		d.setItemStack(new ItemStack(item));
		d.setBillboardConstraints(Display.BillboardConstraints.FIXED);
		return d;
	}

	@SuppressWarnings("unchecked")
	private static <T extends Display> EntityType<T> displayType(String name) {
		return (EntityType<T>) BuiltInRegistries.ENTITY_TYPE.getValue(
				Identifier.fromNamespaceAndPath("minecraft", name));
	}
}
