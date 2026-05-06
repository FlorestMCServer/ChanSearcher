package ru.florestdev.chanSearcher;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapView;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class ChanSearcher extends JavaPlugin implements CommandExecutor {
    private Economy economy = null;
    private HikariDataSource dataSource;

    @Override
    public void onEnable() {
        if (!setupDatabase()) {
            getLogger().severe("Could not setup database! Disabling.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        if (!setupEconomy()) {
            getLogger().severe("Vault not found! Disabling.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        getCommand("chan").setExecutor(this);
        getServer().getPluginManager().registerEvents(new MapListener(this), this);

        getLogger().info("ChanSearcher enabled. Maps will be restored via MapInitializeEvent.");
    }

    @Override
    public void onDisable() {
        if (dataSource != null) dataSource.close();
    }

    public HikariDataSource getDataSource() {
        return dataSource;
    }

    private boolean setupDatabase() {
        try {
            File dbFile = new File(getDataFolder(), "chans.db");
            if (!getDataFolder().exists()) getDataFolder().mkdirs();

            HikariConfig config = new HikariConfig();
            config.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
            config.setDriverClassName("org.sqlite.JDBC");
            config.setMaximumPoolSize(5);
            dataSource = new HikariDataSource(config);

            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("CREATE TABLE IF NOT EXISTS maps (id INTEGER PRIMARY KEY, image BLOB)");
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        economy = rsp.getProvider();
        return economy != null;
    }

    public BufferedImage getChan(String category, String nsfw) throws IOException {
        String nsfw1 = nsfw.equals("nsfw") ? "True" : "False";
        String apiUrl = String.format("https://api.waifu.im/images?IncludedTags=%s&IsNsfw=%s", category, nsfw1);
        URL url = new URL(apiUrl);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestProperty("User-Agent", "ChanSearcher/1.0");

        if (conn.getResponseCode() != 200) return null;

        try (BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
            StringBuilder content = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) content.append(line);
            JSONObject json = new JSONObject(content.toString());
            JSONArray items = json.getJSONArray("items");

            if (items.length() == 0) return null;

            String imageUrl = items.getJSONObject(0).getString("url");

            return ImageIO.read(new URL(imageUrl));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) return true;
        Player player = (Player) sender;

        if (args.length != 2) {
            player.sendMessage("§cИспользование: /chan <category> <sfw/nsfw>");
            return true;
        }

        if (!economy.has(player, 50.0)) {
            player.sendMessage("§cНужно 50 рублей!");
            return true;
        }

        player.sendMessage("§7Загрузка...");
        String category = args[0];
        String type = args[1];

        Bukkit.getAsyncScheduler().runNow(this, task -> {
            try {
                BufferedImage image = getChan(category, type);
                if (image == null) {
                    Bukkit.getScheduler().runTask(this, () -> player.sendMessage("§cОшибка загрузки (неверная категория или тип)."));
                    return;
                }

                Bukkit.getScheduler().runTask(this, () -> {
                    economy.withdrawPlayer(player, 50.0);
                    giveMap(player, image, category, type);
                });
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(this, () -> player.sendMessage("§cОшибка: " + e.getMessage()));
            }
        });
        return true;
    }

    private void giveMap(Player player, BufferedImage image, String category, String type) {
        MapView map = Bukkit.createMap(player.getWorld());
        map.getRenderers().clear();
        map.addRenderer(new ChanMapRenderer(image));

        int mapId = map.getId();

        Bukkit.getAsyncScheduler().runNow(this, task -> {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement("INSERT OR REPLACE INTO maps (id, image) VALUES (?, ?)")) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(image, "png", baos);
                ps.setInt(1, mapId);
                ps.setBytes(2, baos.toByteArray());
                ps.executeUpdate();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        ItemStack item = new ItemStack(Material.FILLED_MAP);
        MapMeta meta = (MapMeta) item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§d§l" + type.toUpperCase());
            List<String> lore = new ArrayList<>();
            lore.add("§7━━━━━━━━━━━━━━━━━━━━");
            lore.add("§fКатегория: §d" + category);
            lore.add("§fЦена: 50 рублей");
            lore.add("§fContent by FlorestMC.");
            lore.add("§7━━━━━━━━━━━━━━━━━━━━");
            meta.setLore(lore);
            meta.setMapId(mapId);
            item.setItemMeta(meta);
        }

        player.getInventory().addItem(item);
        player.sendMessage("§aКартина получена!");
    }
}