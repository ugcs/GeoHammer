package com.ugcs.geohammer.api.service;

import com.ugcs.geohammer.AppContext;
import com.ugcs.geohammer.chart.Chart;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.map.layer.GridLayer;
import com.ugcs.geohammer.model.LatLon;
import com.ugcs.geohammer.model.MapField;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.service.gridding.GriddingResult;
import com.ugcs.geohammer.util.Check;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

// renders parts of the app to PNG images
@Service
public class ImageService {

    private static final int MIN_GRID_IMAGE_WIDTH = 200;

    private static final int MIN_GRID_IMAGE_SIZE = 100;

    private static final int MAX_GRID_IMAGE_SIZE = 2000;

    // pixels around the grid extent
    private static final int GRID_IMAGE_MARGIN = 10;

    // part of the requested image size the grid extent is fitted to
    private static final double GRID_IMAGE_FILL = 0.95;

    private static final double MIN_EXTENT_METERS = 1e-6;

    private final Model model;

    private final GridLayer gridLayer;

    public ImageService(Model model, GridLayer gridLayer) {
        this.model = Check.notNull(model);
        this.gridLayer = Check.notNull(gridLayer);
    }

    private static byte[] snapshot(Node node) {
        WritableImage image = node.snapshot(new SnapshotParameters(), null);
        return toPng(SwingFXUtils.fromFXImage(image, null));
    }

    private static byte[] toPng(BufferedImage image) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to encode image", e);
        }
    }

    // the chart of the file as it is shown; called on the FX thread
    public byte[] getChartImage(SgyFile file) {
        Chart chart = model.getChart(file);
        Check.condition(chart != null, "File has no chart");
        return snapshot(chart.getRootNode());
    }

    // the app window as it is shown; called on the FX thread
    public byte[] getScreenshot() {
        if (AppContext.stage == null || AppContext.stage.getScene() == null) {
            throw new IllegalStateException("Application window is not available");
        }
        return snapshot(AppContext.stage.getScene().getRoot());
    }

    // the grid of the file inside the bounds, the whole grid when no bounds are set
    public byte[] getGridImage(SgyFile file, int width, @Nullable LatLon min, @Nullable LatLon max) {
        GriddingResult result = gridLayer.getResult(file);
        Check.condition(result != null, "File has no grid");
        // the displayable grid is built asynchronously after gridding
        Check.condition(gridLayer.getGrid(file) != null, "Grid is not ready yet");

        LatLon gridMin = result.minLatLon();
        LatLon gridMax = result.maxLatLon();
        if (min == null || max == null) {
            min = gridMin;
            max = gridMax;
        } else {
            double south = Math.max(min.getLatDgr(), gridMin.getLatDgr());
            double west = Math.max(min.getLonDgr(), gridMin.getLonDgr());
            double north = Math.min(max.getLatDgr(), gridMax.getLatDgr());
            double east = Math.min(max.getLonDgr(), gridMax.getLonDgr());
            Check.condition(south < north && west < east, "Bounds do not intersect the grid extent: "
                    + "latitude " + gridMin.getLatDgr() + ".." + gridMax.getLatDgr()
                    + ", longitude " + gridMin.getLonDgr() + ".." + gridMax.getLonDgr());
            min = new LatLon(south, west);
            max = new LatLon(north, east);
        }
        LatLon center = new LatLon(
                0.5 * (min.getLatDgr() + max.getLatDgr()),
                0.5 * (min.getLonDgr() + max.getLonDgr()));

        MapField field = new MapField();
        field.setPathCenter(center);
        field.setPathEdgeLL(
                new LatLon(max.getLatDgr(), min.getLonDgr()),
                new LatLon(min.getLatDgr(), max.getLonDgr()));
        field.setSceneCenter(center);

        // extent aspect ratio in meters
        double widthMeters = new LatLon(center.getLatDgr(), min.getLonDgr())
                .getDistance(new LatLon(center.getLatDgr(), max.getLonDgr()));
        double heightMeters = new LatLon(min.getLatDgr(), center.getLonDgr())
                .getDistance(new LatLon(max.getLatDgr(), center.getLonDgr()));
        width = Math.clamp(width, MIN_GRID_IMAGE_WIDTH, MAX_GRID_IMAGE_SIZE);
        int height = Math.clamp(Math.round(width * heightMeters / Math.max(MIN_EXTENT_METERS, widthMeters)),
                MIN_GRID_IMAGE_SIZE, MAX_GRID_IMAGE_SIZE);
        field.adjustZoom((int) (width * GRID_IMAGE_FILL), (int) (height * GRID_IMAGE_FILL));

        // crop to the actual extent at the selected zoom
        Point2D corner = field.latLonToScreen(field.getPathRightBottom());
        int imageWidth = Math.clamp(2 * (int) Math.abs(corner.getX()) + 2 * GRID_IMAGE_MARGIN,
                MIN_GRID_IMAGE_SIZE, MAX_GRID_IMAGE_SIZE);
        int imageHeight = Math.clamp(2 * (int) Math.abs(corner.getY()) + 2 * GRID_IMAGE_MARGIN,
                MIN_GRID_IMAGE_SIZE, MAX_GRID_IMAGE_SIZE);

        BufferedImage image = new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = image.createGraphics();
        try {
            g2.translate(imageWidth / 2, imageHeight / 2);
            gridLayer.drawOnMapField(g2, field);
        } finally {
            g2.dispose();
        }
        return toPng(image);
    }
}
