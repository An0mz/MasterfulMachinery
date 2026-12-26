package io.ticticboom.mods.mm.client.model.connected;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.ticticboom.mods.mm.extra.IExtraBlock;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;

public class ConnectedBlockModel implements DynamicBlockStateModel {
    private static final Direction[] FACES = Direction.values();
    private static final int TILE_COUNT = 5;

    private static final int ALONE = 0;
    private static final int JOINED = 1;
    private static final int JOINED_ALONG_U = 2;
    private static final int JOINED_ALONG_V = 3;
    private static final int INNER_CORNER = 4;

    private final BakedQuad[][][] base = new BakedQuad[6][4][TILE_COUNT];
    private final BakedQuad[][] overlay = new BakedQuad[6][4];
    private final Material.Baked particle;
    private final int materialFlags;

    private ConnectedBlockModel(ModelBaker baker, List<Material.Baked> tiles, Material.Baked overlayTexture) {
        this.particle = tiles.get(ALONE);
        int flags = 0;
        for (Direction face : FACES) {
            for (int quarter = 0; quarter < 4; quarter++) {
                var from = faceFrom(face);
                var to = faceTo(face);
                int a = quarter / 2;
                int b = quarter % 2;
                from.setComponent(uAxis(face), a * 8);
                to.setComponent(uAxis(face), a * 8 + 8);
                from.setComponent(vAxis(face), b * 8);
                to.setComponent(vAxis(face), b * 8 + 8);
                for (int tile = 0; tile < TILE_COUNT; tile++) {
                    var quad = bake(baker, face, from, to, tiles.get(tile));
                    base[face.ordinal()][quarter][tile] = quad;
                    flags |= quad.materialInfo().flags();
                }
                var quad = bake(baker, face, from, to, overlayTexture);
                overlay[face.ordinal()][quarter] = quad;
                flags |= quad.materialInfo().flags();
            }
        }
        this.materialFlags = flags;
    }

    private static BakedQuad bake(ModelBaker baker, Direction face, Vector3f from, Vector3f to, Material.Baked texture) {
        var cuboidFace = new CuboidFace(face, CuboidFace.NO_TINT, "", FaceBakery.defaultFaceUV(from, to, face), com.mojang.math.Quadrant.R0);
        return FaceBakery.bakeQuad(baker, from, to, cuboidFace, texture, face, BlockModelRotation.IDENTITY, null, true, 0);
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
        var tiles = new byte[24];
        if (state.getBlock() instanceof IExtraBlock self) {
            var group = self.getModel().resolvedConnectGroup();
            for (Direction face : FACES) {
                for (int quarter = 0; quarter < 4; quarter++) {
                    tiles[face.ordinal() * 4 + quarter] = (byte) tileFor(level, pos, group, face, quarter);
                }
            }
        }
        parts.add(new Part(tiles));
    }

    private static int tileFor(BlockAndTintGetter level, BlockPos pos, String group, Direction face, int quarter) {
        var u = uNeighbour(face, quarter / 2);
        var v = vNeighbour(face, quarter % 2);
        boolean alongU = joins(level, pos.relative(u), group);
        boolean alongV = joins(level, pos.relative(v), group);
        if (!alongU && !alongV) {
            return ALONE;
        }
        if (alongU && !alongV) {
            return JOINED_ALONG_U;
        }
        if (!alongU) {
            return JOINED_ALONG_V;
        }
        return joins(level, pos.relative(u).relative(v), group) ? JOINED : INNER_CORNER;
    }

    private static boolean joins(BlockAndTintGetter level, BlockPos pos, String group) {
        return level.getBlockState(pos).getBlock() instanceof IExtraBlock other
                && group.equals(other.getModel().resolvedConnectGroup());
    }

    @Override
    public Material.Baked particleMaterial() {
        return particle;
    }

    @Override
    public int materialFlags() {
        return materialFlags;
    }

    private static Vector3f faceFrom(Direction face) {
        return switch (face) {
            case UP -> new Vector3f(0, 16, 0);
            case SOUTH -> new Vector3f(0, 0, 16);
            case EAST -> new Vector3f(16, 0, 0);
            default -> new Vector3f(0, 0, 0);
        };
    }

    private static Vector3f faceTo(Direction face) {
        return switch (face) {
            case DOWN -> new Vector3f(16, 0, 16);
            case NORTH -> new Vector3f(16, 16, 0);
            case WEST -> new Vector3f(0, 16, 16);
            default -> new Vector3f(16, 16, 16);
        };
    }

    private static int uAxis(Direction face) {
        return face.getAxis() == Direction.Axis.X ? 2 : 0;
    }

    private static int vAxis(Direction face) {
        return face.getAxis() == Direction.Axis.Y ? 2 : 1;
    }

    private static Direction uNeighbour(Direction face, int half) {
        if (face.getAxis() == Direction.Axis.X) {
            return half == 0 ? Direction.NORTH : Direction.SOUTH;
        }
        return half == 0 ? Direction.WEST : Direction.EAST;
    }

    private static Direction vNeighbour(Direction face, int half) {
        if (face.getAxis() == Direction.Axis.Y) {
            return half == 0 ? Direction.NORTH : Direction.SOUTH;
        }
        return half == 0 ? Direction.DOWN : Direction.UP;
    }

    private class Part implements BlockStateModelPart {
        private final BakedQuad[][] quads = new BakedQuad[6][8];

        private Part(byte[] tiles) {
            for (int face = 0; face < 6; face++) {
                for (int quarter = 0; quarter < 4; quarter++) {
                    quads[face][quarter] = base[face][quarter][tiles[face * 4 + quarter]];
                    quads[face][quarter + 4] = overlay[face][quarter];
                }
            }
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return direction == null ? List.of() : List.of(quads[direction.ordinal()]);
        }

        @Override
        public boolean useAmbientOcclusion() {
            return true;
        }

        @Override
        public Material.Baked particleMaterial() {
            return particle;
        }

        @Override
        public int materialFlags() {
            return materialFlags;
        }
    }

    public record Unbaked(List<Identifier> tiles, Identifier overlay) implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.list(Identifier.CODEC, TILE_COUNT, TILE_COUNT).fieldOf("tiles").forGetter(Unbaked::tiles),
                Identifier.CODEC.fieldOf("overlay").forGetter(Unbaked::overlay)
        ).apply(instance, Unbaked::new));

        @Override
        public MapCodec<Unbaked> codec() {
            return CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            var baked = tiles.stream().map(tile -> baker.materials().get(new Material(tile), tile::toString)).toList();
            return new ConnectedBlockModel(baker, baked, baker.materials().get(new Material(overlay, true), overlay::toString));
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
        }
    }
}
