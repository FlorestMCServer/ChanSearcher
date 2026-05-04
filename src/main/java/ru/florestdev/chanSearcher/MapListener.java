package ru.florestdev.chanSearcher;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.MapInitializeEvent;
import org.bukkit.map.MapView;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

public class MapListener implements Listener {
    private final ChanSearcher plugin;

    public MapListener(ChanSearcher plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onMapInit(MapInitializeEvent event) {
        MapView view = event.getMap();
        int id = view.getId();

        // Работаем с БД асинхронно или напрямую (событие MapInit позволяет небольшую задержку)
        try (Connection conn = plugin.getDataSource().getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT image FROM maps WHERE id = ?")) {

            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    byte[] bytes = rs.getBytes("image");
                    if (bytes != null) {
                        BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
                        view.getRenderers().clear();
                        view.addRenderer(new ChanMapRenderer(img));
                    }
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Не удалось восстановить карту #" + id + ": " + e.getMessage());
        }
    }
}