package dev.nordfjell.regen;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.*;
import java.util.logging.Level;

/** Destructive administrative cleanup, never world generation. */
public final class NordRegenPlugin extends JavaPlugin implements Listener {
    private record Selection(UUID world, int x, int z, long expires) {}

    private final Map<UUID, Selection> selections = new ConcurrentHashMap<>();
    private final AtomicReference<Job> active = new AtomicReference<>();
    private CleanupSettings settings;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            settings = CleanupSettings.read(getConfig());
        } catch (IllegalArgumentException e) {
            getLogger().severe("Invalid cleanup config: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        PluginCommand regenCommand = Objects.requireNonNull(getCommand("regenchunk"));
        regenCommand.setExecutor((sender, command, label, args) -> command(sender, label, args));
        regenCommand.setTabCompleter(
                (sender, command, alias, args) ->
                        args.length == 1
                                ? List.of("confirm", "cancel").stream()
                                        .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT)))
                                        .toList()
                                : List.of());
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.getGlobalRegionScheduler().runAtFixedRate(this, ignored -> checkTimeout(), 20, 20);
        getLogger().info("Cleanup radius in chunks: " + settings.radius());
    }

    @Override
    public void onDisable() {
        selections.clear();
        Job job = active.get();
        if (job != null) job.finish("Interrupted by shutdown.");
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        selections.remove(event.getPlayer().getUniqueId());
    }

    private void checkTimeout() {
        Job job = active.get();
        if (job != null && job.tracker.stalled(System.nanoTime()))
            job.finish("Stopped after 30s without progress.");
    }

    private boolean command(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("nordregen.use")) {
            sender.sendMessage("You do not have permission.");
        } else if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can select an area.");
        } else if (Bukkit.isOwnedByCurrentRegion(player)) {
            if (args.length == 0) select(player, label);
            else if (args.length == 1 && args[0].equalsIgnoreCase("cancel")) cancel(player);
            else if (args.length == 1 && args[0].equalsIgnoreCase("confirm")) confirm(player);
            else player.sendMessage("Usage: /" + label + " [confirm|cancel]");
        }
        return true;
    }

    private void cancel(Player player) {
        UUID id = player.getUniqueId();
        boolean pending = selections.remove(id) != null;
        Job job = active.get();
        if (job != null && job.owner.equals(id)) {
            job.finish("Cancelled.");
        } else {
            player.sendMessage(
                    pending ? "Pending cleanup cancelled." : "No cleanup of yours to cancel.");
        }
    }

    private void select(Player player, String label) {
        if (active.get() != null) {
            player.sendMessage("Another cleanup is running.");
            return;
        }
        long now = System.nanoTime();
        selections.entrySet().removeIf(e -> now - e.getValue().expires() >= 0);
        if (selections.size() >= 256 && !selections.containsKey(player.getUniqueId())) {
            player.sendMessage("Too many selections; try later.");
            return;
        }
        Location at = player.getLocation();
        int x = at.getBlockX() >> 4;
        int z = at.getBlockZ() >> 4;
        selections.put(
                player.getUniqueId(),
                new Selection(
                        player.getWorld().getUID(),
                        x,
                        z,
                        now + settings.confirmSeconds() * 1_000_000_000L));
        int count = CleanupArea.circle(x, z, settings.radius()).size();
        Component details =
                Component.text(
                        "Blocks: "
                                + settings.blocks().stream().map(Enum::name).sorted().toList()
                                + "\nEntities: "
                                + settings.entities().stream().map(Enum::name).sorted().toList());
        player.sendMessage(
                Component.text(
                                "Center "
                                        + x
                                        + ", "
                                        + z
                                        + " in "
                                        + player.getWorld().getName()
                                        + ", radius "
                                        + settings.radius()
                                        + " ("
                                        + count
                                        + " chunks, full height). Unloaded chunks skipped."
                                        + " WARNING: permanent removal including contents. No drops or undo. You may fall. [Hover for list]")
                        .hoverEvent(details));
        player.sendMessage(
                "Stay in the center chunk and use /"
                        + label
                        + " confirm within "
                        + settings.confirmSeconds()
                        + "s. /"
                        + label
                        + " cancel stops cleanup.");
    }

    private void confirm(Player player) {
        Selection selection = selections.remove(player.getUniqueId());
        if (selection == null || System.nanoTime() - selection.expires() >= 0) {
            player.sendMessage("Selection missing or expired. Select again.");
            return;
        }
        Location at = player.getLocation();
        if (!selection.world().equals(player.getWorld().getUID())
                || (at.getBlockX() >> 4) != selection.x()
                || (at.getBlockZ() >> 4) != selection.z()) {
            player.sendMessage("Stand in the original center chunk and select again.");
            return;
        }
        Job job = new Job(player.getUniqueId(), player.getWorld(), selection);
        if (!active.compareAndSet(null, job)) {
            player.sendMessage("Another cleanup is running.");
            return;
        }
        player.sendMessage(
                "Cleanup started. Use /regenchunk cancel to stop. Terrain will not regenerate.");
        getLogger()
                .info(
                        "Cleanup requested by "
                                + job.owner
                                + " in "
                                + selection.world()
                                + " center "
                                + selection.x()
                                + ","
                                + selection.z()
                                + " radius "
                                + settings.radius());
        job.scheduleChunk();
    }

    private void notifyOwner(UUID id, String message) {
        if (!isEnabled()) return;
        Player player = Bukkit.getPlayer(id);
        if (player != null)
            player.getScheduler()
                    .execute(
                            this,
                            () -> {
                                if (player.isOnline()) player.sendMessage(message);
                            },
                            null,
                            1);
    }

    private final class Job {
        final UUID owner;
        final World world;
        final List<CleanupArea> area;
        final int minY;
        final int total;
        final AtomicBoolean stopped = new AtomicBoolean();
        final AtomicInteger removedEntities = new AtomicInteger();
        ScheduledTask task;
        final CleanupProgress tracker = new CleanupProgress(System.nanoTime());
        final AtomicInteger removedBlocks = new AtomicInteger();
        int completed;
        int skipped;

        Job(UUID owner, World world, Selection selection) {
            this.owner = owner;
            this.world = world;
            area = CleanupArea.circle(selection.x(), selection.z(), settings.radius());
            minY = world.getMinHeight();
            total = 256 * (world.getMaxHeight() - minY);
        }

        synchronized void scheduleChunk() {
            if (stopped.get()) return;
            CleanupArea point = area.get(completed);
            ChunkWork work = new ChunkWork(point);
            try {
                ScheduledTask scheduled =
                        Bukkit.getRegionScheduler()
                                .runAtFixedRate(
                                        NordRegenPlugin.this,
                                        world,
                                        point.x(),
                                        point.z(),
                                        work::tick,
                                        1,
                                        1);
                task = scheduled;
            } catch (RuntimeException error) {
                fail(point, error);
            }
        }

        synchronized void advance(ScheduledTask current, boolean unloaded) {
            current.cancel();
            if (stopped.get()) return;
            if (unloaded) skipped++;
            completed++;
            tracker.advance(System.nanoTime());
            if (completed == area.size()) finish("Finished.");
            else scheduleChunk();
        }

        synchronized void progress(int index) {
            int percent =
                    (int) ((completed * (long) total + index) * 100 / (area.size() * (long) total));
            if (!stopped.get() && tracker.announce(percent)) {
                notifyOwner(
                        owner,
                        "Area scan " + percent + "%, skipped " + skipped + " unloaded chunks.");
            }
        }

        void fail(CleanupArea point, RuntimeException error) {
            getLogger().log(Level.SEVERE, "Cleanup failed at " + point, error);
            finish("Failed. Check logs.");
        }

        synchronized void finish(String reason) {
            if (!stopped.compareAndSet(false, true)) return;
            ScheduledTask current = task;
            if (current != null) current.cancel();
            active.compareAndSet(this, null);
            String message =
                    reason
                            + " Chunks cleaned: "
                            + (completed - skipped)
                            + "/"
                            + area.size()
                            + ", skipped: "
                            + skipped
                            + ". Removed "
                            + removedBlocks.get()
                            + " blocks and "
                            + removedEntities.get()
                            + " entities. Changes are permanent.";
            getLogger().info(world.getUID() + " center " + area.getFirst() + " " + message);
            notifyOwner(owner, message);
        }

        private final class ChunkWork {
            final CleanupArea point;
            final AtomicInteger outstanding = new AtomicInteger();
            Chunk chunk;
            Entity[] entities;
            int entityIndex;
            int blockIndex;
            long lastRun;

            ChunkWork(CleanupArea point) {
                this.point = point;
            }

            // Folia serializes invocations for this chunk. Only this task owns the scan cursors.
            void tick(ScheduledTask current) {
                if (stopped.get()) {
                    current.cancel();
                    return;
                }
                try {
                    if (!Bukkit.isOwnedByCurrentRegion(world, point.x(), point.z()))
                        throw new IllegalStateException("Wrong region");
                    if (!world.isChunkLoaded(point.x(), point.z())) {
                        if (chunk == null) advance(current, true);
                        else finish("Stopped. Current chunk unloaded during cleanup.");
                        return;
                    }
                    long now = System.nanoTime();
                    long delay = lastRun == 0 ? 0 : now - lastRun;
                    lastRun = now;
                    if (delay > 150_000_000L) return;
                    if (chunk == null) {
                        chunk = world.getChunkAt(point.x(), point.z());
                        entities = chunk.getEntities();
                        tracker.advance(System.nanoTime());
                        return;
                    }
                    long deadline = now + settings.budgetNanos();
                    int before = entityIndex + blockIndex;
                    scanEntities(deadline);
                    scanBlocks(deadline);
                    if (before != entityIndex + blockIndex) tracker.advance(System.nanoTime());
                    progress(blockIndex);
                    if (blockIndex == total
                            && entityIndex == entities.length
                            && outstanding.get() == 0) advance(current, false);
                } catch (RuntimeException error) {
                    fail(point, error);
                }
            }

            void scanEntities(long deadline) {
                for (int i = 0;
                        i < settings.entityChecks()
                                && entityIndex < entities.length
                                && outstanding.get() < 32
                                && !stopped.get()
                                && System.nanoTime() < deadline;
                        i++) {
                    Entity entity = entities[entityIndex++];
                    if (entity instanceof Player || !settings.entities().contains(entity.getType()))
                        continue;
                    scheduleRemoval(entity);
                }
            }

            void scheduleRemoval(Entity entity) {
                outstanding.incrementAndGet();
                AtomicBoolean released = new AtomicBoolean();
                Runnable release =
                        () -> {
                            if (released.compareAndSet(false, true)) outstanding.decrementAndGet();
                        };
                try {
                    if (!entity.getScheduler()
                            .execute(
                                    NordRegenPlugin.this,
                                    () -> {
                                        try {
                                            removeIfPresent(entity);
                                        } catch (RuntimeException error) {
                                            fail(point, error);
                                        } finally {
                                            release.run();
                                        }
                                    },
                                    release,
                                    1)) release.run();
                } catch (RuntimeException error) {
                    release.run();
                    throw error;
                }
            }

            void removeIfPresent(Entity entity) {
                if (stopped.get() || !entity.isValid() || entity instanceof Player) return;
                Location location = entity.getLocation();
                if (world.equals(location.getWorld())
                        && (location.getBlockX() >> 4) == point.x()
                        && (location.getBlockZ() >> 4) == point.z()
                        && settings.entities().contains(entity.getType())
                        && !stopped.get()) {
                    entity.remove();
                    removedEntities.incrementAndGet();
                }
            }

            void scanBlocks(long deadline) {
                for (int i = 0;
                        i < settings.blockChecks()
                                && blockIndex < total
                                && !stopped.get()
                                && System.nanoTime() < deadline;
                        i++) {
                    int index = blockIndex++;
                    var block =
                            chunk.getBlock(index & 15, minY + (index >>> 8), (index >>> 4) & 15);
                    if (!settings.blocks().contains(block.getType()) || stopped.get()) continue;
                    if (block.getState() instanceof org.bukkit.block.Container container) {
                        container.getSnapshotInventory().clear();
                        if (!container.update(true, false))
                            throw new IllegalStateException("Could not clear container");
                    }
                    block.setType(Material.AIR, false);
                    removedBlocks.incrementAndGet();
                }
            }
        }
    }
}
