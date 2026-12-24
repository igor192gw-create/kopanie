package pl.autokopanie;

import net.minecraft.block.BlockState;
import net.minecraft.block.FallingBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;
import java.util.function.Predicate;

/** Szuka rud wedlug priorytetu, prowadzi do nich gracza i je kopie. */
public class Miner {
    private static final int MAX_NODES = 20000;
    private static final int STUCK_TICKS = 200;

    private record Node(BlockPos pos, Node parent, double cost, double score) {}

    private final Config config;
    private final AutoKopanie mod;
    private final Set<BlockPos> ignored = new HashSet<>();
    private List<BlockPos> path = new ArrayList<>();
    private int index;
    private BlockPos ore;
    private boolean collecting;
    private int idle;
    private Direction heading;

    public Miner(Config config, AutoKopanie mod) {
        this.config = config;
        this.mod = mod;
    }

    public void reset() {
        ignored.clear();
        clearPath();
        heading = null;
    }

    private void clearPath() {
        path = new ArrayList<>();
        ore = null;
        collecting = false;
        index = 0;
        idle = 0;
    }

    /** Zwraca null albo powod zatrzymania. */
    public String tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        World world = client.world;
        mod.releaseAll();

        if (player.isInLava()) return "lawa";

        if (ore != null && !collecting && !isWanted(world, ore)) {
            // Ruda wykopana: podejdz po drop.
            BlockPos broken = ore;
            clearPath();
            List<BlockPos> way = findPath(world, player.getBlockPos(), p ->
                    p.getX() == broken.getX() && p.getZ() == broken.getZ()
                            && Math.abs(p.getY() - broken.getY()) <= 1);
            if (way != null) {
                path = way;
                index = 1;
                ore = broken;
                collecting = true;
            }
        }

        if (path.isEmpty()) {
            if (!player.isOnGround()) return null;
            return plan(client);
        }

        if (++idle > STUCK_TICKS) {
            if (ore != null) ignored.add(ore);
            else if (heading != null) heading = heading.rotateYClockwise();
            clearPath();
            return null;
        }

        BlockPos feet = player.getBlockPos();
        for (int i = path.size() - 1; i >= index; i--) {
            if (path.get(i).equals(feet) && player.isOnGround()) {
                index = i + 1;
                idle = 0;
                break;
            }
        }

        if (index >= path.size()) {
            if (ore == null || collecting) {
                clearPath();
            } else {
                dig(client, ore);
            }
            return null;
        }

        BlockPos prev = path.get(index - 1);
        BlockPos next = path.get(index);
        if (player.isOnGround() && !feet.equals(prev) && !feet.equals(next)) {
            clearPath(); // zboczylismy z trasy
            return null;
        }

        for (BlockPos p : toClear(prev, next)) {
            if (!passable(world, p)) {
                if (!diggable(world, p)) {
                    clearPath();
                } else {
                    dig(client, p);
                }
                return null;
            }
        }

        Vec3d center = Vec3d.ofCenter(next);
        double lookY = config.snow ? next.getY() + 0.1 : player.getEyePos().y - 0.2;
        lookAt(player, new Vec3d(center.x, lookY, center.z));
        if (config.snow && client.crosshairTarget instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && rankOf(world.getBlockState(hit.getBlockPos()), config.activeOres()) >= 0
                && !hit.getBlockPos().equals(player.getBlockPos().down())
                && diggable(world, hit.getBlockPos())) {
            selectTool(player, world.getBlockState(hit.getBlockPos()));
            mod.hold(client.options.attackKey, true);
        }
        float diff = Math.abs(MathHelper.wrapDegrees(yawTo(player, center) - player.getYaw()));
        if (diff < 20) mod.hold(client.options.forwardKey, true);
        if (next.getY() > feet.getY()) mod.hold(client.options.jumpKey, true);
        return null;
    }

    private String plan(MinecraftClient client) {
        World world = client.world;
        ClientPlayerEntity player = client.player;
        BlockPos start = player.getBlockPos();

        List<String> wanted = config.activeOres();
        List<BlockPos> found = new ArrayList<>();
        Map<BlockPos, Integer> rank = new HashMap<>();
        int r = config.radius;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    m.set(start.getX() + x, start.getY() + y, start.getZ() + z);
                    int i = rankOf(world.getBlockState(m), wanted);
                    if (i < 0 || ignored.contains(m)) continue;
                    BlockPos p = m.toImmutable();
                    found.add(p);
                    rank.put(p, i);
                }
            }
        }
        if (config.snow) {
            found.sort(Comparator.<BlockPos>comparingDouble(
                    p -> Math.abs(Math.sqrt(p.getSquaredDistance(start)) - 5)));
        } else {
            found.sort(Comparator.<BlockPos>comparingInt(rank::get)
                    .thenComparingDouble(p -> p.getSquaredDistance(start)));
        }

        // Najwyzej kilka prob na raz, zeby nie przycinac gry.
        for (int i = 0; i < Math.min(3, found.size()); i++) {
            BlockPos target = found.get(i);
            List<BlockPos> way = findPath(world, start, p -> inReach(p, target));
            if (way != null) {
                path = way;
                index = 1;
                ore = target;
                return null;
            }
            ignored.add(target);
        }
        if (!found.isEmpty()) return null;

        if (!config.explore) return "brak rud w zasiegu";
        return explore(world, player, start);
    }

    /** Kopie prosty tunel w wybranym kierunku, gdy w zasiegu nie ma rud. */
    private String explore(World world, ClientPlayerEntity player, BlockPos start) {
        if (heading == null) {
            heading = switch (config.direction) {
                case NORTH -> Direction.NORTH;
                case SOUTH -> Direction.SOUTH;
                case EAST -> Direction.EAST;
                case WEST -> Direction.WEST;
                case AUTO -> player.getHorizontalFacing();
            };
        }
        for (int turn = 0; turn < 4; turn++) {
            List<BlockPos> way = new ArrayList<>();
            way.add(start);
            BlockPos p = start;
            for (int i = 0; i < 8; i++) {
                p = p.offset(heading);
                if (!canMove(world, way.get(way.size() - 1), p)) break;
                way.add(p);
            }
            if (way.size() > 1) {
                path = way;
                index = 1;
                return null;
            }
            heading = heading.rotateYClockwise();
        }
        return "brak bezpiecznej drogi";
    }

    private static boolean inReach(BlockPos p, BlockPos ore) {
        int dx = Math.abs(p.getX() - ore.getX());
        int dz = Math.abs(p.getZ() - ore.getZ());
        int dy = ore.getY() - p.getY();
        if (dx + dz == 1) return dy == 0 || dy == 1;
        return dx + dz == 0 && (dy == 2 || dy == -1);
    }

    private List<BlockPos> findPath(World world, BlockPos start, Predicate<BlockPos> goal) {
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::score));
        Map<BlockPos, Double> best = new HashMap<>();
        open.add(new Node(start, null, 0, 0));
        best.put(start, 0.0);
        int visited = 0;

        while (!open.isEmpty() && visited++ < MAX_NODES) {
            Node node = open.poll();
            if (goal.test(node.pos())) {
                LinkedList<BlockPos> way = new LinkedList<>();
                for (Node n = node; n != null; n = n.parent()) way.addFirst(n.pos());
                return new ArrayList<>(way);
            }
            for (Direction dir : Direction.Type.HORIZONTAL) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = node.pos().offset(dir).up(dy);
                    if (next.getSquaredDistance(start) > 4.0 * config.radius * config.radius) continue;
                    if (!canMove(world, node.pos(), next)) continue;
                    double cost = node.cost() + 1 + Math.abs(dy) * 0.5;
                    for (BlockPos p : toClear(node.pos(), next)) {
                        if (!passable(world, p)) cost += 2;
                    }
                    if (cost >= best.getOrDefault(next, Double.MAX_VALUE)) continue;
                    best.put(next, cost);
                    open.add(new Node(next, node, cost, cost));
                }
            }
        }
        return null;
    }

    private static List<BlockPos> toClear(BlockPos from, BlockPos to) {
        List<BlockPos> list = new ArrayList<>();
        if (to.getY() > from.getY()) list.add(from.up(2));
        if (to.getY() < from.getY()) list.add(to.up(2));
        list.add(to.up());
        list.add(to);
        return list;
    }

    private boolean canMove(World world, BlockPos from, BlockPos to) {
        BlockState floor = world.getBlockState(to.down());
        if (floor.getCollisionShape(world, to.down()).isEmpty()) return false;
        String name = Registries.BLOCK.getId(floor.getBlock()).getPath();
        if (name.equals("magma_block")) return false;
        for (BlockPos p : toClear(from, to)) {
            if (!passable(world, p) && !diggable(world, p)) return false;
        }
        return true;
    }

    private static boolean passable(World world, BlockPos p) {
        BlockState s = world.getBlockState(p);
        return s.getFluidState().isEmpty() && s.getCollisionShape(world, p).isEmpty();
    }

    private static boolean diggable(World world, BlockPos p) {
        BlockState s = world.getBlockState(p);
        if (s.isAir() || !s.getFluidState().isEmpty()) return false;
        if (s.getHardness(world, p) < 0 || s.hasBlockEntity()) return false; // bedrock, skrzynie
        if (world.getBlockState(p.up()).getBlock() instanceof FallingBlock) return false;
        for (Direction d : Direction.values()) {
            var fluid = world.getBlockState(p.offset(d)).getFluidState();
            if (fluid.isIn(FluidTags.LAVA) || fluid.isIn(FluidTags.WATER)) return false;
        }
        return true;
    }

    private void dig(MinecraftClient client, BlockPos target) {
        ClientPlayerEntity player = client.player;
        var shape = client.world.getBlockState(target).getOutlineShape(client.world, target);
        lookAt(player, shape.isEmpty() ? Vec3d.ofCenter(target)
                : shape.getBoundingBox().getCenter().add(target.getX(), target.getY(), target.getZ()));
        if (client.crosshairTarget instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && diggable(client.world, hit.getBlockPos())
                && (!config.snow || hit.getBlockPos().equals(target)
                    || rankOf(client.world.getBlockState(hit.getBlockPos()), config.activeOres()) >= 0
                    || !passable(client.world, hit.getBlockPos()))) {
            selectTool(player, client.world.getBlockState(hit.getBlockPos()));
            mod.hold(client.options.attackKey, true);
        }
    }

    /** Wybiera z paska najszybsze narzedzie, ktore nie jest na wykonczeniu. */
    private void selectTool(ClientPlayerEntity player, BlockState state) {
        var inv = player.getInventory();
        int bestSlot = inv.getSelectedSlot();
        float bestSpeed = 0;
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getStack(i);
            if (s.isDamageable() && s.getMaxDamage() - s.getDamage() <= config.minDurability) continue;
            float speed = s.getMiningSpeedMultiplier(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                bestSlot = i;
            }
        }
        inv.setSelectedSlot(bestSlot);
    }

    private static int rankOf(BlockState state, List<String> wanted) {
        if (state.isAir()) return -1;
        String name = Registries.BLOCK.getId(state.getBlock()).getPath();
        if (name.startsWith("deepslate_")) name = name.substring("deepslate_".length());
        return wanted.indexOf(name);
    }

    private boolean isWanted(World world, BlockPos p) {
        return rankOf(world.getBlockState(p), config.activeOres()) >= 0;
    }

    private static float yawTo(ClientPlayerEntity player, Vec3d target) {
        Vec3d d = target.subtract(player.getEyePos());
        return (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90f;
    }

    /** Plynnie obraca celownik w strone celu. */
    private static void lookAt(ClientPlayerEntity player, Vec3d target) {
        Vec3d d = target.subtract(player.getEyePos());
        float yaw = yawTo(player, target);
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        float yawStep = MathHelper.clamp(MathHelper.wrapDegrees(yaw - player.getYaw()), -30f, 30f);
        float pitchStep = MathHelper.clamp(pitch - player.getPitch(), -30f, 30f);
        player.setYaw(player.getYaw() + yawStep);
        player.setPitch(player.getPitch() + pitchStep);
    }
}
