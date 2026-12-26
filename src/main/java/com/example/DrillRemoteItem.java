package com.example;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

// Right-click: looks along the view (up to 15 blocks) for the ground, then calls the drill there.
// Too close in survival: the drill is placed 20 blocks ahead instead.
public class DrillRemoteItem extends Item {

	public DrillRemoteItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}

		if (DrillCore.isActive()) {
			actionbar(sp, "The drill is already working");
			return InteractionResult.SUCCESS;
		}
		if (sl.dimension() == Level.NETHER) {
			actionbar(sp, "The drill does not work in the Nether");
			return InteractionResult.SUCCESS;
		}

		Vec3 eye = sp.getEyePosition();
		Vec3 look = sp.getLookAngle();
		Vec3 hitPoint = null;
		BlockPos hitBlock = null;
		for (double d = 0.5; d <= 15.0; d += 0.5) {
			Vec3 p = eye.add(look.scale(d));
			BlockPos bp = BlockPos.containing(p);
			if (!isPassable(sl.getBlockState(bp))) {
				hitBlock = bp;
				hitPoint = p;
				break;
			}
		}
		if (hitBlock == null) {
			return InteractionResult.SUCCESS;
		}

		double x = hitBlock.getX() + 0.5;
		double z = hitBlock.getZ() + 0.5;
		if (!sp.isCreative() && sp.position().distanceTo(hitPoint) <= 14.0) {
			// Too close in survival: build it 20 blocks ahead, in the horizontal look direction
			double yaw = Math.toRadians(sp.getYRot());
			x = sp.getX() - Math.sin(yaw) * 20.0;
			z = sp.getZ() + Math.cos(yaw) * 20.0;
		}

		DrillCore.start(sl, x, z);
		actionbar(sp, "Drill incoming!");
		return InteractionResult.SUCCESS;
	}

	// Shows a short message above the hotbar
	private static void actionbar(ServerPlayer player, String text) {
		player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(text)));
	}

	private static boolean isPassable(BlockState s) {
		return s.isAir()
				|| s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.FERN)
				|| s.is(Blocks.LARGE_FERN) || s.is(Blocks.SNOW) || s.is(Blocks.DEAD_BUSH)
				|| s.is(BlockTags.SMALL_FLOWERS);
	}
}
