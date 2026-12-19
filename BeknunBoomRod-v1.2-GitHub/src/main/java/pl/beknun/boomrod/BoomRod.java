package pl.beknun.boomrod;

import java.util.List;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;

public final class BoomRod extends JavaPlugin implements Listener {
    private static final String ROD_NAME = ChatColor.GOLD + "" + ChatColor.BOLD + "Beknun BoomRod";

    @Override public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("Beknun BoomRod enabled.");
    }

    @Override public boolean onCommand(org.bukkit.command.CommandSender sender,
            org.bukkit.command.Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Tej komendy może użyć gracz.");
            return true;
        }
        if (!player.hasPermission("boomrod.give")) {
            player.sendMessage(ChatColor.RED + "Brak uprawnień.");
            return true;
        }
        player.getInventory().addItem(createBoomRod());
        player.sendMessage(ChatColor.GREEN + "Otrzymujesz jednorazową Beknun BoomRod!");
        return true;
    }

    private ItemStack createBoomRod() {
        ItemStack rod = new ItemStack(Material.FISHING_ROD);
        ItemMeta meta = rod.getItemMeta();
        meta.setDisplayName(ROD_NAME);
        meta.setLore(List.of(ChatColor.GRAY + "Jedno użycie",
                ChatColor.RED + "Natychmiastowy wybuch"));
        meta.setUnbreakable(true);
        rod.setItemMeta(meta);
        return rod;
    }

    @EventHandler(ignoreCancelled = true)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR &&
                event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        if (item == null || item.getType() != Material.FISHING_ROD || !isBoomRod(item)) return;
        event.setCancelled(true);

        Player shooter = event.getPlayer();
        // Consume exactly one rod from the hand.
        item.setAmount(item.getAmount() - 1);

        double range = getConfig().getDouble("range", 45.0);
        double radius = getConfig().getDouble("damage-radius", 4.0);
        double remainingHealth = getConfig().getDouble("health-after-hit", 4.0);
        RayTraceResult hit = shooter.getWorld().rayTraceBlocks(
                shooter.getEyeLocation(), shooter.getEyeLocation().getDirection(),
                range, FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitPosition() == null) {
            shooter.sendMessage(ChatColor.YELLOW + "Nie trafiono bloku. Wędka została zużyta.");
            return;
        }

        Location center = hit.getHitPosition().toLocation(shooter.getWorld());
        World world = shooter.getWorld();
        // Real Minecraft explosion: entity damage/knockback, but no block destruction.
        world.createExplosion(center, 6.0f, false, false);
        world.spawnParticle(Particle.EXPLOSION, center, 1);
        world.spawnParticle(Particle.FLASH, center, 1);
        world.spawnParticle(Particle.CLOUD, center, 35, 1.2, 1.0, 1.2, 0.08);

        if (getConfig().getBoolean("fire", true)) {
            Block surface = center.getBlock();
            if (!surface.getType().isAir() && surface.getRelative(0, 1, 0).getType().isAir()) {
                surface = surface.getRelative(0, 1, 0);
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Block fireBlock = surface.getRelative(dx, 0, dz);
                    if (fireBlock.getType().isAir()
                            && fireBlock.getRelative(0, -1, 0).getType().isSolid()) {
                        fireBlock.setType(Material.FIRE, false);
                    }
                }
            }
        }

        // Direct health setting intentionally bypasses armor and Protection enchantments.
        for (Player target : world.getPlayers()) {
            if (target.equals(shooter) && !getConfig().getBoolean("hit-shooter", false)) continue;
            if (target.isDead() || target.getLocation().distanceSquared(center) > radius * radius) continue;
            if (target.getHealth() > remainingHealth) {
                target.setNoDamageTicks(0);
                target.setHealth(Math.max(0.5, remainingHealth));
                target.setVelocity(target.getLocation().toVector().subtract(center.toVector())
                        .normalize().multiply(1.35).setY(0.65));
            }
        }
    }

    private boolean isBoomRod(ItemStack item) {
        if (!item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta.hasDisplayName() && ROD_NAME.equals(meta.getDisplayName());
    }
}
