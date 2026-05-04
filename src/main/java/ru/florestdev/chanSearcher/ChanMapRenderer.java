package ru.florestdev.chanSearcher;

import org.bukkit.entity.Player;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapPalette;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import java.awt.Image;
import java.awt.image.BufferedImage;

public class ChanMapRenderer extends MapRenderer {

    private final BufferedImage image;
    private boolean rendered = false;

    public ChanMapRenderer(BufferedImage image) {
        this.image = prepareImage(image);
    }

    private BufferedImage prepareImage(BufferedImage original) {
        Image scaled = original.getScaledInstance(128, 128, Image.SCALE_SMOOTH);
        BufferedImage buffered = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        buffered.getGraphics().drawImage(scaled, 0, 0, null);
        return MapPalette.resizeImage(buffered);
    }

    @Override
    public void render(MapView map, MapCanvas canvas, Player player) {
        if (rendered) return;
        canvas.drawImage(0, 0, image);
        rendered = true;
    }
}